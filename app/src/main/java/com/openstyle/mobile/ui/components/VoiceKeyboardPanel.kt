package com.openstyle.mobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.KeyboardReturn
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openstyle.mobile.ime.VoiceImeActionType
import com.openstyle.mobile.ime.VoiceImeController
import com.openstyle.mobile.ime.VoiceImePhase
import com.openstyle.mobile.ime.VoiceImeUiState
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import com.openstyle.mobile.ui.theme.SpaceGroteskFamily
import com.openstyle.mobile.ui.theme.UrbanistFamily
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Openstyle Voice IME keyboard panel — Design System v1.0 (`voice-keyboard-panel`).
 *
 * Strictly obeys Coral Fence (live signal dot, waveform tip, stop square inside dark-ink CTA)
 * and Blue Fence (active waveform bars, language pill, send action key).
 */
@Composable
fun VoiceKeyboardPanel(
    state: VoiceImeUiState,
    actionType: VoiceImeActionType,
    onToggleDictation: () -> Unit,
    onSwitchKeyboard: () -> Unit,
    onCycleLanguage: () -> Unit,
    onOpenSettings: () -> Unit,
    onDeleteChar: () -> Unit,
    onDeleteWord: () -> Unit,
    onInsertQuickToken: (String) -> Unit,
    onUndo: () -> Unit,
    onPerformAction: () -> Unit,
    onSetupAction: () -> Unit,
    bottomSafeArea: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val colors = OpenstyleTheme.colors
    val haptics = rememberOpenstyleHaptics()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .padding(bottom = bottomSafeArea),
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.border)

        // 1. Compact utility header (48dp + 1dp hairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OpenstyleBrandMark(size = 22.dp)
                when (state.phase) {
                    VoiceImePhase.LISTENING -> LiveBadge(text = "AO VIVO", showDot = true)
                    VoiceImePhase.PROCESSING -> LiveBadge(text = "FINALIZANDO", showDot = false)
                    VoiceImePhase.LOADING_MODEL -> PassiveBadge(text = "CARREGANDO")
                    else -> MonoEyebrow(
                        text = "OPENSTYLE VOZ",
                        color = colors.mutedForeground,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (state.phase != VoiceImePhase.SETUP_NO_MODEL &&
                    state.phase != VoiceImePhase.SETUP_NO_MIC_PERMISSION
                ) {
                    val langPillText = "${state.activeModelShortLabel} · ${VoiceImeController.languageBadgeCode(state.languageCode)}"
                    Box(
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.accentPassiveBg)
                            .border(1.dp, colors.accentPassiveBorder, RoundedCornerShape(999.dp))
                            .semantics {
                                role = Role.Button
                                contentDescription = "Alternar idioma do ditado, atual $langPillText"
                            }
                            .clickable(role = Role.Button) {
                                haptics.tick()
                                onCycleLanguage()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = langPillText,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            letterSpacing = 0.6.sp,
                            color = colors.accentPassiveInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                IconButton(
                    onClick = {
                        haptics.tick()
                        onOpenSettings()
                    },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Abrir configurações do Teclado de Voz",
                        tint = colors.mutedForeground,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = colors.border.copy(alpha = 0.72f))

        // 2. Center stage (Setup / Busy card OR Unboxed Voice Stage)
        when (state.phase) {
            VoiceImePhase.SETUP_NO_MODEL -> {
                VoiceImeNoticeStage(
                    title = "Baixe o Cohere 2.0 Nano",
                    description = "Modelo compacto (503 MB) otimizado para ditar rápido e 100% offline em qualquer app.",
                    ctaLabel = "Abrir Openstyle",
                    onCtaClick = {
                        haptics.confirm()
                        onSetupAction()
                    },
                    onSwitchKeyboard = {
                        haptics.tick()
                        onSwitchKeyboard()
                    },
                )
                return
            }

            VoiceImePhase.SETUP_NO_MIC_PERMISSION -> {
                VoiceImeNoticeStage(
                    title = "Permita acesso ao microfone",
                    description = "O Openstyle Voz precisa da permissão de microfone para transcrever offline no aparelho.",
                    ctaLabel = "Conceder permissão",
                    onCtaClick = {
                        haptics.confirm()
                        onSetupAction()
                    },
                    onSwitchKeyboard = {
                        haptics.tick()
                        onSwitchKeyboard()
                    },
                )
                return
            }

            VoiceImePhase.MIC_BUSY_LIVE_RECORDING -> {
                VoiceImeNoticeStage(
                    title = "Gravação ao vivo em andamento",
                    description = "Finalize ou pause a gravação principal no Openstyle antes de usar o teclado de voz.",
                    ctaLabel = "Voltar ao teclado",
                    onCtaClick = {
                        haptics.tick()
                        onSwitchKeyboard()
                    },
                    onSwitchKeyboard = {
                        haptics.tick()
                        onSwitchKeyboard()
                    },
                )
                return
            }

            else -> Unit
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 114.dp)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.phase == VoiceImePhase.LISTENING || state.phase == VoiceImePhase.PROCESSING) {
                val bars = state.waveformBars
                val tipStart = (bars.size - 3).coerceAtLeast(0)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    bars.forEachIndexed { idx, amplitude ->
                        val frac = amplitude.coerceIn(0.10f, 1.0f)
                        val barColor = when {
                            state.phase == VoiceImePhase.PROCESSING || frac <= 0.16f -> colors.border
                            idx >= tipStart -> colors.brandCoral
                            else -> colors.ring
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height((40f * frac).dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(barColor),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (state.phase == VoiceImePhase.LISTENING) {
                            CoralSignalDot(size = 7.dp, pulsing = true)
                        }
                        Text(
                            text = formatDurationMs(state.elapsedMs),
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = colors.foreground,
                        )
                    }
                    MonoEyebrow(
                        text = state.statusHint,
                        color = colors.mutedForeground,
                    )
                }
            } else if (state.phase == VoiceImePhase.LOADING_MODEL) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.ring,
                    )
                    Text(
                        text = "Preparando motor local...",
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp,
                        color = colors.foreground,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                MonoEyebrow(
                    text = state.statusHint,
                    color = colors.mutedForeground,
                )
            } else {
                // IDLE / PAUSED state
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(VoiceImeUiState.WAVEFORM_BAR_COUNT) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.border),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = state.errorMessage ?: "Toque em Falar para ditar",
                    fontFamily = UrbanistFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp,
                    color = if (state.errorMessage != null) colors.destructive else colors.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                MonoEyebrow(
                    text = "100% OFFLINE · ${state.activeModelShortLabel}",
                    color = colors.mutedForeground,
                )
            }
        }

        // Quick punctuation & Undo chip strip when paused/idle
        if (state.phase == VoiceImePhase.IDLE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickImeChip(label = "Espaço", contentDesc = "Inserir espaço") {
                    haptics.tick()
                    onInsertQuickToken(" ")
                }
                QuickImeChip(label = ",", contentDesc = "Inserir vírgula") {
                    haptics.tick()
                    onInsertQuickToken(",")
                }
                QuickImeChip(label = ".", contentDesc = "Inserir ponto final") {
                    haptics.tick()
                    onInsertQuickToken(".")
                }
                QuickImeChip(label = "?", contentDesc = "Inserir ponto de interrogação") {
                    haptics.tick()
                    onInsertQuickToken("?")
                }
                if (state.canUndo) {
                    QuickImeChip(
                        label = "Desfazer",
                        contentDesc = "Desfazer último trecho ditado",
                        accent = true,
                    ) {
                        haptics.tick()
                        onUndo()
                    }
                }
            }
        }

        // 3. Ergonomic bottom action dock (>= 48dp touch targets)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Switch back to previous keyboard
            RoundImeKey(
                contentDescription = "Voltar para o teclado anterior",
                onClick = {
                    haptics.tick()
                    onSwitchKeyboard()
                },
            ) {
                Icon(
                    imageVector = Icons.Outlined.Keyboard,
                    contentDescription = null,
                    tint = colors.foreground,
                    modifier = Modifier.size(20.dp),
                )
            }

            // Backspace (tap = char, hold = repeat word delete)
            HoldRepeatBackspaceKey(
                onDeleteChar = {
                    haptics.tick()
                    onDeleteChar()
                },
                onDeleteWord = {
                    haptics.tick()
                    onDeleteWord()
                },
            )

            // Center hero CTA (strictly dark-ink PRIMARY + CoralStopSquare when active)
            val primaryLabel = when (state.phase) {
                VoiceImePhase.LISTENING -> "Parar"
                VoiceImePhase.PROCESSING -> "Finalizando..."
                VoiceImePhase.LOADING_MODEL -> "Carregando..."
                else -> "Falar"
            }
            val primaryEnabled = state.phase != VoiceImePhase.PROCESSING
            EditorialButton(
                text = primaryLabel,
                onClick = {
                    haptics.confirm()
                    onToggleDictation()
                },
                style = EditorialButtonStyle.PRIMARY,
                enabled = primaryEnabled,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp),
                leadingIcon = {
                    when (state.phase) {
                        VoiceImePhase.LISTENING, VoiceImePhase.PROCESSING -> CoralStopSquare()
                        VoiceImePhase.LOADING_MODEL -> CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.primaryForeground,
                        )
                        else -> Icon(
                            imageVector = Icons.Outlined.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
            )

            // Adaptive IME action key (Send / Search / Done / Go / Return)
            val actionIcon = when (actionType) {
                VoiceImeActionType.SEND -> Icons.AutoMirrored.Outlined.Send
                VoiceImeActionType.SEARCH -> Icons.Outlined.Search
                VoiceImeActionType.DONE -> Icons.Outlined.Check
                VoiceImeActionType.GO, VoiceImeActionType.NEXT -> Icons.AutoMirrored.Outlined.ArrowForward
                VoiceImeActionType.NEWLINE -> Icons.AutoMirrored.Outlined.KeyboardReturn
            }
            RoundImeKey(
                contentDescription = actionType.contentDescription,
                accent = actionType != VoiceImeActionType.NEWLINE,
                onClick = {
                    haptics.confirm()
                    onPerformAction()
                },
            ) {
                Icon(
                    imageVector = actionIcon,
                    contentDescription = null,
                    tint = if (actionType != VoiceImeActionType.NEWLINE) colors.accentPassiveInk else colors.foreground,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun VoiceImeNoticeStage(
    title: String,
    description: String,
    ctaLabel: String,
    onCtaClick: () -> Unit,
    onSwitchKeyboard: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        EditorialCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = title,
                fontFamily = SpaceGroteskFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.5.sp,
                lineHeight = 21.sp,
                color = colors.foreground,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                fontFamily = UrbanistFamily,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                color = colors.mutedForeground,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundImeKey(
                    contentDescription = "Voltar para o teclado anterior",
                    onClick = onSwitchKeyboard,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Keyboard,
                        contentDescription = null,
                        tint = colors.foreground,
                        modifier = Modifier.size(20.dp),
                    )
                }
                EditorialButton(
                    text = ctaLabel,
                    onClick = onCtaClick,
                    style = EditorialButtonStyle.PRIMARY,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                )
            }
        }
    }
}

@Composable
private fun RoundImeKey(
    contentDescription: String,
    accent: Boolean = false,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (accent) colors.accentPassiveBg else colors.card)
            .border(
                BorderStroke(1.dp, if (accent) colors.accentPassiveBorder else colors.border),
                CircleShape,
            )
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun HoldRepeatBackspaceKey(
    onDeleteChar: () -> Unit,
    onDeleteWord: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val currentDeleteChar by rememberUpdatedState(onDeleteChar)
    val currentDeleteWord by rememberUpdatedState(onDeleteWord)

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(colors.card)
            .border(BorderStroke(1.dp, colors.border), CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = "Apagar texto. Segure para apagar por palavra"
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        coroutineScope {
                            var repeated = false
                            val repeatJob = launch {
                                delay(380L)
                                repeated = true
                                while (true) {
                                    currentDeleteWord()
                                    delay(240L)
                                }
                            }
                            tryAwaitRelease()
                            repeatJob.cancel()
                            if (!repeated) {
                                currentDeleteChar()
                            }
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.Backspace,
            contentDescription = null,
            tint = colors.foreground,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun QuickImeChip(
    label: String,
    contentDesc: String,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    Box(
        modifier = Modifier
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (accent) colors.accentPassiveBg else colors.card)
            .border(
                BorderStroke(1.dp, if (accent) colors.accentPassiveBorder else colors.border),
                RoundedCornerShape(999.dp),
            )
            .semantics {
                role = Role.Button
                contentDescription = contentDesc
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = if (accent) colors.accentPassiveInk else colors.mutedForeground,
        )
    }
}
