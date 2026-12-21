package com.openstyle.mobile.model

import java.util.Locale

data class ModelSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val description: String,
    val fileName: String,
    val downloadUrl: String,
    val expectedSizeBytes: Long,
    val sha256: String,
    val minRamGb: Int,
    val recommendedMinRamGb: Int,
    val qualityDots: Int,
    val speedDots: Int,
    val isHelper: Boolean = false,
    val showOnlyIfInstalled: Boolean = false,
    val familyId: String = id,
    val quantizationCode: String = "Q8_0",
    val isDefaultVariant: Boolean = true,
    val variantTitle: String = "Padrão · Q8_0",
    val variantDescription: String = "",
) {
    /**
     * User-friendly badge label without quantization jargon for default Q8_0 variants.
     * Non-default quantizations (Q4_K_M / Q5_K_M) show a subtle suffix only when explicitly chosen.
     */
    val shortLabel: String
        get() = when (id) {
            ModelCatalog.ID_COHERE_Q8_0 -> "COHERE 2.0"
            ModelCatalog.ID_COHERE_NANO_Q8_0 -> "COHERE 2.0 NANO"
            ModelCatalog.ID_COHERE_Q4_K_M -> "COHERE 2.0 · Q4"
            ModelCatalog.ID_COHERE_Q5_K_M -> "COHERE 2.0 · Q5"
            ModelCatalog.ID_SILERO_VAD -> "SILERO VAD v6.2"
            ModelCatalog.ID_NEMOTRON_DIARIZER -> "NEMOTRON DIARIZER"
            else -> title.uppercase(Locale.US)
        }

    /** Technical label used strictly inside the collapsible Advanced / Diagnostics drawer. */
    val technicalLabel: String
        get() = when (id) {
            ModelCatalog.ID_COHERE_Q8_0 -> "COHERE 2.0 (Q8_0)"
            ModelCatalog.ID_COHERE_NANO_Q8_0 -> "COHERE 2.0 NANO (Q8_0)"
            ModelCatalog.ID_COHERE_Q4_K_M -> "COHERE 2.0 (Q4_K_M)"
            ModelCatalog.ID_COHERE_Q5_K_M -> "COHERE 2.0 (Q5_K_M)"
            ModelCatalog.ID_SILERO_VAD -> "SILERO VAD v6.2"
            ModelCatalog.ID_NEMOTRON_DIARIZER -> "NEMOTRON-3 DIARIZATION (Q8_0)"
            else -> "$title ($quantizationCode)"
        }
}

/**
 * User-facing model family grouping quantization variants under one clean product card.
 */
data class ModelFamily(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val description: String,
    val defaultSpecId: String,
    val variantIds: List<String>,
)

data class LanguageOption(
    val code: String,
    val label: String,
    val shortCode: String,
)

object ModelCatalog {
    const val ID_COHERE_Q8_0 = "cohere-2.0-q8_0"
    const val ID_COHERE_Q4_K_M = "cohere-2.0-q4_k_m"
    const val ID_COHERE_NANO_Q8_0 = "cohere-2.0-nano-q8_0"
    const val ID_COHERE_Q5_K_M = "cohere-2.0-q5_k_m"
    const val ID_SILERO_VAD = "silero-vad-v6.2"
    const val ID_NEMOTRON_DIARIZER = "nemotron-3-diarization-q8_0"

    const val FAMILY_ID_COHERE_2 = "family-cohere-2.0"
    const val FAMILY_ID_COHERE_NANO = "family-cohere-2.0-nano"

    val sileroVad = ModelSpec(
        id = ID_SILERO_VAD,
        title = "Silero VAD v6.2",
        subtitle = "Detector de voz pré-ASR",
        badge = "AUXILIAR AUTOMÁTICO",
        description = "Filtra silêncio e ruído de fundo antes da inferência pesada.",
        fileName = "silero-vad-v6.2-F32.gguf",
        downloadUrl = "https://huggingface.co/handy-computer/silero-vad-v6.2-gguf/resolve/main/silero-vad-v6.2-F32.gguf",
        expectedSizeBytes = 1_241_056L,
        sha256 = "0d871a800c420fdd5d1b17a3aea4296d1c39608f0ff4a9295eb76457eb1c88e6",
        minRamGb = 4,
        recommendedMinRamGb = 4,
        qualityDots = 5,
        speedDots = 5,
        isHelper = true,
        quantizationCode = "F32",
        variantTitle = "F32",
    )

    val nemotronDiarizer = ModelSpec(
        id = ID_NEMOTRON_DIARIZER,
        title = "Nemotron-3 Diarization",
        subtitle = "Identificador de falantes · Até 8 vozes",
        badge = "DIARIZAÇÃO OPCIONAL",
        description = "Separa quem falou o quê sob demanda usando os timestamps de 10 ms. Baixado apenas quando você quiser identificar falantes.",
        fileName = "Nemotron-3-Diarization-Q8_0.gguf",
        downloadUrl = "https://huggingface.co/handy-computer/Nemotron-3-Diarization-gguf/resolve/main/Nemotron-3-Diarization-Q8_0.gguf",
        expectedSizeBytes = 108_664_384L,
        sha256 = "8bb6dbb3de10c94f2b413e83e0219f6a7c4a86e3a9be3074e2b46e17b9770028",
        minRamGb = 6,
        recommendedMinRamGb = 8,
        qualityDots = 5,
        speedDots = 5,
        isHelper = true,
        quantizationCode = "Q8_0",
        variantTitle = "Padrão · Q8_0",
    )

    val asrModels: List<ModelSpec> = listOf(
        ModelSpec(
            id = ID_COHERE_Q8_0,
            title = "Cohere Transcribe 2.0",
            subtitle = "Modelo completo · Máxima fidelidade",
            badge = "QUALIDADE MÁXIMA",
            description = "Máxima fidelidade em português e inglês com pontuação natural e sincronia palavra a palavra de 10 ms.",
            fileName = "cohere-transcribe-2.0-Q8_0.gguf",
            downloadUrl = "https://huggingface.co/handy-computer/cohere-transcribe-2.0-gguf/resolve/main/cohere-transcribe-2.0-Q8_0.gguf",
            expectedSizeBytes = 2_352_361_856L,
            sha256 = "5541edf296d1c2eac72aa299d653ad750dc1161c8986e1a3df560c3f1507d9ca",
            minRamGb = 10,
            recommendedMinRamGb = 12,
            qualityDots = 5,
            speedDots = 4,
            familyId = FAMILY_ID_COHERE_2,
            quantizationCode = "Q8_0",
            isDefaultVariant = true,
            variantTitle = "Padrão · Q8_0",
            variantDescription = "Recomendada: fidelidade máxima e ~3× mais rápida em ARM dotprod.",
        ),
        ModelSpec(
            id = ID_COHERE_Q4_K_M,
            title = "Cohere Transcribe 2.0",
            subtitle = "Modelo completo · Versão compacta",
            badge = "COMPACTO",
            description = "Mesmo modelo completo de 2.1B parâmetros com menor uso de armazenamento e RAM.",
            fileName = "cohere-transcribe-2.0-Q4_K_M.gguf",
            downloadUrl = "https://huggingface.co/handy-computer/cohere-transcribe-2.0-gguf/resolve/main/cohere-transcribe-2.0-Q4_K_M.gguf",
            expectedSizeBytes = 1_404_711_296L,
            sha256 = "27ce7f9d9a69bf00353e8d69a17a4a79f070fad993a3e836ab76514589da8890",
            minRamGb = 8,
            recommendedMinRamGb = 8,
            qualityDots = 5,
            speedDots = 3,
            familyId = FAMILY_ID_COHERE_2,
            quantizationCode = "Q4_K_M",
            isDefaultVariant = false,
            variantTitle = "Compacta · Q4_K_M",
            variantDescription = "Economiza ~900 MB em disco e RAM, porém mais lenta na CPU.",
        ),
        ModelSpec(
            id = ID_COHERE_NANO_Q8_0,
            title = "Cohere Transcribe 2.0 Nano",
            subtitle = "Compacto & veloz",
            badge = "LEVE & RÁPIDO",
            description = "Variante leve para notas rápidas do dia a dia ou aparelhos com menor memória livre.",
            fileName = "cohere-transcribe-2.0-nano-Q8_0.gguf",
            downloadUrl = "https://huggingface.co/handy-computer/cohere-transcribe-2.0-nano-gguf/resolve/main/cohere-transcribe-2.0-nano-Q8_0.gguf",
            expectedSizeBytes = 527_797_280L,
            sha256 = "2afb16bce03e75f2c25aefc3dbc0eaba8734a98a6ddb3bba50147d6b6fcbcd89",
            minRamGb = 6,
            recommendedMinRamGb = 8,
            qualityDots = 4,
            speedDots = 5,
            familyId = FAMILY_ID_COHERE_NANO,
            quantizationCode = "Q8_0",
            isDefaultVariant = true,
            variantTitle = "Padrão · Q8_0",
            variantDescription = "Leve, ágil e com timestamps nativos de 10 ms.",
        ),
        ModelSpec(
            id = ID_COHERE_Q5_K_M,
            title = "Cohere Transcribe 2.0",
            subtitle = "Modelo completo · Q5_K_M",
            badge = "INSTALADO",
            description = "Quantização 5-bit preservada no aparelho para comparação e retranscrição.",
            fileName = "cohere-transcribe-2.0-Q5_K_M.gguf",
            downloadUrl = "https://huggingface.co/handy-computer/cohere-transcribe-2.0-gguf/resolve/main/cohere-transcribe-2.0-Q5_K_M.gguf",
            expectedSizeBytes = 1_660_023_168L,
            sha256 = "dc4636fdfaee6f073eedc9f596277571b0d8ae978d5cb350aea1b68f9b1d6c72",
            minRamGb = 8,
            recommendedMinRamGb = 12,
            qualityDots = 5,
            speedDots = 2,
            showOnlyIfInstalled = true,
            familyId = FAMILY_ID_COHERE_2,
            quantizationCode = "Q5_K_M",
            isDefaultVariant = false,
            variantTitle = "Intermediária · Q5_K_M",
            variantDescription = "Preservada no aparelho (pode ser removida para liberar espaço).",
        ),
    )

    val families: List<ModelFamily> = listOf(
        ModelFamily(
            id = FAMILY_ID_COHERE_2,
            title = "Cohere Transcribe 2.0",
            subtitle = "Modelo completo · Máxima fidelidade",
            badge = "QUALIDADE MÁXIMA",
            description = "Máxima fidelidade em português e inglês com pontuação natural e sincronia palavra a palavra de 10 ms.",
            defaultSpecId = ID_COHERE_Q8_0,
            variantIds = listOf(ID_COHERE_Q8_0, ID_COHERE_Q4_K_M, ID_COHERE_Q5_K_M),
        ),
        ModelFamily(
            id = FAMILY_ID_COHERE_NANO,
            title = "Cohere Transcribe 2.0 Nano",
            subtitle = "Compacto & veloz",
            badge = "LEVE & RÁPIDO",
            description = "Variante leve para notas rápidas do dia a dia ou aparelhos com menor memória livre.",
            defaultSpecId = ID_COHERE_NANO_Q8_0,
            variantIds = listOf(ID_COHERE_NANO_Q8_0),
        ),
    )

    val allModels: List<ModelSpec> = asrModels + sileroVad + nemotronDiarizer

    fun findById(id: String): ModelSpec? = allModels.firstOrNull { it.id == id }

    fun findByFileName(fileName: String): ModelSpec? = allModels.firstOrNull { it.fileName == fileName }

    fun familyForSpecId(specId: String): ModelFamily? =
        families.firstOrNull { specId in it.variantIds }

    /**
     * Always defaults to a Q8_0 model across all RAM tiers (Q8_0 full 2.1B on >= 9.5 GB RAM,
     * Q8_0 Nano on < 9.5 GB RAM). Q4_K_M lives exclusively behind the per-model Advanced menu.
     */
    fun recommendedDefaultModelId(totalRamBytes: Long): String {
        return if (totalRamBytes >= 9_500_000_000L) ID_COHERE_Q8_0 else ID_COHERE_NANO_Q8_0
    }

    fun recommendedFamily(totalRamBytes: Long): ModelFamily {
        val defaultId = recommendedDefaultModelId(totalRamBytes)
        return familyForSpecId(defaultId) ?: families.first()
    }

    fun visibleAsrModels(states: Map<String, ModelInstallState>): List<ModelSpec> {
        return asrModels.filter { spec ->
            !spec.showOnlyIfInstalled || states[spec.id] is ModelInstallState.Installed
        }
    }

    fun visibleVariantsForFamily(
        family: ModelFamily,
        states: Map<String, ModelInstallState>,
    ): List<ModelSpec> {
        return family.variantIds
            .mapNotNull(::findById)
            .filter { spec -> !spec.showOnlyIfInstalled || states[spec.id] is ModelInstallState.Installed }
    }

    fun effectiveSpecForFamily(
        family: ModelFamily,
        activeModelId: String,
        states: Map<String, ModelInstallState>,
    ): ModelSpec {
        if (activeModelId in family.variantIds) {
            findById(activeModelId)?.let { return it }
        }
        val defaultSpec = findById(family.defaultSpecId)!!
        val defaultState = states[defaultSpec.id]
        if (defaultState is ModelInstallState.Installed ||
            defaultState is ModelInstallState.Downloading ||
            defaultState is ModelInstallState.Verifying
        ) {
            return defaultSpec
        }
        val anyInstalled = family.variantIds
            .mapNotNull(::findById)
            .firstOrNull { states[it.id] is ModelInstallState.Installed }
        return anyInstalled ?: defaultSpec
    }

    /**
     * Normalizes both fresh and legacy DB `modelLabel` strings so default Q8_0 models
     * never show quantization jargon in badges or card footers.
     */
    fun friendlyDisplayLabel(rawLabel: String): String {
        val trimmed = rawLabel.trim()
        if (trimmed.isEmpty()) return ""
        return when (trimmed.uppercase(Locale.US)) {
            "COHERE 2.0 Q8_0", "COHERE 2.0 (Q8_0)" -> "COHERE 2.0"
            "COHERE NANO Q8_0", "COHERE 2.0 NANO Q8_0", "COHERE 2.0 NANO (Q8_0)" -> "COHERE 2.0 NANO"
            "COHERE 2.0 Q4_K_M", "COHERE 2.0 (Q4_K_M)" -> "COHERE 2.0 · Q4"
            "COHERE 2.0 Q5_K_M", "COHERE 2.0 (Q5_K_M)" -> "COHERE 2.0 · Q5"
            else -> trimmed
        }
    }

    val supportedLanguages: List<LanguageOption> = listOf(
        LanguageOption("auto", "Detectar (Auto)", "AUTO"),
        LanguageOption("pt", "Português", "PT"),
        LanguageOption("en", "Inglês", "EN"),
        LanguageOption("es", "Espanhol", "ES"),
        LanguageOption("fr", "Francês", "FR"),
        LanguageOption("de", "Alemão", "DE"),
        LanguageOption("it", "Italiano", "IT"),
        LanguageOption("nl", "Holandês", "NL"),
        LanguageOption("pl", "Polonês", "PL"),
        LanguageOption("el", "Grego", "EL"),
        LanguageOption("ar", "Árabe", "AR"),
        LanguageOption("zh", "Chinês", "ZH"),
        LanguageOption("ja", "Japonês", "JA"),
        LanguageOption("ko", "Coreano", "KO"),
        LanguageOption("vi", "Vietnamita", "VI"),
    )

    fun defaultLanguageForLocale(locale: Locale = Locale.getDefault()): String {
        val lang = locale.language.lowercase(Locale.US)
        return if (supportedLanguages.any { it.code == lang && it.code != "auto" }) lang else "auto"
    }

    fun languageLabel(code: String): String =
        supportedLanguages.firstOrNull { it.code == code }?.label ?: code.uppercase(Locale.US)

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        if (gb >= 1.0) return String.format(Locale.US, "%.2f GB", gb)
        val mb = bytes / (1024.0 * 1024.0)
        if (mb >= 1.0) return String.format(Locale.US, "%.1f MB", mb)
        val kb = bytes / 1024.0
        return String.format(Locale.US, "%.0f KB", kb)
    }
}
