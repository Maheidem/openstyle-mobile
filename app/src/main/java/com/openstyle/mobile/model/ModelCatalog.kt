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
) {
    val shortLabel: String
        get() = when (id) {
            ModelCatalog.ID_COHERE_Q8_0 -> "COHERE 2.0 Q8_0"
            ModelCatalog.ID_COHERE_Q4_K_M -> "COHERE 2.0 Q4_K_M"
            ModelCatalog.ID_COHERE_NANO_Q8_0 -> "COHERE NANO Q8_0"
            ModelCatalog.ID_COHERE_Q5_K_M -> "COHERE 2.0 Q5_K_M"
            ModelCatalog.ID_SILERO_VAD -> "SILERO VAD v6.2"
            else -> title.uppercase(Locale.US)
        }
}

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

    val sileroVad = ModelSpec(
        id = ID_SILERO_VAD,
        title = "Silero VAD v6.2",
        subtitle = "F32 · Detector de voz pré-ASR",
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
    )

    val asrModels: List<ModelSpec> = listOf(
        ModelSpec(
            id = ID_COHERE_Q8_0,
            title = "Cohere Transcribe 2.0",
            subtitle = "Full 2.1B · Q8_0 INT8",
            badge = "QUALIDADE MÁXIMA",
            description = "Máxima fidelidade em PT-BR e inglês com kernels ARM dotprod e timestamps nativos de 10 ms.",
            fileName = "cohere-transcribe-2.0-Q8_0.gguf",
            downloadUrl = "https://huggingface.co/handy-computer/cohere-transcribe-2.0-gguf/resolve/main/cohere-transcribe-2.0-Q8_0.gguf",
            expectedSizeBytes = 2_352_361_856L,
            sha256 = "5541edf296d1c2eac72aa299d653ad750dc1161c8986e1a3df560c3f1507d9ca",
            minRamGb = 10,
            recommendedMinRamGb = 12,
            qualityDots = 5,
            speedDots = 4,
        ),
        ModelSpec(
            id = ID_COHERE_Q4_K_M,
            title = "Cohere Transcribe 2.0",
            subtitle = "Full 2.1B · Q4_K_M",
            badge = "EQUILIBRADO 8–12 GB",
            description = "Mesmo modelo completo de 2.1B parâmetros com menor uso de armazenamento e RAM.",
            fileName = "cohere-transcribe-2.0-Q4_K_M.gguf",
            downloadUrl = "https://huggingface.co/handy-computer/cohere-transcribe-2.0-gguf/resolve/main/cohere-transcribe-2.0-Q4_K_M.gguf",
            expectedSizeBytes = 1_404_711_296L,
            sha256 = "27ce7f9d9a69bf00353e8d69a17a4a79f070fad993a3e836ab76514589da8890",
            minRamGb = 8,
            recommendedMinRamGb = 8,
            qualityDots = 5,
            speedDots = 3,
        ),
        ModelSpec(
            id = ID_COHERE_NANO_Q8_0,
            title = "Cohere Transcribe 2.0 Nano",
            subtitle = "456M · Q8_0 INT8",
            badge = "LEVE & RÁPIDO",
            description = "Variante compacta e veloz para aparelhos de 8 GB ou transcrições rápidas no dia a dia.",
            fileName = "cohere-transcribe-2.0-nano-Q8_0.gguf",
            downloadUrl = "https://huggingface.co/handy-computer/cohere-transcribe-2.0-nano-gguf/resolve/main/cohere-transcribe-2.0-nano-Q8_0.gguf",
            expectedSizeBytes = 527_797_280L,
            sha256 = "2afb16bce03e75f2c25aefc3dbc0eaba8734a98a6ddb3bba50147d6b6fcbcd89",
            minRamGb = 6,
            recommendedMinRamGb = 8,
            qualityDots = 4,
            speedDots = 5,
        ),
        ModelSpec(
            id = ID_COHERE_Q5_K_M,
            title = "Cohere Transcribe 2.0",
            subtitle = "Full 2.1B · Q5_K_M",
            badge = "INSTALADO (FASE 0)",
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
        ),
    )

    val allModels: List<ModelSpec> = asrModels + sileroVad

    fun findById(id: String): ModelSpec? = allModels.firstOrNull { it.id == id }

    fun findByFileName(fileName: String): ModelSpec? = allModels.firstOrNull { it.fileName == fileName }

    fun recommendedDefaultModelId(totalRamBytes: Long): String {
        return if (totalRamBytes >= 9_500_000_000L) ID_COHERE_Q8_0 else ID_COHERE_Q4_K_M
    }

    fun visibleAsrModels(states: Map<String, ModelInstallState>): List<ModelSpec> {
        return asrModels.filter { spec ->
            !spec.showOnlyIfInstalled || states[spec.id] is ModelInstallState.Installed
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
