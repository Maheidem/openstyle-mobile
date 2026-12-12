package com.openstyle.mobile.ui.screens.record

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openstyle.mobile.AppContainer
import com.openstyle.mobile.data.db.TranscriptionStatus
import com.openstyle.mobile.service.TranscriptionService
import com.openstyle.mobile.ui.components.DashedEmptyState
import com.openstyle.mobile.ui.components.EditorialButton
import com.openstyle.mobile.ui.components.EditorialButtonStyle
import com.openstyle.mobile.ui.components.EditorialCard
import com.openstyle.mobile.ui.components.EditorialTitle
import com.openstyle.mobile.ui.components.MonoEyebrow
import com.openstyle.mobile.ui.components.OliveBadge
import com.openstyle.mobile.ui.components.formatDurationMs
import com.openstyle.mobile.ui.theme.DmSansFamily
import com.openstyle.mobile.ui.theme.InstrumentSerifFamily
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import java.util.Locale

@Composable
fun LiveRecordingScreen(
    container: AppContainer,
    transcriptionId: String,
    onFinishedNavigateToDetail: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = OpenstyleTheme.colors

    val liveState by container.liveRecorder.state.collectAsState()
    val entity by remember(transcriptionId) {
        container.repository.observeById(transcriptionId)
    }.collectAsState(initial = null)
    val segments by remember(transcriptionId) {
        container.repository.observeSegments(transcriptionId)
    }.collectAsState(initial = emptyList())
    val listState = rememberLazyListState()

    LaunchedEffect(segments.size) {
        if (segments.isNotEmpty()) {
            listState.animateScrollToItem(segments.lastIndex)
        }
    }

    LaunchedEffect(entity?.status) {
        if (entity?.status == TranscriptionStatus.DONE) {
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
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    EditorialButton(
                        text = if (liveState.isPaused) "Retomar" else "Pausar",
                        onClick = {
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
                        onClick = { TranscriptionService.stopLiveRecording(context) },
                        style = EditorialButtonStyle.OLIVE,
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
                MonoEyebrow("AO VIVO · TELA LIGADA OU BLOQUEADA")
                val modelBadge = buildString {
                    append(liveState.activeModelLabel.ifBlank { entity?.modelLabel ?: "COHERE 2.0" })
                    append(" · ")
                    append((liveState.language.ifBlank { entity?.language ?: "auto" }).uppercase(Locale.US))
                }
                OliveBadge(text = modelBadge, showDot = !liveState.isPaused && !liveState.isStopping)
            }

            Spacer(modifier = Modifier.height(14.dp))
            EditorialTitle(
                accentWord = when {
                    liveState.isStopping -> "Finalizando"
                    liveState.isPaused -> "Pausado"
                    else -> "Gravando"
                },
            )

            Spacer(modifier = Modifier.height(16.dp))

            EditorialCard(
                highlighted = !liveState.isPaused,
                padding = PaddingValues(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = formatDurationMs(liveState.elapsedMs),
                        fontFamily = InstrumentSerifFamily,
                        fontSize = 46.sp,
                        lineHeight = 46.sp,
                        color = colors.foreground,
                    )
                    val statusText = when {
                        liveState.isStopping -> "FINALIZANDO ÚLTIMO TRECHO..."
                        liveState.isProcessingUtterance -> "TRANSCREVENDO FRASE..."
                        liveState.isPaused -> "MICROFONE EM PAUSA"
                        else -> "ESCUTANDO MICROFONE"
                    }
                    MonoEyebrow(
                        text = statusText,
                        color = if (liveState.isPaused) colors.mutedForeground else colors.primary,
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Editorial minimalist waveform bars
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    liveState.waveformBars.forEach { amplitude ->
                        val frac = amplitude.coerceIn(0.08f, 1.0f)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height((44f * frac).dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (!liveState.isPaused && frac > 0.16f) {
                                        colors.primary
                                    } else {
                                        colors.border
                                    },
                                ),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            MonoEyebrow("TRANSCRIÇÃO EM TEMPO REAL")
            Spacer(modifier = Modifier.height(10.dp))

            if (segments.isEmpty()) {
                DashedEmptyState(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Fale naturalmente.",
                        fontFamily = InstrumentSerifFamily,
                        fontSize = 24.sp,
                        color = colors.foreground,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Cada frase aparece pontuada aqui logo após uma pausa, com timestamps de 10 ms.",
                        fontFamily = DmSansFamily,
                        fontSize = 13.5.sp,
                        color = colors.mutedForeground,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    items(segments, key = { it.id }) { seg ->
                        EditorialCard(padding = PaddingValues(14.dp)) {
                            Text(
                                text = "${formatDurationMs(seg.startMs)} – ${formatDurationMs(seg.endMs)}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = colors.mutedForeground,
                                letterSpacing = 0.8.sp,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = seg.text,
                                fontFamily = DmSansFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 15.5.sp,
                                lineHeight = 24.sp,
                                color = colors.foreground,
                            )
                        }
                    }
                }
            }
        }
    }
}
