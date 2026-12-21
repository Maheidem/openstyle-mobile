package com.openstyle.mobile.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BluetoothAudio
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.HeadsetMic
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openstyle.mobile.audio.AudioInputKind
import com.openstyle.mobile.audio.AudioInputPreference
import com.openstyle.mobile.audio.AudioInputState
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import com.openstyle.mobile.ui.theme.SpaceGroteskFamily
import com.openstyle.mobile.ui.theme.UrbanistFamily
import java.util.Locale

fun audioInputIcon(kind: AudioInputKind): ImageVector = when (kind) {
    AudioInputKind.BLUETOOTH -> Icons.Outlined.BluetoothAudio
    AudioInputKind.WIRED_OR_USB -> Icons.Outlined.HeadsetMic
    AudioInputKind.BUILTIN_MIC -> Icons.Outlined.PhoneAndroid
}

/**
 * Compact audio input source indicator & selector pill (Design System `audio-input-pill`).
 */
@Composable
fun AudioInputPill(
    inputState: AudioInputState,
    preferredMode: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenstyleTheme.colors
    val shape = RoundedCornerShape(999.dp)
    val isExternal = inputState.activeKind != AudioInputKind.BUILTIN_MIC
    val bg = if (isExternal) colors.accentPassiveBg else colors.card
    val border = if (isExternal) colors.accentPassiveBorder else colors.border
    val tint = if (isExternal) colors.accentPassiveInk else colors.mutedForeground
    val label = if (preferredMode == AudioInputPreference.BUILTIN) {
        "MIC INTERNO"
    } else {
        inputState.activeLabel.uppercase(Locale.getDefault())
    }

    Row(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "Microfone ativo: ${inputState.activeLabel}. Toque para trocar a entrada de áudio."
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = audioInputIcon(
                if (preferredMode == AudioInputPreference.BUILTIN) AudioInputKind.BUILTIN_MIC else inputState.activeKind,
            ),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.6.sp,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioInputSelectorSheet(
    inputState: AudioInputState,
    preferredMode: String,
    onSelectMode: (String) -> Unit,
    onBluetoothPermissionResult: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val btPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onBluetoothPermissionResult(granted)
    }

    val wiredDevice = inputState.availableDevices.firstOrNull { it.kind == AudioInputKind.WIRED_OR_USB }
    val btDevice = inputState.availableDevices.firstOrNull { it.kind == AudioInputKind.BLUETOOTH }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MonoEyebrow("MICROFONE DE ENTRADA", color = colors.accentPassiveInk)
            Text(
                text = "Escolha a fonte de áudio",
                fontFamily = SpaceGroteskFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 22.sp,
                color = colors.foreground,
            )
            Text(
                text = "Usado tanto na gravação ao vivo quanto no Teclado de Voz Openstyle.",
                fontFamily = UrbanistFamily,
                fontSize = 13.5.sp,
                color = colors.mutedForeground,
            )
            Spacer(modifier = Modifier.height(2.dp))

            AudioInputSheetRow(
                title = "Automático (recomendado)",
                subtitle = "Usa fone conectado (USB-C / Bluetooth) ou microfone do celular",
                icon = audioInputIcon(inputState.activeKind),
                selected = preferredMode == AudioInputPreference.AUTO,
                onClick = {
                    onSelectMode(AudioInputPreference.AUTO)
                    onDismiss()
                },
            )

            AudioInputSheetRow(
                title = "Microfone do celular",
                subtitle = "Força o microfone interno mesmo com fone conectado",
                icon = Icons.Outlined.PhoneAndroid,
                selected = preferredMode == AudioInputPreference.BUILTIN,
                onClick = {
                    onSelectMode(AudioInputPreference.BUILTIN)
                    onDismiss()
                },
            )

            if (wiredDevice != null || preferredMode == AudioInputPreference.WIRED) {
                AudioInputSheetRow(
                    title = wiredDevice?.name ?: "Fone com fio / USB-C",
                    subtitle = if (wiredDevice != null) "Conectado agora" else "Conecte um fone com fio ou USB-C",
                    icon = Icons.Outlined.HeadsetMic,
                    selected = preferredMode == AudioInputPreference.WIRED,
                    onClick = {
                        onSelectMode(AudioInputPreference.WIRED)
                        onDismiss()
                    },
                )
            }

            if (btDevice != null || preferredMode == AudioInputPreference.BLUETOOTH) {
                AudioInputSheetRow(
                    title = btDevice?.name ?: "Fone Bluetooth",
                    subtitle = if (btDevice != null) "Conectado agora (SCO / BLE)" else "Usa fone Bluetooth quando conectado",
                    icon = Icons.Outlined.BluetoothAudio,
                    selected = preferredMode == AudioInputPreference.BLUETOOTH,
                    onClick = {
                        onSelectMode(AudioInputPreference.BLUETOOTH)
                        onDismiss()
                    },
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !inputState.hasBluetoothPermission) {
                Spacer(modifier = Modifier.height(4.dp))
                EditorialCard(padding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BluetoothAudio,
                            contentDescription = null,
                            tint = colors.accentPassiveInk,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Usar fone Bluetooth pelo nome",
                                fontFamily = UrbanistFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = colors.foreground,
                            )
                            Text(
                                text = "Permissão opcional para detectar e rotear fones Bluetooth no Android 12+.",
                                fontFamily = UrbanistFamily,
                                fontSize = 12.sp,
                                color = colors.mutedForeground,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    EditorialButton(
                        text = "Permitir Bluetooth",
                        onClick = {
                            btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        },
                        style = EditorialButtonStyle.OUTLINE,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AudioInputSheetRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(if (selected) colors.accentPassiveBg else colors.background)
            .border(
                BorderStroke(1.dp, if (selected) colors.accentPassiveBorder else colors.border),
                shape,
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "$title. $subtitle${if (selected) ". Selecionado" else ""}"
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.accentPassiveInk else colors.foreground,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = UrbanistFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp,
                color = if (selected) colors.accentPassiveInk else colors.foreground,
            )
            Text(
                text = subtitle,
                fontFamily = UrbanistFamily,
                fontSize = 12.sp,
                color = colors.mutedForeground,
            )
        }
        if (selected) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Selecionado",
                tint = colors.accentPassiveInk,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
