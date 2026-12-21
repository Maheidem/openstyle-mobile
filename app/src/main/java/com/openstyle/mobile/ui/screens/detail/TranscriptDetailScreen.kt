package com.openstyle.mobile.ui.screens.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.sizeIn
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
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openstyle.mobile.AppContainer
import com.openstyle.mobile.asr.WordTimestamp
import com.openstyle.mobile.audio.AudioPlayerController
import com.openstyle.mobile.audio.PlaybackState
import com.openstyle.mobile.audio.WaveformEnvelope
import com.openstyle.mobile.audio.WaveformPeakExtractor
import com.openstyle.mobile.data.db.SpeakerNameCodec
import com.openstyle.mobile.data.db.TagCodec
import com.openstyle.mobile.data.db.TranscriptSegmentEntity
import com.openstyle.mobile.data.db.TranscriptionEntity
import com.openstyle.mobile.data.db.TranscriptionSource
import com.openstyle.mobile.data.db.TranscriptionStatus
import com.openstyle.mobile.data.db.WordTimestampCodec
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.model.ModelInstallState
import com.openstyle.mobile.service.TranscriptionService
import com.openstyle.mobile.ui.accessibility.AccessibilityLabels
import com.openstyle.mobile.ui.screens.library.collectAvailableTags
import com.openstyle.mobile.ui.components.DashedEmptyState
import com.openstyle.mobile.ui.components.EditorialButton
import com.openstyle.mobile.ui.components.EditorialButtonStyle
import com.openstyle.mobile.ui.components.EditorialCard
import com.openstyle.mobile.ui.components.EditorialProgressBar
import com.openstyle.mobile.ui.components.MonoEyebrow
import com.openstyle.mobile.ui.components.OpenstyleTopNavBar
import com.openstyle.mobile.ui.components.PassiveBadge
import com.openstyle.mobile.ui.components.PlayerZoomMicroscope
import com.openstyle.mobile.ui.components.SegmentWaveformRail
import com.openstyle.mobile.ui.components.SpeakerBadge
import com.openstyle.mobile.ui.components.VisibleSegmentSlot
import com.openstyle.mobile.ui.components.WaveformScrubPhysics
import com.openstyle.mobile.ui.components.WaveformScrubState
import com.openstyle.mobile.ui.components.formatDurationMs
import com.openstyle.mobile.ui.components.rememberOpenstyleHaptics
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import com.openstyle.mobile.ui.theme.SpaceGroteskFamily
import com.openstyle.mobile.ui.theme.UrbanistFamily
import com.openstyle.mobile.util.ExportFormatter
import com.openstyle.mobile.util.TranscriptShareExporter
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    previewWaveformEnvelope: WaveformEnvelope? = null,
    onBack: () -> Unit,
    onDeleted: (String) -> Unit = { onBack() },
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
    val allTranscriptions by remember {
        container.repository.observeAll()
    }.collectAsState(initial = emptyList())
    val folders by remember {
        container.repository.observeFolders()
    }.collectAsState(initial = emptyList())
    val folderCounts = remember(allTranscriptions) {
        allTranscriptions.mapNotNull { it.folderId }.groupingBy { it }.eachCount()
    }
    val unassignedCount = remember(allTranscriptions) {
        allTranscriptions.count { it.folderId == null }
    }
    val currentFolder = remember(entity?.folderId, folders) {
        entity?.folderId?.let { id -> folders.firstOrNull { it.id == id } }
    }
    val libraryTags = remember(allTranscriptions) {
        collectAvailableTags(allTranscriptions)
    }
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

    var waveformEnvelope by remember(entity?.audioPath, previewWaveformEnvelope) {
        mutableStateOf(previewWaveformEnvelope ?: WaveformEnvelope.EMPTY)
    }
    LaunchedEffect(entity?.audioPath, entity?.updatedAt, previewWaveformEnvelope) {
        if (previewWaveformEnvelope != null) return@LaunchedEffect
        val path = entity?.audioPath
        waveformEnvelope = if (
            path.isNullOrBlank() ||
            entity?.status == TranscriptionStatus.RECORDING ||
            entity?.status == TranscriptionStatus.DECODING
        ) {
            WaveformEnvelope.EMPTY
        } else {
            WaveformPeakExtractor.extract(path)
        }
    }

    var wordSyncMode by remember { mutableStateOf(true) }
    var autoFollowEnabled by remember { mutableStateOf(initialAutoFollowEnabled) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember { mutableStateOf("") }
    var showFolderAssignSheet by remember { mutableStateOf(false) }
    var showAddTagDialog by remember { mutableStateOf(false) }
    var tagDraft by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showRetranscribeSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showTechnicalDetailsDialog by remember { mutableStateOf(false) }

    // On-demand local speaker diarization state
    val diarizationStatus by TranscriptionService.diarizationStatus.collectAsState()
    val diarizerInstallState = installStates[ModelCatalog.ID_NEMOTRON_DIARIZER] ?: ModelInstallState.NotInstalled
    var showDownloadDiarizerDialog by remember { mutableStateOf(false) }
    var pendingDiarizeAfterDownload by remember { mutableStateOf(false) }
    var renamingSpeakerId by remember { mutableStateOf<Int?>(null) }
    var renamingSpeakerDraft by remember { mutableStateOf("") }

    val speakerNames = remember(entity?.speakerNamesJson) {
        SpeakerNameCodec.decode(entity?.speakerNamesJson)
    }
    val hasSpeakers = remember(segments) {
        segments.any { it.speakerId != null }
    }
    val isDiarizingThis = (diarizationStatus as? TranscriptionService.DiarizationJobStatus.Running)
        ?.transcriptionId == transcriptionId

    LaunchedEffect(pendingDiarizeAfterDownload, diarizerInstallState) {
        if (pendingDiarizeAfterDownload && diarizerInstallState is ModelInstallState.Installed) {
            pendingDiarizeAfterDownload = false
            TranscriptionService.enqueueDiarizeJob(context, transcriptionId)
        } else if (pendingDiarizeAfterDownload && diarizerInstallState is ModelInstallState.Failed) {
            pendingDiarizeAfterDownload = false
            snackbarHostState.showSnackbar("Falha ao baixar modelo de diarização: ${diarizerInstallState.message}")
        }
    }

    LaunchedEffect(diarizationStatus, transcriptionId) {
        when (val st = diarizationStatus) {
            is TranscriptionService.DiarizationJobStatus.Completed -> {
                if (st.transcriptionId == transcriptionId) {
                    haptics.confirm()
                    val msg = if (st.speakerCount <= 1) {
                        "1 falante identificado nesta gravação."
                    } else {
                        "${st.speakerCount} falantes identificados. Toque no nome para renomear."
                    }
                    snackbarHostState.showSnackbar(msg)
                    TranscriptionService.clearDiarizationStatus()
                }
            }
            is TranscriptionService.DiarizationJobStatus.Failed -> {
                if (st.transcriptionId == transcriptionId) {
                    snackbarHostState.showSnackbar(st.message)
                    TranscriptionService.clearDiarizationStatus()
                }
            }
            else -> Unit
        }
    }

    // In-transcript search state
    var showSearchBar by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery.isNotBlank()) }
    var searchQuery by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery) }
    var activeMatchCursor by remember { mutableIntStateOf(0) }

    // Inline segment edit state
    var editingSegmentId by remember { mutableStateOf<Long?>(null) }
    var editingDraft by remember { mutableStateOf("") }

    // Interactive vertical waveform scrub + accelerated edge auto-scroll state
    var waveformScrubState by remember { mutableStateOf(WaveformScrubState()) }
    var scrubPointerY by remember { mutableFloatStateOf(0f) }
    var scrubEdgeDepth by remember { mutableFloatStateOf(0f) }
    var viewportHeightPx by remember { mutableFloatStateOf(0f) }
    var viewportTopInRootPx by remember { mutableFloatStateOf(0f) }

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
        writeExportUri(uri, ExportFormatter.formatSrt(segments, speakerNames), "Legendas (.srt) exportadas.")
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
                    val display = if (!seg.isEdited && words.isNotEmpty()) words.joinToString(" ") { it.text } else seg.text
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

    val effectivePlaybackPositionMs = if (waveformScrubState.isScrubbing) {
        waveformScrubState.targetMs
    } else {
        playback.positionMs
    }

    val activeSegmentIndex = remember(decodedSegments, effectivePlaybackPositionMs, playback.isReady, waveformScrubState.isScrubbing) {
        if ((!playback.isReady && !waveformScrubState.isScrubbing) || decodedSegments.isEmpty()) {
            -1
        } else {
            val pos = effectivePlaybackPositionMs
            decodedSegments.indexOfFirst { (seg, _) -> pos >= seg.startMs && pos <= seg.endMs + 250L }
                .takeIf { it >= 0 }
                ?: decodedSegments.indexOfLast { (seg, _) -> pos >= seg.startMs }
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
                        val isEditingAny = editingSegmentId != null
                        EditorialButton(
                            text = "Copiar",
                            onClick = {
                                haptics.confirm()
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(
                                    ClipData.newPlainText(
                                        current.title,
                                        ExportFormatter.formatPlainText(current, segments),
                                    ),
                                )
                                scope.launch { snackbarHostState.showSnackbar("Texto copiado.") }
                            },
                            style = EditorialButtonStyle.PRIMARY,
                            enabled = current.fullText.isNotBlank() && !isEditingAny,
                            contentDescription = "Copiar transcrição",
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp),
                            leadingIcon = {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                        )
                        EditorialButton(
                            text = "Compartilhar",
                            onClick = {
                                haptics.tick()
                                showExportSheet = true
                            },
                            style = EditorialButtonStyle.OUTLINE,
                            enabled = current.fullText.isNotBlank() && !isEditingAny,
                            contentDescription = "Compartilhar ou exportar transcrição",
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp),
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

        val showDiarizationCard = isDiarizingThis ||
            (pendingDiarizeAfterDownload && (diarizerInstallState is ModelInstallState.Downloading || diarizerInstallState is ModelInstallState.Verifying))

        // Exact LazyColumn item offset before the first decoded segment row:
        // title_meta (1) + diarization_card (0|1) + progress_card (0|1) + error_card (0|1) + transcript_eyebrow (1)
        val firstSegmentLazyIndex = 1 +
            (if (showDiarizationCard) 1 else 0) +
            (if (isInProgress) 1 else 0) +
            (if (hasErrorCard) 1 else 0) +
            1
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

        // Auto-follow active spoken segment during playback (paused while actively scrubbing waveform)
        LaunchedEffect(activeSegmentIndex, autoFollowEnabled, playback.isPlaying, wordSyncMode, waveformScrubState.isScrubbing) {
            if (waveformScrubState.isScrubbing || !autoFollowEnabled || !playback.isPlaying || activeSegmentIndex < 0 || !wordSyncMode || !hasWordTimestamps) {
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
            // 1. Standardized Level 1 OpenstyleTopNavBar (56dp + 1dp hairline, generous 48dp Back icon, icon-only back affordance)
            OpenstyleTopNavBar(
                onBack = onBack,
                backContentDescription = "Voltar para a biblioteca",
                actions = {
                    val starColor = colors.starAccent
                    IconButton(
                        onClick = {
                            haptics.tick()
                            scope.launch {
                                container.repository.setStarred(current.id, !current.isStarred)
                            }
                        },
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            imageVector = if (current.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = if (current.isStarred) "Remover dos favoritos" else "Favoritar",
                            tint = if (current.isStarred) starColor else colors.foreground,
                            modifier = Modifier.size(20.dp),
                        )
                    }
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
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = "Buscar na transcrição",
                                tint = if (showSearchBar) colors.accentPassiveInk else colors.foreground,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Box {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                showOverflowMenu = true
                            },
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "Mais ações",
                                tint = colors.foreground,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = colors.card,
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Renomear",
                                        fontFamily = UrbanistFamily,
                                        color = colors.foreground,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = null,
                                        tint = colors.foreground,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                modifier = Modifier.semantics {
                                    role = Role.Button
                                    contentDescription = "Renomear transcrição"
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    renameDraft = current.title
                                    showRenameDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (currentFolder != null) "Pasta: ${currentFolder.name}" else "Mover para pasta",
                                        fontFamily = UrbanistFamily,
                                        color = colors.foreground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.DriveFileMove,
                                        contentDescription = null,
                                        tint = colors.foreground,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                modifier = Modifier.semantics {
                                    role = Role.Button
                                    contentDescription = if (currentFolder != null) {
                                        "Trocar pasta da transcrição, atualmente em ${currentFolder.name}"
                                    } else {
                                        "Mover transcrição para pasta"
                                    }
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    haptics.tick()
                                    showFolderAssignSheet = true
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Detalhes técnicos",
                                        fontFamily = UrbanistFamily,
                                        color = colors.foreground,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = colors.foreground,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                modifier = Modifier.semantics {
                                    role = Role.Button
                                    contentDescription = "Ver detalhes técnicos"
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    haptics.tick()
                                    showTechnicalDetailsDialog = true
                                },
                            )
                            if (hasWordTimestamps) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (wordSyncMode) "Seleção livre de texto" else "Modo tocar palavra",
                                            fontFamily = UrbanistFamily,
                                            color = colors.foreground,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (wordSyncMode) Icons.Outlined.SelectAll else Icons.Outlined.TouchApp,
                                            contentDescription = null,
                                            tint = colors.foreground,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    modifier = Modifier.semantics {
                                        role = Role.Button
                                        contentDescription = if (wordSyncMode) {
                                            "Alternar para seleção livre de texto"
                                        } else {
                                            "Alternar para modo tocar palavra"
                                        }
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        haptics.tick()
                                        wordSyncMode = !wordSyncMode
                                    },
                                )
                            }
                            if (audioExists && !isInProgress && decodedSegments.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (hasSpeakers) "Reidentificar falantes" else "Identificar falantes",
                                            fontFamily = UrbanistFamily,
                                            color = colors.foreground,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Groups,
                                            contentDescription = null,
                                            tint = colors.foreground,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    enabled = !isDiarizingThis,
                                    modifier = Modifier.semantics {
                                        role = Role.Button
                                        contentDescription = "Identificar falantes localmente"
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        haptics.tick()
                                        if (diarizerInstallState is ModelInstallState.Installed) {
                                            TranscriptionService.enqueueDiarizeJob(context, current.id)
                                        } else if (diarizerInstallState is ModelInstallState.Downloading || diarizerInstallState is ModelInstallState.Verifying) {
                                            pendingDiarizeAfterDownload = true
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Download em andamento — identificaremos os falantes ao concluir.")
                                            }
                                        } else {
                                            showDownloadDiarizerDialog = true
                                        }
                                    },
                                )
                            }
                            if (hasSpeakers && !isInProgress && !isDiarizingThis) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Remover rótulos de falantes",
                                            fontFamily = UrbanistFamily,
                                            color = colors.mutedForeground,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = null,
                                            tint = colors.mutedForeground,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        haptics.tick()
                                        scope.launch {
                                            container.repository.clearDiarization(current.id)
                                            snackbarHostState.showSnackbar("Rótulos de falantes removidos.")
                                        }
                                    },
                                )
                            }
                            if (audioExists && !isInProgress) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Retranscrever",
                                            fontFamily = UrbanistFamily,
                                            color = colors.foreground,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Refresh,
                                            contentDescription = null,
                                            tint = colors.foreground,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    modifier = Modifier.semantics {
                                        role = Role.Button
                                        contentDescription = "Retranscrever áudio"
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showRetranscribeSheet = true
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Excluir",
                                        fontFamily = UrbanistFamily,
                                        color = colors.destructive,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = null,
                                        tint = colors.destructive,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                modifier = Modifier.semantics {
                                    role = Role.Button
                                    contentDescription = "Excluir transcrição"
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showDeleteDialog = true
                                },
                            )
                        }
                    }
                },
            )

            // 2. Compact Sticky Audio Player pinned above transcript scroll (stays on top per Design System)
            if (showStickyPlayer) {
                StickyAudioPlayerBar(
                    playback = playback,
                    waveformEnvelope = waveformEnvelope,
                    externalScrubMs = waveformScrubState.targetMs.takeIf { waveformScrubState.isScrubbing },
                    externalScrubSpeedMultiplier = waveformScrubState.speedMultiplier.takeIf { waveformScrubState.isScrubbing },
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
                            .heightIn(min = 44.dp)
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
                                    lineHeight = 18.sp,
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
                                    lineHeight = 18.sp,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics {
                                        contentDescription = "Buscar na transcrição"
                                    },
                            )
                        }
                        if (searchQuery.isNotBlank()) {
                            Text(
                                text = if (searchMatches.isEmpty()) "0/0" else "${safeMatchCursor + 1}/${searchMatches.size}",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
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
                        modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp),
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
                        modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp),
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
                        modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp),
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

            // 3. Scrollable Transcript Viewport + Flush-left Waveform Scrub Overlay + Floating "Seguir áudio" Capsule
            val latestDecodedSegments by rememberUpdatedState(decodedSegments)
            val latestFirstSegmentIdx by rememberUpdatedState(firstSegmentLazyIndex)
            val latestMaxDurationMs by rememberUpdatedState(
                maxOf(
                    segments.lastOrNull()?.endMs ?: 0L,
                    playback.durationMs,
                    current.durationMs,
                ),
            )
            val latestMinMs by rememberUpdatedState(segments.firstOrNull()?.startMs ?: 0L)
            val baseEdgeScrollPxPerSec = remember(density) {
                with(density) { WaveformScrubPhysics.BASE_EDGE_SCROLL_DP_PER_SEC.dp.toPx() }
            }
            val edgeZoneMaxPx = remember(density) {
                with(density) { WaveformScrubPhysics.EDGE_ZONE_MAX_DP.dp.toPx() }
            }

            fun buildVisibleSegmentSlots(): List<VisibleSegmentSlot> {
                val segs = latestDecodedSegments
                if (segs.isEmpty()) return emptyList()
                val startOffset = latestFirstSegmentIdx
                return listState.layoutInfo.visibleItemsInfo.mapNotNull { item ->
                    val segIdx = item.index - startOffset
                    if (segIdx in segs.indices) {
                        val seg = segs[segIdx].first
                        VisibleSegmentSlot(
                            segmentIndex = segIdx,
                            topPx = item.offset.toFloat(),
                            heightPx = item.size.toFloat(),
                            startMs = seg.startMs,
                            endMs = seg.endMs,
                        )
                    } else {
                        null
                    }
                }
            }

            // Accelerated edge auto-scroll (1× → 2× → 4×) while holding finger near top/bottom viewport edges
            LaunchedEffect(waveformScrubState.isScrubbing, waveformScrubState.edgeDirection) {
                val direction = waveformScrubState.edgeDirection
                if (!waveformScrubState.isScrubbing || direction == 0) return@LaunchedEffect

                var holdDurationMs = 0L
                var lastFrameMs = withFrameMillis { it }
                var lastMultiplier = 1
                var lastSeekWallMs = 0L
                var lastSegmentIdx = -1

                while (waveformScrubState.isScrubbing && waveformScrubState.edgeDirection == direction) {
                    val nowFrameMs = withFrameMillis { it }
                    val dtMs = (nowFrameMs - lastFrameMs).coerceIn(0L, 64L)
                    lastFrameMs = nowFrameMs
                    holdDurationMs += dtMs

                    val multiplier = WaveformScrubPhysics.accelerationMultiplier(holdDurationMs, direction)
                    if (multiplier != lastMultiplier) {
                        lastMultiplier = multiplier
                        haptics.tick()
                    }

                    val deltaPx = WaveformScrubPhysics.scrollDeltaPx(
                        edgeDirection = direction,
                        multiplier = multiplier,
                        edgeDepth = scrubEdgeDepth,
                        dtMs = dtMs,
                        basePxPerSec = baseEdgeScrollPxPerSec,
                    )
                    val consumed = listState.scrollBy(deltaPx)

                    val slots = buildVisibleSegmentSlots()
                    val resolved = WaveformScrubPhysics.resolveTargetForViewportY(
                        pointerY = scrubPointerY,
                        visibleSlots = slots,
                        minMs = latestMinMs,
                        maxMs = latestMaxDurationMs,
                    )
                    val nextTargetMs = when {
                        consumed == 0f && direction > 0 -> latestMaxDurationMs
                        consumed == 0f && direction < 0 -> latestMinMs
                        resolved != null -> resolved.timeMs
                        else -> waveformScrubState.targetMs
                    }
                    val nextSegIdx = resolved?.segmentIndex ?: lastSegmentIdx
                    if (nextSegIdx != lastSegmentIdx && nextSegIdx >= 0) {
                        lastSegmentIdx = nextSegIdx
                        haptics.tick()
                    }

                    waveformScrubState = waveformScrubState.copy(
                        targetMs = nextTargetMs,
                        speedMultiplier = multiplier,
                    )

                    if (nowFrameMs - lastSeekWallMs >= 60L) {
                        lastSeekWallMs = nowFrameMs
                        player.seekTo(nextTargetMs)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        viewportHeightPx = coords.size.height.toFloat()
                        viewportTopInRootPx = coords.positionInRoot().y
                    },
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.Top,
                ) {
                    item(key = "title_meta") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                        ) {
                            val sourceLabel = when (current.source) {
                                TranscriptionSource.LIVE -> "AO VIVO"
                                TranscriptionSource.SHARE -> "WHATSAPP · SHARE"
                                else -> "ARQUIVO IMPORTADO"
                            }
                            val dateFmt = SimpleDateFormat("dd MMM yyyy · HH:mm", Locale("pt", "BR"))
                            MonoEyebrow("$sourceLabel · ${dateFmt.format(Date(current.createdAt))}")
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "${current.title}, tocar para renomear"
                                    }
                                    .clickable(role = Role.Button) {
                                        haptics.tick()
                                        renameDraft = current.title
                                        showRenameDialog = true
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = current.title,
                                    fontFamily = SpaceGroteskFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 28.sp,
                                    lineHeight = 36.sp,
                                    letterSpacing = (-0.56).sp,
                                    color = colors.foreground,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    tint = colors.mutedForeground.copy(alpha = 0.65f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            if (currentFolder != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                com.openstyle.mobile.ui.components.FolderInlineChip(
                                    folder = currentFolder,
                                    onClick = {
                                        haptics.tick()
                                        showFolderAssignSheet = true
                                    },
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                        }
                    }

                    if (showDiarizationCard) {
                        item(key = "diarization_card") {
                            EditorialCard(
                                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                            ) {
                                val dl = diarizerInstallState as? ModelInstallState.Downloading
                                val stageLabel = when {
                                    isDiarizingThis ->
                                        (diarizationStatus as? TranscriptionService.DiarizationJobStatus.Running)?.stageText
                                            ?: "Identificando falantes..."
                                    diarizerInstallState is ModelInstallState.Verifying ->
                                        "Verificando integridade do Nemotron-3..."
                                    dl != null -> {
                                        val pct = (dl.progress * 100f).toInt().coerceIn(0, 100)
                                        "Baixando Nemotron-3 Diarization · $pct%"
                                    }
                                    else -> "Preparando diarização local..."
                                }
                                MonoEyebrow("DIARIZAÇÃO LOCAL", color = colors.accentPassiveInk)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stageLabel,
                                    fontFamily = UrbanistFamily,
                                    fontSize = 14.sp,
                                    color = colors.foreground,
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                EditorialProgressBar(progress = dl?.progress ?: 0.55f)
                            }
                        }
                    }

                    if (isInProgress) {
                        item(key = "progress_card") {
                            EditorialCard(
                                highlighted = true,
                                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                            ) {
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
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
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
                            EditorialCard(modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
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

                    if (decodedSegments.isNotEmpty() && wordSyncMode) {
                        item(key = "transcript_eyebrow") {
                            val countLabel = if (decodedSegments.size == 1) "1 TRECHO" else "${decodedSegments.size} TRECHOS"
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                MonoEyebrow("TRANSCRIÇÃO · $countLabel")
                                if (!isInProgress) {
                                    MonoEyebrow(
                                        text = if (editingSegmentId != null) "MODO EDIÇÃO" else "SEGURE P/ EDITAR",
                                        color = colors.accentPassiveInk,
                                    )
                                }
                            }
                        }
                        itemsIndexed(decodedSegments, key = { _, pair -> pair.first.id }) { index, (seg, words) ->
                            val isActiveSegment = index == activeSegmentIndex
                            val isAnySegmentEditing = editingSegmentId != null
                            val segActiveTime = effectivePlaybackPositionMs.takeIf {
                                !isAnySegmentEditing && isActiveSegment && (playback.isReady || waveformScrubState.isScrubbing)
                            }
                            val segMatches = searchMatches.filter { it.segmentIndex == index }
                            val segActiveMatch = activeMatch?.takeIf { it.segmentIndex == index }
                            val isEditingThis = editingSegmentId == seg.id
                            val segPeaks = remember(waveformEnvelope, seg.startMs, seg.endMs) {
                                waveformEnvelope.sliceRange(seg.startMs, seg.endMs)
                            }
                            TimelineTranscriptRow(
                                segment = seg,
                                segmentIndex = index,
                                peaks = segPeaks,
                                words = words,
                                activePositionMs = segActiveTime,
                                playbackPositionMs = effectivePlaybackPositionMs,
                                playbackReady = playback.isReady || waveformScrubState.isScrubbing,
                                isScrubbing = waveformScrubState.isScrubbing,
                                scrubPointerYInViewport = scrubPointerY.takeIf { waveformScrubState.isScrubbing },
                                viewportTopInRootPx = viewportTopInRootPx,
                                activeSegmentIndex = activeSegmentIndex,
                                isSegmentActive = isActiveSegment,
                                searchMatches = segMatches,
                                activeSearchMatch = segActiveMatch,
                                canEdit = !isInProgress,
                                isEditing = isEditingThis,
                                isAnySegmentEditing = isAnySegmentEditing,
                                editDraft = if (isEditingThis) editingDraft else "",
                                speakerLabel = seg.speakerId?.let { SpeakerNameCodec.displayName(it, speakerNames) },
                                onRenameSpeaker = { spkId ->
                                    haptics.tick()
                                    renamingSpeakerId = spkId
                                    renamingSpeakerDraft = speakerNames[spkId] ?: SpeakerNameCodec.defaultLabel(spkId)
                                },
                                onStartEdit = {
                                    haptics.tick()
                                    autoFollowEnabled = false
                                    if (playback.isPlaying) {
                                        player.togglePlayPause()
                                    }
                                    editingSegmentId = seg.id
                                    editingDraft = seg.text
                                },
                                onEditDraftChange = { editingDraft = it },
                                onSaveEdit = {
                                    val draftToSave = editingDraft
                                    val segId = seg.id
                                    editingSegmentId = null
                                    editingDraft = ""
                                    scope.launch {
                                        container.repository.updateSegmentText(transcriptionId, segId, draftToSave)
                                        haptics.confirm()
                                        snackbarHostState.showSnackbar("Trecho atualizado.")
                                    }
                                },
                                onCancelEdit = {
                                    editingSegmentId = null
                                    editingDraft = ""
                                },
                                onSeekToWord = { ms ->
                                    haptics.tick()
                                    autoFollowEnabled = true
                                    player.seekTo(ms)
                                },
                            )
                        }
                    } else if (current.fullText.isNotBlank()) {
                        item(key = "plain_transcript") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                            ) {
                                MonoEyebrow("TRANSCRIÇÃO (SELEÇÃO LIVRE)")
                                Spacer(modifier = Modifier.height(8.dp))
                                EditorialCard {
                                    SelectionContainer {
                                        Text(
                                            text = current.fullText,
                                            fontFamily = UrbanistFamily,
                                            fontSize = 16.sp,
                                            lineHeight = 25.5.sp,
                                            color = colors.foreground,
                                        )
                                    }
                                }
                            }
                        }
                    } else if (!isInProgress) {
                        item(key = "empty_transcript") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                            ) {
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
                    }

                    item(key = "spacer_end") { Spacer(modifier = Modifier.height(52.dp)) }
                }

                // Viewport-level left-edge waveform touch, press-and-hold zoom & vertical scrub rail (survives LazyColumn item recycling)
                if (showStickyPlayer && wordSyncMode && decodedSegments.isNotEmpty() && editingSegmentId == null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 4.dp)
                            .width(44.dp)
                            .fillMaxHeight()
                            .pointerInput(showStickyPlayer, wordSyncMode) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val initialSlots = buildVisibleSegmentSlots()
                                    if (initialSlots.isEmpty()) return@awaitEachGesture
                                    val minTop = initialSlots.first().topPx
                                    val maxBottom = initialSlots.last().let { it.topPx + it.heightPx }
                                    // Ignore touches in header/title region above the waveform rail
                                    if (down.position.y < minTop || down.position.y > maxBottom) {
                                        return@awaitEachGesture
                                    }

                                    var enteredDrag = false
                                    var completedBeforeTimeout = false
                                    var latestTargetMs = WaveformScrubPhysics.resolveTargetForViewportY(
                                        pointerY = down.position.y,
                                        visibleSlots = initialSlots,
                                        minMs = latestMinMs,
                                        maxMs = latestMaxDurationMs,
                                    )?.timeMs ?: playback.positionMs
                                    var lastCrossedSegment = -1
                                    var lastSeekClockMs = 0L

                                    val slopChange = withTimeoutOrNull(150L) {
                                        val res = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                                            change.consume()
                                            enteredDrag = true
                                        }
                                        completedBeforeTimeout = true
                                        res
                                    }

                                    if (completedBeforeTimeout && (!enteredDrag || slopChange == null)) {
                                        // Quick tap (<150ms) on the waveform rail -> proportional seek inside segment
                                        val tapTarget = WaveformScrubPhysics.resolveTargetForViewportY(
                                            pointerY = down.position.y,
                                            visibleSlots = buildVisibleSegmentSlots(),
                                            minMs = latestMinMs,
                                            maxMs = latestMaxDurationMs,
                                        )
                                        if (tapTarget != null) {
                                            haptics.tick()
                                            autoFollowEnabled = true
                                            player.seekTo(tapTarget.timeMs)
                                        }
                                        return@awaitEachGesture
                                    }

                                    // Either vertical drag started immediately OR user pressed-and-held (>=150ms) -> activate zoom + scrub
                                    try {
                                        autoFollowEnabled = false
                                        haptics.tick()

                                        fun applyPointerPosition(pointerY: Float, forceSeek: Boolean) {
                                            val clampedY = pointerY.coerceIn(0f, viewportHeightPx.coerceAtLeast(1f))
                                            scrubPointerY = clampedY
                                            val edgeZonePx = minOf(
                                                edgeZoneMaxPx,
                                                viewportHeightPx * WaveformScrubPhysics.EDGE_ZONE_VIEWPORT_FRACTION,
                                            )
                                            val edge = WaveformScrubPhysics.computeEdgeZone(
                                                pointerY = clampedY,
                                                viewportHeightPx = viewportHeightPx,
                                                edgeZonePx = edgeZonePx,
                                            )
                                            scrubEdgeDepth = edge.depth

                                            val target = WaveformScrubPhysics.resolveTargetForViewportY(
                                                pointerY = clampedY,
                                                visibleSlots = buildVisibleSegmentSlots(),
                                                minMs = latestMinMs,
                                                maxMs = latestMaxDurationMs,
                                            )
                                            if (target != null) {
                                                latestTargetMs = target.timeMs
                                                if (target.segmentIndex != lastCrossedSegment) {
                                                    lastCrossedSegment = target.segmentIndex
                                                    haptics.tick()
                                                }
                                            }

                                            val nextMultiplier = if (edge.direction == 0) 1 else waveformScrubState.speedMultiplier
                                            waveformScrubState = WaveformScrubState(
                                                isScrubbing = true,
                                                targetMs = latestTargetMs,
                                                edgeDirection = edge.direction,
                                                speedMultiplier = nextMultiplier,
                                            )

                                            val nowMs = System.currentTimeMillis()
                                            if (forceSeek || nowMs - lastSeekClockMs >= 50L) {
                                                lastSeekClockMs = nowMs
                                                player.seekTo(latestTargetMs)
                                            }
                                        }

                                        applyPointerPosition(slopChange?.position?.y ?: down.position.y, forceSeek = true)

                                        verticalDrag(down.id) { change ->
                                            change.consume()
                                            applyPointerPosition(change.position.y, forceSeek = false)
                                        }
                                    } finally {
                                        val finalMs = if (waveformScrubState.isScrubbing) {
                                            waveformScrubState.targetMs
                                        } else {
                                            latestTargetMs
                                        }
                                        player.seekTo(finalMs)
                                        waveformScrubState = WaveformScrubState()
                                        scrubEdgeDepth = 0f
                                        autoFollowEnabled = true
                                    }
                                }
                            },
                    )
                }

                // Discrete edge auto-scroll speed badge aligned with the 10dp waveform spine (zero overlap with transcript text)
                if (waveformScrubState.isScrubbing && waveformScrubState.edgeDirection != 0) {
                    val badgeAlignment = if (waveformScrubState.edgeDirection < 0) {
                        Alignment.TopStart
                    } else {
                        Alignment.BottomStart
                    }
                    Box(
                        modifier = Modifier
                            .align(badgeAlignment)
                            .padding(
                                start = 10.dp,
                                top = if (waveformScrubState.edgeDirection < 0) 6.dp else 0.dp,
                                bottom = if (waveformScrubState.edgeDirection > 0) 6.dp else 0.dp,
                            )
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.accentPassiveBg)
                            .border(1.dp, colors.accentPassiveBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "${waveformScrubState.speedMultiplier}×",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            color = colors.accentPassiveInk,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                // Floating Dark Capsule to resume auto-follow scroll
                val showFollowPill = showStickyPlayer &&
                    wordSyncMode &&
                    hasWordTimestamps &&
                    !waveformScrubState.isScrubbing &&
                    !autoFollowEnabled &&
                    activeSegmentIndex >= 0 &&
                    (playback.isPlaying || !isActiveSegmentVisible)

                if (showFollowPill) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Seguir áudio"
                            }
                            .clickable(role = Role.Button) {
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
            var showMoreFormats by remember { mutableStateOf(false) }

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
                    MonoEyebrow(
                        text = "COMPARTILHAR E EXPORTAR",
                        color = colors.accentPassiveInk,
                    )
                    Text(
                        text = "Como deseja compartilhar?",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 22.sp,
                        color = colors.foreground,
                    )
                    Spacer(modifier = Modifier.height(2.dp))

                    ExportOptionRow(
                        icon = Icons.Outlined.Description,
                        title = "Como arquivo (.md)",
                        subtitle = "Documento formatado com título e marcações de tempo",
                        onClick = {
                            showExportSheet = false
                            haptics.confirm()
                            val ok = TranscriptShareExporter.shareTranscript(context, current, segments)
                            if (!ok) {
                                scope.launch { snackbarHostState.showSnackbar("Não foi possível preparar o arquivo.") }
                            }
                        },
                    )
                    ExportOptionRow(
                        icon = Icons.Outlined.Share,
                        title = "Como texto",
                        subtitle = "Cola direto no WhatsApp, e-mail ou mensagens",
                        onClick = {
                            showExportSheet = false
                            haptics.confirm()
                            TranscriptShareExporter.sharePlainText(context, current)
                        },
                    )
                    ExportOptionRow(
                        icon = Icons.Outlined.Download,
                        title = "Salvar no celular (.md)",
                        subtitle = "Documento Markdown com título, idioma e marcações de tempo",
                        onClick = {
                            showExportSheet = false
                            exportMdLauncher.launch("$safeFileBase.md")
                        },
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = if (showMoreFormats) "Ocultar mais formatos" else "Mostrar mais formatos"
                            }
                            .clickable(role = Role.Button) { showMoreFormats = !showMoreFormats }
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MonoEyebrow(
                            text = "MAIS FORMATOS",
                            color = colors.mutedForeground,
                        )
                        Icon(
                            imageVector = if (showMoreFormats) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                            contentDescription = null,
                            tint = colors.mutedForeground,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    if (showMoreFormats) {
                        ExportOptionRow(
                            icon = Icons.Outlined.Download,
                            title = "Salvar texto puro (.txt)",
                            subtitle = "Somente os parágrafos transcritos",
                            onClick = {
                                showExportSheet = false
                                exportTxtLauncher.launch("$safeFileBase.txt")
                            },
                        )
                        ExportOptionRow(
                            icon = Icons.Outlined.Share,
                            title = "Compartilhar arquivo (.txt)",
                            subtitle = "Enviar arquivo de texto simples",
                            onClick = {
                                showExportSheet = false
                                haptics.confirm()
                                TranscriptShareExporter.shareTxt(context, current, segments)
                            },
                        )
                        ExportOptionRow(
                            icon = Icons.Outlined.Subtitles,
                            title = "Salvar legendas (.srt)",
                            subtitle = "SubRip padrão com marcações de tempo",
                            enabled = segments.isNotEmpty(),
                            onClick = {
                                showExportSheet = false
                                exportSrtLauncher.launch("$safeFileBase.srt")
                            },
                        )
                        ExportOptionRow(
                            icon = Icons.Outlined.Subtitles,
                            title = "Compartilhar legendas (.srt)",
                            subtitle = "Enviar arquivo de legendas SubRip",
                            enabled = segments.isNotEmpty(),
                            onClick = {
                                showExportSheet = false
                                haptics.confirm()
                                TranscriptShareExporter.shareSrt(context, current, segments)
                            },
                        )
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
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }

    if (showFolderAssignSheet) {
        val current = entity
        if (current != null) {
            com.openstyle.mobile.ui.components.FolderPickerSheet(
                mode = com.openstyle.mobile.ui.components.FolderSheetMode.ASSIGN,
                folders = folders,
                folderCounts = folderCounts,
                totalActiveCount = allTranscriptions.size,
                unassignedCount = unassignedCount,
                selectedFolderId = current.folderId,
                onSelectFolder = { chosenFolderId ->
                    showFolderAssignSheet = false
                    scope.launch {
                        container.repository.setTranscriptionFolder(current.id, chosenFolderId)
                        val msg = if (chosenFolderId == null) {
                            "Removido da pasta."
                        } else {
                            val name = folders.firstOrNull { it.id == chosenFolderId }?.name ?: "pasta"
                            "Movido para \"$name\"."
                        }
                        snackbarHostState.showSnackbar(msg)
                    }
                },
                onCreateFolder = { name, colorKey ->
                    showFolderAssignSheet = false
                    scope.launch {
                        val created = container.repository.createFolder(name, colorKey)
                        if (created != null) {
                            container.repository.setTranscriptionFolder(current.id, created.id)
                            snackbarHostState.showSnackbar("Movido para \"${created.name}\".")
                        }
                    }
                },
                onUpdateFolder = { folderId, newName, newColorKey ->
                    scope.launch {
                        container.repository.updateFolder(folderId, newName, newColorKey)
                        snackbarHostState.showSnackbar("Pasta atualizada.")
                    }
                },
                onDeleteFolder = { folderId ->
                    scope.launch {
                        container.repository.deleteFolder(folderId)
                        snackbarHostState.showSnackbar("Pasta excluída. Suas gravações foram mantidas.")
                    }
                },
                onDismiss = { showFolderAssignSheet = false },
            )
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

    if (showAddTagDialog) {
        val current = entity
        val currentTags = remember(current?.tagsJson) { TagCodec.decode(current?.tagsJson) }
        val suggestedTags = remember(libraryTags, currentTags) {
            libraryTags.filter { candidate -> currentTags.none { it.equals(candidate, ignoreCase = true) } }
        }
        val parsedNewTags = remember(tagDraft) {
            tagDraft.split(',').mapNotNull { TagCodec.normalize(it) }
        }
        AlertDialog(
            onDismissRequest = {
                showAddTagDialog = false
                tagDraft = ""
            },
            containerColor = colors.card,
            title = {
                Text(
                    "Adicionar tag",
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 20.sp,
                    color = colors.foreground,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = tagDraft,
                        onValueChange = { tagDraft = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = "Ex: Trabalho, Ideias",
                                fontFamily = UrbanistFamily,
                                color = colors.mutedForeground,
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (suggestedTags.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MonoEyebrow("TAGS EXISTENTES")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                suggestedTags.forEach { suggestion ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(colors.secondary)
                                            .border(1.dp, colors.border, RoundedCornerShape(999.dp))
                                            .clickable {
                                                haptics.tick()
                                                if (current != null) {
                                                    val merged = currentTags + suggestion
                                                    scope.launch {
                                                        container.repository.updateTags(current.id, merged)
                                                    }
                                                }
                                                showAddTagDialog = false
                                                tagDraft = ""
                                            }
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                    ) {
                                        Text(
                                            text = "#$suggestion",
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            color = colors.foreground,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = parsedNewTags.isNotEmpty(),
                    onClick = {
                        if (current != null && parsedNewTags.isNotEmpty()) {
                            haptics.confirm()
                            val merged = currentTags + parsedNewTags
                            scope.launch {
                                container.repository.updateTags(current.id, merged)
                            }
                        }
                        showAddTagDialog = false
                        tagDraft = ""
                    },
                ) {
                    Text(
                        "Adicionar",
                        color = if (parsedNewTags.isNotEmpty()) colors.accentPassiveInk else colors.mutedForeground,
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddTagDialog = false
                        tagDraft = ""
                    },
                ) {
                    Text("Cancelar", color = colors.mutedForeground, fontFamily = UrbanistFamily)
                }
            },
        )
    }

    if (showDownloadDiarizerDialog) {
        val diarSpec = ModelCatalog.nemotronDiarizer
        AlertDialog(
            onDismissRequest = { showDownloadDiarizerDialog = false },
            containerColor = colors.card,
            title = {
                Text(
                    "Identificar falantes offline?",
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 20.sp,
                    color = colors.foreground,
                )
            },
            text = {
                Text(
                    "Para separar quem falou o quê (até 8 vozes), o Openstyle baixa uma única vez o modelo ${diarSpec.title} (${ModelCatalog.formatBytes(diarSpec.expectedSizeBytes)}). Tudo roda 100% no seu aparelho.",
                    fontFamily = UrbanistFamily,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = colors.mutedForeground,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDownloadDiarizerDialog = false
                        pendingDiarizeAfterDownload = true
                        TranscriptionService.startModelDownload(context, diarSpec.id)
                    },
                ) {
                    Text(
                        "Baixar e identificar",
                        color = colors.accentPassiveInk,
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDownloadDiarizerDialog = false }) {
                    Text("Cancelar", color = colors.mutedForeground, fontFamily = UrbanistFamily)
                }
            },
        )
    }

    val activeRenamingSpeakerId = renamingSpeakerId
    if (activeRenamingSpeakerId != null) {
        AlertDialog(
            onDismissRequest = { renamingSpeakerId = null },
            containerColor = colors.card,
            title = {
                Text(
                    "Renomear ${SpeakerNameCodec.defaultLabel(activeRenamingSpeakerId)}",
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 20.sp,
                    color = colors.foreground,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "O nome será aplicado a todas as falas deste participante nesta transcrição e nos exports.",
                        fontFamily = UrbanistFamily,
                        fontSize = 13.5.sp,
                        color = colors.mutedForeground,
                    )
                    OutlinedTextField(
                        value = renamingSpeakerDraft,
                        onValueChange = { renamingSpeakerDraft = it },
                        singleLine = true,
                        placeholder = { Text("Ex.: Marcos, Mari…") },
                        textStyle = TextStyle(
                            fontFamily = UrbanistFamily,
                            fontSize = 15.sp,
                            color = colors.foreground,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val spkId = activeRenamingSpeakerId
                        val draft = renamingSpeakerDraft
                        renamingSpeakerId = null
                        haptics.confirm()
                        scope.launch {
                            container.repository.updateSpeakerName(transcriptionId, spkId, draft)
                            snackbarHostState.showSnackbar("Falante atualizado.")
                        }
                    },
                ) {
                    Text(
                        "Salvar",
                        color = colors.accentPassiveInk,
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingSpeakerId = null }) {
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
                    "Mover para a Lixeira?",
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 20.sp,
                    color = colors.foreground,
                )
            },
            text = {
                Text(
                    "A gravação e seu áudio ficarão na Lixeira por 30 dias. Você poderá restaurá-los antes da remoção permanente.",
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
                            onDeleted(transcriptionId)
                        }
                    },
                ) {
                    Text("Mover para Lixeira", color = colors.destructive, fontFamily = UrbanistFamily, fontWeight = FontWeight.SemiBold)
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
                            Text(rowSubtitle, fontFamily = JetBrainsMonoFamily, fontSize = 11.5.sp, lineHeight = 15.sp, color = colors.mutedForeground)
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

    if (showTechnicalDetailsDialog) {
        val current = entity
        if (current != null) {
            val modelDisplay = ModelCatalog.friendlyDisplayLabel(current.modelLabel)
                .ifBlank { current.modelLabel.ifBlank { "—" } }
            val languageDisplay = ModelCatalog.supportedLanguages
                .firstOrNull { it.code.equals(current.language, ignoreCase = true) }
                ?.let { "${it.label} (${current.language.uppercase(Locale.US)})" }
                ?: current.language.uppercase(Locale.US)
            val styleDisplay = if (current.cleanStyle) "Clean (pontuado)" else "Verbatim (literal)"
            val durationDisplay = if (current.durationMs > 0L) formatDurationMs(current.durationMs) else "—"
            val rtfDisplay = if (current.rtf != null && current.rtf > 0.0) {
                String.format(Locale.US, "%.2fx RTF", current.rtf)
            } else {
                "—"
            }

            AlertDialog(
                onDismissRequest = { showTechnicalDetailsDialog = false },
                containerColor = colors.card,
                title = {
                    Text(
                        text = "Detalhes técnicos",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        color = colors.foreground,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TechnicalDetailRow(label = "MODELO", value = modelDisplay)
                        TechnicalDetailRow(label = "IDIOMA", value = languageDisplay)
                        TechnicalDetailRow(label = "ESTILO", value = styleDisplay)
                        TechnicalDetailRow(label = "DURAÇÃO", value = durationDisplay)
                        TechnicalDetailRow(label = "VELOCIDADE", value = rtfDisplay)
                        TechnicalDetailRow(label = "TRECHOS", value = "${segments.size}")
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showTechnicalDetailsDialog = false }) {
                        Text(
                            text = "Fechar",
                            color = colors.accentPassiveInk,
                            fontFamily = UrbanistFamily,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun TechnicalDetailRow(
    label: String,
    value: String,
) {
    val colors = OpenstyleTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            letterSpacing = 0.8.sp,
            color = colors.mutedForeground,
        )
        Text(
            text = value,
            fontFamily = UrbanistFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.5.sp,
            lineHeight = 20.sp,
            color = colors.foreground,
        )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StickyAudioPlayerBar(
    playback: PlaybackState,
    waveformEnvelope: WaveformEnvelope = WaveformEnvelope.EMPTY,
    externalScrubMs: Long? = null,
    externalScrubSpeedMultiplier: Int? = null,
    onCycleSpeed: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipBackward: () -> Unit,
    onSkipForward: () -> Unit,
    onSeekTo: (Long) -> Unit,
) {
    val colors = OpenstyleTheme.colors
    var isSliderScrubbing by remember { mutableStateOf(false) }
    var sliderScrubPositionMs by remember { mutableLongStateOf(playback.positionMs) }
    val isWaveformScrubbing = externalScrubMs != null
    val displayedMs = when {
        externalScrubMs != null -> externalScrubMs
        isSliderScrubbing -> sliderScrubPositionMs
        else -> playback.positionMs
    }
    val maxDuration = playback.durationMs.coerceAtLeast(1L)
    val speedLabel = AudioPlayerController.formatSpeed(playback.speed)

    val sliderColors = SliderDefaults.colors(
        thumbColor = colors.accentPassiveInk,
        activeTrackColor = colors.accentPassiveInk,
        inactiveTrackColor = colors.secondary,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.card),
    ) {
        Layout(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
        content = {
            IconButton(
                onClick = onSkipBackward,
                modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.secondary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Replay10,
                        contentDescription = "Voltar 10 segundos",
                        tint = colors.foreground,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pausar" else "Reproduzir",
                        tint = colors.primaryForeground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            IconButton(
                onClick = onSkipForward,
                modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.secondary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Forward10,
                        contentDescription = "Avançar 10 segundos",
                        tint = colors.foreground,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Slider(
                value = displayedMs.toFloat().coerceIn(0f, maxDuration.toFloat()),
                onValueChange = { value ->
                    isSliderScrubbing = true
                    sliderScrubPositionMs = value.toLong()
                },
                onValueChangeFinished = {
                    onSeekTo(sliderScrubPositionMs)
                    isSliderScrubbing = false
                },
                valueRange = 0f..maxDuration.toFloat(),
                colors = sliderColors,
                thumb = {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(colors.accentPassiveInk),
                    )
                },
                track = { sliderState ->
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        colors = sliderColors,
                        drawStopIndicator = null,
                        thumbTrackGapSize = 2.dp,
                        modifier = Modifier.height(4.dp),
                    )
                },
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .heightIn(min = 24.dp)
                    .semantics {
                        contentDescription = "Posição do áudio, ${formatDurationMs(displayedMs)} de ${formatDurationMs(playback.durationMs)}"
                    },
            )

            Box(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Velocidade de reprodução $speedLabel, tocar para alterar"
                    }
                    .clickable(role = Role.Button, onClick = onCycleSpeed)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.secondary)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = speedLabel,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        color = colors.foreground,
                    )
                }
            }

            Row(
                modifier = Modifier.padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isWaveformScrubbing) {
                    val scrubLabel = WaveformScrubPhysics.formatScrubReadout(
                        timeMs = displayedMs,
                        speedMultiplier = externalScrubSpeedMultiplier ?: 1,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.accentPassiveBg)
                            .border(1.dp, colors.accentPassiveBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                            .semantics {
                                contentDescription = "Buscando em $scrubLabel"
                            },
                    ) {
                        Text(
                            text = scrubLabel,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            maxLines = 1,
                            softWrap = false,
                            color = colors.accentPassiveInk,
                        )
                    }
                } else {
                    Text(
                        text = formatDurationMs(displayedMs),
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        color = colors.accentPassiveInk,
                    )
                }
                Text(
                    text = formatDurationMs(playback.durationMs),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    color = colors.mutedForeground,
                )
            }
        },
    ) { measurables, constraints ->
        val gapPx = 2.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val skipBack = measurables[0].measure(loose)
        val playPause = measurables[1].measure(loose)
        val skipFwd = measurables[2].measure(loose)
        val speed = measurables[4].measure(loose)

        val fixedWidth = skipBack.width + playPause.width + skipFwd.width + speed.width + gapPx * 4
        val sliderWidth = (constraints.maxWidth - fixedWidth).coerceAtLeast(0)
        val slider = measurables[3].measure(
            loose.copy(minWidth = sliderWidth, maxWidth = sliderWidth),
        )
        val timestamps = measurables[5].measure(
            loose.copy(minWidth = sliderWidth, maxWidth = sliderWidth),
        )

        val controlsHeight = maxOf(
            skipBack.height,
            playPause.height,
            skipFwd.height,
            slider.height,
            speed.height,
        )
        val timestampsTop = controlsHeight / 2 + 11.dp.roundToPx()
        val totalHeight = maxOf(controlsHeight, timestampsTop + timestamps.height)

        layout(constraints.maxWidth, totalHeight) {
            var x = 0
            skipBack.placeRelative(x, (controlsHeight - skipBack.height) / 2)
            x += skipBack.width + gapPx
            playPause.placeRelative(x, (controlsHeight - playPause.height) / 2)
            x += playPause.width + gapPx
            skipFwd.placeRelative(x, (controlsHeight - skipFwd.height) / 2)
            x += skipFwd.width + gapPx
            val sliderX = x
            slider.placeRelative(sliderX, (controlsHeight - slider.height) / 2)
            x += slider.width + gapPx
            speed.placeRelative(x, (controlsHeight - speed.height) / 2)
            timestamps.placeRelative(sliderX, timestampsTop)
        }
    }

        AnimatedVisibility(
            visible = isWaveformScrubbing && !waveformEnvelope.isEmpty,
            enter = expandVertically(animationSpec = tween(durationMillis = 150)) + fadeIn(animationSpec = tween(durationMillis = 120)),
            exit = shrinkVertically(animationSpec = tween(durationMillis = 140)) + fadeOut(animationSpec = tween(durationMillis = 100)),
        ) {
            PlayerZoomMicroscope(
                envelope = waveformEnvelope,
                centerMs = displayedMs,
                totalDurationMs = maxDuration,
                speedMultiplier = externalScrubSpeedMultiplier ?: 1,
            )
        }
    }
}

/**
 * Flush-left Editorial Waveform Timeline row:
 * one-sided constant-scale vertical waveform rail flush at x = 0 with live blue progress fill,
 * horizontal playhead needle, proportional tap-to-seek, and vertical drag scrub hook, paired with
 * a seamless borderless soft blue active-region wash extending continuously across the active paragraph.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimelineTranscriptRow(
    segment: TranscriptSegmentEntity,
    segmentIndex: Int,
    peaks: FloatArray,
    words: List<WordTimestamp>,
    activePositionMs: Long?,
    playbackPositionMs: Long,
    playbackReady: Boolean,
    isScrubbing: Boolean,
    scrubPointerYInViewport: Float?,
    viewportTopInRootPx: Float,
    activeSegmentIndex: Int,
    isSegmentActive: Boolean,
    searchMatches: List<TranscriptSearchMatch>,
    activeSearchMatch: TranscriptSearchMatch?,
    canEdit: Boolean,
    isEditing: Boolean,
    isAnySegmentEditing: Boolean = false,
    editDraft: String,
    speakerLabel: String? = null,
    onRenameSpeaker: (Int) -> Unit = {},
    onStartEdit: () -> Unit,
    onEditDraftChange: (String) -> Unit,
    onSaveEdit: () -> Unit,
    onCancelEdit: () -> Unit,
    onSeekToWord: (Long) -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val useWordTokens = !segment.isEdited && words.isNotEmpty()
    val activeWordIdx = remember(words, activePositionMs, useWordTokens) {
        if (useWordTokens && activePositionMs != null) {
            WordTimestampCodec.findActiveWordIndex(words, activePositionMs)
        } else {
            -1
        }
    }

    val isFocused = isSegmentActive || activeSearchMatch != null
    val hasStartedPlayback = playbackReady && (playbackPositionMs > 0L || activeSegmentIndex >= 0)
    val isPastSegment = hasStartedPlayback && (
        (activeSegmentIndex >= 0 && segmentIndex < activeSegmentIndex) ||
            (activeSegmentIndex < 0 && playbackPositionMs > segment.endMs)
        )

    val annotated = remember(segment.text, segment.isEdited, words, activeWordIdx, searchMatches, activeSearchMatch, colors) {
        buildAnnotatedString {
            if (!useWordTokens) {
                withStyle(SpanStyle(color = colors.foreground)) {
                    append(segment.text)
                }
            } else {
                words.forEachIndexed { idx, w ->
                    if (idx > 0) append(' ')
                    pushStringAnnotation(tag = "WORD_IDX", annotation = idx.toString())
                    if (idx == activeWordIdx) {
                        withStyle(
                            SpanStyle(
                                background = colors.accentPassiveBorder,
                                color = colors.accentPassiveInk,
                                fontWeight = FontWeight.Bold,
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
    var rowTopInViewportPx by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableFloatStateOf(0f) }

    // Single Focus Rule: when ANY segment is being edited, playback blue wash recedes to 0 and non-edited rows dim to 0.40
    val isDimmedBySiblingEdit = isAnySegmentEditing && !isEditing
    val focusWashAlpha by animateFloatAsState(
        targetValue = if (isFocused && !isAnySegmentEditing) {
            if (colors.isDark) 1f else 0.72f
        } else {
            0f
        },
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "timelineFocusWashAlpha",
    )
    val focusWashColor = colors.accentPassiveBg.copy(
        alpha = colors.accentPassiveBg.alpha * focusWashAlpha,
    )
    val rowEditDimAlpha by animateFloatAsState(
        targetValue = if (isDimmedBySiblingEdit) 0.40f else 1f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "timelineRowEditDimAlpha",
    )

    val timestampText = formatDurationMs(segment.startMs)
    val timestampHighlighted = (!isAnySegmentEditing && (isSegmentActive || activeSearchMatch != null)) || isEditing
    val timestampColor by animateColorAsState(
        targetValue = if (timestampHighlighted) colors.accentPassiveInk else colors.mutedForeground,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "timelineTimestampColor",
    )
    val activeRowShape = RoundedCornerShape(14.dp)
    val animatedRailWidth by animateDpAsState(
        targetValue = if (isScrubbing && !isAnySegmentEditing) 56.dp else 28.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "waveformRailWidth",
    )
    val localScrubFocusY = scrubPointerYInViewport?.let { it - rowTopInViewportPx }
    val density = LocalDensity.current
    val textFalloffRadiusPx = remember(density) { with(density) { 220.dp.toPx() } }
    val distanceFromFocusPx = when {
        localScrubFocusY == null -> 0f
        localScrubFocusY < 0f -> -localScrubFocusY
        localScrubFocusY > rowHeightPx -> localScrubFocusY - rowHeightPx
        else -> 0f
    }
    val targetTextVisual = WaveformScrubPhysics.computeTextFocusVisual(
        isScrubbing = isScrubbing && !isAnySegmentEditing,
        isSegmentActive = isSegmentActive,
        distanceFromFocusPx = distanceFromFocusPx,
        falloffRadiusPx = textFalloffRadiusPx,
    )
    val textFocusScale by animateFloatAsState(
        targetValue = targetTextVisual.scale,
        animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing),
        label = "timelineTextFocusScale",
    )
    val textFocusAlpha by animateFloatAsState(
        targetValue = targetTextVisual.alpha,
        animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing),
        label = "timelineTextFocusAlpha",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                rowTopInViewportPx = coords.positionInRoot().y - viewportTopInRootPx
                rowHeightPx = coords.size.height.toFloat()
            }
            .padding(start = 6.dp, end = 20.dp)
            .height(IntrinsicSize.Min)
            .graphicsLayer { alpha = rowEditDimAlpha }
            .clip(activeRowShape)
            .background(focusWashColor),
    ) {
        // Left one-sided vertical waveform rail inset 10dp from screen edge (6dp outer + 4dp wash inset)
        if (!isEditing) {
            Box(
                modifier = Modifier
                    .padding(start = 4.dp)
                    .width(animatedRailWidth)
                    .fillMaxHeight()
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Ir para $timestampText"
                        onClick(label = "Ir para $timestampText") {
                            onSeekToWord(segment.startMs)
                            true
                        }
                    },
            ) {
                SegmentWaveformRail(
                    peaks = peaks,
                    segmentStartMs = segment.startMs,
                    segmentEndMs = segment.endMs,
                    playbackPositionMs = playbackPositionMs,
                    isPlaybackReady = playbackReady,
                    isSegmentActive = isSegmentActive && !isAnySegmentEditing,
                    isPastSegment = isPastSegment,
                    railWidth = animatedRailWidth,
                    isScrubbing = isScrubbing && !isAnySegmentEditing,
                    localScrubFocusY = localScrubFocusY,
                )
            }
        }

        // Right text column: timestamp + optional Editado pill above unboxed prose (or elevated 1.5dp Blue focus edit card)
        val contentShape = RoundedCornerShape(10.dp)
        val containerModifier = if (isEditing) {
            Modifier
                .weight(1f)
                .padding(start = 14.dp, top = 6.dp, bottom = 10.dp)
                .clip(contentShape)
                .background(colors.card)
                .border(1.5.dp, colors.ring, contentShape)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        } else {
            Modifier
                .weight(1f)
                .graphicsLayer {
                    scaleX = textFocusScale
                    scaleY = textFocusScale
                    alpha = textFocusAlpha
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)
        }

        Column(
            modifier = containerModifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isEditing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PassiveBadge(text = "EDITANDO · $timestampText")
                    MonoEyebrow("ÁUDIO PAUSADO")
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val displayTs = if (isDimmedBySiblingEdit && isSegmentActive) {
                        "$timestampText · PAUSADO AQUI"
                    } else {
                        timestampText
                    }
                    Text(
                        text = displayTs,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = if (timestampHighlighted) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                        softWrap = false,
                        color = timestampColor,
                    )
                    val segSpeakerId = segment.speakerId
                    if (segSpeakerId != null && !speakerLabel.isNullOrBlank()) {
                        SpeakerBadge(
                            speakerId = segSpeakerId,
                            label = speakerLabel,
                            onClick = { onRenameSpeaker(segSpeakerId) },
                        )
                    }
                    if (segment.isEdited) {
                        PassiveBadge(text = "EDITADO")
                    }
                }
            }

            if (isEditing) {
                OutlinedTextField(
                    value = editDraft,
                    onValueChange = onEditDraftChange,
                    textStyle = TextStyle(
                        fontFamily = UrbanistFamily,
                        fontSize = 15.5.sp,
                        lineHeight = 23.sp,
                        color = colors.foreground,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = "Editar texto do trecho"
                        },
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EditorialButton(
                        text = "Cancelar",
                        onClick = onCancelEdit,
                        style = EditorialButtonStyle.OUTLINE,
                        contentDescription = "Cancelar edição",
                    )
                    EditorialButton(
                        text = "Salvar",
                        onClick = onSaveEdit,
                        style = EditorialButtonStyle.PRIMARY,
                        enabled = editDraft.isNotBlank(),
                        contentDescription = "Salvar edição",
                    )
                }
            } else {
                Text(
                    text = annotated,
                    fontFamily = UrbanistFamily,
                    fontWeight = if (isSegmentActive) FontWeight.Medium else FontWeight.Normal,
                    fontSize = if (isSegmentActive) 17.sp else 16.sp,
                    lineHeight = if (isSegmentActive) 26.5.sp else 25.5.sp,
                    onTextLayout = { layoutResult = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            if (canEdit) {
                                onLongClick(label = "Editar trecho") {
                                    onStartEdit()
                                    true
                                }
                            }
                        }
                        .pointerInput(words, segment.isEdited, canEdit) {
                            detectTapGestures(
                                onLongPress = {
                                    if (canEdit) onStartEdit()
                                },
                                onTap = { offset ->
                                    val layout = layoutResult ?: return@detectTapGestures
                                    val charOffset = layout.getOffsetForPosition(offset)
                                    val ann = annotated.getStringAnnotations("WORD_IDX", charOffset, charOffset).firstOrNull()
                                    val idx = ann?.item?.toIntOrNull()
                                    if (useWordTokens && idx != null && idx in words.indices) {
                                        onSeekToWord(words[idx].t0Ms)
                                    } else {
                                        onSeekToWord(segment.startMs)
                                    }
                                },
                            )
                        },
                )
            }
        }
    }
}
