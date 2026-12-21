package com.openstyle.mobile.ui.screens.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openstyle.mobile.AppContainer
import com.openstyle.mobile.data.db.FolderEntity
import com.openstyle.mobile.data.db.TagCodec
import com.openstyle.mobile.data.db.TranscriptionEntity
import com.openstyle.mobile.data.db.TranscriptionRepository
import com.openstyle.mobile.data.db.TranscriptionSource
import com.openstyle.mobile.data.db.TranscriptionStatus
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.model.ModelInstallState
import com.openstyle.mobile.ui.accessibility.AccessibilityLabels
import com.openstyle.mobile.ui.components.CoralSignalDot
import com.openstyle.mobile.ui.components.DashedEmptyState
import com.openstyle.mobile.ui.components.EditorialButton
import com.openstyle.mobile.ui.components.EditorialButtonStyle
import com.openstyle.mobile.ui.components.EditorialCard
import com.openstyle.mobile.ui.components.FolderFilterPill
import com.openstyle.mobile.ui.components.FolderPickerSheet
import com.openstyle.mobile.ui.components.FolderSheetMode
import com.openstyle.mobile.ui.components.LiveEqualizer
import com.openstyle.mobile.ui.components.EditorialProgressBar
import com.openstyle.mobile.ui.components.LiveBadge
import com.openstyle.mobile.ui.components.MonoEyebrow
import com.openstyle.mobile.ui.components.NeutralBadge
import com.openstyle.mobile.ui.components.OpenstyleBrandMark
import com.openstyle.mobile.ui.components.PageHeader
import com.openstyle.mobile.ui.components.PassiveBadge
import com.openstyle.mobile.ui.components.folderColorForWire
import com.openstyle.mobile.ui.components.formatDurationMs
import com.openstyle.mobile.ui.components.rememberOpenstyleHaptics
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import com.openstyle.mobile.ui.theme.SpaceGroteskFamily
import com.openstyle.mobile.ui.theme.UrbanistFamily
import com.openstyle.mobile.util.TranscriptShareExporter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    container: AppContainer,
    onStartRecord: () -> Unit,
    onImportAudio: () -> Unit,
    onOpenDetail: (id: String, searchQuery: String) -> Unit,
    onOpenModels: () -> Unit,
    pendingUndoDeleteIds: List<String> = emptyList(),
    onConsumePendingUndo: () -> Unit = {},
) {
    val colors = OpenstyleTheme.colors
    val haptics = rememberOpenstyleHaptics()
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    var showFolderFilterSheet by remember { mutableStateOf(false) }
    var showBulkMoveSheet by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showTrashSheet by remember { mutableStateOf(false) }
    var pendingPermanentDelete by remember { mutableStateOf<TranscriptionEntity?>(null) }
    var showEmptyTrashDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val transcriptions by remember {
        container.repository.observeAll()
    }.collectAsState(initial = emptyList())

    val trashedTranscriptions by remember {
        container.repository.observeTrashed()
    }.collectAsState(initial = emptyList())

    val folders by remember {
        container.repository.observeFolders()
    }.collectAsState(initial = emptyList())
    val folderById = remember(folders) { folders.associateBy { it.id } }
    val folderNamesById = remember(folders) { folders.associate { it.id to it.name } }
    val folderCounts = remember(transcriptions) {
        transcriptions.mapNotNull { it.folderId }.groupingBy { it }.eachCount()
    }
    val unassignedCount = remember(transcriptions) {
        transcriptions.count { it.folderId == null }
    }
    LaunchedEffect(folderById, selectedFolderId) {
        val current = selectedFolderId
        if (current != null && current != UNASSIGNED_FOLDER_FILTER && current !in folderById) {
            selectedFolderId = null
        }
    }
    val activeFolder = selectedFolderId?.let { folderById[it] }
    val isUnassignedFilter = selectedFolderId == UNASSIGNED_FOLDER_FILTER

    val liveState by container.liveRecorder.state.collectAsState()
    val settings by container.preferences.settingsFlow.collectAsState(
        initial = com.openstyle.mobile.data.prefs.UserSettings(container.recommendedModelId),
    )
    val installStates by container.modelDownloader.states.collectAsState()
    val hasInstalledModel = remember(installStates) {
        ModelCatalog.asrModels.any { installStates[it.id] is ModelInstallState.Installed }
    }
    val activeModelSpec = remember(settings.activeModelId, installStates) {
        ModelCatalog.findById(settings.activeModelId)?.takeIf { installStates[it.id] is ModelInstallState.Installed }
            ?: ModelCatalog.asrModels.firstOrNull { installStates[it.id] is ModelInstallState.Installed }
    }

    val availableTags = remember(transcriptions) {
        collectAvailableTags(transcriptions)
    }
    LaunchedEffect(availableTags, selectedTag) {
        val current = selectedTag
        if (current != null && availableTags.none { it.equals(current, ignoreCase = true) }) {
            selectedTag = null
        }
    }

    val searchMatched = remember(transcriptions, searchQuery, selectedFolderId, folderNamesById) {
        filterTranscriptions(
            items = transcriptions,
            filter = LibraryFilter.ALL,
            selectedTag = null,
            searchQuery = searchQuery,
            selectedFolderId = selectedFolderId,
            folderNamesById = folderNamesById,
        )
    }
    val liveCount = searchMatched.count { it.source == TranscriptionSource.LIVE }
    val importedCount = searchMatched.count { it.source != TranscriptionSource.LIVE }
    val starredCount = searchMatched.count { it.isStarred }
    val filteredTranscriptions = remember(transcriptions, selectedFilter, selectedTag, searchQuery, selectedFolderId, folderNamesById) {
        filterTranscriptions(
            items = transcriptions,
            filter = selectedFilter,
            selectedTag = selectedTag,
            searchQuery = searchQuery,
            selectedFolderId = selectedFolderId,
            folderNamesById = folderNamesById,
        )
    }

    fun exitSelection() {
        selectionMode = false
        selectedIds.clear()
    }

    LaunchedEffect(filteredTranscriptions.isEmpty(), selectionMode) {
        if (selectionMode && filteredTranscriptions.isEmpty()) exitSelection()
    }

    BackHandler(enabled = selectionMode) {
        haptics.tick()
        exitSelection()
    }

    LaunchedEffect(pendingUndoDeleteIds) {
        if (pendingUndoDeleteIds.isNotEmpty()) {
            val ids = pendingUndoDeleteIds.toList()
            onConsumePendingUndo()
            val result = snackbarHostState.showSnackbar(
                message = if (ids.size == 1) {
                    "Gravação movida para a Lixeira."
                } else {
                    "${ids.size} gravações movidas para a Lixeira."
                },
                actionLabel = "Desfazer",
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                haptics.confirm()
                ids.forEach { container.repository.restore(it) }
            }
        }
    }

    fun deleteSelected() {
        val ids = selectedIds.toList()
        if (ids.isEmpty()) return
        exitSelection()
        scope.launch {
            ids.forEach { container.repository.delete(it) }
            val result = snackbarHostState.showSnackbar(
                message = if (ids.size == 1) {
                    "1 gravação movida para a Lixeira."
                } else {
                    "${ids.size} gravações movidas para a Lixeira."
                },
                actionLabel = "Desfazer",
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                haptics.confirm()
                ids.forEach { container.repository.restore(it) }
            }
        }
    }

    fun shareSelected() {
        val entities = filteredTranscriptions.filter { it.id in selectedIds }
        if (entities.isEmpty()) return
        scope.launch {
            var shared = 0
            var skipped = 0
            entities.forEach { entity ->
                if (TranscriptShareExporter.shareTranscript(context, entity)) shared++ else skipped++
            }
            snackbarHostState.showSnackbar(
                buildString {
                    append(if (shared == 1) "1 transcrição compartilhada." else "$shared transcrições compartilhadas.")
                    if (skipped > 0) {
                        append(if (skipped == 1) " 1 sem texto foi ignorada." else " $skipped sem texto foram ignoradas.")
                    }
                },
            )
            exitSelection()
        }
    }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                    if (selectionMode) {
                        EditorialButton(
                            text = "Excluir",
                            onClick = {
                                haptics.confirm()
                                showDeleteDialog = true
                            },
                            style = EditorialButtonStyle.DESTRUCTIVE_OUTLINE,
                            enabled = selectedIds.isNotEmpty(),
                            contentDescription = AccessibilityLabels.selectionDeleteActionDescription(selectedIds.size),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                        )
                        EditorialButton(
                            text = "Compartilhar",
                            onClick = {
                                haptics.confirm()
                                shareSelected()
                            },
                            style = EditorialButtonStyle.OUTLINE,
                            enabled = selectedIds.isNotEmpty(),
                            contentDescription = AccessibilityLabels.selectionShareActionDescription(selectedIds.size),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                        )
                    } else {
                        EditorialButton(
                            text = if (liveState.isRecording) {
                                "${formatDurationMs(liveState.elapsedMs)} · Voltar"
                            } else {
                                "Gravar ao vivo"
                            },
                            onClick = {
                                haptics.confirm()
                                if (hasInstalledModel) onStartRecord() else onOpenModels()
                            },
                            style = EditorialButtonStyle.PRIMARY,
                            modifier = Modifier
                                .weight(1.12f)
                                .heightIn(min = 52.dp),
                            leadingIcon = {
                                if (liveState.isRecording) {
                                    CoralSignalDot(pulsing = !liveState.isPaused)
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Mic,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                        )
                        EditorialButton(
                            text = "Importar",
                            onClick = {
                                if (hasInstalledModel) onImportAudio() else onOpenModels()
                            },
                            style = EditorialButtonStyle.OUTLINE,
                            modifier = Modifier
                                .weight(0.82f)
                                .heightIn(min = 52.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.AudioFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = if (selectionMode) "selection_toolbar" else "header") {
                if (selectionMode) {
                    val selectableIds = remember(filteredTranscriptions) {
                        filteredTranscriptions
                            .filter { !TranscriptionStatus.isInProgress(it.status) }
                            .map { it.id }
                    }
                    val allSelected = selectableIds.isNotEmpty() && selectableIds.all { it in selectedIds }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    exitSelection()
                                },
                                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Fechar seleção",
                                    tint = colors.foreground,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            MonoEyebrow(
                                text = if (selectedIds.size == 1) "1 SELECIONADO" else "${selectedIds.size} SELECIONADOS",
                                color = colors.accentPassiveInk,
                                modifier = Modifier.semantics {
                                    contentDescription = AccessibilityLabels.selectionToolbarCountDescription(selectedIds.size)
                                },
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    showBulkMoveSheet = true
                                },
                                enabled = selectedIds.isNotEmpty(),
                                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.DriveFileMove,
                                    contentDescription = AccessibilityLabels.selectionMoveActionDescription(selectedIds.size),
                                    tint = if (selectedIds.isNotEmpty()) colors.foreground else colors.mutedForeground.copy(alpha = 0.4f),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    if (allSelected) {
                                        selectedIds.clear()
                                    } else {
                                        selectedIds.clear()
                                        selectedIds.addAll(selectableIds)
                                    }
                                },
                                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SelectAll,
                                    contentDescription = AccessibilityLabels.selectionToggleAllDescription(allSelected),
                                    tint = colors.foreground,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OpenstyleBrandMark(size = 20.dp)
                            Text(
                                text = "OPENSTYLE · LOCAL",
                                color = colors.mutedForeground,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                letterSpacing = 0.7.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = AccessibilityLabels.modelsButtonDescription(
                                        activeModelLabel = activeModelSpec?.shortLabel,
                                        hasInstalledModel = hasInstalledModel,
                                    )
                                }
                                .clickable(role = Role.Button, onClick = onOpenModels),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (hasInstalledModel) colors.accentPassiveBg else colors.card)
                                    .border(
                                        BorderStroke(
                                            1.dp,
                                            if (hasInstalledModel) colors.accentPassiveBorder else colors.border,
                                        ),
                                        RoundedCornerShape(999.dp),
                                    )
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (hasInstalledModel) colors.accentPassiveInk else colors.destructive),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = activeModelSpec?.shortLabel ?: "INSTALAR MODELO",
                                    color = if (hasInstalledModel) colors.accentPassiveInk else colors.foreground,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp,
                                    letterSpacing = 0.7.sp,
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = null,
                                    tint = if (hasInstalledModel) colors.accentPassiveInk else colors.mutedForeground,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Biblioteca",
                            color = colors.foreground,
                            fontFamily = SpaceGroteskFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 32.sp,
                            lineHeight = 40.sp,
                            letterSpacing = (-0.64).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        Row(
                            modifier = Modifier.align(Alignment.CenterVertically),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FolderFilterPill(
                                selectedFolder = activeFolder,
                                isUnassignedSelected = isUnassignedFilter,
                                filteredCount = if (selectedFolderId != null) searchMatched.size else null,
                                totalFoldersCount = folders.size,
                                onClick = {
                                    haptics.tick()
                                    showFolderFilterSheet = true
                                },
                            )
                            if (trashedTranscriptions.isNotEmpty()) {
                                TrashHeaderChip(
                                    count = trashedTranscriptions.size,
                                    onClick = {
                                        haptics.tick()
                                        showTrashSheet = true
                                    },
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = "Gravações ao vivo e áudios importados transcritos localmente no aparelho.",
                        color = colors.mutedForeground,
                        fontFamily = UrbanistFamily,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                    )
                }
            }

            item(key = "search") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.card)
                        .border(1.dp, colors.border, RoundedCornerShape(999.dp))
                        .padding(start = 16.dp, end = if (searchQuery.isNotEmpty()) 4.dp else 16.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = colors.mutedForeground,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Buscar por título, texto ou pasta...",
                                color = colors.mutedForeground,
                                fontFamily = UrbanistFamily,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            cursorBrush = SolidColor(colors.ring),
                            textStyle = TextStyle(
                                color = colors.foreground,
                                fontFamily = UrbanistFamily,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics {
                                    contentDescription = "Buscar gravações por título, texto ou pasta"
                                },
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Limpar busca",
                                tint = colors.mutedForeground,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            if (!hasInstalledModel) {
                item(key = "no_model_banner") {
                    DashedEmptyState {
                        MonoEyebrow("PRIMEIRO PASSO", color = colors.accentPassiveInk)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Baixe um modelo local Cohere 2.0",
                            fontFamily = SpaceGroteskFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 22.sp,
                            color = colors.foreground,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Os pesos ficam salvos apenas no seu celular para transcrições privadas e sem limite.",
                            fontFamily = UrbanistFamily,
                            fontSize = 13.5.sp,
                            color = colors.mutedForeground,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        EditorialButton(
                            text = "Configurar modelos",
                            onClick = onOpenModels,
                            style = EditorialButtonStyle.PRIMARY,
                        )
                    }
                }
            }

            if (transcriptions.isNotEmpty() || selectedFilter != LibraryFilter.ALL || selectedTag != null || selectedFolderId != null) {
                item(key = "filter_pills") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val filterItems = listOf(
                            Triple(LibraryFilter.ALL, "Todos", searchMatched.size),
                            Triple(LibraryFilter.LIVE, "Ao vivo", liveCount),
                            Triple(LibraryFilter.IMPORTED, "Importados", importedCount),
                            Triple(LibraryFilter.STARRED, "Favoritos", starredCount),
                        )
                        filterItems.forEach { (filter, label, count) ->
                            val isSelected = selectedFilter == filter
                            val isStarredFilter = filter == LibraryFilter.STARRED
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        selected = isSelected
                                        contentDescription = AccessibilityLabels.filterChipDescription(label, count)
                                    }
                                    .clickable(role = Role.Button) {
                                        if (selectedFilter != filter) {
                                            haptics.tick()
                                            selectedFilter = filter
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (isSelected) colors.foreground else colors.card)
                                        .border(
                                            1.dp,
                                            if (isSelected) colors.foreground else colors.border,
                                            RoundedCornerShape(999.dp),
                                        )
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    if (isStarredFilter) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (isSelected || count > 0) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                                contentDescription = null,
                                                tint = if (isSelected) colors.background else if (count > 0) colors.starAccent else colors.mutedForeground,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                text = if (count > 0) "Favoritos ($count)" else "Favoritos",
                                                fontFamily = UrbanistFamily,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                fontSize = 12.sp,
                                                lineHeight = 16.sp,
                                                color = if (isSelected) colors.background else colors.mutedForeground,
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = if (count > 0) "$label ($count)" else label,
                                            fontFamily = UrbanistFamily,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            color = if (isSelected) colors.background else colors.mutedForeground,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Calm white background recording banner with animated 5-bar coral equalizer + live elapsed clock
            if (liveState.isRecording && !selectionMode) {
                item(key = "live_recording_banner") {
                    EditorialCard(
                        onClick = {
                            haptics.tick()
                            onStartRecord()
                        },
                        padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                LiveEqualizer(active = !liveState.isPaused)
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (liveState.isPaused) "Gravação pausada em 2º plano" else "Gravando em 2º plano",
                                        color = colors.foreground,
                                        fontFamily = UrbanistFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        lineHeight = 18.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${formatDurationMs(liveState.elapsedMs)} · ${if (liveState.isPaused) "Toque para retomar" else "Transcrevendo ao vivo"}",
                                        color = colors.mutedForeground,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(colors.background)
                                    .border(1.dp, colors.border, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "Abrir",
                                    color = colors.foreground,
                                    fontFamily = UrbanistFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp,
                                    lineHeight = 16.sp,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                    contentDescription = null,
                                    tint = colors.foreground,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (filteredTranscriptions.isEmpty()) {
                item(key = "empty_list") {
                    DashedEmptyState {
                        MonoEyebrow(
                            if (searchQuery.isBlank() && selectedFilter == LibraryFilter.ALL && selectedTag == null && selectedFolderId == null) {
                                "NENHUMA TRANSCRIÇÃO"
                            } else {
                                "SEM RESULTADOS"
                            },
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when {
                                searchQuery.isNotBlank() -> "Nenhum trecho encontrado para \"$searchQuery\"."
                                activeFolder != null -> "Nenhuma gravação na pasta \"${activeFolder.name}\"."
                                isUnassignedFilter -> "Nenhuma gravação sem pasta encontrada."
                                selectedTag != null -> "Nenhuma gravação encontrada com a tag #$selectedTag."
                                selectedFilter == LibraryFilter.STARRED -> "Nenhuma gravação favorita encontrada."
                                selectedFilter == LibraryFilter.LIVE -> "Nenhuma gravação ao vivo encontrada."
                                selectedFilter == LibraryFilter.IMPORTED -> "Nenhum áudio importado encontrado."
                                else -> "Toque em Gravar ao vivo ou compartilhe um áudio do WhatsApp para começar."
                            },
                            fontFamily = UrbanistFamily,
                            fontSize = 14.sp,
                            color = colors.mutedForeground,
                            textAlign = TextAlign.Center,
                        )
                        if (selectedFolderId != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            TextButton(
                                onClick = {
                                    haptics.tick()
                                    selectedFolderId = null
                                },
                            ) {
                                Text(
                                    text = "Mostrar todas as pastas",
                                    fontFamily = UrbanistFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.accentPassiveInk,
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "section_label") {
                    val sectionLabel = when {
                        activeFolder != null -> "RECENTES · ${activeFolder.name.uppercase(Locale("pt", "BR"))}"
                        isUnassignedFilter -> "RECENTES · SEM PASTA"
                        else -> "RECENTES"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MonoEyebrow(
                            text = sectionLabel,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        MonoEyebrow("${filteredTranscriptions.size} ${if (filteredTranscriptions.size == 1) "ITEM" else "ITENS"}")
                    }
                }
                items(filteredTranscriptions, key = { it.id }) { item ->
                    TranscriptionListCard(
                        item = item,
                        folder = item.folderId?.let { folderById[it] },
                        selectionMode = selectionMode,
                        selected = item.id in selectedIds,
                        onToggleStar = {
                            haptics.tick()
                            scope.launch {
                                container.repository.setStarred(item.id, !item.isStarred)
                            }
                        },
                        onClick = {
                            if (selectionMode) {
                                haptics.tick()
                                if (!selectedIds.remove(item.id)) selectedIds.add(item.id)
                            } else {
                                onOpenDetail(item.id, searchQuery.trim())
                            }
                        },
                        onLongPress = {
                            if (TranscriptionStatus.isInProgress(item.status)) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Aguarde a transcrição terminar para selecionar.")
                                }
                            } else {
                                haptics.tick()
                                selectionMode = true
                                selectedIds.clear()
                                selectedIds.add(item.id)
                            }
                        },
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Mover para a Lixeira?",
                    color = colors.foreground,
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                )
            },
            text = {
                Text(
                    text = if (selectedIds.size == 1) {
                        "1 gravação será movida para a Lixeira. Você poderá restaurá-la em até 30 dias."
                    } else {
                        "${selectedIds.size} gravações serão movidas para a Lixeira. Você poderá restaurá-las em até 30 dias."
                    },
                    color = colors.mutedForeground,
                    fontFamily = UrbanistFamily,
                    fontSize = 13.5.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        haptics.confirm()
                        deleteSelected()
                    },
                ) {
                    Text("Mover para Lixeira", color = colors.destructive, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancelar", color = colors.mutedForeground)
                }
            },
        )
    }

    if (showTrashSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTrashSheet = false },
            containerColor = colors.background,
        ) {
            TrashSheetContent(
                items = trashedTranscriptions,
                onRestore = { item ->
                    haptics.confirm()
                    scope.launch {
                        container.repository.restore(item.id)
                        snackbarHostState.showSnackbar("Gravação restaurada para a Biblioteca.")
                    }
                },
                onRequestPermanentDelete = { item ->
                    haptics.tick()
                    pendingPermanentDelete = item
                },
                onRequestEmptyTrash = {
                    haptics.tick()
                    showEmptyTrashDialog = true
                },
            )
        }
    }

    pendingPermanentDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingPermanentDelete = null },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Excluir permanentemente?",
                    color = colors.foreground,
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                )
            },
            text = {
                Text(
                    text = "\"${item.title}\" e seu arquivo de áudio serão removidos do aparelho. Esta ação não pode ser desfeita.",
                    color = colors.mutedForeground,
                    fontFamily = UrbanistFamily,
                    fontSize = 13.5.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val targetId = item.id
                        pendingPermanentDelete = null
                        haptics.confirm()
                        scope.launch {
                            container.repository.permanentlyDelete(targetId)
                            snackbarHostState.showSnackbar("Gravação excluída permanentemente.")
                        }
                    },
                ) {
                    Text("Excluir", color = colors.destructive, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPermanentDelete = null }) {
                    Text("Cancelar", color = colors.mutedForeground)
                }
            },
        )
    }

    if (showEmptyTrashDialog) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashDialog = false },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Esvaziar lixeira?",
                    color = colors.foreground,
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                )
            },
            text = {
                val count = trashedTranscriptions.size
                Text(
                    text = if (count == 1) {
                        "1 gravação e seu arquivo de áudio serão removidos permanentemente. Esta ação não pode ser desfeita."
                    } else {
                        "$count gravações e seus arquivos de áudio serão removidos permanentemente. Esta ação não pode ser desfeita."
                    },
                    color = colors.mutedForeground,
                    fontFamily = UrbanistFamily,
                    fontSize = 13.5.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEmptyTrashDialog = false
                        haptics.confirm()
                        scope.launch {
                            val removed = container.repository.emptyTrash()
                            snackbarHostState.showSnackbar(
                                if (removed == 1) {
                                    "1 gravação removida permanentemente."
                                } else {
                                    "$removed gravações removidas permanentemente."
                                },
                            )
                        }
                    },
                ) {
                    Text("Esvaziar", color = colors.destructive, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashDialog = false }) {
                    Text("Cancelar", color = colors.mutedForeground)
                }
            },
        )
    }

    if (showFolderFilterSheet) {
        FolderPickerSheet(
            mode = FolderSheetMode.FILTER,
            folders = folders,
            folderCounts = folderCounts,
            totalActiveCount = transcriptions.size,
            unassignedCount = unassignedCount,
            selectedFolderId = selectedFolderId,
            onSelectFolder = { chosen ->
                selectedFolderId = chosen
                showFolderFilterSheet = false
            },
            onCreateFolder = { name, colorKey ->
                scope.launch {
                    val created = container.repository.createFolder(name, colorKey)
                    if (created != null) {
                        snackbarHostState.showSnackbar("Pasta \"${created.name}\" criada.")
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
                if (selectedFolderId == folderId) {
                    selectedFolderId = null
                }
                scope.launch {
                    container.repository.deleteFolder(folderId)
                    snackbarHostState.showSnackbar("Pasta excluída. Suas gravações foram mantidas.")
                }
            },
            onDismiss = { showFolderFilterSheet = false },
        )
    }

    if (showBulkMoveSheet) {
        val idsSnapshot = selectedIds.toList()
        FolderPickerSheet(
            mode = FolderSheetMode.ASSIGN,
            folders = folders,
            folderCounts = folderCounts,
            totalActiveCount = transcriptions.size,
            unassignedCount = unassignedCount,
            selectedFolderId = null,
            subtitleEyebrow = if (idsSnapshot.size == 1) "1 SELECIONADO" else "${idsSnapshot.size} SELECIONADOS",
            onSelectFolder = { chosenFolderId ->
                showBulkMoveSheet = false
                exitSelection()
                scope.launch {
                    container.repository.setTranscriptionsFolder(idsSnapshot, chosenFolderId)
                    val msg = if (chosenFolderId == null) {
                        if (idsSnapshot.size == 1) "1 gravação removida da pasta." else "${idsSnapshot.size} gravações removidas da pasta."
                    } else {
                        val folderName = folderById[chosenFolderId]?.name ?: "pasta"
                        if (idsSnapshot.size == 1) {
                            "Movido para \"$folderName\"."
                        } else {
                            "${idsSnapshot.size} gravações movidas para \"$folderName\"."
                        }
                    }
                    snackbarHostState.showSnackbar(msg)
                }
            },
            onCreateFolder = { name, colorKey ->
                showBulkMoveSheet = false
                exitSelection()
                scope.launch {
                    val created = container.repository.createFolder(name, colorKey)
                    if (created != null) {
                        container.repository.setTranscriptionsFolder(idsSnapshot, created.id)
                        val msg = if (idsSnapshot.size == 1) {
                            "Movido para \"${created.name}\"."
                        } else {
                            "${idsSnapshot.size} gravações movidas para \"${created.name}\"."
                        }
                        snackbarHostState.showSnackbar(msg)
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
                if (selectedFolderId == folderId) {
                    selectedFolderId = null
                }
                scope.launch {
                    container.repository.deleteFolder(folderId)
                    snackbarHostState.showSnackbar("Pasta excluída. Suas gravações foram mantidas.")
                }
            },
            onDismiss = { showBulkMoveSheet = false },
        )
    }
}

@Composable
private fun TrashHeaderChip(
    count: Int,
    onClick: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val hasItems = count > 0
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = AccessibilityLabels.trashChipDescription(count)
            }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(shape)
                .background(if (hasItems) colors.secondary else colors.card)
                .border(1.dp, colors.border, shape)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = null,
                tint = if (hasItems) colors.foreground else colors.mutedForeground,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = if (hasItems) "Lixeira ($count)" else "Lixeira",
                color = if (hasItems) colors.foreground else colors.mutedForeground,
                fontFamily = UrbanistFamily,
                fontWeight = if (hasItems) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrashSheetContent(
    items: List<TranscriptionEntity>,
    onRestore: (TranscriptionEntity) -> Unit,
    onRequestPermanentDelete: (TranscriptionEntity) -> Unit,
    onRequestEmptyTrash: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Lixeira",
                color = colors.foreground,
                fontFamily = SpaceGroteskFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
                lineHeight = 28.sp,
            )
            if (items.isNotEmpty()) {
                TextButton(
                    onClick = onRequestEmptyTrash,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics {
                            contentDescription = AccessibilityLabels.emptyTrashDescription(items.size)
                        },
                ) {
                    Text(
                        text = "Esvaziar lixeira",
                        color = colors.destructive,
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = "Itens na lixeira são removidos após ${TranscriptionRepository.DEFAULT_TRASH_RETENTION_DAYS} dias.",
            color = colors.mutedForeground,
            fontFamily = UrbanistFamily,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (items.isEmpty()) {
            DashedEmptyState {
                MonoEyebrow("LIXEIRA VAZIA")
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Nenhuma gravação na lixeira.",
                    color = colors.mutedForeground,
                    fontFamily = UrbanistFamily,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    TrashedTranscriptionCard(
                        item = item,
                        onRestore = { onRestore(item) },
                        onPermanentDelete = { onRequestPermanentDelete(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TrashedTranscriptionCard(
    item: TranscriptionEntity,
    onRestore: () -> Unit,
    onPermanentDelete: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val daysRemaining = remember(item.deletedAt) {
        computeTrashDaysRemaining(item.deletedAt)
    }
    EditorialCard(padding = PaddingValues(14.dp)) {
        Text(
            text = item.title,
            color = colors.foreground,
            fontFamily = UrbanistFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.5.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        val deletedLabel = item.deletedAt?.let { formatRelativeDate(it) } ?: formatRelativeDate(item.createdAt)
        val expiryLabel = when {
            daysRemaining <= 0 -> "EXPIRA HOJE"
            daysRemaining == 1 -> "EXPIRA EM 1 DIA"
            else -> "EXPIRA EM $daysRemaining DIAS"
        }
        Text(
            text = "$deletedLabel · $expiryLabel",
            color = colors.mutedForeground,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            letterSpacing = 0.5.sp,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EditorialButton(
                text = "Restaurar",
                onClick = onRestore,
                style = EditorialButtonStyle.OUTLINE,
                contentDescription = AccessibilityLabels.restoreTrashItemDescription(item.title),
                modifier = Modifier.weight(1f),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.RestoreFromTrash,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
            EditorialButton(
                text = "Excluir",
                onClick = onPermanentDelete,
                style = EditorialButtonStyle.DESTRUCTIVE_OUTLINE,
                contentDescription = AccessibilityLabels.permanentlyDeleteTrashItemDescription(item.title),
                modifier = Modifier.weight(1f),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
        }
    }
}

private fun computeTrashDaysRemaining(
    deletedAt: Long?,
    nowMs: Long = System.currentTimeMillis(),
    retentionDays: Int = TranscriptionRepository.DEFAULT_TRASH_RETENTION_DAYS,
): Int {
    if (deletedAt == null) return retentionDays
    val elapsedMs = (nowMs - deletedAt).coerceAtLeast(0L)
    val elapsedDays = (elapsedMs / TranscriptionRepository.MILLIS_PER_DAY).toInt()
    return (retentionDays - elapsedDays).coerceAtLeast(0)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TranscriptionListCard(
    item: TranscriptionEntity,
    folder: FolderEntity? = null,
    selectionMode: Boolean,
    selected: Boolean,
    onToggleStar: () -> Unit,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val isInProgress = TranscriptionStatus.isInProgress(item.status)
    val isLiveActive = item.status == TranscriptionStatus.RECORDING
    val starColor = colors.starAccent
    val sourceLabel = when (item.source) {
        TranscriptionSource.LIVE -> "AO VIVO"
        TranscriptionSource.SHARE -> "WHATSAPP"
        else -> "ARQUIVO"
    }
    val durationLabel = remember(item.durationMs) {
        if (item.durationMs > 0L) formatDurationMs(item.durationMs) else null
    }
    val dateLabel = remember(item.createdAt) { formatRelativeDate(item.createdAt) }
    val cleanMetaLine = remember(sourceLabel, durationLabel, dateLabel) {
        listOfNotNull(sourceLabel, durationLabel, dateLabel).joinToString(" · ")
    }
    val folderColor = folder?.let { folderColorForWire(it.colorKey, colors) }
    val cardDescription = remember(
        item.title,
        durationLabel,
        folder?.name,
        item.isStarred,
        selectionMode,
        selected,
    ) {
        AccessibilityLabels.libraryCardDescription(
            title = item.title,
            durationLabel = durationLabel,
            isStarred = item.isStarred,
            tags = emptyList(),
            inSelectionMode = selectionMode,
            isSelected = selected,
            folderName = folder?.name,
        )
    }

    EditorialCard(
        modifier = Modifier.semantics {
            contentDescription = cardDescription
            role = Role.Button
            if (selectionMode) {
                this.selected = selected
                stateDescription = if (selected) "Selecionada" else "Não selecionada"
            }
        },
        highlighted = selected || (isInProgress && !isLiveActive),
        liveHighlighted = false,
        onClick = onClick,
        onLongClick = onLongPress,
        padding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(if (selected) colors.accentPassiveInk else Color.Transparent)
                            .border(
                                1.dp,
                                if (selected) colors.accentPassiveInk else colors.border,
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = colors.background,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
                when {
                    isLiveActive -> LiveBadge(text = "AO VIVO", showDot = true)
                    isInProgress -> PassiveBadge(text = sourceLabel, showDot = true)
                    else -> FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = cleanMetaLine,
                            color = colors.mutedForeground,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            letterSpacing = 0.6.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        if (folder != null && folderColor != null) {
                            Row(
                                modifier = Modifier.align(Alignment.CenterVertically),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(folderColor),
                                )
                                Text(
                                    text = folder.name.uppercase(Locale("pt", "BR")),
                                    color = folderColor,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    letterSpacing = 0.6.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            IconButton(
                onClick = onToggleStar,
                enabled = !selectionMode,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = if (item.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = if (item.isStarred) {
                        "Remover ${item.title} dos favoritos"
                    } else {
                        "Favoritar ${item.title}"
                    },
                    tint = if (item.isStarred) starColor else colors.mutedForeground.copy(alpha = if (selectionMode) 0.4f else 0.7f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = item.title,
            color = colors.foreground,
            fontFamily = UrbanistFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 21.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        if (isLiveActive) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LiveEqualizer(active = true)
                MonoEyebrow(
                    text = "TRANSCREVENDO AO VIVO...",
                    color = colors.mutedForeground,
                )
            }
        } else if (isInProgress) {
            Spacer(modifier = Modifier.height(10.dp))
            val frac = if (item.totalChunks > 0) {
                item.completedChunks.toFloat() / item.totalChunks.toFloat()
            } else {
                0.2f
            }
            EditorialProgressBar(progress = frac, isLive = false)
            Spacer(modifier = Modifier.height(6.dp))
            val statusMsg = when (item.status) {
                TranscriptionStatus.DECODING -> "DECODIFICANDO ÁUDIO..."
                TranscriptionStatus.TRANSCRIBING -> if (item.totalChunks > 0) {
                    "TRANSCREVENDO TRECHO ${item.completedChunks} / ${item.totalChunks}"
                } else {
                    "TRANSCREVENDO..."
                }
                else -> "NA FILA..."
            }
            MonoEyebrow(
                text = statusMsg,
                color = colors.accentPassiveInk,
            )
        } else if (item.status == TranscriptionStatus.FAILED || item.status == TranscriptionStatus.INTERRUPTED) {
            Spacer(modifier = Modifier.height(8.dp))
            NeutralBadge(
                text = if (item.status == TranscriptionStatus.INTERRUPTED) "INTERROMPIDO · TOQUE PARA RETOMAR" else "FALHOU",
                isDestructive = true,
            )
        }

        if (item.fullText.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.fullText.replace('\n', ' '),
                color = colors.mutedForeground,
                fontFamily = UrbanistFamily,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatRelativeDate(epochMs: Long): String {
    val fmt = SimpleDateFormat("dd MMM · HH:mm", Locale("pt", "BR"))
    return fmt.format(Date(epochMs)).replace(".", "").uppercase(Locale("pt", "BR"))
}
