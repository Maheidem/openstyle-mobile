package com.openstyle.mobile.model

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.security.MessageDigest

class ModelCatalogAndDownloaderTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun recommendsQ8DefaultAcrossAllRamTiersAndFriendlyLabels() {
        assertEquals(ModelCatalog.ID_COHERE_Q8_0, ModelCatalog.recommendedDefaultModelId(11_400_000_000L))
        assertEquals(ModelCatalog.ID_COHERE_NANO_Q8_0, ModelCatalog.recommendedDefaultModelId(7_800_000_000L))
        assertEquals(2, ModelCatalog.families.size)
        assertEquals("COHERE 2.0", ModelCatalog.friendlyDisplayLabel("COHERE 2.0 Q8_0"))
        assertEquals("COHERE 2.0 NANO", ModelCatalog.friendlyDisplayLabel("COHERE 2.0 NANO Q8_0"))
        assertEquals("COHERE 2.0 · Q4", ModelCatalog.friendlyDisplayLabel("COHERE 2.0 Q4_K_M"))
        assertEquals("COHERE 2.0 · Q5", ModelCatalog.friendlyDisplayLabel("COHERE 2.0 Q5_K_M"))
    }

    @Test
    fun detectsPreExistingModelFileAndResumesPartialDownloadWithSha256() = runBlocking {
        val payload = ByteArray(1024) { idx -> ((idx * 31) and 0xFF).toByte() }
        val expectedSha = MessageDigest.getInstance("SHA-256")
            .digest(payload)
            .joinToString("") { "%02x".format(it) }

        val server = MockWebServer()
        server.start()
        try {
            val spec = ModelSpec(
                id = "test-model",
                title = "Test Model",
                subtitle = "Q8_0",
                badge = "TEST",
                description = "Test",
                fileName = "test-model.gguf",
                downloadUrl = server.url("/test-model.gguf").toString(),
                expectedSizeBytes = payload.size.toLong(),
                sha256 = expectedSha,
                minRamGb = 8,
                recommendedMinRamGb = 8,
                qualityDots = 5,
                speedDots = 5,
            )

            // Seed a partial .part file (first 400 bytes) to verify HTTP 206 resume
            val modelsDir = File(tempFolder.root, "models").apply { mkdirs() }
            File(modelsDir, "${spec.fileName}.part").writeBytes(payload.copyOfRange(0, 400))

            server.enqueue(
                MockResponse()
                    .setResponseCode(206)
                    .setBody(Buffer().write(payload.copyOfRange(400, payload.size))),
            )

            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val downloader = ModelDownloader(
                modelsDir = modelsDir,
                scope = scope,
                specs = listOf(spec),
                freeBytesProvider = { 10L * 1024L * 1024L * 1024L },
            )
            assertFalse(downloader.isInstalled(spec.id))

            val downloaded = downloader.downloadBlocking(spec)
            assertTrue(downloaded.exists())
            assertEquals(payload.size.toLong(), downloaded.length())
            assertTrue(downloader.isInstalled(spec.id))

            val recordedRequest = server.takeRequest()
            assertEquals("bytes=400-", recordedRequest.getHeader("Range"))

            // New downloader instance must immediately detect pre-existing file
            val secondDownloader = ModelDownloader(
                modelsDir = modelsDir,
                scope = scope,
                specs = listOf(spec),
                freeBytesProvider = { 10L * 1024L * 1024L * 1024L },
            )
            assertTrue(secondDownloader.isInstalled(spec.id))
            assertTrue(secondDownloader.states.value[spec.id] is ModelInstallState.Installed)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun rejectsCorruptedDownloadWhenSha256Mismatches() = runBlocking {
        val payload = "corrupted-payload".toByteArray()
        val server = MockWebServer()
        server.start()
        try {
            val spec = ModelSpec(
                id = "bad-sha",
                title = "Bad SHA",
                subtitle = "Q8_0",
                badge = "TEST",
                description = "Test",
                fileName = "bad.gguf",
                downloadUrl = server.url("/bad.gguf").toString(),
                expectedSizeBytes = payload.size.toLong(),
                sha256 = "0000000000000000000000000000000000000000000000000000000000000000",
                minRamGb = 8,
                recommendedMinRamGb = 8,
                qualityDots = 5,
                speedDots = 5,
            )
            server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(payload)))

            val modelsDir = File(tempFolder.root, "models-bad").apply { mkdirs() }
            val downloader = ModelDownloader(
                modelsDir = modelsDir,
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
                specs = listOf(spec),
                freeBytesProvider = { 10L * 1024L * 1024L * 1024L },
            )

            var threw = false
            try {
                downloader.downloadBlocking(spec)
            } catch (_: IOException) {
                threw = true
            }
            assertTrue("Expected IOException on SHA-256 mismatch", threw)
            assertFalse(downloader.isInstalled(spec.id))
            assertTrue(downloader.states.value[spec.id] is ModelInstallState.Failed)
        } finally {
            server.shutdown()
        }
    }
}
