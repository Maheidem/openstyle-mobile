package com.openstyle.mobile.asr

data class WordTimestamp(
    val t0Ms: Long,
    val t1Ms: Long,
    val text: String,
)

data class SpeechSpan(
    val startMs: Long,
    val endMs: Long,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

data class AudioSegment(
    val startMs: Long,
    val endMs: Long,
    val voicedMs: Long? = null,
    val speechSpans: List<SpeechSpan>? = null,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

enum class ChunkStatus {
    OK,
    EMPTY,
    FAILED,
}

data class ChunkTranscript(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val status: ChunkStatus,
    val text: String,
    val words: List<WordTimestamp>,
    val melMs: Float = 0f,
    val encodeMs: Float = 0f,
    val decodeMs: Float = 0f,
    val wallMs: Long = 0L,
    val truncated: Boolean = false,
    val skippedReason: String? = null,
)

data class TranscriptionSummary(
    val modelFileName: String,
    val modelInfo: NativeModelInfo,
    val audioFileName: String,
    val audioDurationMs: Long,
    val language: String,
    val cleanStyle: Boolean,
    val wordTimestampsEnabled: Boolean,
    val vadGateEnabled: Boolean,
    val threads: Int,
    val modelLoadWallMs: Long,
    val segmentationWallMs: Long,
    val transcriptionWallMs: Long,
    val totalWallMs: Long,
    val rtf: Double,
    val totalSegments: Int,
    val transcribedSegments: Int,
    val vadSkippedSegments: Int,
    val silenceSkippedSegments: Int,
    val emptyOutputSegments: Int,
    val chunks: List<ChunkTranscript>,
    val fullText: String,
    val words: List<WordTimestamp>,
)
