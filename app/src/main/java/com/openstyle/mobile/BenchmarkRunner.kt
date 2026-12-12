package com.openstyle.mobile

import android.content.Context
import android.os.Debug
import android.os.PowerManager
import android.util.Log
import com.openstyle.mobile.asr.ChunkedTranscriber
import com.openstyle.mobile.asr.TranscribeEngine
import com.openstyle.mobile.asr.TranscriptionSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class MemorySnapshot(
    val totalPssKb: Int,
    val nativePssKb: Int,
    val dalvikPssKb: Int,
    val otherPssKb: Int,
    val nativeHeapAllocatedKb: Long,
    val vmRssKb: Long,
    val vmHwmKb: Long,
)

data class BenchmarkRunResult(
    val summary: TranscriptionSummary,
    val memory: MemorySnapshot,
    val jsonReportFile: File,
)

data class DiscoveredAssets(
    val modelsDir: File,
    val audioDir: File,
    val resultsDir: File,
    val asrModels: List<File>,
    val vadModel: File?,
    val audioFiles: List<File>,
)

object BenchmarkRunner {
    private const val TAG = "OpenstyleBench"

    fun discoverAssets(context: Context): DiscoveredAssets {
        val modelsDir = context.getExternalFilesDir("models")
            ?: File(context.filesDir, "models")
        val audioDir = context.getExternalFilesDir("bench_audio")
            ?: File(context.filesDir, "bench_audio")
        val resultsDir = context.getExternalFilesDir("bench_results")
            ?: File(context.filesDir, "bench_results")

        modelsDir.mkdirs()
        audioDir.mkdirs()
        resultsDir.mkdirs()

        val allModels = modelsDir.listFiles().orEmpty()
            .filter { it.isFile && (it.name.endsWith(".gguf", ignoreCase = true) || it.name.endsWith(".bin", ignoreCase = true)) }
            .sortedBy { it.name }

        val vadModel = allModels.firstOrNull {
            it.name.contains("silero", ignoreCase = true) || it.name.contains("vad", ignoreCase = true)
        }
        val asrModels = allModels.filter {
            it.name.endsWith(".gguf", ignoreCase = true) && it != vadModel
        }
        val audioFiles = audioDir.listFiles().orEmpty()
            .filter { it.isFile && it.name.endsWith(".wav", ignoreCase = true) }
            .sortedBy { it.name }

        return DiscoveredAssets(
            modelsDir = modelsDir,
            audioDir = audioDir,
            resultsDir = resultsDir,
            asrModels = asrModels,
            vadModel = vadModel,
            audioFiles = audioFiles,
        )
    }

    fun captureMemorySnapshot(): MemorySnapshot {
        val info = Debug.MemoryInfo()
        Debug.getMemoryInfo(info)
        val (vmRssKb, vmHwmKb) = readProcStatusRss()
        return MemorySnapshot(
            totalPssKb = info.totalPss,
            nativePssKb = info.nativePss,
            dalvikPssKb = info.dalvikPss,
            otherPssKb = info.otherPss,
            nativeHeapAllocatedKb = Debug.getNativeHeapAllocatedSize() / 1024L,
            vmRssKb = vmRssKb,
            vmHwmKb = vmHwmKb,
        )
    }

    private fun readProcStatusRss(): Pair<Long, Long> {
        return try {
            var rss = 0L
            var hwm = 0L
            File("/proc/self/status").forEachLine { line ->
                when {
                    line.startsWith("VmRSS:") -> {
                        rss = line.substringAfter(":").trim().substringBefore(" ").toLongOrNull() ?: 0L
                    }
                    line.startsWith("VmHWM:") -> {
                        hwm = line.substringAfter(":").trim().substringBefore(" ").toLongOrNull() ?: 0L
                    }
                }
            }
            rss to hwm
        } catch (_: Throwable) {
            0L to 0L
        }
    }

    suspend fun runBenchmark(
        context: Context,
        engine: TranscribeEngine,
        modelFile: File,
        vadFile: File?,
        audioFile: File,
        language: String,
        cleanStyle: Boolean,
        wordTimestamps: Boolean,
        vadGateEnabled: Boolean,
        threads: Int,
        outFileName: String? = null,
        onProgress: ((String) -> Unit)? = null,
    ): BenchmarkRunResult = withContext(Dispatchers.Default) {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "OpenstyleMobile::Phase0Benchmark",
        )
        wakeLock.acquire(30 * 60 * 1000L)
        try {
            val summary = ChunkedTranscriber.transcribeWav(
                engine = engine,
                modelFile = modelFile,
                vadFile = vadFile,
                audioFile = audioFile,
                language = language,
                cleanStyle = cleanStyle,
                wordTimestamps = wordTimestamps,
                vadGateEnabled = vadGateEnabled,
                threads = threads,
                onProgress = { msg ->
                    Log.i(TAG, "PROGRESS: $msg")
                    onProgress?.invoke(msg)
                },
            )

            val mem = captureMemorySnapshot()
            val resultsDir = context.getExternalFilesDir("bench_results")
                ?: File(context.filesDir, "bench_results")
            resultsDir.mkdirs()

            val safeOutName = (outFileName?.takeIf { it.isNotBlank() }
                ?: "bench_${System.currentTimeMillis()}.json")
                .let { if (it.endsWith(".json")) it else "$it.json" }
            val reportFile = File(resultsDir, safeOutName)
            reportFile.writeText(toJson(summary, mem).toString(2))

            Log.i(
                TAG,
                String.format(
                    Locale.US,
                    "OPENSTYLE_BENCH_DONE out=%s model=%s audio=%s lang=%s style=%s threads=%d " +
                        "loadWallMs=%d audioMs=%d txWallMs=%d rtf=%.3f totalPssKb=%d nativePssKb=%d " +
                        "vmRssKb=%d vmHwmKb=%d chunks=%d/%d words=%d",
                    reportFile.name,
                    summary.modelFileName,
                    summary.audioFileName,
                    summary.language,
                    if (summary.cleanStyle) "clean" else "verbatim",
                    summary.threads,
                    summary.modelLoadWallMs,
                    summary.audioDurationMs,
                    summary.transcriptionWallMs,
                    summary.rtf,
                    mem.totalPssKb,
                    mem.nativePssKb,
                    mem.vmRssKb,
                    mem.vmHwmKb,
                    summary.transcribedSegments,
                    summary.totalSegments,
                    summary.words.size,
                ),
            )

            BenchmarkRunResult(summary = summary, memory = mem, jsonReportFile = reportFile)
        } finally {
            if (wakeLock.isHeld) {
                wakeLock.release()
            }
        }
    }

    private fun toJson(summary: TranscriptionSummary, mem: MemorySnapshot): JSONObject {
        val root = JSONObject()
        root.put("modelFile", summary.modelFileName)
        root.put("arch", summary.modelInfo.arch)
        root.put("variant", summary.modelInfo.variant)
        root.put("backend", summary.modelInfo.backend)
        root.put("maxTimestampKind", summary.modelInfo.maxTimestampKind)
        root.put("supportsTranscriptStyle", summary.modelInfo.supportsTranscriptStyle)
        root.put("supportsLanguageDetect", summary.modelInfo.supportsLanguageDetect)
        root.put("maxAudioMs", summary.modelInfo.maxAudioMs)
        root.put("audioFile", summary.audioFileName)
        root.put("audioDurationMs", summary.audioDurationMs)
        root.put("language", summary.language)
        root.put("style", if (summary.cleanStyle) "clean" else "verbatim")
        root.put("wordTimestampsEnabled", summary.wordTimestampsEnabled)
        root.put("vadGateEnabled", summary.vadGateEnabled)
        root.put("threads", summary.threads)
        root.put("modelLoadWallMs", summary.modelLoadWallMs)
        root.put("nativeReportedLoadMs", summary.modelInfo.loadMs.toDouble())
        root.put("segmentationWallMs", summary.segmentationWallMs)
        root.put("transcriptionWallMs", summary.transcriptionWallMs)
        root.put("totalWallMs", summary.totalWallMs)
        root.put("rtf", summary.rtf)
        root.put("totalSegments", summary.totalSegments)
        root.put("transcribedSegments", summary.transcribedSegments)
        root.put("vadSkippedSegments", summary.vadSkippedSegments)
        root.put("silenceSkippedSegments", summary.silenceSkippedSegments)
        root.put("emptyOutputSegments", summary.emptyOutputSegments)
        root.put("totalPssKb", mem.totalPssKb)
        root.put("nativePssKb", mem.nativePssKb)
        root.put("dalvikPssKb", mem.dalvikPssKb)
        root.put("otherPssKb", mem.otherPssKb)
        root.put("nativeHeapAllocatedKb", mem.nativeHeapAllocatedKb)
        root.put("vmRssKb", mem.vmRssKb)
        root.put("vmHwmKb", mem.vmHwmKb)
        root.put("fullText", summary.fullText)
        root.put("wordCount", summary.words.size)

        val chunksArr = JSONArray()
        for (c in summary.chunks) {
            chunksArr.put(
                JSONObject().apply {
                    put("index", c.index)
                    put("startMs", c.startMs)
                    put("endMs", c.endMs)
                    put("status", c.status.name)
                    put("wallMs", c.wallMs)
                    put("melMs", c.melMs.toDouble())
                    put("encodeMs", c.encodeMs.toDouble())
                    put("decodeMs", c.decodeMs.toDouble())
                    put("truncated", c.truncated)
                    put("skippedReason", c.skippedReason)
                    put("wordCount", c.words.size)
                    put("text", c.text)
                },
            )
        }
        root.put("chunks", chunksArr)

        val wordsArr = JSONArray()
        for (w in summary.words) {
            wordsArr.put(
                JSONObject().apply {
                    put("t0Ms", w.t0Ms)
                    put("t1Ms", w.t1Ms)
                    put("text", w.text)
                },
            )
        }
        root.put("words", wordsArr)
        return root
    }
}
