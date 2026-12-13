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
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Subtitles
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openstyle.mobile.AppContainer
import com.openstyle.mobile.asr.WordTimestamp
import com.openstyle.mobile.audio.AudioPlayerController
import com.openstyle.mobile.audio.PlaybackState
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
import com.openstyle.mobile.ui.components.PassiveBadge
import com.openstyle.mobile.ui.components.formatDurationMs
import com.openstyle.mobile.ui.components.rememberOpenstyleHaptics
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import com.openstyle.mobile.ui.theme.SpaceGroteskFamily
import com.openstyle.mobile.ui.theme.UrbanistFamily
import com.openstyle.mobile.util.ExportFormatter
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class TranscriptSearchMatch(
    val segmentIndex: Int,
    val startChar: Int,
    val endChar: Int,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscriptDetailScreen(
    container: AppContainer,
    transcriptionId: String,
    initialSeekMs: Long = -1L,
    initialSearchQuery: String = "",
    initialEntity: TranscriptionEntity? = null,
    initialSegments: List<TranscriptSegmentEntity> = emptyList(),
    initialAutoFollowEnabled: Boolean = true,
    initialFirstVisibleItemIndex: Int = 0,
    previewPlaybackState: PlaybackState? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = OpenstyleTheme.colors
    val haptics = rememberOpenstyleHaptics()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val entity by remember(transcriptionId) {
        container.repository.observeById(transcriptionId)
    }.collectAsState(initial = initialEntity)
    val segments by remember(transcriptionId) {
        container.repository.observeSegments(transcriptionId)
    }.collectAsState(initial = initialSegments)
    val installStates by container.modelDownloader.states.collectAsState()

    val player = remember(initialEntity?.audioPath, initialSeekMs, previewPlaybackState) {
        AudioPlayerController(scope).apply {
            if (previewPlaybackState == null) {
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
    }
    val livePlayback by player.state.collectAsState()
    val playback = previewPlaybackState ?: livePlayback

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    LaunchedEffect(entity?.audioPath, entity?.status, previewPlaybackState) {
        if (previewPlaybackState != null) return@LaunchedEffect
        val path = entity?.audioPath
        if (!path.isNullOrBlank() && entity?.status != TranscriptionStatus.RECORDING && entity?.status != TranscriptionStatus.DECODING) {
            player.prepare(path)
        }
    }

    LaunchedEffect(playback.isReady, initialSeekMs, previewPlaybackState) {
        if (previewPlaybackState == null && playback.isReady && initialSeekMs >= 0L) {
            player.seekTo(initialSeekMs)
        }
    }

    var wordSyncMode by remember { mutableStateOf(true) }
    var autoFollowEnabled by remember { mutableStateOf(initialAutoFollowEnabled) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showRetranscribeSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }

    // In-transcript search state
    var showSearchBar by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery.isNotBlank()) }
    var searchQuery by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery) }
    var activeMatchCursor by remember { mutableIntStateOf(0) }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialFirstVisibleItemIndex)
    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) {
            autoFollowEnabled = false
        }
    }

    fun writeExportUri(uri: android.net.Uri?, payload: String, successMsg: String) {
        if (uri == null) return
        scope.launch {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(payload.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                haptics.confirm()
                snackbarHostState.showSnackbar(successMsg)
            }
        }
    }

    val exportMdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        val current = entity ?: return@rememberLauncherForActivityResult
        writeExportUri(uri, ExportFormatter.formatMarkdown(current, segments), "Markdown exportado.")
    }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        val current = entity ?: return@rememberLauncherForActivityResult
        writeExportUri(uri, ExportFormatter.formatPlainText(current, segments), "Texto (.txt) exportado.")
    }

    val exportSrtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip"),
    ) { uri ->
        writeExportUri(uri, ExportFormatter.formatSrt(segments), "Legendas (.srt) exportadas.")
    }

    val decodedSegments = remember(segments) {
        segments.map { seg -> seg to WordTimestampCodec.decode(seg.wordsJson) }
    }
    val hasWordTimestamps = remember(decodedSegments) {
        decodedSegments.any { it.second.isNotEmpty() }
    }

    val searchMatches = remember(decodedSegments, searchQuery) {
        val needle = searchQuery.trim()
        if (needle.isEmpty()) {
            emptyList()
        } else {
            buildList {
                decodedSegments.forEachIndexed { segIdx, (seg, words) ->
                    val display = if (words.isNotEmpty()) words.joinToString(" ") { it.text } else seg.text
                    var start = 0
                    while (start < display.length) {
                        val found = display.indexOf(needle, startIndex = start, ignoreCase = true)
                        if (found < 0) break
                        add(TranscriptSearchMatch(segIdx, found, found + needle.length))
                        start = found + needle.length
                    }
                }
            }
        }
    }
    val safeMatchCursor = if (searchMatches.isEmpty()) 0 else activeMatchCursor.mod(searchMatches.size)
    val activeMatch = searchMatches.getOrNull(safeMatchCursor)

    val activeSegmentIndex = remember(decodedSegments, playback.positionMs, playback.isReady) {
        if (!playback.isReady || decodedSegments.isEmpty()) {
            -1
        } else {
            val pos = playback.positionMs
            decodedSegments.indexOfFirst { (seg, _) -> pos >= seg.startMs && pos <= seg.endMs + 250L }
        }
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
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        EditorialButton(
                            text = "Copiar",
                            onClick = {
                                haptics.confirm()
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText(current.title, current.fullText))
                                scope.launch { snackbarHostState.showSnackbar("Texto copiado.") }
                            },
                            style = EditorialButtonStyle.PRIMARY,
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
        val hasErrorCard = current.status == TranscriptionStatus.FAILED || current.status == TranscriptionStatus.INTERRUPTED
        val audioExists = !current.audioPath.isNullOrBlank() && File(current.audioPath).exists()
        val showStickyPlayer = (audioExists && playback.isReady) || previewPlaybackState?.isReady == true

        // Exact LazyColumn item offset before the first decoded segment row:
        // title_meta (1) + progress_card (0|1) + error_card (0|1) + transcript_eyebrow (1)
        val firstSegmentLazyIndex = 1 + (if (isInProgress) 1 else 0) + (if (hasErrorCard) 1 else 0) + 1
        val density = LocalDensity.current
        val contextOffsetPx = remember(density) { with(density) { 44.dp.roundToPx() } }

        val isActiveSegmentVisible by remember(activeSegmentIndex, firstSegmentLazyIndex) {
            derivedStateOf {
                if (activeSegmentIndex < 0) return@derivedStateOf true
                val targetIdx = firstSegmentLazyIndex + activeSegmentIndex
                listState.layoutInfo.visibleItemsInfo.any { it.index == targetIdx }
            }
        }

        // Jump smoothly to active search match when query or cursor changes
        LaunchedEffect(activeMatch, firstSegmentLazyIndex) {
            val match = activeMatch ?: return@LaunchedEffect
            autoFollowEnabled = false
            val targetIdx = firstSegmentLazyIndex + match.segmentIndex
            listState.animateScrollToItem(index = targetIdx, scrollOffset = -contextOffsetPx)
        }

        // Auto-follow active spoken segment during playback
        LaunchedEffect(activeSegmentIndex, autoFollowEnabled, playback.isPlaying, wordSyncMode) {
            if (!autoFollowEnabled || !playback.isPlaying || activeSegmentIndex < 0 || !wordSyncMode || !hasWordTimestamps) {
                return@LaunchedEffect
            }
            val targetIdx = firstSegmentLazyIndex + activeSegmentIndex
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIdx }
            val viewportHeight = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
            val comfortablyVisible = visible != null &&
                visible.offset >= layoutInfo.viewportStartOffset &&
                (visible.offset + minOf(visible.size, viewportHeight / 2)) <= (layoutInfo.viewportEndOffset - contextOffsetPx)
            if (!comfortablyVisible) {
                listState.animateScrollToItem(index = targetIdx, scrollOffset = -contextOffsetPx)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding),
        ) {
            // 1. Fixed Top Navigation Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onBack)
                        .padding(vertical = 6.dp, horizontal = 8.dp),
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

                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                    if (current.fullText.isNotBlank()) {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                showSearchBar = !showSearchBar
                                if (!showSearchBar) {
                                    searchQuery = ""
                                    activeMatchCursor = 0
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = "Buscar na transcrição",
                                tint = if (showSearchBar) colors.accentPassiveInk else colors.foreground,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            renameDraft = current.title
                            showRenameDialog = true
                        },
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Renomear", tint = colors.foreground, modifier = Modifier.size(18.dp))
                    }
                    if (audioExists && !isInProgress) {
                        IconButton(onClick = { showRetranscribeSheet = true }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Retranscrever", tint = colors.foreground, modifier = Modifier.size(19.dp))
                        }
                    }
                    if (current.fullText.isNotBlank()) {
                        IconButton(onClick = { showExportSheet = true }) {
                            Icon(Icons.Outlined.Download, contentDescription = "Exportar ou copiar", tint = colors.foreground, modifier = Modifier.size(19.dp))
                        }
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Excluir", tint = colors.destructive, modifier = Modifier.size(19.dp))
                    }
                }
            }

            // 2. Sticky 10 ms Word-Sync Audio Player pinned above transcript scroll
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            if (showStickyPlayer) {
                StickyAudioPlayerBar(
                    playback = playback,
                    hasWordTimestamps = hasWordTimestamps,
                    wordSyncMode = wordSyncMode,
                    onToggleWordSync = {
                        haptics.tick()
                        wordSyncMode = !wordSyncMode
                    },
                    onCycleSpeed = {
                        haptics.tick()
                        player.cycleSpeed()
                    },
                    onTogglePlayPause = {
                        haptics.tick()
                        if (!playback.isPlaying) {
                            autoFollowEnabled = true
                        }
                        player.togglePlayPause()
                    },
                    onSkipBackward = {
                        haptics.tick()
                        player.skipBy(-10_000L)
                    },
                    onSkipForward = {
                        haptics.tick()
                        player.skipBy(10_000L)
                    },
                    onSeekTo = { ms -> player.seekTo(ms) },
                )
                HorizontalDivider(thickness = 1.dp, color = colors.border)
            }

            // 2b. Optional pinned in-transcript search bar
            if (showSearchBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.background)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.card)
                            .border(1.dp, colors.accentPassiveBorder, RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = colors.accentPassiveInk,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Buscar na transcrição...",
                                    fontFamily = UrbanistFamily,
                                    fontSize = 13.5.sp,
                                    color = colors.mutedForeground,
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = {
                                    searchQuery = it
                                    activeMatchCursor = 0
                                },
                                singleLine = true,
                                cursorBrush = SolidColor(colors.ring),
                                textStyle = TextStyle(
                                    color = colors.foreground,
                                    fontFamily = UrbanistFamily,
                                    fontSize = 13.5.sp,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (searchQuery.isNotBlank()) {
                            Text(
                                text = if (searchMatches.isEmpty()) "0/0" else "${safeMatchCursor + 1}/${searchMatches.size}",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 10.5.sp,
                                color = if (searchMatches.isEmpty()) colors.mutedForeground else colors.accentPassiveInk,
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            if (searchMatches.isNotEmpty()) {
                                haptics.tick()
                                activeMatchCursor = (safeMatchCursor - 1).mod(searchMatches.size)
                            }
                        },
                        enabled = searchMatches.size > 1,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowUp,
                            contentDescription = "Ocorrência anterior",
                            tint = if (searchMatches.size > 1) colors.foreground else colors.mutedForeground.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            if (searchMatches.isNotEmpty()) {
                                haptics.tick()
                                activeMatchCursor = (safeMatchCursor + 1).mod(searchMatches.size)
                            }
                        },
                        enabled = searchMatches.size > 1,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = "Próxima ocorrência",
                            tint = if (searchMatches.size > 1) colors.foreground else colors.mutedForeground.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            searchQuery = ""
                            activeMatchCursor = 0
                            showSearchBar = false
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Fechar busca",
                            tint = colors.mutedForeground,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = colors.border)
            }

            // 3. Scrollable Transcript Viewport + Floating "Seguir áudio" Dark Capsule
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "title_meta") {
                        val sourceLabel = when (current.source) {
                            TranscriptionSource.LIVE -> "GRAVAÇÃO AO VIVO"
                            TranscriptionSource.SHARE -> "WHATSAPP · SHARE"
                            else -> "ARQUIVO IMPORTADO"
                        }
                        val dateFmt = SimpleDateFormat("dd MMM yyyy · HH:mm", Locale("pt", "BR"))
                        MonoEyebrow("$sourceLabel · ${dateFmt.format(Date(current.createdAt))}")
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = current.title,
                            fontFamily = SpaceGroteskFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 28.sp,
                            lineHeight = 32.sp,
                            letterSpacing = (-0.56).sp,
                            color = colors.foreground,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (current.modelLabel.isNotBlank()) {
                                PassiveBadge(
                                    text = ModelCatalog.friendlyDisplayLabel(current.modelLabel),
                                    showDot = true,
                                )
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
                                        color = colors.accentPassiveInk,
                                    )
                                    Text(
                                        text = "${(frac * 100).toInt()}%",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        color = colors.accentPassiveInk,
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

                    if (hasErrorCard) {
                        item(key = "error_card") {
                            EditorialCard {
                                MonoEyebrow(
                                    text = if (current.status == TranscriptionStatus.INTERRUPTED) "PROCESSO INTERROMPIDO" else "ERRO NA TRANSCRIÇÃO",
                                    color = colors.destructive,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = current.errorMessage ?: "Ocorreu um problema ao processar este áudio.",
                                    fontFamily = UrbanistFamily,
                                    fontSize = 13.5.sp,
                                    color = colors.foreground,
                                )
                                if (audioExists) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    EditorialButton(
                                        text = "Retranscrever áudio salvo",
                                        onClick = { showRetranscribeSheet = true },
                                        style = EditorialButtonStyle.PRIMARY,
                                    )
                                }
                            }
                        }
                    }

                    if (decodedSegments.isNotEmpty() && wordSyncMode && hasWordTimestamps) {
                        item(key = "transcript_eyebrow") {
                            val countLabel = if (decodedSegments.size == 1) "1 TRECHO" else "${decodedSegments.size} TRECHOS"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MonoEyebrow("TRANSCRIÇÃO · $countLabel")
                                MonoEyebrow("TOQUE NA PALAVRA", color = colors.accentPassiveInk)
                            }
                        }
                        itemsIndexed(decodedSegments, key = { _, pair -> pair.first.id }) { index, (seg, words) ->
                            val isActiveSegment = index == activeSegmentIndex
                            val segActiveTime = playback.positionMs.takeIf { isActiveSegment && playback.isReady }
                            val segMatches = searchMatches.filter { it.segmentIndex == index }
                            val segActiveMatch = activeMatch?.takeIf { it.segmentIndex == index }
                            WordSyncedTranscriptRow(
                                segment = seg,
                                words = words,
                                activePositionMs = segActiveTime,
                                isSegmentActive = isActiveSegment,
                                searchMatches = segMatches,
                                activeSearchMatch = segActiveMatch,
                                onSeekToWord = { ms ->
                                    haptics.tick()
                                    autoFollowEnabled = true
                                    player.seekTo(ms)
                                },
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
                                        fontFamily = UrbanistFamily,
                                        fontSize = 15.5.sp,
                                        lineHeight = 25.sp,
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
                                    fontFamily = UrbanistFamily,
                                    fontSize = 14.sp,
                                    color = colors.mutedForeground,
                                )
                            }
                        }
                    }

                    item(key = "spacer_end") { Spacer(modifier = Modifier.height(52.dp)) }
                }

                // Floating Dark Capsule to resume auto-follow scroll
                val showFollowPill = showStickyPlayer &&
                    wordSyncMode &&
                    hasWordTimestamps &&
                    !autoFollowEnabled &&
                    activeSegmentIndex >= 0 &&
                    (playback.isPlaying || !isActiveSegmentVisible)

                if (showFollowPill) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                haptics.tick()
                                autoFollowEnabled = true
                                val targetIdx = firstSegmentLazyIndex + activeSegmentIndex
                                scope.launch {
                                    listState.animateScrollToItem(index = targetIdx, scrollOffset = -contextOffsetPx)
                                }
                            },
                        shape = RoundedCornerShape(999.dp),
                        color = colors.darkCapsuleBg,
                        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.28f)),
                        shadowElevation = 4.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MyLocation,
                                contentDescription = null,
                                tint = colors.darkCapsuleInk,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "Seguir áudio",
                                fontFamily = UrbanistFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = colors.darkCapsuleInk,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showExportSheet) {
        val current = entity
        if (current != null) {
            val safeFileBase = current.title
                .replace(Regex("[^\\p{L}\\p{N}\\s._-]"), "")
                .trim()
                .take(40)
                .ifBlank { "transcricao" }
            ModalBottomSheet(
                onDismissRequest = { showExportSheet = false },
                containerColor = colors.card,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MonoEyebrow("EXPORTAR & COPIAR", color = colors.accentPassiveInk)
                    Text(
                        text = "Escolha o formato",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 22.sp,
                        color = colors.foreground,
                    )
                    Spacer(modifier = Modifier.height(2.dp))

                    ExportOptionRow(
                        icon = Icons.Outlined.Schedule,
                        title = "Copiar com timestamps",
                        subtitle = "Formato [00:14] Texto por trecho",
                        onClick = {
                            showExportSheet = false
                            haptics.confirm()
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(
                                ClipData.newPlainText(
                                    current.title,
                                    ExportFormatter.formatWithTimestamps(current, segments),
                                ),
                            )
                            scope.launch { snackbarHostState.showSnackbar("Copiado com timestamps.") }
                        },
                    )
                    ExportOptionRow(
                        icon = Icons.Outlined.Subtitles,
                        title = "Exportar legendas (.SRT)",
                        subtitle = "SubRip padrão com marcações de tempo",
                        enabled = segments.isNotEmpty(),
                        onClick = {
                            showExportSheet = false
                            exportSrtLauncher.launch("$safeFileBase.srt")
                        },
                    )
                    ExportOptionRow(
                        icon = Icons.Outlined.Description,
                        title = "Exportar Markdown (.MD)",
                        subtitle = "Cabeçalho com modelo, idioma e timestamps",
                        onClick = {
                            showExportSheet = false
                            exportMdLauncher.launch("$safeFileBase.md")
                        },
                    )
                    ExportOptionRow(
                        icon = Icons.Outlined.Download,
                        title = "Exportar texto puro (.TXT)",
                        subtitle = "Somente os parágrafos transcritos",
                        onClick = {
                            showExportSheet = false
                            exportTxtLauncher.launch("$safeFileBase.txt")
                        },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = colors.card,
            title = {
                Text(
                    "Renomear transcrição",
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 20.sp,
                    color = colors.foreground,
                )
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
                    Text("Salvar", color = colors.accentPassiveInk, fontFamily = UrbanistFamily, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancelar", color = colors.mutedForeground, fontFamily = UrbanistFamily)
                }
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = colors.card,
            title = {
                Text(
                    "Excluir transcrição?",
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 20.sp,
                    color = colors.foreground,
                )
            },
            text = {
                Text(
                    "O texto e o arquivo de áudio local serão removidos permanentemente do aparelho.",
                    fontFamily = UrbanistFamily,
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
                    Text("Excluir", color = colors.destructive, fontFamily = UrbanistFamily, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancelar", color = colors.mutedForeground, fontFamily = UrbanistFamily)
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
                MonoEyebrow("RETRANSCREVER ÁUDIO SALVO", color = colors.accentPassiveInk)
                Text(
                    text = "Escolha o modelo e o idioma",
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 24.sp,
                    color = colors.foreground,
                )

                MonoEyebrow("MODELO INSTALADO")
                installedModels.forEach { spec ->
                    val selected = spec.id == pickedModelId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) colors.accentPassiveBg else colors.background)
                            .border(
                                BorderStroke(1.dp, if (selected) colors.accentPassiveBorder else colors.border),
                                RoundedCornerShape(10.dp),
                            )
                            .clickable { pickedModelId = spec.id }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            val rowTitle = if (spec.isDefaultVariant) {
                                spec.title
                            } else {
                                "${spec.title} · ${spec.quantizationCode}"
                            }
                            val rowSubtitle = if (spec.isDefaultVariant) spec.subtitle else spec.variantTitle
                            Text(rowTitle, fontFamily = UrbanistFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.foreground)
                            Text(rowSubtitle, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = colors.mutedForeground)
                        }
                        if (selected) PassiveBadge("ATIVO")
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
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) colors.accentPassiveBg else colors.background)
                                .border(
                                    1.dp,
                                    if (selected) colors.accentPassiveBorder else colors.border,
                                    RoundedCornerShape(999.dp),
                                )
                                .clickable { pickedLang = lang.code }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = lang.label,
                                fontFamily = UrbanistFamily,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 13.sp,
                                color = if (selected) colors.accentPassiveInk else colors.foreground,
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
                        Text("Estilo limpo e pontuado (Clean)", fontFamily = UrbanistFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = colors.foreground)
                        Text("Desative para transcrição literal (Verbatim)", fontFamily = UrbanistFamily, fontSize = 12.sp, color = colors.mutedForeground)
                    }
                    Switch(
                        checked = pickedClean,
                        onCheckedChange = { pickedClean = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.background,
                            checkedTrackColor = colors.foreground,
                        ),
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
                    style = EditorialButtonStyle.PRIMARY,
                    enabled = installedModels.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ExportOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.background)
            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) colors.foreground else colors.mutedForeground.copy(alpha = 0.45f),
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = UrbanistFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp,
                color = if (enabled) colors.foreground else colors.mutedForeground.copy(alpha = 0.5f),
            )
            Text(
                text = subtitle,
                fontFamily = UrbanistFamily,
                fontSize = 12.sp,
                color = colors.mutedForeground,
            )
        }
    }
}

@Composable
private fun StickyAudioPlayerBar(
    playback: PlaybackState,
    hasWordTimestamps: Boolean,
    wordSyncMode: Boolean,
    onToggleWordSync: () -> Unit,
    onCycleSpeed: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipBackward: () -> Unit,
    onSkipForward: () -> Unit,
    onSeekTo: (Long) -> Unit,
) {
    val colors = OpenstyleTheme.colors
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(playback.positionMs) }
    val displayedMs = if (isScrubbing) scrubPositionMs else playback.positionMs
    val maxDuration = playback.durationMs.coerceAtLeast(1L)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.card)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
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
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (wordSyncMode) colors.accentPassiveBg else colors.secondary)
                            .border(
                                1.dp,
                                if (wordSyncMode) colors.accentPassiveBorder else Color.Transparent,
                                RoundedCornerShape(5.dp),
                            )
                            .clickable(onClick = onToggleWordSync)
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = if (wordSyncMode) "TOCAR PALAVRA" else "SELEÇÃO LIVRE",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 9.5.sp,
                            color = if (wordSyncMode) colors.accentPassiveInk else colors.mutedForeground,
                            letterSpacing = 0.6.sp,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(colors.secondary)
                        .clickable(onClick = onCycleSpeed)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = AudioPlayerController.formatSpeed(playback.speed),
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        color = colors.foreground,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(colors.secondary)
                    .clickable(onClick = onSkipBackward),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Replay10,
                    contentDescription = "Voltar 10 segundos",
                    tint = colors.foreground,
                    modifier = Modifier.size(18.dp),
                )
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (playback.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = if (playback.isPlaying) "Pausar" else "Reproduzir",
                    tint = colors.primaryForeground,
                    modifier = Modifier.size(20.dp),
                )
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(colors.secondary)
                    .clickable(onClick = onSkipForward),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Forward10,
                    contentDescription = "Avançar 10 segundos",
                    tint = colors.foreground,
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Slider(
                    value = displayedMs.toFloat().coerceIn(0f, maxDuration.toFloat()),
                    onValueChange = { value ->
                        isScrubbing = true
                        scrubPositionMs = value.toLong()
                    },
                    onValueChangeFinished = {
                        onSeekTo(scrubPositionMs)
                        isScrubbing = false
                    },
                    valueRange = 0f..maxDuration.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accentPassiveInk,
                        activeTrackColor = colors.accentPassiveInk,
                        inactiveTrackColor = colors.secondary,
                    ),
                    modifier = Modifier.height(22.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatDurationMs(displayedMs),
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        color = colors.accentPassiveInk,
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

/**
 * Clean 2-column Openstyle Mac v3.3 transcript line:
 * fixed-width mono timestamp on the left + tappable word-synced Urbanist paragraph on the right,
 * supporting both 10 ms active word highlight and in-transcript search match highlights.
 */
@Composable
private fun WordSyncedTranscriptRow(
    segment: TranscriptSegmentEntity,
    words: List<WordTimestamp>,
    activePositionMs: Long?,
    isSegmentActive: Boolean,
    searchMatches: List<TranscriptSearchMatch>,
    activeSearchMatch: TranscriptSearchMatch?,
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

    val annotated = remember(words, activeWordIdx, searchMatches, activeSearchMatch, colors) {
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
                                background = colors.accentPassiveBg,
                                color = colors.accentPassiveInk,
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
            val len = this.length
            searchMatches.forEach { m ->
                val s = m.startChar.coerceIn(0, len)
                val e = m.endChar.coerceIn(s, len)
                if (e > s) {
                    val isCurrent = m == activeSearchMatch
                    addStyle(
                        style = if (isCurrent) {
                            SpanStyle(
                                background = colors.accentPassiveInk,
                                color = colors.primaryForeground,
                                fontWeight = FontWeight.SemiBold,
                            )
                        } else {
                            SpanStyle(
                                background = colors.accentPassiveBg,
                                color = colors.accentPassiveInk,
                                fontWeight = FontWeight.Medium,
                            )
                        },
                        start = s,
                        end = e,
                    )
                }
            }
        }
    }

    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    val highlighted = isSegmentActive || activeSearchMatch != null
    val rowBorder = if (highlighted) colors.accentPassiveBorder else colors.border

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.card)
            .border(1.dp, rowBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = formatDurationMs(segment.startMs),
            fontFamily = JetBrainsMonoFamily,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 11.sp,
            color = if (highlighted) colors.accentPassiveInk else colors.mutedForeground,
            modifier = Modifier
                .width(52.dp)
                .clip(RoundedCornerShape(4.dp))
                .clickable { onSeekToWord(segment.startMs) }
                .padding(top = 4.dp),
        )

        Text(
            text = annotated,
            fontFamily = UrbanistFamily,
            fontSize = 15.5.sp,
            lineHeight = 24.sp,
            onTextLayout = { layoutResult = it },
            modifier = Modifier
                .weight(1f)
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
