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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openstyle.mobile.AppContainer
import com.openstyle.mobile.data.db.TranscriptionEntity
import com.openstyle.mobile.data.db.TranscriptionSource
import com.openstyle.mobile.data.db.TranscriptionStatus
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.model.ModelInstallState
import com.openstyle.mobile.ui.components.DashedEmptyState
import com.openstyle.mobile.ui.components.EditorialButton
import com.openstyle.mobile.ui.components.EditorialButtonStyle
import com.openstyle.mobile.ui.components.EditorialCard
import com.openstyle.mobile.ui.components.EditorialProgressBar
import com.openstyle.mobile.ui.components.LiveBadge
import com.openstyle.mobile.ui.components.MonoEyebrow
import com.openstyle.mobile.ui.components.NeutralBadge
import com.openstyle.mobile.ui.components.OpenstyleBrandMark
import com.openstyle.mobile.ui.components.PageHeader
import com.openstyle.mobile.ui.components.PassiveBadge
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

private enum class LibraryFilter {
    ALL,
    LIVE,
    IMPORTED,
}

@Composable
fun LibraryScreen(
    container: AppContainer,
    onStartRecord: () -> Unit,
    onImportAudio: () -> Unit,
    onOpenDetail: (id: String, searchQuery: String) -> Unit,
    onOpenModels: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val haptics = rememberOpenstyleHaptics()
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var selectionMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val transcriptions by remember(searchQuery) {
        container.repository.observeAll(searchQuery)
    }.collectAsState(initial = emptyList())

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

    val allItems = transcriptions
    val liveCount = allItems.count { it.source == TranscriptionSource.LIVE }
    val importedCount = allItems.count { it.source != TranscriptionSource.LIVE }
    val filteredTranscriptions = when (selectedFilter) {
        LibraryFilter.ALL -> allItems
        LibraryFilter.LIVE -> allItems.filter { it.source == TranscriptionSource.LIVE }
        LibraryFilter.IMPORTED -> allItems.filter { it.source != TranscriptionSource.LIVE }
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

    fun deleteSelected() {
        val ids = selectedIds.toList()
        if (ids.isEmpty()) return
        scope.launch {
            ids.forEach { container.repository.delete(it) }
            snackbarHostState.showSnackbar(
                if (ids.size == 1) "1 gravação excluída." else "${ids.size} gravações excluídas.",
            )
            exitSelection()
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
                            modifier = Modifier.weight(1f),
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
                            modifier = Modifier.weight(1f),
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
                        text = if (liveState.isRecording) "Voltar à gravação" else "Gravar ao vivo",
                        onClick = {
                            haptics.confirm()
                            if (hasInstalledModel) onStartRecord() else onOpenModels()
                        },
                        style = if (liveState.isRecording) EditorialButtonStyle.LIVE else EditorialButtonStyle.PRIMARY,
                        modifier = Modifier.weight(1f),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                    EditorialButton(
                        text = "Importar",
                        onClick = {
                            if (hasInstalledModel) onImportAudio() else onOpenModels()
                        },
                        style = EditorialButtonStyle.OUTLINE,
                        modifier = Modifier.weight(0.82f),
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    exitSelection()
                                },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Fechar seleção",
                                    tint = colors.foreground,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            MonoEyebrow(
                                text = if (selectedIds.size == 1) "1 SELECIONADO" else "${selectedIds.size} SELECIONADOS",
                                color = colors.accentPassiveInk,
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.tick()
                                selectedIds.clear()
                                selectedIds.addAll(
                                    filteredTranscriptions
                                        .filter { !TranscriptionStatus.isInProgress(it.status) }
                                        .map { it.id },
                                )
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SelectAll,
                                contentDescription = "Selecionar todos",
                                tint = colors.foreground,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OpenstyleBrandMark(size = 20.dp)
                        MonoEyebrow("OPENSTYLE · 100% LOCAL")
                    }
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
                            .clickable(onClick = onOpenModels)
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
                            fontSize = 10.sp,
                            letterSpacing = 0.7.sp,
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Modelos e Ajustes",
                            tint = if (hasInstalledModel) colors.accentPassiveInk else colors.mutedForeground,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                }

                if (!selectionMode) {
                    Spacer(modifier = Modifier.height(14.dp))
                    PageHeader(
                        title = "Biblioteca",
                        subtitle = "Gravações ao vivo e áudios importados transcritos localmente no aparelho.",
                    )
                }
            }

            item(key = "search") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.card)
                        .border(1.dp, colors.border, RoundedCornerShape(999.dp))
                        .padding(horizontal = 16.dp, vertical = 11.dp),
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
                                text = "Buscar por título ou palavra transcrita...",
                                color = colors.mutedForeground,
                                fontFamily = UrbanistFamily,
                                fontSize = 14.sp,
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
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(20.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Limpar busca",
                                tint = colors.mutedForeground,
                                modifier = Modifier.size(16.dp),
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

            if (allItems.isNotEmpty() || selectedFilter != LibraryFilter.ALL) {
                item(key = "filter_pills") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val filterItems = listOf(
                            Triple(LibraryFilter.ALL, "Todos", allItems.size),
                            Triple(LibraryFilter.LIVE, "Ao vivo", liveCount),
                            Triple(LibraryFilter.IMPORTED, "Importados", importedCount),
                        )
                        filterItems.forEach { (filter, label, count) ->
                            val selected = selectedFilter == filter
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) colors.foreground else colors.card)
                                    .border(
                                        1.dp,
                                        if (selected) colors.foreground else colors.border,
                                        RoundedCornerShape(999.dp),
                                    )
                                    .clickable {
                                        if (selectedFilter != filter) {
                                            haptics.tick()
                                            selectedFilter = filter
                                        }
                                    }
                                    .padding(horizontal = 13.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "$label ($count)",
                                    fontFamily = UrbanistFamily,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    fontSize = 12.5.sp,
                                    color = if (selected) colors.background else colors.mutedForeground,
                                )
                            }
                        }
                    }
                }
            }

            if (filteredTranscriptions.isEmpty()) {
                item(key = "empty_list") {
                    DashedEmptyState {
                        MonoEyebrow(if (searchQuery.isBlank() && selectedFilter == LibraryFilter.ALL) "NENHUMA TRANSCRIÇÃO" else "SEM RESULTADOS")
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when {
                                searchQuery.isNotBlank() -> "Nenhum trecho encontrado para \"$searchQuery\"."
                                selectedFilter == LibraryFilter.LIVE -> "Nenhuma gravação ao vivo encontrada."
                                selectedFilter == LibraryFilter.IMPORTED -> "Nenhum áudio importado encontrado."
                                else -> "Toque em Gravar ao vivo ou compartilhe um áudio do WhatsApp para começar."
                            },
                            fontFamily = UrbanistFamily,
                            fontSize = 14.sp,
                            color = colors.mutedForeground,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                item(key = "section_label") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MonoEyebrow("RECENTES")
                        MonoEyebrow("${filteredTranscriptions.size} ${if (filteredTranscriptions.size == 1) "ITEM" else "ITENS"}")
                    }
                }
                items(filteredTranscriptions, key = { it.id }) { item ->
                    TranscriptionListCard(
                        item = item,
                        selectionMode = selectionMode,
                        selected = item.id in selectedIds,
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
                    text = "Excluir gravações?",
                    color = colors.foreground,
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                )
            },
            text = {
                Text(
                    text = if (selectedIds.size == 1) {
                        "A gravação selecionada e seu áudio serão excluídos do aparelho."
                    } else {
                        "As ${selectedIds.size} gravações selecionadas e seus áudios serão excluídos do aparelho."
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
                    Text("Excluir", color = colors.destructive, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancelar", color = colors.mutedForeground)
                }
            },
        )
    }
}

@Composable
private fun TranscriptionListCard(
    item: TranscriptionEntity,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val isInProgress = TranscriptionStatus.isInProgress(item.status)
    val isLiveActive = item.status == TranscriptionStatus.RECORDING
    val sourceLabel = when (item.source) {
        TranscriptionSource.LIVE -> "AO VIVO"
        TranscriptionSource.SHARE -> "WHATSAPP · SHARE"
        else -> "ARQUIVO"
    }

    EditorialCard(
        highlighted = selected || (isInProgress && !isLiveActive),
        liveHighlighted = isLiveActive,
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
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
                    isLiveActive -> LiveBadge(text = sourceLabel, showDot = true)
                    isInProgress -> PassiveBadge(text = sourceLabel, showDot = true)
                    else -> NeutralBadge(text = sourceLabel)
                }
                if (item.durationMs > 0L) {
                    NeutralBadge(text = formatDurationMs(item.durationMs))
                }
            }
            Text(
                text = formatRelativeDate(item.createdAt),
                color = colors.mutedForeground,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                letterSpacing = 0.5.sp,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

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

        if (isInProgress) {
            Spacer(modifier = Modifier.height(10.dp))
            val frac = if (item.totalChunks > 0) {
                item.completedChunks.toFloat() / item.totalChunks.toFloat()
            } else {
                0.2f
            }
            EditorialProgressBar(progress = frac, isLive = isLiveActive)
            Spacer(modifier = Modifier.height(6.dp))
            val statusMsg = when (item.status) {
                TranscriptionStatus.DECODING -> "DECODIFICANDO ÁUDIO..."
                TranscriptionStatus.RECORDING -> "GRAVANDO AO VIVO..."
                TranscriptionStatus.TRANSCRIBING -> if (item.totalChunks > 0) {
                    "TRANSCREVENDO TRECHO ${item.completedChunks} / ${item.totalChunks}"
                } else {
                    "TRANSCREVENDO..."
                }
                else -> "NA FILA..."
            }
            MonoEyebrow(
                text = statusMsg,
                color = if (isLiveActive) colors.live else colors.accentPassiveInk,
            )
        } else if (item.status == TranscriptionStatus.FAILED || item.status == TranscriptionStatus.INTERRUPTED) {
            Spacer(modifier = Modifier.height(8.dp))
            NeutralBadge(
                text = if (item.status == TranscriptionStatus.INTERRUPTED) "INTERROMPIDO · TOQUE PARA RETOMAR" else "FALHOU",
                isDestructive = true,
            )
        }

        if (item.fullText.isNotBlank()) {
            Spacer(modifier = Modifier.height(7.dp))
            Text(
                text = item.fullText.replace('\n', ' '),
                color = colors.mutedForeground,
                fontFamily = UrbanistFamily,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        val meta = buildString {
            if (item.modelLabel.isNotBlank()) append(ModelCatalog.friendlyDisplayLabel(item.modelLabel))
            if (item.language.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(item.language.uppercase(Locale.US))
            }
            if (item.rtf != null && item.rtf > 0.0) {
                if (isNotEmpty()) append(" · ")
                append(String.format(Locale.US, "%.2fx RTF", item.rtf))
            }
        }
        if (meta.isNotEmpty()) {
            Text(
                text = meta,
                color = colors.mutedForeground,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                letterSpacing = 0.5.sp,
            )
        }
    }
}

private fun formatRelativeDate(epochMs: Long): String {
    val fmt = SimpleDateFormat("dd MMM · HH:mm", Locale("pt", "BR"))
    return fmt.format(Date(epochMs)).uppercase(Locale("pt", "BR"))
}
