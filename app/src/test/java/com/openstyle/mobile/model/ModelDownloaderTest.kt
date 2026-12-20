package com.openstyle.mobile.model

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

class ModelDownloaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `resumes automatically via HTTP Range after mid-stream disconnect and validates SHA-256`() = runBlocking {
        val payload = ByteArray(256 * 1024) { idx -> ((idx * 31 + 7) and 0xFF).toByte() }
        val expectedSha = sha256Hex(payload)
        val attemptCounter = AtomicInteger(0)

        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val attempt = attemptCounter.incrementAndGet()
                val rangeHeader = request.getHeader("Range")
                if (attempt == 1) {
                    // Simulate mid-stream TCP abort (e.g. Android background socket freeze / Wi-Fi handover)
                    val firstChunk = payload.copyOfRange(0, 96 * 1024)
                    return MockResponse()
                        .setResponseCode(200)
                        .setHeader("Content-Length", payload.size)
                        .setBody(Buffer().write(firstChunk))
                        .setSocketPolicy(SocketPolicy.DISCONNECT_AT_END)
                }

                // Second attempt MUST send HTTP Range resuming from the exact flushed bytes
                val offset = rangeHeader
                    ?.removePrefix("bytes=")
                    ?.removeSuffix("-")
                    ?.toIntOrNull()
                    ?: 0
                assertTrue("Expected Range resume offset > 0, got header=$rangeHeader", offset > 0)
                val remaining = payload.copyOfRange(offset, payload.size)
                return MockResponse()
                    .setResponseCode(206)
                    .setHeader("Content-Range", "bytes $offset-${payload.lastIndex}/${payload.size}")
                    .setHeader("Content-Length", remaining.size)
                    .setBody(Buffer().write(remaining))
            }
        }
        server.start()

        try {
            val spec = testSpec(
                url = server.url("/model.gguf").toString(),
                size = payload.size.toLong(),
                sha256 = expectedSha,
            )
            val downloader = ModelDownloader(
                modelsDir = tempFolder.newFolder("models"),
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
                specs = listOf(spec),
                freeBytesProvider = { 10L * 1024L * 1024L * 1024L },
                retryBackoffMs = listOf(10L, 10L, 10L),
            )

            val file = downloader.downloadBlocking(spec)
            assertTrue(file.exists())
            assertEquals(payload.size.toLong(), file.length())
            assertEquals(expectedSha, ModelDownloader.computeSha256(file))
            assertEquals(2, attemptCounter.get())
            assertTrue(downloader.states.value[spec.id] is ModelInstallState.Installed)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `does not retry non-retryable HTTP 404`() = runBlocking {
        val attemptCounter = AtomicInteger(0)
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                attemptCounter.incrementAndGet()
                return MockResponse().setResponseCode(404)
            }
        }
        server.start()

        try {
            val spec = testSpec(
                url = server.url("/missing.gguf").toString(),
                size = 1024L,
                sha256 = "",
            )
            val downloader = ModelDownloader(
                modelsDir = tempFolder.newFolder("models-404"),
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
                specs = listOf(spec),
                freeBytesProvider = { 10L * 1024L * 1024L * 1024L },
                retryBackoffMs = listOf(10L, 10L, 10L),
            )

            try {
                downloader.downloadBlocking(spec)
                fail("Expected IOException for HTTP 404")
            } catch (_: IOException) {
                // Expected
            }
            assertEquals(1, attemptCounter.get())
            assertTrue(downloader.states.value[spec.id] is ModelInstallState.Failed)
        } finally {
            server.shutdown()
        }
    }

    private fun testSpec(url: String, size: Long, sha256: String) = ModelSpec(
        id = "test-model",
        title = "Test Model",
        subtitle = "Test",
        badge = "TEST",
        description = "Unit test model",
        fileName = "test-model.gguf",
        downloadUrl = url,
        expectedSizeBytes = size,
        sha256 = sha256,
        minRamGb = 4,
        recommendedMinRamGb = 4,
        qualityDots = 4,
        speedDots = 5,
    )

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
