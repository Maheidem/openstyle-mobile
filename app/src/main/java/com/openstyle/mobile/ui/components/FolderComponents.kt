package com.openstyle.mobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openstyle.mobile.data.db.FolderColorKey
import com.openstyle.mobile.data.db.FolderEntity
import com.openstyle.mobile.data.db.TranscriptionRepository
import com.openstyle.mobile.ui.screens.library.UNASSIGNED_FOLDER_FILTER
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleColors
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import com.openstyle.mobile.ui.theme.SpaceGroteskFamily
import com.openstyle.mobile.ui.theme.UrbanistFamily
import java.util.Locale

enum class FolderSheetMode {
    FILTER,
    ASSIGN,
}

/**
 * Resolves a [FolderColorKey] strictly to an existing WCAG AA token in [OpenstyleColors].
 * Never uses Coral Fence colors.
 */
fun folderColorForKey(colorKey: FolderColorKey, colors: OpenstyleColors): Color = when (colorKey) {
    FolderColorKey.NEUTRAL -> colors.mutedForeground
    FolderColorKey.BLUE -> colors.ring
    FolderColorKey.INDIGO -> colors.speaker1
    FolderColorKey.TEAL -> colors.speaker2
    FolderColorKey.PLUM -> colors.speaker3
    FolderColorKey.OCHRE -> colors.speaker4
}

fun folderColorForWire(wireKey: String?, colors: OpenstyleColors): Color =
    folderColorForKey(FolderColorKey.fromWire(wireKey), colors)

/**
 * Option B single compact dropdown pill beside the Library header ('Pastas ▾' or '● Trabalho (4) ▾').
 */
@Composable
fun FolderFilterPill(
    selectedFolder: FolderEntity?,
    isUnassignedSelected: Boolean,
    filteredCount: Int?,
    totalFoldersCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenstyleTheme.colors
    val isFiltered = selectedFolder != null || isUnassignedSelected
    val label = when {
        selectedFolder != null -> if (filteredCount != null) {
            "${selectedFolder.name} ($filteredCount)"
        } else {
            selectedFolder.name
        }
        isUnassignedSelected -> if (filteredCount != null) "Sem pasta ($filteredCount)" else "Sem pasta"
        totalFoldersCount > 0 -> "Pastas ($totalFoldersCount)"
        else -> "Pastas"
    }
    val dotColor = when {
        selectedFolder != null -> folderColorForWire(selectedFolder.colorKey, colors)
        isUnassignedSelected -> colors.mutedForeground
        else -> null
    }
    val pillBg = if (isFiltered) colors.accentPassiveBg else colors.card
    val pillBorder = if (isFiltered) colors.accentPassiveBorder else colors.border
    val pillInk = if (isFiltered) colors.accentPassiveInk else colors.foreground
    val accessibilityDesc = when {
        selectedFolder != null -> "Filtro de pasta ativo: ${selectedFolder.name}. Toque para trocar ou gerenciar pastas"
        isUnassignedSelected -> "Filtro de pasta ativo: Sem pasta. Toque para trocar ou gerenciar pastas"
        else -> "Abrir pastas e coleções"
    }

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = accessibilityDesc
            }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(pillBg)
                .border(BorderStroke(1.dp, pillBorder), RoundedCornerShape(999.dp))
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = colors.mutedForeground,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = label,
                fontFamily = UrbanistFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                color = pillInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = pillInk,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * Subtle inline folder attribution chip for Detail header or single-line card metadata.
 */
@Composable
fun FolderInlineChip(
    folder: FolderEntity,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = OpenstyleTheme.colors
    val dotColor = folderColorForWire(folder.colorKey, colors)
    val baseModifier = modifier
        .clip(RoundedCornerShape(999.dp))
        .background(colors.card)
        .border(BorderStroke(1.dp, colors.border), RoundedCornerShape(999.dp))
        .let { mod ->
            if (onClick != null) {
                mod
                    .heightIn(min = 36.dp)
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Pasta ${folder.name}. Toque para trocar de pasta"
                    }
                    .clickable(role = Role.Button, onClick = onClick)
            } else {
                mod
            }
        }
        .padding(horizontal = 10.dp, vertical = 5.dp)

    Row(
        modifier = baseModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = folder.name,
            fontFamily = UrbanistFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            color = colors.foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onClick != null) {
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = colors.mutedForeground,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

/**
 * Shared Openstyle Design System bottom sheet for filtering by folder, assigning/moving
 * recordings to a folder, and creating/editing/deleting folders safely.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderPickerSheet(
    mode: FolderSheetMode,
    folders: List<FolderEntity>,
    folderCounts: Map<String, Int>,
    totalActiveCount: Int,
    unassignedCount: Int,
    selectedFolderId: String?,
    subtitleEyebrow: String? = null,
    onSelectFolder: (String?) -> Unit,
    onCreateFolder: (name: String, colorKey: FolderColorKey) -> Unit,
    onUpdateFolder: (folderId: String, newName: String, newColorKey: FolderColorKey) -> Unit,
    onDeleteFolder: (folderId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val haptics = rememberOpenstyleHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var newFolderName by remember { mutableStateOf("") }
    var newFolderColor by remember { mutableStateOf(FolderColorKey.INDIGO) }
    var editingFolder by remember { mutableStateOf<FolderEntity?>(null) }
    var editNameDraft by remember { mutableStateOf("") }
    var editColorDraft by remember { mutableStateOf(FolderColorKey.INDIGO) }
    var deleteConfirmFolder by remember { mutableStateOf<FolderEntity?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.card,
        contentColor = colors.foreground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (mode == FolderSheetMode.FILTER) "Pastas" else "Mover para pasta",
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    color = colors.foreground,
                )
                if (!subtitleEyebrow.isNullOrBlank()) {
                    MonoEyebrow(
                        text = subtitleEyebrow.uppercase(Locale.getDefault()),
                        color = colors.accentPassiveInk,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (mode == FolderSheetMode.FILTER) {
                    item(key = "folder_all") {
                        FolderSheetRow(
                            title = "Todas as gravações",
                            count = totalActiveCount,
                            dotColor = null,
                            isSelected = selectedFolderId == null,
                            onClick = {
                                haptics.tick()
                                onSelectFolder(null)
                                onDismiss()
                            },
                        )
                    }
                }

                item(key = "folder_unassigned") {
                    val isSelected = if (mode == FolderSheetMode.FILTER) {
                        selectedFolderId == UNASSIGNED_FOLDER_FILTER
                    } else {
                        selectedFolderId == null
                    }
                    FolderSheetRow(
                        title = "Sem pasta",
                        count = unassignedCount,
                        dotColor = colors.mutedForeground.copy(alpha = 0.45f),
                        isSelected = isSelected,
                        mutedTitle = true,
                        onClick = {
                            haptics.tick()
                            val target = if (mode == FolderSheetMode.FILTER) UNASSIGNED_FOLDER_FILTER else null
                            onSelectFolder(target)
                            onDismiss()
                        },
                    )
                }

                items(folders, key = { it.id }) { folder ->
                    var menuOpen by remember(folder.id) { mutableStateOf(false) }
                    val isSelected = selectedFolderId == folder.id
                    FolderSheetRow(
                        title = folder.name,
                        count = folderCounts[folder.id] ?: 0,
                        dotColor = folderColorForWire(folder.colorKey, colors),
                        isSelected = isSelected,
                        onClick = {
                            haptics.tick()
                            onSelectFolder(folder.id)
                            onDismiss()
                        },
                        trailingAction = {
                            Box {
                                IconButton(
                                    onClick = { menuOpen = true },
                                    modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = "Ações da pasta ${folder.name}",
                                        tint = colors.mutedForeground,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuOpen,
                                    onDismissRequest = { menuOpen = false },
                                    containerColor = colors.card,
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Editar pasta",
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
                                        onClick = {
                                            menuOpen = false
                                            editingFolder = folder
                                            editNameDraft = folder.name
                                            editColorDraft = FolderColorKey.fromWire(folder.colorKey)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Excluir pasta",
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
                                        onClick = {
                                            menuOpen = false
                                            deleteConfirmFolder = folder
                                        },
                                    )
                                }
                            }
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Spacer(modifier = Modifier.height(14.dp))

            MonoEyebrow(text = "CRIAR NOVA PASTA", color = colors.mutedForeground)
            Spacer(modifier = Modifier.height(8.dp))

            FolderNameInputField(
                value = newFolderName,
                onValueChange = { newFolderName = it.take(TranscriptionRepository.MAX_FOLDER_NAME_LENGTH) },
                placeholder = "Ex.: Trabalho, Estudos, Reuniões...",
            )

            Spacer(modifier = Modifier.height(12.dp))
            FolderColorSwatchRow(
                selected = newFolderColor,
                onSelect = {
                    haptics.tick()
                    newFolderColor = it
                },
            )

            Spacer(modifier = Modifier.height(14.dp))
            val sanitized = TranscriptionRepository.sanitizeFolderName(newFolderName)
            EditorialButton(
                text = if (mode == FolderSheetMode.ASSIGN) "Criar e mover" else "Criar e filtrar",
                onClick = {
                    if (sanitized != null) {
                        haptics.confirm()
                        onCreateFolder(sanitized, newFolderColor)
                        newFolderName = ""
                        onDismiss()
                    }
                },
                style = EditorialButtonStyle.PRIMARY,
                enabled = sanitized != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
            )
        }
    }

    val editTarget = editingFolder
    if (editTarget != null) {
        val cleanEdit = TranscriptionRepository.sanitizeFolderName(editNameDraft)
        AlertDialog(
            onDismissRequest = { editingFolder = null },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Editar pasta",
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Medium,
                    color = colors.foreground,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FolderNameInputField(
                        value = editNameDraft,
                        onValueChange = { editNameDraft = it.take(TranscriptionRepository.MAX_FOLDER_NAME_LENGTH) },
                        placeholder = "Nome da pasta",
                    )
                    FolderColorSwatchRow(
                        selected = editColorDraft,
                        onSelect = { editColorDraft = it },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = cleanEdit != null,
                    onClick = {
                        if (cleanEdit != null) {
                            onUpdateFolder(editTarget.id, cleanEdit, editColorDraft)
                        }
                        editingFolder = null
                    },
                ) {
                    Text(
                        text = "Salvar",
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = if (cleanEdit != null) colors.accentPassiveInk else colors.mutedForeground,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { editingFolder = null }) {
                    Text(
                        text = "Cancelar",
                        fontFamily = UrbanistFamily,
                        color = colors.mutedForeground,
                    )
                }
            },
        )
    }

    val deleteTarget = deleteConfirmFolder
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteConfirmFolder = null },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Excluir pasta \"${deleteTarget.name}\"?",
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Medium,
                    color = colors.foreground,
                )
            },
            text = {
                Text(
                    text = "As gravações dentro desta pasta não serão apagadas — elas voltam automaticamente para Sem pasta.",
                    fontFamily = UrbanistFamily,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = colors.mutedForeground,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.confirm()
                        onDeleteFolder(deleteTarget.id)
                        deleteConfirmFolder = null
                    },
                ) {
                    Text(
                        text = "Excluir pasta",
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.destructive,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmFolder = null }) {
                    Text(
                        text = "Cancelar",
                        fontFamily = UrbanistFamily,
                        color = colors.mutedForeground,
                    )
                }
            },
        )
    }
}

@Composable
private fun FolderSheetRow(
    title: String,
    count: Int,
    dotColor: Color?,
    isSelected: Boolean,
    mutedTitle: Boolean = false,
    onClick: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val colors = OpenstyleTheme.colors
    val rowBg = if (isSelected) colors.accentPassiveBg else Color.Transparent
    val rowBorder = if (isSelected) colors.accentPassiveBorder else Color.Transparent
    val countLabel = if (count == 1) "1 item" else "$count itens"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .border(BorderStroke(1.dp, rowBorder), RoundedCornerShape(10.dp))
            .semantics {
                role = Role.Button
                selected = isSelected
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = if (trailingAction != null) 2.dp else 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = if (isSelected) colors.accentPassiveInk else colors.mutedForeground,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = title,
                fontFamily = UrbanistFamily,
                fontWeight = if (isSelected || !mutedTitle) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 14.5.sp,
                lineHeight = 20.sp,
                color = when {
                    isSelected -> colors.accentPassiveInk
                    mutedTitle -> colors.mutedForeground
                    else -> colors.foreground
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = countLabel,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = if (isSelected) colors.accentPassiveInk else colors.mutedForeground,
            )
            if (isSelected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Selecionada",
                    tint = colors.accentPassiveInk,
                    modifier = Modifier.size(16.dp),
                )
            }
            if (trailingAction != null) {
                trailingAction()
            }
        }
    }
}

@Composable
private fun FolderNameInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
) {
    val colors = OpenstyleTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.background)
            .border(BorderStroke(1.dp, colors.border), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                fontFamily = UrbanistFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.mutedForeground,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(colors.ring),
            textStyle = TextStyle(
                color = colors.foreground,
                fontFamily = UrbanistFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = placeholder
                },
        )
    }
}

@Composable
private fun FolderColorSwatchRow(
    selected: FolderColorKey,
    onSelect: (FolderColorKey) -> Unit,
) {
    val colors = OpenstyleTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FolderColorKey.entries.forEach { key ->
            val isPicked = key == selected
            val fill = folderColorForKey(key, colors)
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .border(
                        width = if (isPicked) 2.dp else 0.dp,
                        color = if (isPicked) colors.ring else Color.Transparent,
                        shape = CircleShape,
                    )
                    .semantics {
                        role = Role.RadioButton
                        this.selected = isPicked
                        contentDescription = "Cor da pasta ${key.labelPtBr}"
                    }
                    .clickable(role = Role.RadioButton) { onSelect(key) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(fill),
                )
            }
        }
    }
}
