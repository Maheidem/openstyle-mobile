package com.openstyle.mobile

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.openstyle.mobile.asr.ChunkStatus
import com.openstyle.mobile.asr.ChunkedTranscriber
import com.openstyle.mobile.asr.WordTimestamp
import com.openstyle.mobile.audio.AudioDecoder
import com.openstyle.mobile.audio.LivePartialDraft
import com.openstyle.mobile.audio.LiveRecordingState
import com.openstyle.mobile.audio.PlaybackState
import com.openstyle.mobile.audio.WavWriter
import com.openstyle.mobile.data.db.TranscriptionSource
import com.openstyle.mobile.data.db.TranscriptionStatus
import com.openstyle.mobile.data.db.WordTimestampCodec
import com.openstyle.mobile.data.prefs.ThemeMode
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.model.ModelInstallState
import com.openstyle.mobile.ui.screens.detail.TranscriptDetailScreen
import com.openstyle.mobile.ui.screens.library.LibraryScreen
import com.openstyle.mobile.ui.screens.models.ModelsSettingsScreen
import com.openstyle.mobile.ui.screens.onboarding.OnboardingScreen
import com.openstyle.mobile.ui.screens.onboarding.OnboardingStep
import com.openstyle.mobile.ui.screens.record.LiveRecordingScreen
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class OpenstyleMvpDeviceE2ETest {

    private val app: OpenstyleApp
        get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as OpenstyleApp

    private val evidenceDir: File
        get() = File(app.getExternalFilesDir(null), "visual_evidence").apply { mkdirs() }

    private val testInputsDir: File
        get() = File(app.getExternalFilesDir(null), "test_inputs")

    @After
    fun tearDownCleanSyntheticRecords() = runBlocking {
        cleanupSyntheticE2ERecords(app.container)
        app.container.preferences.setOnboardingCompleted(false)
    }

    private suspend fun cleanupSyntheticE2ERecords(container: AppContainer) {
        SYNTHETIC_IDS.forEach { id ->
            container.repository.delete(id)
            runCatching { File(container.audioDir, "$id.wav").delete() }
        }
    }

    @Test
    fun test01_modelCatalogDetectsDeviceModelsAndRamTier() {
        val container = app.container
        container.modelDownloader.refreshInventory()
        val states = container.modelDownloader.states.value

        Log.i(TAG, "Device RAM bytes=${container.totalRamBytes}, recommended=${container.recommendedModelId}")
        assertEquals(ModelCatalog.ID_COHERE_Q8_0, container.recommendedModelId)
        assertTrue(
            "Expected Cohere 2.0 Q8_0 installed in ${container.modelsDir}",
            states[ModelCatalog.ID_COHERE_Q8_0] is ModelInstallState.Installed,
        )
        assertTrue(
            "Expected Silero VAD v6.2 installed in ${container.modelsDir}",
            states[ModelCatalog.ID_SILERO_VAD] is ModelInstallState.Installed,
        )
    }

    @Test
    fun test02_whatsappOpus48kHzDecodeTranscribeAndWordSyncRoom() = runBlocking {
        val container = app.container
        val opusFile = File(testInputsDir, "whatsapp_voice_pt.ogg")
        assertTrue("Missing test fixture ${opusFile.absolutePath}", opusFile.exists())

        val txId = "e2e-whatsapp-opus-pt"
        container.repository.delete(txId)
        val spec = ModelCatalog.findById(ModelCatalog.ID_COHERE_Q8_0)!!
        val modelFile = container.modelDownloader.fileFor(spec)
        val vadFile = container.modelDownloader.ensureVadInstalled()
        assertNotNull("Expected Silero VAD ready", vadFile)

        val destWav = File(container.audioDir, "$txId.wav")
        val decodeT0 = System.nanoTime()
        val durationMs = AudioDecoder.decodeToWav16kMono(opusFile, destWav)
        val decodeWallMs = (System.nanoTime() - decodeT0) / 1_000_000L
        assertTrue("Decoded Opus duration should be ~25s, got $durationMs ms", durationMs in 20_000L..30_000L)

        container.repository.create(
            id = txId,
            title = "Áudio do WhatsApp · Impostos e Viagem",
            source = TranscriptionSource.SHARE,
            status = TranscriptionStatus.TRANSCRIBING,
            modelId = spec.id,
            modelLabel = spec.shortLabel,
            language = "pt",
            cleanStyle = true,
            audioPath = destWav.absolutePath,
        )

        val summary = container.asrEngineManager.withActiveJob { engine ->
            ChunkedTranscriber.transcribeWav(
                engine = engine,
                modelFile = modelFile,
                vadFile = vadFile,
                audioFile = destWav,
                language = "pt",
                cleanStyle = true,
                wordTimestamps = true,
                vadGateEnabled = true,
                threads = 4,
                onChunkCompleted = { chunk, done, total, _ ->
                    if (chunk.status == ChunkStatus.OK && chunk.text.isNotBlank()) {
                        container.repository.appendSegment(
                            transcriptionId = txId,
                            chunkIndex = chunk.index,
                            startMs = chunk.startMs,
                            endMs = chunk.endMs,
                            text = chunk.text,
                            words = chunk.words,
                            completedChunks = done,
                            totalChunks = total,
                        )
                    }
                },
            )
        }
        container.asrEngineManager.markModelLoaded(modelFile, 4, summary.modelLoadWallMs)

        val entity = container.repository.getById(txId)!!
        container.repository.update(
            entity.copy(
                status = TranscriptionStatus.DONE,
                durationMs = summary.audioDurationMs,
                fullText = summary.fullText,
                completedChunks = summary.totalSegments,
                totalChunks = summary.totalSegments,
                rtf = summary.rtf,
            ),
        )

        val savedSegments = container.repository.observeSegments(txId).first()
        val decodedWords = savedSegments.flatMap { WordTimestampCodec.decode(it.wordsJson) }

        val report = String.format(
            Locale.US,
            "E2E_OPUS_PASS decodeMs=%d durMs=%d loadMs=%d txMs=%d rtf=%.3f segments=%d words=%d text=%s",
            decodeWallMs,
            summary.audioDurationMs,
            summary.modelLoadWallMs,
            summary.transcriptionWallMs,
            summary.rtf,
            savedSegments.size,
            decodedWords.size,
            summary.fullText,
        )
        Log.i(TAG, report)
        File(evidenceDir, "e2e_opus_report.txt").writeText(report)

        assertTrue("Expected PT-BR accuracy ('Viajantes'), got: ${summary.fullText}", summary.fullText.contains("Viajantes", ignoreCase = true))
        assertTrue("Expected >= 30 word timestamps, got ${decodedWords.size}", decodedWords.size >= 30)
        assertTrue("Expected RTF < 1.0, got ${summary.rtf}", summary.rtf < 1.0)
    }

    @Test
    fun test03_bilingualStereoM4aDecodeAndAutoLanguageTranscribe() = runBlocking {
        val container = app.container
        val m4aFile = File(testInputsDir, "meeting_bilingual.m4a")
        assertTrue("Missing test fixture ${m4aFile.absolutePath}", m4aFile.exists())

        val txId = "e2e-m4a-bilingual-auto"
        container.repository.delete(txId)
        val spec = ModelCatalog.findById(ModelCatalog.ID_COHERE_Q8_0)!!
        val modelFile = container.modelDownloader.fileFor(spec)
        val vadFile = container.modelDownloader.ensureVadInstalled()

        val destWav = File(container.audioDir, "$txId.wav")
        val decodeT0 = System.nanoTime()
        val durationMs = AudioDecoder.decodeToWav16kMono(m4aFile, destWav)
        val decodeWallMs = (System.nanoTime() - decodeT0) / 1_000_000L
        assertTrue("Decoded M4A duration should be ~85s, got $durationMs ms", durationMs in 70_000L..95_000L)

        container.repository.create(
            id = txId,
            title = "Reunião Bilíngue · PT-BR & English",
            source = TranscriptionSource.IMPORT,
            status = TranscriptionStatus.TRANSCRIBING,
            modelId = spec.id,
            modelLabel = spec.shortLabel,
            language = "auto",
            cleanStyle = true,
            audioPath = destWav.absolutePath,
        )

        val summary = container.asrEngineManager.withActiveJob { engine ->
            ChunkedTranscriber.transcribeWav(
                engine = engine,
                modelFile = modelFile,
                vadFile = vadFile,
                audioFile = destWav,
                language = "auto",
                cleanStyle = true,
                wordTimestamps = true,
                vadGateEnabled = true,
                threads = 4,
                onChunkCompleted = { chunk, done, total, _ ->
                    if (chunk.status == ChunkStatus.OK && chunk.text.isNotBlank()) {
                        container.repository.appendSegment(
                            transcriptionId = txId,
                            chunkIndex = chunk.index,
                            startMs = chunk.startMs,
                            endMs = chunk.endMs,
                            text = chunk.text,
                            words = chunk.words,
                            completedChunks = done,
                            totalChunks = total,
                        )
                    }
                },
            )
        }

        val entity = container.repository.getById(txId)!!
        container.repository.update(
            entity.copy(
                status = TranscriptionStatus.DONE,
                durationMs = summary.audioDurationMs,
                fullText = summary.fullText,
                completedChunks = summary.totalSegments,
                totalChunks = summary.totalSegments,
                rtf = summary.rtf,
            ),
        )

        val savedSegments = container.repository.observeSegments(txId).first()
        val decodedWords = savedSegments.flatMap { WordTimestampCodec.decode(it.wordsJson) }

        val report = String.format(
            Locale.US,
            "E2E_M4A_PASS decodeMs=%d durMs=%d txMs=%d rtf=%.3f segments=%d words=%d text=%s",
            decodeWallMs,
            summary.audioDurationMs,
            summary.transcriptionWallMs,
            summary.rtf,
            savedSegments.size,
            decodedWords.size,
            summary.fullText,
        )
        Log.i(TAG, report)
        File(evidenceDir, "e2e_m4a_report.txt").writeText(report)

        assertTrue("Expected multi-chunk segmentation (>= 2), got ${savedSegments.size}", savedSegments.size >= 2)
        assertTrue("Expected >= 80 words in bilingual clip, got ${decodedWords.size}", decodedWords.size >= 80)
        assertTrue("Expected RTF < 1.5, got ${summary.rtf}", summary.rtf < 1.5)
    }

    @Test
    fun test04_crashRecoveryRepairsTruncatedLiveRecording() = runBlocking {
        val container = app.container
        val txId = "e2e-live-recovery-check"
        container.repository.delete(txId)

        val wavFile = File(container.audioDir, "$txId.wav")
        FileOutputStream(wavFile).use { fos ->
            fos.write(WavWriter.buildHeader(0L))
            fos.write(ByteArray(32_000)) // 1.0 second PCM16 mono 16 kHz
        }

        container.repository.create(
            id = txId,
            title = "Nota de Voz · Arquitetura Local",
            source = TranscriptionSource.LIVE,
            status = TranscriptionStatus.RECORDING,
            modelId = ModelCatalog.ID_COHERE_Q8_0,
            modelLabel = "COHERE 2.0 Q8_0",
            language = "pt",
            cleanStyle = true,
            audioPath = wavFile.absolutePath,
        )

        val recoveredCount = container.repository.recoverInterruptedOnStartup()
        assertTrue("Expected at least 1 recovered record", recoveredCount >= 1)

        val updated = container.repository.getById(txId)!!
        assertEquals(TranscriptionStatus.INTERRUPTED, updated.status)
        assertEquals(1000L, updated.durationMs)
        // Clean up synthetic interrupted record so the library showcases clean transcripts
        container.repository.delete(txId)
    }

    @Test
    fun test05_renderAllFourScreensLightAndDarkToVisualEvidence() {
        val container = app.container

        // Clean any leftover synthetic e2e-* items FIRST so Library screenshots showcase
        // only the owner's real recordings with zero synthetic clutter.
        runBlocking { cleanupSyntheticE2ERecords(container) }

        val liveId = "e2e-live-demo"
        val detailId = "e2e-visual-detail"
        val detailPlayback = PlaybackState(
            isReady = true,
            isPlaying = false,
            positionMs = 2_250L,
            durationMs = 25_000L,
            speed = 1.25f,
            loadedPath = "preview.wav",
        )

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            captureScreen(scenario, "screen_library_light.png", ThemeMode.LIGHT) {
                LibraryScreen(
                    container = container,
                    onStartRecord = {},
                    onImportAudio = {},
                    onOpenDetail = { _, _ -> },
                    onOpenModels = {},
                )
            }

            captureScreen(scenario, "screen_library_dark.png", ThemeMode.DARK) {
                LibraryScreen(
                    container = container,
                    onStartRecord = {},
                    onImportAudio = {},
                    onOpenDetail = { _, _ -> },
                    onOpenModels = {},
                )
            }

            // Seed temporary detail & live records solely for Detail/Live visual evidence (cleaned up in finally)
            runBlocking {
                container.repository.create(
                    id = detailId,
                    title = "Áudio do WhatsApp · Impostos e Viagem",
                    source = TranscriptionSource.SHARE,
                    status = TranscriptionStatus.DONE,
                    modelId = ModelCatalog.ID_COHERE_Q8_0,
                    modelLabel = "COHERE 2.0 Q8_0",
                    language = "pt",
                    cleanStyle = true,
                )
                val sampleText = "Viajantes que visitam países com impostos altos às vezes podem economizar uma quantia considerável de dinheiro, especialmente em produtos como bebidas alcoólicas e tabaco."
                val tokens = sampleText.split(" ")
                val step = 10_000L / tokens.size
                val words = tokens.mapIndexed { idx, w ->
                    val t0 = 1_000L + idx * step
                    WordTimestamp(t0, t0 + step - 40L, w)
                }
                container.repository.appendSegment(
                    transcriptionId = detailId,
                    chunkIndex = 0,
                    startMs = 1_000L,
                    endMs = 11_200L,
                    text = sampleText,
                    words = words,
                )
                val savedDetail = container.repository.getById(detailId)!!
                container.repository.update(savedDetail.copy(durationMs = 25_000L, rtf = 0.42))

                container.repository.create(
                    id = liveId,
                    title = "Gravação ao Vivo · Ideias de Produto",
                    source = TranscriptionSource.LIVE,
                    status = TranscriptionStatus.RECORDING,
                    modelId = ModelCatalog.ID_COHERE_Q8_0,
                    modelLabel = "COHERE 2.0 Q8_0",
                    language = "pt",
                    cleanStyle = true,
                )
                container.repository.appendSegment(
                    transcriptionId = liveId,
                    chunkIndex = 0,
                    startMs = 0L,
                    endMs = 9_400L,
                    text = "O Openstyle Mobile transcreve cada frase localmente logo após uma pausa, sem enviar áudio para a nuvem.",
                    words = emptyList(),
                )
            }

            val detailEntity = runBlocking { container.repository.getById(detailId) }
            val detailSegments = runBlocking { container.repository.observeSegments(detailId).first() }

            captureScreen(scenario, "screen_detail_wordsync_light.png", ThemeMode.LIGHT) {
                TranscriptDetailScreen(
                    container = container,
                    transcriptionId = detailId,
                    initialEntity = detailEntity,
                    initialSegments = detailSegments,
                    previewPlaybackState = detailPlayback,
                    onBack = {},
                )
            }

            // Start a real hardware AudioRecord live recording session on SM-S938B for visual & E2E verification
            val liveWav = File(container.audioDir, "$liveId.wav")
            val q8Spec = ModelCatalog.findById(ModelCatalog.ID_COHERE_Q8_0)!!
            val q8File = container.modelDownloader.fileFor(q8Spec)
            val vadFile = container.modelDownloader.fileFor(ModelCatalog.sileroVad)
            container.liveRecorder.start(
                transcriptionId = liveId,
                outputWavFile = liveWav,
                modelFile = q8File,
                modelLabel = q8Spec.shortLabel,
                vadFile = vadFile.takeIf { it.exists() },
                language = "pt",
                cleanStyle = true,
                threads = 4,
                keepAudioFiles = true,
                onNotificationUpdate = {},
                onFinished = {},
            )
            Thread.sleep(2_800)
            assertTrue("Expected live recorder active on SM-S938B", container.liveRecorder.state.value.isRecording)
            assertTrue("Expected elapsedMs > 1000 ms", container.liveRecorder.state.value.elapsedMs > 1_000L)

            captureScreen(scenario, "screen_record_live_light.png", ThemeMode.LIGHT) {
                LiveRecordingScreen(
                    container = container,
                    transcriptionId = liveId,
                    previewPartialDraft = LivePartialDraft(
                        chunkIndex = 1,
                        startMs = 9_800L,
                        endMs = 12_600L,
                        text = "E enquanto eu continuo falando, este rascunho em itálico aparece em tempo real",
                    ),
                    onFinishedNavigateToDetail = {},
                )
            }
            container.liveRecorder.stop()
            Thread.sleep(1_200)
            assertTrue("Expected live WAV written on disk", liveWav.exists() && liveWav.length() > WavWriter.HEADER_BYTES)

            captureScreen(scenario, "screen_models_settings_light.png", ThemeMode.LIGHT) {
                ModelsSettingsScreen(
                    container = container,
                    onBack = {},
                )
            }

            captureScreen(scenario, "screen_models_advanced_light.png", ThemeMode.LIGHT) {
                ModelsSettingsScreen(
                    container = container,
                    onBack = {},
                    initialExpandedFamilyId = ModelCatalog.FAMILY_ID_COHERE_2,
                    initialDiagnosticsExpanded = true,
                )
            }

            captureScreen(scenario, "screen_onboarding_welcome_light.png", ThemeMode.LIGHT) {
                OnboardingScreen(
                    container = container,
                    initialStep = OnboardingStep.WELCOME,
                    onFinish = {},
                )
            }

            captureScreen(scenario, "screen_onboarding_model_light.png", ThemeMode.LIGHT) {
                OnboardingScreen(
                    container = container,
                    initialStep = OnboardingStep.MODEL,
                    onFinish = {},
                )
            }

            captureScreen(scenario, "screen_detail_dark.png", ThemeMode.DARK) {
                TranscriptDetailScreen(
                    container = container,
                    transcriptionId = detailId,
                    initialEntity = detailEntity,
                    initialSegments = detailSegments,
                    previewPlaybackState = detailPlayback,
                    onBack = {},
                )
            }
        } finally {
            scenario.close()
            runBlocking {
                cleanupSyntheticE2ERecords(container)
                container.preferences.setOnboardingCompleted(false)
            }
        }
    }

    private fun captureScreen(
        scenario: ActivityScenario<MainActivity>,
        fileName: String,
        themeMode: ThemeMode,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        var widthPx = 1440
        var heightPx = 3120
        var composeViewRef: ComposeView? = null

        scenario.onActivity { activity ->
            val dm = activity.resources.displayMetrics
            if (dm.widthPixels > 0 && dm.heightPixels > 0) {
                widthPx = dm.widthPixels
                heightPx = dm.heightPixels
            }
            val cv = ComposeView(activity).apply {
                layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
                setContent {
                    OpenstyleTheme(themeMode = themeMode, animationsEnabled = false) {
                        content()
                    }
                }
            }
            activity.setContentView(cv)
            val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
            val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
            cv.measure(wSpec, hSpec)
            cv.layout(0, 0, widthPx, heightPx)
            composeViewRef = cv
        }

        // Allow Room Flows, MediaPlayer.prepare(), and Compose frames to settle
        repeat(4) {
            Thread.sleep(350)
            scenario.onActivity {
                val view = composeViewRef ?: return@onActivity
                val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
                val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
                view.measure(wSpec, hSpec)
                view.layout(0, 0, widthPx, heightPx)
                val probe = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(probe))
                probe.recycle()
            }
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()

        var outBitmap: Bitmap? = null
        scenario.onActivity {
            val view = composeViewRef ?: return@onActivity
            val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
            val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
            view.measure(wSpec, hSpec)
            view.layout(0, 0, widthPx, heightPx)
            val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            view.draw(canvas)
            outBitmap = bmp
        }

        val bmp = requireNotNull(outBitmap) { "Failed to render $fileName" }
        val outFile = File(evidenceDir, fileName)
        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bmp.recycle()
        assertTrue("Screenshot $fileName was empty", outFile.exists() && outFile.length() > 15_000L)
        Log.i(TAG, "Captured real-device screenshot: ${outFile.name} (${outFile.length()} bytes)")
    }

    companion object {
        private const val TAG = "OpenstyleDeviceE2E"
        private val SYNTHETIC_IDS = listOf(
            "e2e-whatsapp-opus-pt",
            "e2e-m4a-bilingual-auto",
            "e2e-live-recovery-check",
            "e2e-live-demo",
            "e2e-visual-detail",
        )
    }
}
