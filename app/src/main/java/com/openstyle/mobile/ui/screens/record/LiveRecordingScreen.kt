package com.openstyle.mobile.ui.screens.record

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openstyle.mobile.AppContainer
import com.openstyle.mobile.audio.LivePartialDraft
import com.openstyle.mobile.data.db.TranscriptionStatus
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.service.TranscriptionService
import com.openstyle.mobile.ui.components.AudioInputPill
import com.openstyle.mobile.ui.components.AudioInputSelectorSheet
import com.openstyle.mobile.ui.components.CoralSignalDot
import com.openstyle.mobile.ui.components.CoralStopSquare
import com.openstyle.mobile.ui.components.DashedEmptyState
import com.openstyle.mobile.ui.components.EditorialButton
import com.openstyle.mobile.ui.components.EditorialButtonStyle
import com.openstyle.mobile.ui.components.LiveBadge
import com.openstyle.mobile.ui.components.MonoEyebrow
import com.openstyle.mobile.ui.components.NeutralBadge
import com.openstyle.mobile.ui.components.OpenstyleTopNavBar
import com.openstyle.mobile.ui.components.formatDurationMs
import com.openstyle.mobile.ui.components.rememberOpenstyleHaptics
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import com.openstyle.mobile.ui.theme.SpaceGroteskFamily
import com.openstyle.mobile.ui.theme.UrbanistFamily
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun LiveRecordingScreen(
    container: AppContainer,
    transcriptionId: String,
    previewPartialDraft: LivePartialDraft? = null,
    previewElapsedMs: Long? = null,
    previewWaveformBars: List<Float>? = null,
    onKeepInBackground: () -> Unit = {},
    onFinishedNavigateToDetail: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = OpenstyleTheme.colors
    val haptics = rememberOpenstyleHaptics()
    val scope = rememberCoroutineScope()
    var showBackConfirmDialog by remember { mutableStateOf(false) }
    var showAudioInputSheet by remember { mutableStateOf(false) }

    val settings by container.preferences.settingsFlow.collectAsState(
        initial = com.openstyle.mobile.data.prefs.UserSettings(activeModelId = container.recommendedModelId),
    )
    val audioInputState by container.audioInputRouter.state.collectAsState()
    LaunchedEffect(settings.preferredAudioInput) {
        container.audioInputRouter.refreshDevices(settings.preferredAudioInput)
    }

    val liveState by container.liveRecorder.state.collectAsState()
    val handleBackNavigation: () -> Unit = {
        if (liveState.isRecording && !liveState.isStopping) {
            showBackConfirmDialog = true
        } else {
            onKeepInBackground()
        }
    }
    BackHandler(enabled = liveState.isRecording && !liveState.isStopping) {
        showBackConfirmDialog = true
    }

    val entity by remember(transcriptionId) {
        container.repository.observeById(transcriptionId)
    }.collectAsState(initial = null)
    val segments by remember(transcriptionId) {
        container.repository.observeSegments(transcriptionId)
    }.collectAsState(initial = emptyList())
    val listState = rememberLazyListState()

    val visiblePartial = remember(liveState.partialDraft, previewPartialDraft, segments) {
        val candidate = liveState.partialDraft ?: previewPartialDraft
        candidate?.takeIf { draft -> segments.none { seg -> seg.chunkIndex >= draft.chunkIndex } }
    }

    LaunchedEffect(segments.size, visiblePartial?.text) {
        val totalRows = segments.size + if (visiblePartial != null) 1 else 0
        if (totalRows > 0) {
            listState.animateScrollToItem(totalRows - 1)
        }
    }

    LaunchedEffect(entity?.status) {
        if (entity?.status == TranscriptionStatus.DONE && previewPartialDraft == null) {
            onFinishedNavigateToDetail(transcriptionId)
        }
    }

    val modelBadge = remember(liveState.activeModelLabel, liveState.language, entity?.modelLabel, entity?.language) {
        buildString {
            append(
                ModelCatalog.friendlyDisplayLabel(
                    liveState.activeModelLabel.ifBlank { entity?.modelLabel ?: "COHERE 2.0" },
                ),
            )
            append(" · ")
            append((liveState.language.ifBlank { entity?.language ?: "auto" }).uppercase(Locale.US))
        }
    }

    Scaffold(
        containerColor = colors.background,
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
                    .navigationBarsPadding(),
            ) {
                HorizontalDivider(thickness = 1.dp, color = colors.border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EditorialButton(
                        text = if (liveState.isPaused) "Retomar" else "Pausar",
                        onClick = {
                            haptics.confirm()
                            if (liveState.isPaused) {
                                TranscriptionService.resumeLiveRecording(context)
                            } else {
                                TranscriptionService.pauseLiveRecording(context)
                            }
                        },
                        style = EditorialButtonStyle.OUTLINE,
                        enabled = !liveState.isStopping,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                        leadingIcon = {
                            Icon(
                                imageVector = if (liveState.isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                    EditorialButton(
                        text = if (liveState.isStopping) "Finalizando..." else "Finalizar",
                        onClick = {
                            haptics.confirm()
                            TranscriptionService.stopLiveRecording(context)
                        },
                        style = EditorialButtonStyle.PRIMARY,
                        enabled = !liveState.isStopping,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                        leadingIcon = {
                            CoralStopSquare()
                        },
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding),
        ) {
            // 1. Standardized Level 1 OpenstyleTopNavBar (56dp + 1dp hairline)
            OpenstyleTopNavBar(
                onBack = handleBackNavigation,
                backContentDescription = "Voltar para a biblioteca",
                contextContent = {
                    if (liveState.isPaused) {
                        NeutralBadge(text = "PAUSADO")
                    } else {
                        LiveBadge(
                            text = if (liveState.isStopping) "FINALIZANDO" else "AO VIVO",
                            showDot = !liveState.isStopping,
                        )
                    }
                },
                actions = {
                    MonoEyebrow(
                        text = modelBadge,
                        color = colors.mutedForeground,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                },
            )

            // 2. Unboxed Live Recording Stage (no red card wrapper)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val displayElapsedMs = if (liveState.elapsedMs > 0L) {
                        liveState.elapsedMs
                    } else {
                        previewElapsedMs ?: 0L
                    }
                    Text(
                        text = formatDurationMs(displayElapsedMs),
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 40.sp,
                        lineHeight = 46.sp,
                        letterSpacing = (-1.0).sp,
                        color = colors.foreground,
                    )
                    val statusText = when {
                        liveState.isStopping -> "FINALIZANDO..."
                        liveState.isProcessingUtterance -> "FECHANDO FRASE..."
                        liveState.isUpdatingPartial -> "ATUALIZANDO..."
                        liveState.isPaused -> "EM PAUSA"
                        else -> "ESCUTANDO VOZ"
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!liveState.isPaused && !liveState.isStopping) {
                            CoralSignalDot(size = 7.dp, pulsing = true)
                        }
                        MonoEyebrow(
                            text = statusText,
                            color = colors.mutedForeground,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Fluid continuous live waveform: muted history -> Blue Fence active speech -> Coral live tip
                val bars = previewWaveformBars ?: liveState.waveformBars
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
                            liveState.isPaused || frac <= 0.16f -> colors.border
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
                AudioInputPill(
                    inputState = audioInputState,
                    preferredMode = settings.preferredAudioInput,
                    onClick = {
                        haptics.tick()
                        container.audioInputRouter.refreshDevices(settings.preferredAudioInput)
                        showAudioInputSheet = true
                    },
                )
            }

            HorizontalDivider(thickness = 1.dp, color = colors.border.copy(alpha = 0.72f))

            // 3. Unboxed Live Transcript Stream (shared 16.5sp reading rhythm with Detail)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 20.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MonoEyebrow("TRANSCRIÇÃO AO VIVO")
                    if (visiblePartial != null) {
                        MonoEyebrow("RASCUNHO ATIVO", color = colors.accentPassiveInk)
                    }
                }

                if (segments.isEmpty() && visiblePartial == null) {
                    DashedEmptyState(
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = 16.dp),
                    ) {
                        Text(
                            text = "Fale naturalmente",
                            fontFamily = SpaceGroteskFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 20.sp,
                            color = colors.foreground,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Rascunhos em itálico aparecem enquanto você fala e se fixam pontuados após uma pausa curta.",
                            fontFamily = UrbanistFamily,
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                            color = colors.mutedForeground,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(top = 2.dp, bottom = 20.dp),
                    ) {
                        items(segments, key = { it.id }) { seg ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.border),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = formatDurationMs(seg.startMs),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp,
                                        color = colors.mutedForeground,
                                    )
                                    Text(
                                        text = seg.text,
                                        fontFamily = UrbanistFamily,
                                        fontWeight = FontWeight.Normal,
                                        fontSize = 16.5.sp,
                                        lineHeight = 26.sp,
                                        color = colors.foreground,
                                    )
                                }
                            }
                        }

                        if (visiblePartial != null) {
                            item(key = "live_partial_${visiblePartial.chunkIndex}") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(colors.accentPassiveBg)
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(colors.ring),
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            CoralSignalDot(size = 6.dp, pulsing = !liveState.isPaused)
                                            Text(
                                                text = "${formatDurationMs(visiblePartial.startMs)} · OUVINDO",
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.5.sp,
                                                lineHeight = 15.sp,
                                                letterSpacing = 0.7.sp,
                                                color = colors.accentPassiveInk,
                                            )
                                        }
                                        Text(
                                            text = "${visiblePartial.text} …",
                                            fontFamily = UrbanistFamily,
                                            fontWeight = FontWeight.Normal,
                                            fontStyle = FontStyle.Italic,
                                            fontSize = 16.5.sp,
                                            lineHeight = 26.sp,
                                            color = colors.foreground,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAudioInputSheet) {
        AudioInputSelectorSheet(
            inputState = audioInputState,
            preferredMode = settings.preferredAudioInput,
            onSelectMode = { mode ->
                scope.launch {
                    container.preferences.setPreferredAudioInput(mode)
                    container.audioInputRouter.refreshDevices(mode)
                }
            },
            onBluetoothPermissionResult = {
                container.audioInputRouter.refreshDevices(settings.preferredAudioInput)
            },
            onDismiss = { showAudioInputSheet = false },
        )
    }

    if (showBackConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showBackConfirmDialog = false },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Gravação em andamento",
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 20.sp,
                    color = colors.foreground,
                )
            },
            text = {
                Text(
                    text = "Você pode manter a gravação rodando em segundo plano (inclusive com a tela bloqueada) ou finalizar agora.",
                    fontFamily = UrbanistFamily,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = colors.mutedForeground,
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showBackConfirmDialog = false
                            haptics.confirm()
                            TranscriptionService.stopLiveRecording(context)
                        },
                    ) {
                        Text(
                            text = "Finalizar",
                            color = colors.live,
                            fontFamily = UrbanistFamily,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    TextButton(
                        onClick = {
                            showBackConfirmDialog = false
                            onKeepInBackground()
                        },
                    ) {
                        Text(
                            text = "Manter em 2º plano",
                            color = colors.accentPassiveInk,
                            fontFamily = UrbanistFamily,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackConfirmDialog = false }) {
                    Text("Continuar aqui", color = colors.mutedForeground, fontFamily = UrbanistFamily)
                }
            },
        )
    }
}
