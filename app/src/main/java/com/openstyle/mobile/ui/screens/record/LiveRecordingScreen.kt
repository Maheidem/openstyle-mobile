package com.openstyle.mobile.ui.screens.record

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.outlined.Stop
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
import com.openstyle.mobile.ui.components.DashedEmptyState
import com.openstyle.mobile.ui.components.EditorialButton
import com.openstyle.mobile.ui.components.EditorialButtonStyle
import com.openstyle.mobile.ui.components.EditorialCard
import com.openstyle.mobile.ui.components.LiveBadge
import com.openstyle.mobile.ui.components.MonoEyebrow
import com.openstyle.mobile.ui.components.NeutralBadge
import com.openstyle.mobile.ui.components.PageHeader
import com.openstyle.mobile.ui.components.formatDurationMs
import com.openstyle.mobile.ui.components.rememberOpenstyleHaptics
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import com.openstyle.mobile.ui.theme.SpaceGroteskFamily
import com.openstyle.mobile.ui.theme.UrbanistFamily
import java.util.Locale

@Composable
fun LiveRecordingScreen(
    container: AppContainer,
    transcriptionId: String,
    previewPartialDraft: LivePartialDraft? = null,
    onKeepInBackground: () -> Unit = {},
    onFinishedNavigateToDetail: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = OpenstyleTheme.colors
    val haptics = rememberOpenstyleHaptics()
    var showBackConfirmDialog by remember { mutableStateOf(false) }

    val liveState by container.liveRecorder.state.collectAsState()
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
                        modifier = Modifier.weight(1f),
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
                        style = EditorialButtonStyle.LIVE,
                        enabled = !liveState.isStopping,
                        modifier = Modifier.weight(1f),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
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
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (liveState.isPaused) {
                    NeutralBadge(text = "PAUSADO")
                } else {
                    LiveBadge(
                        text = if (liveState.isStopping) "FINALIZANDO" else "AO VIVO",
                        showDot = !liveState.isStopping,
                    )
                }
                val modelBadge = buildString {
                    append(
                        ModelCatalog.friendlyDisplayLabel(
                            liveState.activeModelLabel.ifBlank { entity?.modelLabel ?: "COHERE 2.0" },
                        ),
                    )
                    append(" · ")
                    append((liveState.language.ifBlank { entity?.language ?: "auto" }).uppercase(Locale.US))
                }
                NeutralBadge(text = modelBadge)
            }

            Spacer(modifier = Modifier.height(12.dp))
            PageHeader(
                title = when {
                    liveState.isStopping -> "Finalizando"
                    liveState.isPaused -> "Gravação pausada"
                    else -> "Gravando"
                },
            )

            Spacer(modifier = Modifier.height(14.dp))

            EditorialCard(
                liveHighlighted = !liveState.isPaused,
                padding = PaddingValues(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = formatDurationMs(liveState.elapsedMs),
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 36.sp,
                        lineHeight = 38.sp,
                        letterSpacing = (-0.5).sp,
                        color = colors.foreground,
                    )
                    val statusText = when {
                        liveState.isStopping -> "FINALIZANDO ÚLTIMO TRECHO..."
                        liveState.isProcessingUtterance -> "FECHANDO FRASE..."
                        liveState.isUpdatingPartial -> "ATUALIZANDO RASCUNHO..."
                        liveState.isPaused -> "MICROFONE EM PAUSA"
                        else -> "ESCUTANDO MICROFONE"
                    }
                    MonoEyebrow(
                        text = statusText,
                        color = if (liveState.isPaused) colors.mutedForeground else colors.live,
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Coral-fenced live audio meter bars
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    liveState.waveformBars.forEach { amplitude ->
                        val frac = amplitude.coerceIn(0.08f, 1.0f)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height((40f * frac).dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (!liveState.isPaused && frac > 0.16f) {
                                        colors.live
                                    } else {
                                        colors.border
                                    },
                                ),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MonoEyebrow("TRANSCRIÇÃO EM TEMPO REAL")
                if (visiblePartial != null) {
                    MonoEyebrow("RASCUNHO ATIVO", color = colors.mutedForeground)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            if (segments.isEmpty() && visiblePartial == null) {
                DashedEmptyState(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Fale naturalmente",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 20.sp,
                        color = colors.foreground,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Rascunhos em itálico aparecem a cada ~3 s enquanto você fala e se fixam pontuados após uma pausa curta.",
                        fontFamily = UrbanistFamily,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        color = colors.mutedForeground,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                EditorialCard(
                    modifier = Modifier.weight(1f),
                    padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        items(segments, key = { it.id }) { seg ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(
                                    text = formatDurationMs(seg.startMs),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = colors.mutedForeground,
                                    modifier = Modifier
                                        .width(52.dp)
                                        .padding(top = 4.dp),
                                )
                                Text(
                                    text = seg.text,
                                    fontFamily = UrbanistFamily,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 15.5.sp,
                                    lineHeight = 23.sp,
                                    color = colors.foreground,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        if (visiblePartial != null) {
                            item(key = "live_partial_${visiblePartial.chunkIndex}") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Text(
                                        text = formatDurationMs(visiblePartial.startMs),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        color = colors.live,
                                        modifier = Modifier
                                            .width(52.dp)
                                            .padding(top = 4.dp),
                                    )
                                    Text(
                                        text = "${visiblePartial.text} …",
                                        fontFamily = UrbanistFamily,
                                        fontWeight = FontWeight.Normal,
                                        fontStyle = FontStyle.Italic,
                                        fontSize = 15.5.sp,
                                        lineHeight = 23.sp,
                                        color = colors.mutedForeground,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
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
