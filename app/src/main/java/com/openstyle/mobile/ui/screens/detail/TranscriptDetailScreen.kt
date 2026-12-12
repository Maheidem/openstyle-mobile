package com.openstyle.mobile.ui.screens.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openstyle.mobile.AppContainer
import com.openstyle.mobile.asr.WordTimestamp
import com.openstyle.mobile.audio.AudioPlayerController
import com.openstyle.mobile.data.db.TranscriptSegmentEntity
import com.openstyle.mobile.data.db.TranscriptionEntity
import com.openstyle.mobile.data.db.TranscriptionSource
import com.openstyle.mobile.data.db.TranscriptionStatus
import com.openstyle.mobile.data.db.WordTimestampCodec
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.model.ModelInstallState
import com.openstyle.mobile.service.TranscriptionService
import com.openstyle.mobile.ui.components.DashedEmptyState
import com.openstyle.mobile.ui.components.EditorialButton
import com.openstyle.mobile.ui.components.EditorialButtonStyle
import com.openstyle.mobile.ui.components.EditorialCard
import com.openstyle.mobile.ui.components.EditorialProgressBar
import com.openstyle.mobile.ui.components.MonoEyebrow
import com.openstyle.mobile.ui.components.NeutralBadge
import com.openstyle.mobile.ui.components.OliveBadge
import com.openstyle.mobile.ui.components.formatDurationMs
import com.openstyle.mobile.ui.theme.DmSansFamily
import com.openstyle.mobile.ui.theme.InstrumentSerifFamily
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscriptDetailScreen(
    container: AppContainer,
    transcriptionId: String,
    initialSeekMs: Long = -1L,
    initialEntity: TranscriptionEntity? = null,
    initialSegments: List<TranscriptSegmentEntity> = emptyList(),
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = OpenstyleTheme.colors
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val entity by remember(transcriptionId) {
        container.repository.observeById(transcriptionId)
    }.collectAsState(initial = initialEntity)
    val segments by remember(transcriptionId) {
        container.repository.observeSegments(transcriptionId)
    }.collectAsState(initial = initialSegments)
    val installStates by container.modelDownloader.states.collectAsState()

    val player = remember(initialEntity?.audioPath, initialSeekMs) {
        AudioPlayerController(scope).apply {
            val path = initialEntity?.audioPath
            if (!path.isNullOrBlank() &&
                initialEntity.status != TranscriptionStatus.RECORDING &&
                initialEntity.status != TranscriptionStatus.DECODING
            ) {
                prepare(path)
                if (initialSeekMs >= 0L) {
                    seekTo(initialSeekMs)
                }
            }
        }
    }
    val playback by player.state.collectAsState()

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    LaunchedEffect(entity?.audioPath, entity?.status) {
        val path = entity?.audioPath
        if (!path.isNullOrBlank() && entity?.status != TranscriptionStatus.RECORDING && entity?.status != TranscriptionStatus.DECODING) {
            player.prepare(path)
        }
    }

    LaunchedEffect(playback.isReady, initialSeekMs) {
        if (playback.isReady && initialSeekMs >= 0L) {
            player.seekTo(initialSeekMs)
        }
    }

    var wordSyncMode by remember { mutableStateOf(true) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showRetranscribeSheet by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        val current = entity ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        val md = buildString {
                            append("# ").append(current.title).append("\n\n")
                            append("- Modelo: ").append(current.modelLabel).append('\n')
                            append("- Idioma: ").append(current.language.uppercase(Locale.US)).append('\n')
                            append("- Duração: ").append(formatDurationMs(current.durationMs)).append("\n\n")
                            append(current.fullText)
                        }
                        os.write(md.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    snackbarHostState.showSnackbar("Transcrição exportada com sucesso.")
                }
            }
        }
    }

    val decodedSegments = remember(segments) {
        segments.map { seg -> seg to WordTimestampCodec.decode(seg.wordsJson) }
    }
    val hasWordTimestamps = remember(decodedSegments) {
        decodedSegments.any { it.second.isNotEmpty() }
    }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            val current = entity
            if (current != null && !TranscriptionStatus.isInProgress(current.status)) {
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
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EditorialButton(
                            text = "Copiar",
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText(current.title, current.fullText))
                                scope.launch { snackbarHostState.showSnackbar("Texto copiado.") }
                            },
                            style = EditorialButtonStyle.INK,
                            enabled = current.fullText.isNotBlank(),
                            modifier = Modifier.weight(1f),
                            leadingIcon = {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                        )
                        EditorialButton(
                            text = "Compartilhar",
                            onClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, current.title)
                                    putExtra(Intent.EXTRA_TEXT, current.fullText)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Compartilhar transcrição"))
                            },
                            style = EditorialButtonStyle.OUTLINE,
                            enabled = current.fullText.isNotBlank(),
                            modifier = Modifier.weight(1f),
                            leadingIcon = {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        val current = entity
        if (current == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                MonoEyebrow("CARREGANDO TRANSCRIÇÃO...")
            }
            return@Scaffold
        }

        val isInProgress = TranscriptionStatus.isInProgress(current.status)
        val audioExists = !current.audioPath.isNullOrBlank() && File(current.audioPath).exists()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "top_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onBack)
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Voltar",
                            tint = colors.foreground,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        MonoEyebrow("BIBLIOTECA", color = colors.foreground)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = {
                                renameDraft = current.title
                                showRenameDialog = true
                            },
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Renomear", tint = colors.foreground, modifier = Modifier.size(19.dp))
                        }
                        if (audioExists && !isInProgress) {
                            IconButton(onClick = { showRetranscribeSheet = true }) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Retranscrever", tint = colors.primary, modifier = Modifier.size(20.dp))
                            }
                        }
                        if (current.fullText.isNotBlank()) {
                            IconButton(onClick = { exportLauncher.launch("${current.title.take(36)}.md") }) {
                                Icon(Icons.Outlined.Download, contentDescription = "Exportar Markdown", tint = colors.foreground, modifier = Modifier.size(19.dp))
                            }
                        }
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Excluir", tint = colors.destructive, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            item(key = "title_meta") {
                val sourceLabel = when (current.source) {
                    TranscriptionSource.LIVE -> "GRAVAÇÃO AO VIVO"
                    TranscriptionSource.SHARE -> "WHATSAPP · SHARE"
                    else -> "ARQUIVO IMPORTADO"
                }
                val dateFmt = SimpleDateFormat("dd MMM yyyy · HH:mm", Locale("pt", "BR"))
                MonoEyebrow("$sourceLabel · ${dateFmt.format(Date(current.createdAt))}")
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = current.title,
                    fontFamily = InstrumentSerifFamily,
                    fontSize = 34.sp,
                    lineHeight = 36.sp,
                    color = colors.foreground,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (current.modelLabel.isNotBlank()) {
                        OliveBadge(text = current.modelLabel, showDot = true)
                    }
                    NeutralBadge(text = current.language.uppercase(Locale.US))
                    NeutralBadge(text = if (current.cleanStyle) "CLEAN" else "VERBATIM")
                    if (current.durationMs > 0L) {
                        NeutralBadge(text = formatDurationMs(current.durationMs))
                    }
                    if (current.rtf != null && current.rtf > 0.0) {
                        NeutralBadge(text = String.format(Locale.US, "%.2fx RTF", current.rtf))
                    }
                }
            }

            if (isInProgress) {
                item(key = "progress_card") {
                    EditorialCard(highlighted = true) {
                        val frac = if (current.totalChunks > 0) {
                            current.completedChunks.toFloat() / current.totalChunks.toFloat()
                        } else {
                            0.18f
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MonoEyebrow(
                                text = when (current.status) {
                                    TranscriptionStatus.DECODING -> "DECODIFICANDO ÁUDIO (MEDIACODEC)..."
                                    TranscriptionStatus.TRANSCRIBING -> if (current.totalChunks > 0) {
                                        "TRANSCREVENDO TRECHO ${current.completedChunks} / ${current.totalChunks}"
                                    } else {
                                        "INICIANDO COHERE 2.0..."
                                    }
                                    else -> "PREPARANDO..."
                                },
                                color = colors.primary,
                            )
                            Text(
                                text = "${(frac * 100).toInt()}%",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = colors.primary,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        EditorialProgressBar(progress = frac)
                        Spacer(modifier = Modifier.height(12.dp))
                        EditorialButton(
                            text = "Cancelar transcrição",
                            onClick = { TranscriptionService.cancelJob(context, current.id) },
                            style = EditorialButtonStyle.DESTRUCTIVE_OUTLINE,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (current.status == TranscriptionStatus.FAILED || current.status == TranscriptionStatus.INTERRUPTED) {
                item(key = "error_card") {
                    EditorialCard {
                        MonoEyebrow(
                            text = if (current.status == TranscriptionStatus.INTERRUPTED) "PROCESSO INTERROMPIDO" else "ERRO NA TRANSCRIÇÃO",
                            color = colors.destructive,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = current.errorMessage ?: "Ocorreu um problema ao processar este áudio.",
                            fontFamily = DmSansFamily,
                            fontSize = 13.5.sp,
                            color = colors.foreground,
                        )
                        if (audioExists) {
                            Spacer(modifier = Modifier.height(12.dp))
                            EditorialButton(
                                text = "Retranscrever áudio salvo",
                                onClick = { showRetranscribeSheet = true },
                                style = EditorialButtonStyle.OLIVE,
                            )
                        }
                    }
                }
            }

            if (audioExists && playback.isReady) {
                item(key = "audio_player") {
                    EditorialCard(padding = PaddingValues(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MonoEyebrow("PLAYER SINCRONIZADO · 10 MS")
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (hasWordTimestamps) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (wordSyncMode) colors.accent else colors.secondary)
                                            .clickable { wordSyncMode = !wordSyncMode }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = if (wordSyncMode) "TOCAR PALAVRA" else "SELEÇÃO LIVRE",
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 9.5.sp,
                                            color = if (wordSyncMode) colors.accentForeground else colors.mutedForeground,
                                            letterSpacing = 0.6.sp,
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(colors.secondary)
                                        .clickable { player.cycleSpeed() }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = String.format(Locale.US, "%.1fx", playback.speed),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp,
                                        color = colors.foreground,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.primary)
                                    .clickable { player.togglePlayPause() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (playback.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    contentDescription = if (playback.isPlaying) "Pausar" else "Reproduzir",
                                    tint = colors.primaryForeground,
                                    modifier = Modifier.size(22.dp),
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Slider(
                                    value = playback.positionMs.toFloat(),
                                    onValueChange = { player.seekTo(it.toLong()) },
                                    valueRange = 0f..(playback.durationMs.coerceAtLeast(1L).toFloat()),
                                    colors = SliderDefaults.colors(
                                        thumbColor = colors.primary,
                                        activeTrackColor = colors.primary,
                                        inactiveTrackColor = colors.muted,
                                    ),
                                    modifier = Modifier.height(26.dp),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = formatDurationMs(playback.positionMs),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp,
                                        color = colors.primary,
                                    )
                                    Text(
                                        text = formatDurationMs(playback.durationMs),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp,
                                        color = colors.mutedForeground,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (decodedSegments.isNotEmpty() && wordSyncMode && hasWordTimestamps) {
                item(key = "transcript_eyebrow") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        MonoEyebrow("TRANSCRIÇÃO")
                        MonoEyebrow("TOQUE EM QUALQUER PALAVRA", color = colors.primary)
                    }
                }
                items(decodedSegments, key = { it.first.id }) { (seg, words) ->
                    val segActiveTime = playback.positionMs.takeIf {
                        playback.isReady && it >= seg.startMs && it <= seg.endMs + 250L
                    }
                    WordSyncedSegmentCard(
                        segment = seg,
                        words = words,
                        activePositionMs = segActiveTime,
                        onSeekToWord = { ms -> player.seekTo(ms) },
                    )
                }
            } else if (current.fullText.isNotBlank()) {
                item(key = "plain_transcript") {
                    MonoEyebrow("TRANSCRIÇÃO (SELEÇÃO LIVRE)")
                    Spacer(modifier = Modifier.height(8.dp))
                    EditorialCard {
                        SelectionContainer {
                            Text(
                                text = current.fullText,
                                fontFamily = DmSansFamily,
                                fontSize = 16.sp,
                                lineHeight = 26.sp,
                                color = colors.foreground,
                            )
                        }
                    }
                }
            } else if (!isInProgress) {
                item(key = "empty_transcript") {
                    DashedEmptyState {
                        MonoEyebrow("SEM FALA DETECTADA")
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Nenhuma fala foi reconhecida neste áudio.",
                            fontFamily = DmSansFamily,
                            fontSize = 14.sp,
                            color = colors.mutedForeground,
                        )
                    }
                }
            }

            item(key = "spacer_end") { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = colors.card,
            title = {
                Text("Renomear transcrição", fontFamily = InstrumentSerifFamily, fontSize = 24.sp, color = colors.foreground)
            },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            container.repository.updateTitle(transcriptionId, renameDraft)
                        }
                        showRenameDialog = false
                    },
                ) {
                    Text("Salvar", color = colors.primary, fontFamily = DmSansFamily, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancelar", color = colors.mutedForeground, fontFamily = DmSansFamily)
                }
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = colors.card,
            title = {
                Text("Excluir transcrição?", fontFamily = InstrumentSerifFamily, fontSize = 24.sp, color = colors.foreground)
            },
            text = {
                Text(
                    "O texto e o arquivo de áudio local serão removidos permanentemente do aparelho.",
                    fontFamily = DmSansFamily,
                    fontSize = 14.sp,
                    color = colors.mutedForeground,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        player.release()
                        scope.launch {
                            container.repository.delete(transcriptionId)
                            onBack()
                        }
                    },
                ) {
                    Text("Excluir", color = colors.destructive, fontFamily = DmSansFamily, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancelar", color = colors.mutedForeground, fontFamily = DmSansFamily)
                }
            },
        )
    }

    if (showRetranscribeSheet) {
        val current = entity
        val installedModels = remember(installStates) {
            ModelCatalog.asrModels.filter { installStates[it.id] is ModelInstallState.Installed }
        }
        var pickedModelId by remember(current?.modelId, installedModels) {
            mutableStateOf(
                current?.modelId?.takeIf { id -> installedModels.any { it.id == id } }
                    ?: installedModels.firstOrNull()?.id
                    ?: ModelCatalog.ID_COHERE_Q8_0,
            )
        }
        var pickedLang by remember(current?.language) { mutableStateOf(current?.language ?: "auto") }
        var pickedClean by remember(current?.cleanStyle) { mutableStateOf(current?.cleanStyle ?: true) }

        ModalBottomSheet(
            onDismissRequest = { showRetranscribeSheet = false },
            containerColor = colors.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                MonoEyebrow("RETRANSCREVER ÁUDIO SALVO", color = colors.primary)
                Text(
                    text = "Escolha o modelo e o idioma",
                    fontFamily = InstrumentSerifFamily,
                    fontSize = 28.sp,
                    color = colors.foreground,
                )

                MonoEyebrow("MODELO INSTALADO")
                installedModels.forEach { spec ->
                    val selected = spec.id == pickedModelId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) colors.primary.copy(alpha = 0.08f) else colors.background)
                            .border(
                                BorderStroke(1.dp, if (selected) colors.primary else colors.border),
                                RoundedCornerShape(10.dp),
                            )
                            .clickable { pickedModelId = spec.id }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(spec.title, fontFamily = DmSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.foreground)
                            Text(spec.subtitle, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = colors.mutedForeground)
                        }
                        if (selected) OliveBadge("ATIVO")
                    }
                }

                MonoEyebrow("IDIOMA")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ModelCatalog.supportedLanguages.take(6).forEach { lang ->
                        val selected = lang.code == pickedLang
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.accent else colors.background)
                                .border(1.dp, if (selected) colors.primary else colors.border, RoundedCornerShape(8.dp))
                                .clickable { pickedLang = lang.code }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = lang.label,
                                fontFamily = DmSansFamily,
                                fontSize = 13.sp,
                                color = if (selected) colors.accentForeground else colors.foreground,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Estilo limpo e pontuado (Clean)", fontFamily = DmSansFamily, fontSize = 14.sp, color = colors.foreground)
                        Text("Desative para transcrição literal (Verbatim)", fontFamily = DmSansFamily, fontSize = 12.sp, color = colors.mutedForeground)
                    }
                    Switch(
                        checked = pickedClean,
                        onCheckedChange = { pickedClean = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primaryForeground, checkedTrackColor = colors.primary),
                    )
                }

                EditorialButton(
                    text = "Iniciar retranscrição",
                    onClick = {
                        showRetranscribeSheet = false
                        player.release()
                        TranscriptionService.enqueueRetranscribeJob(
                            context = context,
                            transcriptionId = transcriptionId,
                            modelId = pickedModelId,
                            language = pickedLang,
                            cleanStyle = pickedClean,
                        )
                    },
                    style = EditorialButtonStyle.OLIVE,
                    enabled = installedModels.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun WordSyncedSegmentCard(
    segment: TranscriptSegmentEntity,
    words: List<WordTimestamp>,
    activePositionMs: Long?,
    onSeekToWord: (Long) -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val activeWordIdx = remember(words, activePositionMs) {
        if (activePositionMs != null && words.isNotEmpty()) {
            WordTimestampCodec.findActiveWordIndex(words, activePositionMs)
        } else {
            -1
        }
    }

    val annotated = remember(words, activeWordIdx, colors) {
        buildAnnotatedString {
            if (words.isEmpty()) {
                append(segment.text)
            } else {
                words.forEachIndexed { idx, w ->
                    if (idx > 0) append(' ')
                    pushStringAnnotation(tag = "WORD_IDX", annotation = idx.toString())
                    if (idx == activeWordIdx) {
                        withStyle(
                            SpanStyle(
                                background = colors.primary.copy(alpha = 0.25f),
                                color = colors.foreground,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        ) {
                            append(w.text)
                        }
                    } else {
                        withStyle(SpanStyle(color = colors.foreground)) {
                            append(w.text)
                        }
                    }
                    pop()
                }
            }
        }
    }

    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    EditorialCard(
        highlighted = activeWordIdx >= 0,
        padding = PaddingValues(16.dp),
    ) {
        Text(
            text = "${formatDurationMs(segment.startMs)} – ${formatDurationMs(segment.endMs)}",
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.sp,
            color = if (activeWordIdx >= 0) colors.primary else colors.mutedForeground,
            letterSpacing = 0.8.sp,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = annotated,
            fontFamily = DmSansFamily,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            onTextLayout = { layoutResult = it },
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(words) {
                    detectTapGestures { offset ->
                        val layout = layoutResult ?: return@detectTapGestures
                        val charOffset = layout.getOffsetForPosition(offset)
                        val ann = annotated.getStringAnnotations("WORD_IDX", charOffset, charOffset).firstOrNull()
                        val idx = ann?.item?.toIntOrNull()
                        if (idx != null && idx in words.indices) {
                            onSeekToWord(words[idx].t0Ms)
                        } else {
                            onSeekToWord(segment.startMs)
                        }
                    }
                },
        )
    }
}
