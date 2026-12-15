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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Forward10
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
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Subtitles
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
    val allTranscriptions by remember {
        container.repository.observeAll()
    }.collectAsState(initial = emptyList())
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

    var wordSyncMode by remember { mutableStateOf(true) }
    var autoFollowEnabled by remember { mutableStateOf(initialAutoFollowEnabled) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember { mutableStateOf("") }
    var showAddTagDialog by remember { mutableStateOf(false) }
    var tagDraft by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showRetranscribeSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    // In-transcript search state
    var showSearchBar by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery.isNotBlank()) }
    var searchQuery by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery) }
    var activeMatchCursor by remember { mutableIntStateOf(0) }

    // Inline segment edit state
    var editingSegmentId by remember { mutableStateOf<Long?>(null) }
    var editingDraft by remember { mutableStateOf("") }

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
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, current.title)
                                    putExtra(Intent.EXTRA_TEXT, current.fullText)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Compartilhar transcrição"))
                            },
                            style = EditorialButtonStyle.OUTLINE,
                            enabled = current.fullText.isNotBlank(),
                            contentDescription = "Compartilhar transcrição",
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
            // 1. Fixed Top Navigation Bar (primary actions + overflow menu for secondary actions)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Voltar para a biblioteca"
                        }
                        .clickable(role = Role.Button, onClick = onBack)
                        .padding(vertical = 6.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = null,
                        tint = colors.foreground,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "BIBLIOTECA",
                        color = colors.foreground,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        letterSpacing = 0.9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val starColor = if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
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
                        IconButton(
                            onClick = { showExportSheet = true },
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = "Exportar ou copiar",
                                tint = colors.foreground,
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
                            lineHeight = 36.sp,
                            letterSpacing = (-0.56).sp,
                            color = colors.foreground,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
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
                        val currentTags = remember(current.tagsJson) { TagCodec.decode(current.tagsJson) }
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            currentTags.forEach { tag ->
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.accentPassiveBg)
                                        .border(1.dp, colors.accentPassiveBorder, RoundedCornerShape(999.dp))
                                        .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "#$tag",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        color = colors.accentPassiveInk,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .sizeIn(minWidth = 32.dp, minHeight = 32.dp)
                                            .clip(CircleShape)
                                            .semantics {
                                                role = Role.Button
                                                contentDescription = AccessibilityLabels.removeTagDescription(tag)
                                            }
                                            .clickable(role = Role.Button) {
                                                haptics.tick()
                                                val updated = currentTags.filterNot { it.equals(tag, ignoreCase = true) }
                                                scope.launch {
                                                    container.repository.updateTags(current.id, updated)
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = null,
                                            tint = colors.accentPassiveInk,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Adicionar tag"
                                    }
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(colors.card)
                                    .border(1.dp, colors.border, RoundedCornerShape(999.dp))
                                    .clickable(role = Role.Button) {
                                        haptics.tick()
                                        tagDraft = ""
                                        showAddTagDialog = true
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    tint = colors.mutedForeground,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Tag",
                                    fontFamily = UrbanistFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp,
                                    color = colors.mutedForeground,
                                )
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

                    if (decodedSegments.isNotEmpty() && wordSyncMode) {
                        item(key = "transcript_eyebrow") {
                            val countLabel = if (decodedSegments.size == 1) "1 TRECHO" else "${decodedSegments.size} TRECHOS"
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                MonoEyebrow("TRANSCRIÇÃO · $countLabel")
                                if (hasWordTimestamps) {
                                    MonoEyebrow("TOQUE NA PALAVRA", color = colors.accentPassiveInk)
                                }
                            }
                        }
                        itemsIndexed(decodedSegments, key = { _, pair -> pair.first.id }) { index, (seg, words) ->
                            val isActiveSegment = index == activeSegmentIndex
                            val segActiveTime = playback.positionMs.takeIf { isActiveSegment && playback.isReady }
                            val segMatches = searchMatches.filter { it.segmentIndex == index }
                            val segActiveMatch = activeMatch?.takeIf { it.segmentIndex == index }
                            val isEditingThis = editingSegmentId == seg.id
                            WordSyncedTranscriptRow(
                                segment = seg,
                                words = words,
                                activePositionMs = segActiveTime,
                                isSegmentActive = isActiveSegment,
                                searchMatches = segMatches,
                                activeSearchMatch = segActiveMatch,
                                canEdit = !isInProgress,
                                isEditing = isEditingThis,
                                editDraft = if (isEditingThis) editingDraft else "",
                                onStartEdit = {
                                    haptics.tick()
                                    autoFollowEnabled = false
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
                                            fontSize = 11.sp,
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
                            onBack()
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

@OptIn(ExperimentalLayoutApi::class)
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
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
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
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = if (wordSyncMode) {
                                    "Modo tocar palavra ativo, alternar para seleção livre"
                                } else {
                                    "Modo seleção livre ativo, alternar para tocar palavra"
                                }
                            }
                            .clickable(role = Role.Button, onClick = onToggleWordSync)
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = if (wordSyncMode) "TOCAR PALAVRA" else "SELEÇÃO LIVRE",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 9.5.sp,
                            lineHeight = 13.sp,
                            color = if (wordSyncMode) colors.accentPassiveInk else colors.mutedForeground,
                            letterSpacing = 0.6.sp,
                        )
                    }
                }
                val speedLabel = AudioPlayerController.formatSpeed(playback.speed)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(colors.secondary)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Velocidade de reprodução $speedLabel, tocar para alterar"
                        }
                        .clickable(role = Role.Button, onClick = onCycleSpeed)
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = speedLabel,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        color = colors.foreground,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            IconButton(
                onClick = onSkipBackward,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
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
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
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
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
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
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .semantics {
                            contentDescription = "Posição do áudio, ${formatDurationMs(displayedMs)} de ${formatDurationMs(playback.durationMs)}"
                        },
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
                        lineHeight = 13.sp,
                        color = colors.accentPassiveInk,
                    )
                    Text(
                        text = formatDurationMs(playback.durationMs),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        color = colors.mutedForeground,
                    )
                }
            }
        }
    }
}

/**
 * Clean Openstyle Mac v3.3 transcript card:
 * header row with mono timestamp, optional "Editado" provenance badge, and inline edit action,
 * followed by either an inline editor or a tappable word-synced Urbanist paragraph supporting
 * 10 ms active word highlight and in-transcript search match highlights.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordSyncedTranscriptRow(
    segment: TranscriptSegmentEntity,
    words: List<WordTimestamp>,
    activePositionMs: Long?,
    isSegmentActive: Boolean,
    searchMatches: List<TranscriptSearchMatch>,
    activeSearchMatch: TranscriptSearchMatch?,
    canEdit: Boolean,
    isEditing: Boolean,
    editDraft: String,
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
    val highlighted = isSegmentActive || activeSearchMatch != null || isEditing
    val rowBorder = if (highlighted) colors.accentPassiveBorder else colors.border

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.card)
            .border(1.dp, rowBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val timestampText = formatDurationMs(segment.startMs)
                Text(
                    text = timestampText,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = if (highlighted) colors.accentPassiveInk else colors.mutedForeground,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .semantics {
                            role = Role.Button
                            contentDescription = "Ir para $timestampText"
                        }
                        .clickable(role = Role.Button) { onSeekToWord(segment.startMs) }
                        .padding(vertical = 4.dp),
                )
                if (segment.isEdited) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.accentPassiveBg)
                            .border(1.dp, colors.accentPassiveBorder, RoundedCornerShape(999.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "Editado",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 9.5.sp,
                            lineHeight = 13.sp,
                            color = colors.accentPassiveInk,
                        )
                    }
                }
            }

            if (!isEditing) {
                IconButton(
                    onClick = onStartEdit,
                    enabled = canEdit,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Editar trecho",
                        tint = if (canEdit) colors.mutedForeground else colors.mutedForeground.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (isEditing) {
            OutlinedTextField(
                value = editDraft,
                onValueChange = onEditDraftChange,
                textStyle = TextStyle(
                    fontFamily = UrbanistFamily,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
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
                TextButton(
                    onClick = onCancelEdit,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics {
                            contentDescription = "Cancelar edição"
                        },
                ) {
                    Text(
                        text = "Cancelar",
                        fontFamily = UrbanistFamily,
                        color = colors.mutedForeground,
                    )
                }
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
                fontSize = 15.5.sp,
                lineHeight = 24.sp,
                onTextLayout = { layoutResult = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(words, segment.isEdited) {
                        detectTapGestures { offset ->
                            val layout = layoutResult ?: return@detectTapGestures
                            val charOffset = layout.getOffsetForPosition(offset)
                            val ann = annotated.getStringAnnotations("WORD_IDX", charOffset, charOffset).firstOrNull()
                            val idx = ann?.item?.toIntOrNull()
                            if (useWordTokens && idx != null && idx in words.indices) {
                                onSeekToWord(words[idx].t0Ms)
                            } else {
                                onSeekToWord(segment.startMs)
                            }
                        }
                    },
            )
        }
    }
}
