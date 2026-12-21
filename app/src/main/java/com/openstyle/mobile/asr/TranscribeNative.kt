package com.openstyle.mobile.asr

data class NativeWord(
    val t0Ms: Long,
    val t1Ms: Long,
    val text: String,
)

data class SpeakerTurn(
    val startMs: Long,
    val endMs: Long,
    val speakerId: Int,
)

data class NativeTranscribeResult(
    val status: Int,
    val statusName: String,
    val text: String,
    val detectedLanguage: String,
    val truncated: Boolean,
    val returnedTimestampKind: Int,
    val loadMs: Float,
    val melMs: Float,
    val encodeMs: Float,
    val decodeMs: Float,
    val words: Array<NativeWord>,
)

data class NativeModelInfo(
    val arch: String,
    val variant: String,
    val backend: String,
    val maxTimestampKind: Int,
    val supportsTranscriptStyle: Boolean,
    val supportsLanguageDetect: Boolean,
    val maxAudioMs: Long,
    val loadMs: Float,
)

internal object TranscribeNative {
    init {
        System.loadLibrary("openstyle_asr")
    }

    external fun nativeLibraryVersion(): String

    external fun nativeLoadAsr(modelPath: String, nThreads: Int): Long

    external fun nativeGetModelInfo(handle: Long): Array<String>

    external fun nativeTranscribePcm(
        handle: Long,
        pcm: FloatArray,
        language: String?,
        cleanStyle: Boolean,
        wordTimestamps: Boolean,
    ): NativeTranscribeResult

    external fun nativeFreeAsr(handle: Long)

    external fun nativeLoadVad(modelPath: String, nThreads: Int): Long

    external fun nativeRunVad(
        handle: Long,
        pcm: FloatArray,
        threshold: Double,
        minSpeechMs: Int,
        minSilenceMs: Int,
        speechPadMs: Int,
    ): LongArray

    external fun nativeFreeVad(handle: Long)

    external fun nativeLoadDiarizer(modelPath: String, nThreads: Int): Long

    external fun nativeRunDiarizer(
        handle: Long,
        pcm: FloatArray,
    ): LongArray

    external fun nativeFreeDiarizer(handle: Long)

    fun parseModelInfo(fields: Array<String>): NativeModelInfo = NativeModelInfo(
        arch = fields.getOrElse(0) { "" },
        variant = fields.getOrElse(1) { "" },
        backend = fields.getOrElse(2) { "" },
        maxTimestampKind = fields.getOrNull(3)?.toIntOrNull() ?: 0,
        supportsTranscriptStyle = fields.getOrNull(4) == "1",
        supportsLanguageDetect = fields.getOrNull(5) == "1",
        maxAudioMs = fields.getOrNull(6)?.toLongOrNull() ?: 0L,
        loadMs = fields.getOrNull(7)?.toFloatOrNull() ?: 0f,
    )
}
