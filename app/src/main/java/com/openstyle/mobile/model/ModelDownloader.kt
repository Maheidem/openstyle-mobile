package com.openstyle.mobile.model

import android.os.StatFs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

sealed interface ModelInstallState {
    data object NotInstalled : ModelInstallState
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val bytesPerSec: Long = 0L,
    ) : ModelInstallState {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
    }

    data object Verifying : ModelInstallState
    data class Installed(val sizeBytes: Long) : ModelInstallState
    data class Failed(val message: String) : ModelInstallState
}

class ModelDownloader(
    private val modelsDir: File,
    private val scope: CoroutineScope,
    private val specs: List<ModelSpec> = ModelCatalog.allModels,
    private val okHttpClient: OkHttpClient = defaultOkHttpClient(),
    private val freeBytesProvider: () -> Long = { defaultAvailableBytes(modelsDir) },
    private val onBeforeDeleteModel: (suspend (File) -> Unit)? = null,
    private val retryBackoffMs: List<Long> = DEFAULT_RETRY_BACKOFF_MS,
) {
    private val _states = MutableStateFlow<Map<String, ModelInstallState>>(emptyMap())
    val states: StateFlow<Map<String, ModelInstallState>> = _states.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()

    init {
        modelsDir.mkdirs()
        refreshInventory()
    }

    fun refreshInventory() {
        modelsDir.mkdirs()
        val updated = LinkedHashMap<String, ModelInstallState>(specs.size)
        for (spec in specs) {
            val active = activeJobs[spec.id]
            val current = _states.value[spec.id]
            if (active != null && active.isActive && current != null) {
                updated[spec.id] = current
                continue
            }
            val file = fileFor(spec)
            if (isInstalledFileValid(file, spec)) {
                updated[spec.id] = ModelInstallState.Installed(file.length())
            } else {
                updated[spec.id] = ModelInstallState.NotInstalled
            }
        }
        _states.value = updated
    }

    fun fileFor(spec: ModelSpec): File = File(modelsDir, spec.fileName)

    internal fun overrideStateForTest(modelId: String, state: ModelInstallState) {
        _states.update { cur -> cur + (modelId to state) }
    }

    fun fileForId(modelId: String): File? = specs.firstOrNull { it.id == modelId }?.let { fileFor(it) }

    fun isInstalled(modelId: String): Boolean {
        val spec = specs.firstOrNull { it.id == modelId } ?: return false
        return isInstalledFileValid(fileFor(spec), spec)
    }

    fun installedAsrModels(): List<ModelSpec> {
        return specs.filter { !it.isHelper && isInstalledFileValid(fileFor(it), it) }
    }

    fun totalInstalledBytes(): Long {
        return specs.sumOf { spec ->
            val f = fileFor(spec)
            if (f.exists()) f.length() else 0L
        }
    }

    fun hasActiveDownloads(): Boolean = activeJobs.values.any { it.isActive }

    fun startDownload(modelId: String): Job? {
        val spec = specs.firstOrNull { it.id == modelId } ?: return null
        val existing = activeJobs[modelId]
        if (existing?.isActive == true) return existing
        val job = scope.launch(Dispatchers.IO) {
            try {
                downloadBlocking(spec)
            } catch (ce: CancellationException) {
                setState(spec.id, ModelInstallState.NotInstalled)
                throw ce
            } catch (t: Throwable) {
                setState(spec.id, ModelInstallState.Failed(t.message ?: "Erro no download"))
            } finally {
                activeJobs.remove(modelId)
            }
        }
        activeJobs[modelId] = job
        return job
    }

    fun cancelDownload(modelId: String) {
        activeJobs.remove(modelId)?.cancel()
        val spec = specs.firstOrNull { it.id == modelId } ?: return
        val file = fileFor(spec)
        if (isInstalledFileValid(file, spec)) {
            setState(modelId, ModelInstallState.Installed(file.length()))
        } else {
            setState(modelId, ModelInstallState.NotInstalled)
        }
    }

    suspend fun deleteModel(modelId: String) = withContext(Dispatchers.IO) {
        activeJobs.remove(modelId)?.cancel()
        val spec = specs.firstOrNull { it.id == modelId } ?: return@withContext
        val file = fileFor(spec)
        val part = partFileFor(spec)
        onBeforeDeleteModel?.invoke(file)
        if (file.exists()) file.delete()
        if (part.exists()) part.delete()
        setState(modelId, ModelInstallState.NotInstalled)
    }

    suspend fun ensureVadInstalled(): File? = withContext(Dispatchers.IO) {
        val vadSpec = specs.firstOrNull { it.id == ModelCatalog.ID_SILERO_VAD } ?: ModelCatalog.sileroVad
        val target = fileFor(vadSpec)
        if (isInstalledFileValid(target, vadSpec)) {
            setState(vadSpec.id, ModelInstallState.Installed(target.length()))
            return@withContext target
        }
        return@withContext try {
            downloadBlocking(vadSpec)
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun downloadBlocking(spec: ModelSpec): File = withContext(Dispatchers.IO) {
        modelsDir.mkdirs()
        val finalFile = fileFor(spec)
        if (isInstalledFileValid(finalFile, spec)) {
            setState(spec.id, ModelInstallState.Installed(finalFile.length()))
            return@withContext finalFile
        }

        val partFile = partFileFor(spec)
        var existingBytes = if (partFile.exists()) partFile.length() else 0L
        if (existingBytes > spec.expectedSizeBytes && spec.expectedSizeBytes > 0L) {
            partFile.delete()
            existingBytes = 0L
        }

        val remainingNeeded = (spec.expectedSizeBytes - existingBytes).coerceAtLeast(0L)
        val freeBytes = freeBytesProvider()
        if (remainingNeeded > 0L && freeBytes < remainingNeeded + SAFETY_MARGIN_BYTES) {
            val msg = "Espaço insuficiente (${ModelCatalog.formatBytes(freeBytes)} livres; necessário ${ModelCatalog.formatBytes(remainingNeeded + SAFETY_MARGIN_BYTES)})"
            setState(spec.id, ModelInstallState.Failed(msg))
            throw NonRetryableDownloadException(msg)
        }

        var attempt = 0
        while (spec.expectedSizeBytes <= 0L || existingBytes < spec.expectedSizeBytes) {
            currentCoroutineContext().ensureActive()
            existingBytes = if (partFile.exists()) partFile.length() else 0L
            if (spec.expectedSizeBytes > 0L && existingBytes >= spec.expectedSizeBytes) {
                break
            }
            if (spec.expectedSizeBytes > 0L && existingBytes > spec.expectedSizeBytes) {
                partFile.delete()
                existingBytes = 0L
            }

            try {
                val transferComplete = executeTransferAttempt(spec, partFile, existingBytes)
                existingBytes = if (partFile.exists()) partFile.length() else 0L
                if (transferComplete && (spec.expectedSizeBytes <= 0L || existingBytes >= spec.expectedSizeBytes)) {
                    break
                }
                // Stream closed cleanly before expectedSizeBytes: treat as transient disconnect and resume
                if (spec.expectedSizeBytes > 0L && existingBytes < spec.expectedSizeBytes) {
                    throw IOException("Transferência incompleta ($existingBytes/${spec.expectedSizeBytes})")
                }
                break
            } catch (ce: CancellationException) {
                throw ce
            } catch (nre: NonRetryableDownloadException) {
                setState(spec.id, ModelInstallState.Failed(nre.message ?: "Erro no download"))
                throw nre
            } catch (io: IOException) {
                existingBytes = if (partFile.exists()) partFile.length() else 0L
                if (attempt >= retryBackoffMs.size) {
                    val friendly = "Conexão interrompida ao baixar ${spec.shortLabel}. Toque para retomar de onde parou."
                    setState(spec.id, ModelInstallState.Failed(friendly))
                    throw IOException(friendly, io)
                }
                setState(
                    spec.id,
                    ModelInstallState.Downloading(
                        downloadedBytes = existingBytes,
                        totalBytes = spec.expectedSizeBytes,
                        bytesPerSec = 0L,
                    ),
                )
                delay(retryBackoffMs[attempt])
                attempt++
            }
        }

        currentCoroutineContext().ensureActive()
        setState(spec.id, ModelInstallState.Verifying)
        if (spec.sha256.isNotBlank()) {
            val actualHash = computeSha256(partFile)
            if (!actualHash.equals(spec.sha256, ignoreCase = true)) {
                partFile.delete()
                val msg = "Falha na verificação SHA-256 de ${spec.fileName}"
                setState(spec.id, ModelInstallState.Failed(msg))
                throw NonRetryableDownloadException(msg)
            }
        }

        if (finalFile.exists()) {
            finalFile.delete()
        }
        if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
        }

        setState(spec.id, ModelInstallState.Installed(finalFile.length()))
        return@withContext finalFile
    }

    private suspend fun executeTransferAttempt(
        spec: ModelSpec,
        partFile: File,
        initialExistingBytes: Long,
    ): Boolean {
        var existingBytes = initialExistingBytes
        val reqBuilder = Request.Builder().url(spec.downloadUrl)
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }
        val call = okHttpClient.newCall(reqBuilder.build())
        setState(
            spec.id,
            ModelInstallState.Downloading(
                downloadedBytes = existingBytes,
                totalBytes = spec.expectedSizeBytes,
                bytesPerSec = 0L,
            ),
        )

        call.execute().use { response ->
            val code = response.code
            val isPartial = code == 206
            val isSatisfied = code == 416 && existingBytes == spec.expectedSizeBytes && spec.expectedSizeBytes > 0L
            if (!response.isSuccessful && !isSatisfied) {
                val msg = "HTTP $code ao baixar ${spec.fileName}"
                if (code in 400..499 && code != 408 && code != 429) {
                    throw NonRetryableDownloadException(msg)
                }
                throw IOException(msg)
            }
            if (isSatisfied) return true

            val body = response.body ?: throw IOException("Corpo vazio para ${spec.fileName}")
            val append = isPartial && existingBytes > 0L
            if (!append) {
                existingBytes = 0L
            }
            val totalBytes = when {
                spec.expectedSizeBytes > 0L -> spec.expectedSizeBytes
                body.contentLength() > 0L -> existingBytes + body.contentLength()
                else -> 0L
            }

            body.byteStream().use { input ->
                FileOutputStream(partFile, append).use { output ->
                    val buf = ByteArray(128 * 1024)
                    var downloaded = existingBytes
                    var lastEmitNs = System.nanoTime()
                    var lastEmitBytes = downloaded
                    try {
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buf)
                            if (read < 0) break
                            output.write(buf, 0, read)
                            downloaded += read

                            val nowNs = System.nanoTime()
                            val deltaNs = nowNs - lastEmitNs
                            if (deltaNs >= PROGRESS_EMIT_INTERVAL_NS) {
                                val bps = ((downloaded - lastEmitBytes) * 1_000_000_000L) / deltaNs.coerceAtLeast(1L)
                                setState(
                                    spec.id,
                                    ModelInstallState.Downloading(
                                        downloadedBytes = downloaded,
                                        totalBytes = totalBytes,
                                        bytesPerSec = bps.coerceAtLeast(0L),
                                    ),
                                )
                                lastEmitNs = nowNs
                                lastEmitBytes = downloaded
                            }
                        }
                    } finally {
                        runCatching { output.flush() }
                    }
                }
            }
        }
        return true
    }

    private class NonRetryableDownloadException(message: String) : IOException(message)

    private fun partFileFor(spec: ModelSpec): File = File(modelsDir, "${spec.fileName}.part")

    private fun isInstalledFileValid(file: File, spec: ModelSpec): Boolean {
        if (!file.exists() || !file.isFile) return false
        return if (spec.expectedSizeBytes > 0L) {
            file.length() == spec.expectedSizeBytes
        } else {
            file.length() > 0L
        }
    }

    private fun setState(modelId: String, state: ModelInstallState) {
        _states.update { current ->
            val next = LinkedHashMap(current)
            next[modelId] = state
            next
        }
    }

    companion object {
        private const val SAFETY_MARGIN_BYTES = 256L * 1024L * 1024L
        private const val PROGRESS_EMIT_INTERVAL_NS = 150_000_000L
        private val DEFAULT_RETRY_BACKOFF_MS = listOf(1_500L, 3_000L, 6_000L, 10_000L)

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        fun defaultAvailableBytes(dir: File): Long {
            return try {
                dir.mkdirs()
                StatFs(dir.absolutePath).availableBytes
            } catch (_: Throwable) {
                Long.MAX_VALUE
            }
        }

        fun computeSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(256 * 1024)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read < 0) break
                    digest.update(buf, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
