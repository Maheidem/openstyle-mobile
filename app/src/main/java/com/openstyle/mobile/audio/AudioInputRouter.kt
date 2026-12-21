package com.openstyle.mobile.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioRecord
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.Closeable

enum class AudioInputKind {
    BUILTIN_MIC,
    WIRED_OR_USB,
    BLUETOOTH,
}

data class AudioInputDevice(
    val id: Int,
    val name: String,
    val kind: AudioInputKind,
    val deviceType: Int,
)

data class AudioInputState(
    val availableDevices: List<AudioInputDevice> = emptyList(),
    val activeDevice: AudioInputDevice? = null,
    val hasBluetoothPermission: Boolean = true,
) {
    val activeLabel: String
        get() = activeDevice?.name ?: "Microfone do celular"

    val activeKind: AudioInputKind
        get() = activeDevice?.kind ?: AudioInputKind.BUILTIN_MIC
}

object AudioInputPreference {
    const val AUTO = "auto"
    const val BUILTIN = "builtin"
    const val WIRED = "wired"
    const val BLUETOOTH = "bluetooth"

    fun labelFor(mode: String): String = when (mode) {
        BUILTIN -> "Microfone do celular"
        WIRED -> "Fone com fio / USB-C"
        BLUETOOTH -> "Fone Bluetooth"
        else -> "Automático"
    }
}

/**
 * Coordinates microphone input discovery and routing across built-in mic, wired/USB-C headsets,
 * and Bluetooth SCO/BLE headsets (with optional `BLUETOOTH_CONNECT` on Android 12+).
 *
 * Strictly safe when `BLUETOOTH_CONNECT` is denied: built-in & wired inputs always work without
 * ever blocking recording or dictation.
 */
class AudioInputRouter(
    private val context: Context,
) {
    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _state = MutableStateFlow(AudioInputState())
    val state: StateFlow<AudioInputState> = _state.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
        }
    }

    init {
        runCatching {
            audioManager?.registerAudioDeviceCallback(deviceCallback, null)
        }
        refreshDevices()
    }

    fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun refreshDevices(preferredMode: String = AudioInputPreference.AUTO) {
        val btPerm = hasBluetoothPermission()
        val rawInfos = runCatching {
            audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS)?.toList().orEmpty()
        }.getOrDefault(emptyList())

        val parsed = rawInfos.mapNotNull { info -> toInputDevice(info, btPerm) }
            .distinctBy { it.kind to it.name }
            .sortedBy { kindSortOrder(it.kind) }

        val resolved = resolvePreferredDevice(preferredMode, parsed)
        _state.update {
            it.copy(
                availableDevices = parsed,
                activeDevice = resolved ?: it.activeDevice,
                hasBluetoothPermission = btPerm,
            )
        }
    }

    /**
     * Applies preferred audio input routing to [audioRecord] and activates Bluetooth SCO /
     * Communication Device only when a Bluetooth headset is targeted. Always close the returned
     * [AudioRouteHandle] in a `finally` block so Bluetooth never stays stuck in call mode.
     */
    @SuppressLint("MissingPermission")
    fun applyRoute(
        audioRecord: AudioRecord,
        preferredMode: String,
    ): AudioRouteHandle {
        val btPerm = hasBluetoothPermission()
        val rawInfos = runCatching {
            audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS)?.toList().orEmpty()
        }.getOrDefault(emptyList())

        val parsedPairs = rawInfos.mapNotNull { info ->
            toInputDevice(info, btPerm)?.let { dev -> dev to info }
        }
        val parsed = parsedPairs.map { it.first }
        val chosen = resolvePreferredDevice(preferredMode, parsed)
        val chosenInfo = chosen?.let { target ->
            parsedPairs.firstOrNull { it.first.id == target.id }?.second
        }

        var usedCommDevice = false
        var usedLegacySco = false

        if (chosen != null && chosenInfo != null) {
            val shouldForcePreferred = preferredMode != AudioInputPreference.AUTO ||
                chosen.kind != AudioInputKind.BUILTIN_MIC
            if (shouldForcePreferred) {
                runCatching { audioRecord.setPreferredDevice(chosenInfo) }
            }

            if (chosen.kind == AudioInputKind.BLUETOOTH && btPerm) {
                val am = audioManager
                if (am != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val commMatch = runCatching {
                            am.availableCommunicationDevices.firstOrNull { c ->
                                c.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                                    c.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                            }
                        }.getOrNull()
                        if (commMatch != null) {
                            usedCommDevice = runCatching { am.setCommunicationDevice(commMatch) }.getOrDefault(false)
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        runCatching {
                            am.startBluetoothSco()
                            am.isBluetoothScoOn = true
                            usedLegacySco = true
                        }
                    }
                }
            }
        }

        val actualRouted = runCatching { audioRecord.routedDevice }.getOrNull()
            ?.let { toInputDevice(it, btPerm) }
        _state.update {
            it.copy(
                availableDevices = parsed.distinctBy { d -> d.kind to d.name }.sortedBy { d -> kindSortOrder(d.kind) },
                activeDevice = chosen ?: actualRouted,
                hasBluetoothPermission = btPerm,
            )
        }

        return AudioRouteHandle(
            audioManager = audioManager,
            usedCommDevice = usedCommDevice,
            usedLegacySco = usedLegacySco,
        )
    }

    private fun toInputDevice(info: AudioDeviceInfo, hasBtPerm: Boolean): AudioInputDevice? {
        val kind = classifyDeviceType(info.type) ?: return null
        val rawName = runCatching { info.productName?.toString()?.trim() }.getOrNull().orEmpty()
        val label = when (kind) {
            AudioInputKind.BUILTIN_MIC -> "Microfone do celular"
            AudioInputKind.WIRED_OR_USB -> when {
                rawName.isNotBlank() && !isGenericDeviceName(rawName) -> rawName
                info.type == AudioDeviceInfo.TYPE_USB_HEADSET || info.type == AudioDeviceInfo.TYPE_USB_DEVICE ->
                    "Microfone USB-C"
                else -> "Fone com fio"
            }
            AudioInputKind.BLUETOOTH -> when {
                hasBtPerm && rawName.isNotBlank() && !isGenericDeviceName(rawName) -> rawName
                else -> "Fone Bluetooth"
            }
        }
        return AudioInputDevice(
            id = info.id,
            name = label,
            kind = kind,
            deviceType = info.type,
        )
    }

    class AudioRouteHandle(
        private val audioManager: AudioManager?,
        private val usedCommDevice: Boolean,
        private val usedLegacySco: Boolean,
    ) : Closeable {
        override fun close() {
            val am = audioManager ?: return
            if (usedCommDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { am.clearCommunicationDevice() }
                    .onFailure { Log.w(TAG, "clearCommunicationDevice failed: ${it.message}") }
            }
            if (usedLegacySco) {
                @Suppress("DEPRECATION")
                runCatching {
                    am.isBluetoothScoOn = false
                    am.stopBluetoothSco()
                }.onFailure { Log.w(TAG, "stopBluetoothSco failed: ${it.message}") }
            }
        }
    }

    companion object {
        private const val TAG = "OpenstyleAudioRouter"

        internal fun classifyDeviceType(type: Int): AudioInputKind? = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> AudioInputKind.BUILTIN_MIC
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE -> AudioInputKind.WIRED_OR_USB
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET -> AudioInputKind.BLUETOOTH
            else -> null
        }

        private fun kindSortOrder(kind: AudioInputKind): Int = when (kind) {
            AudioInputKind.BLUETOOTH -> 0
            AudioInputKind.WIRED_OR_USB -> 1
            AudioInputKind.BUILTIN_MIC -> 2
        }

        private fun isGenericDeviceName(name: String): Boolean {
            val lower = name.lowercase()
            return lower.startsWith("sm-") ||
                lower == "android" ||
                lower == "phone" ||
                lower == "default"
        }

        /**
         * Pure selection rule tested by `AudioInputRouterTest`:
         * - `builtin` -> prefers `BUILTIN_MIC`
         * - `wired` -> prefers `WIRED_OR_USB`, falls back to `BUILTIN_MIC`
         * - `bluetooth` -> prefers `BLUETOOTH`, falls back to `BUILTIN_MIC`
         * - `auto` -> prefers external headset (`WIRED_OR_USB` then `BLUETOOTH`), else `BUILTIN_MIC`
         */
        fun resolvePreferredDevice(
            preferredMode: String,
            devices: List<AudioInputDevice>,
        ): AudioInputDevice? {
            if (devices.isEmpty()) return null
            val builtin = devices.firstOrNull { it.kind == AudioInputKind.BUILTIN_MIC }
            val wired = devices.firstOrNull { it.kind == AudioInputKind.WIRED_OR_USB }
            val bluetooth = devices.firstOrNull { it.kind == AudioInputKind.BLUETOOTH }
            return when (preferredMode) {
                AudioInputPreference.BUILTIN -> builtin ?: devices.first()
                AudioInputPreference.WIRED -> wired ?: builtin ?: devices.first()
                AudioInputPreference.BLUETOOTH -> bluetooth ?: builtin ?: devices.first()
                else -> wired ?: bluetooth ?: builtin ?: devices.first()
            }
        }
    }
}
