package com.openstyle.mobile.ui.accessibility

/**
 * Pure PT-BR TalkBack label formatters for Openstyle Mobile screens.
 */
object AccessibilityLabels {

    fun libraryCardDescription(
        title: String,
        durationLabel: String?,
        isStarred: Boolean,
        tags: List<String>,
        inSelectionMode: Boolean,
        isSelected: Boolean,
        folderName: String? = null,
    ): String {
        val parts = mutableListOf<String>()
        parts += title.trim().ifBlank { "Gravação sem título" }
        val cleanDuration = durationLabel?.trim().orEmpty()
        if (cleanDuration.isNotEmpty()) {
            parts += cleanDuration
        }
        val cleanFolder = folderName?.trim().orEmpty()
        if (cleanFolder.isNotEmpty()) {
            parts += "pasta $cleanFolder"
        }
        if (isStarred) {
            parts += "favorita"
        }
        val cleanTags = tags.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanTags.isNotEmpty()) {
            parts += "tags ${cleanTags.joinToString(", ")}"
        }
        if (inSelectionMode) {
            parts += if (isSelected) "selecionada" else "não selecionada"
        }
        return parts.joinToString(", ")
    }

    fun selectionToolbarCountDescription(count: Int): String = when (count) {
        0 -> "Nenhuma gravação selecionada"
        1 -> "1 gravação selecionada"
        else -> "$count gravações selecionadas"
    }

    fun selectionToggleAllDescription(allSelected: Boolean): String =
        if (allSelected) "Desmarcar todos" else "Selecionar todos"

    fun selectionDeleteActionDescription(count: Int): String = when (count) {
        0 -> "Excluir selecionados"
        1 -> "Excluir 1 gravação selecionada"
        else -> "Excluir $count gravações selecionadas"
    }

    fun selectionShareActionDescription(count: Int): String = when (count) {
        0 -> "Compartilhar selecionados"
        1 -> "Compartilhar 1 gravação selecionada"
        else -> "Compartilhar $count gravações selecionadas"
    }

    fun selectionMoveActionDescription(count: Int): String = when (count) {
        0 -> "Mover selecionados para pasta"
        1 -> "Mover 1 gravação selecionada para pasta"
        else -> "Mover $count gravações selecionadas para pasta"
    }

    fun trashChipDescription(count: Int): String = when (count) {
        0 -> "Lixeira, vazia"
        1 -> "Lixeira, 1 item"
        else -> "Lixeira, $count itens"
    }

    fun restoreTrashItemDescription(title: String): String =
        "Restaurar ${title.trim().ifBlank { "gravação" }}"

    fun permanentlyDeleteTrashItemDescription(title: String): String =
        "Excluir permanentemente ${title.trim().ifBlank { "gravação" }}"

    fun emptyTrashDescription(count: Int): String = when (count) {
        0 -> "Esvaziar lixeira"
        1 -> "Esvaziar lixeira, 1 item"
        else -> "Esvaziar lixeira, $count itens"
    }

    fun modelsButtonDescription(activeModelLabel: String?, hasInstalledModel: Boolean): String =
        if (hasInstalledModel && !activeModelLabel.isNullOrBlank()) {
            "Modelos e Ajustes, modelo ativo $activeModelLabel"
        } else {
            "Modelos e Ajustes, instalar modelo"
        }

    fun filterChipDescription(label: String, count: Int): String =
        "$label, $count ${if (count == 1) "item" else "itens"}"

    fun tagFilterDescription(tag: String): String = "Filtrar pela tag $tag"

    fun removeTagDescription(tag: String): String = "Remover tag $tag"
}
