package com.openstyle.mobile.audio

import android.media.AudioDeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioInputRouterTest {

    private val builtin = AudioInputDevice(1, "Microfone do celular", AudioInputKind.BUILTIN_MIC, AudioDeviceInfo.TYPE_BUILTIN_MIC)
    private val wired = AudioInputDevice(2, "Microfone USB-C", AudioInputKind.WIRED_OR_USB, AudioDeviceInfo.TYPE_USB_HEADSET)
    private val buds = AudioInputDevice(3, "Galaxy Buds3 Pro", AudioInputKind.BLUETOOTH, AudioDeviceInfo.TYPE_BLUETOOTH_SCO)

    @Test
    fun `auto prefers wired then bluetooth then builtin`() {
        assertEquals(wired, AudioInputRouter.resolvePreferredDevice(AudioInputPreference.AUTO, listOf(builtin, buds, wired)))
        assertEquals(buds, AudioInputRouter.resolvePreferredDevice(AudioInputPreference.AUTO, listOf(builtin, buds)))
        assertEquals(builtin, AudioInputRouter.resolvePreferredDevice(AudioInputPreference.AUTO, listOf(builtin)))
    }

    @Test
    fun `builtin forces phone mic even when bluetooth and wired are connected`() {
        assertEquals(builtin, AudioInputRouter.resolvePreferredDevice(AudioInputPreference.BUILTIN, listOf(builtin, buds, wired)))
    }

    @Test
    fun `bluetooth picks headset when connected and falls back to builtin otherwise`() {
        assertEquals(buds, AudioInputRouter.resolvePreferredDevice(AudioInputPreference.BLUETOOTH, listOf(builtin, buds)))
        assertEquals(builtin, AudioInputRouter.resolvePreferredDevice(AudioInputPreference.BLUETOOTH, listOf(builtin)))
    }

    @Test
    fun `empty device list returns null safely`() {
        assertNull(AudioInputRouter.resolvePreferredDevice(AudioInputPreference.AUTO, emptyList()))
    }
}
