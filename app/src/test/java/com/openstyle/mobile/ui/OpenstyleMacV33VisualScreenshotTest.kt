package com.openstyle.mobile.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ActivityScenario
import com.openstyle.mobile.OpenstyleApp
import com.openstyle.mobile.asr.WordTimestamp
import com.openstyle.mobile.audio.LivePartialDraft
import com.openstyle.mobile.audio.PlaybackState
import com.openstyle.mobile.audio.WaveformEnvelope
import com.openstyle.mobile.data.db.FolderColorKey
import com.openstyle.mobile.data.db.SpeakerNameCodec
import com.openstyle.mobile.data.db.TranscriptionSource
import com.openstyle.mobile.data.db.TranscriptionStatus
import com.openstyle.mobile.data.prefs.ThemeMode
import com.openstyle.mobile.ime.VoiceImeActionType
import com.openstyle.mobile.ime.VoiceImePhase
import com.openstyle.mobile.ime.VoiceImeUiState
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.model.ModelInstallState
import com.openstyle.mobile.ui.components.MonoEyebrow
import com.openstyle.mobile.ui.components.VoiceKeyboardPanel
import com.openstyle.mobile.ui.screens.detail.TranscriptDetailScreen
import com.openstyle.mobile.ui.screens.library.LibraryScreen
import com.openstyle.mobile.ui.screens.models.ModelsSettingsScreen
import com.openstyle.mobile.ui.screens.onboarding.OnboardingScreen
import com.openstyle.mobile.ui.screens.onboarding.OnboardingStep
import com.openstyle.mobile.ui.screens.record.LiveRecordingScreen
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import com.openstyle.mobile.ui.theme.SpaceGroteskFamily
import com.openstyle.mobile.ui.theme.UrbanistFamily
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OpenstyleMacV33VisualScreenshotTest {

    private val outputDir: File
        get() = File("build/visual_evidence").apply { mkdirs() }

    @Test
    fun renderAllFourMacV33ScreensLightAndDark() {
        val app = RuntimeEnvironment.getApplication() as OpenstyleApp
        val container = app.container
        val cohereQ8 = ModelCatalog.findById(ModelCatalog.ID_COHERE_Q8_0)!!
        container.modelDownloader.overrideStateForTest(
            ModelCatalog.ID_COHERE_Q8_0,
            ModelInstallState.Installed(cohereQ8.expectedSizeBytes),
        )
        container.modelDownloader.overrideStateForTest(
            ModelCatalog.ID_SILERO_VAD,
            ModelInstallState.Installed(ModelCatalog.sileroVad.expectedSizeBytes),
        )
        container.modelDownloader.overrideStateForTest(
            ModelCatalog.ID_NEMOTRON_DIARIZER,
            ModelInstallState.Installed(ModelCatalog.nemotronDiarizer.expectedSizeBytes),
        )

        // Seed realistic PT-BR library items, including a multi-segment long recording with 10 ms word timestamps
        val detailId = "visual-detail-long"
        val liveId = "visual-live-session"
        val shareId = "visual-whatsapp-share"

        runBlocking {
            container.repository.delete(detailId)
            container.repository.delete(liveId)
            container.repository.delete(shareId)

            // 1. Long recording (like user's 54m48s dogfooding file) with 12 segments & 10 ms words
            container.repository.create(
                id = detailId,
                title = "Voz 261209 090923 · Revisão de Produto",
                source = TranscriptionSource.IMPORT,
                status = TranscriptionStatus.DONE,
                modelId = ModelCatalog.ID_COHERE_Q8_0,
                modelLabel = "COHERE 2.0 Q8_0",
                language = "pt",
                cleanStyle = true,
            )

            val paragraphs = listOf(
                "Então a gente validou o fluxo de transcrição local no aparelho e a qualidade em português ficou excelente mesmo em gravações longas de quase uma hora.",
                "O recurso de acompanhar as palavras em sincronia de dez milissegundos enquanto o áudio toca facilita muito revisar trechos específicos sem perder o contexto.",
                "Agora o player fica fixo no topo da tela e acompanha a leitura automaticamente, mas basta rolar com o dedo para inspecionar qualquer ponto e tocar em Seguir áudio para voltar.",
                "Na gravação ao vivo, o detector de pausas agora calibra o piso de ruído real do microfone e fecha cada frase em meio segundo sem esperar vinte e dois segundos.",
                "Mesmo falando sem parar em ritmo acelerado, o corte acontece no micro-respiro mais silencioso entre oito e doze segundos, preservando todas as sílabas.",
                "Enquanto você fala, rascunhos especulativos em itálico aparecem a cada três segundos e são substituídos pelo texto final pontuado assim que a pausa fecha.",
                "O visual segue o sistema de design atual do Openstyle no Mac, usando Space Grotesk nos títulos, Urbanist no corpo e JetBrains Mono nos timestamps e badges.",
                "A paleta neutra com fundo cinza claro e cartões brancos mantém o foco no texto, reservando o azul para a palavra ativa e o coral apenas para gravação ao vivo.",
            )

            paragraphs.forEachIndexed { idx, text ->
                val startMs = idx * 14_000L
                val endMs = startMs + 13_200L
                val tokens = text.split(" ")
                val step = 12_800L / tokens.size.coerceAtLeast(1)
                val words = tokens.mapIndexed { wIdx, word ->
                    val t0 = startMs + wIdx * step
                    val t1 = (t0 + step - 40L).coerceAtLeast(t0 + 60L)
                    WordTimestamp(t0Ms = t0, t1Ms = t1, text = word)
                }
                container.repository.appendSegment(
                    transcriptionId = detailId,
                    chunkIndex = idx,
                    startMs = startMs,
                    endMs = endMs,
                    text = text,
                    words = words,
                )
            }
            val detailSaved = container.repository.getById(detailId)!!
            val workFolder = container.repository.createFolder("Trabalho", FolderColorKey.INDIGO)!!
            container.repository.createFolder("Estudos", FolderColorKey.TEAL)
            container.repository.update(
                detailSaved.copy(
                    durationMs = 3_288_512L,
                    rtf = 0.86,
                    folderId = workFolder.id,
                ),
            )

            // 2. WhatsApp Share entry
            container.repository.create(
                id = shareId,
                title = "Áudio do WhatsApp · Impostos e Viagem",
                source = TranscriptionSource.SHARE,
                status = TranscriptionStatus.DONE,
                modelId = ModelCatalog.ID_COHERE_Q8_0,
                modelLabel = "COHERE 2.0 Q8_0",
                language = "pt",
                cleanStyle = true,
            )
            container.repository.appendSegment(
                transcriptionId = shareId,
                chunkIndex = 0,
                startMs = 0L,
                endMs = 25_000L,
                text = "Viajantes podem trazer até mil dólares em compras isentas de imposto ao retornar por via aérea.",
                words = emptyList(),
            )
            val shareSaved = container.repository.getById(shareId)!!
            container.repository.update(shareSaved.copy(durationMs = 25_000L, rtf = 0.42))

            // 3. Active live recording entry with 2 committed final lines
            container.repository.create(
                id = liveId,
                title = "Gravação · 12 dez. · 20:15",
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
                startMs = 800L,
                endMs = 6_800L,
                text = "Então eu consigo ir falando naturalmente e cada frase já aparece pontuada logo após uma pausa curta.",
                words = emptyList(),
            )
            container.repository.appendSegment(
                transcriptionId = liveId,
                chunkIndex = 1,
                startMs = 7_400L,
                endMs = 13_100L,
                text = "A latência ficou muito mais leve porque o detector agora entende o ruído real do ambiente.",
                words = emptyList(),
            )
            val liveSaved = container.repository.getById(liveId)!!
            container.repository.update(liveSaved.copy(durationMs = 18_400L))
        }

        val detailEntity = runBlocking { container.repository.getById(detailId)!! }
        val detailSegments = runBlocking { container.repository.observeSegments(detailId).first() }
        val activeWordPlayback = PlaybackState(
            isReady = true,
            isPlaying = true,
            positionMs = 15_600L, // Inside segment 1 ("acompanhar as palavras")
            durationMs = 3_288_512L,
            speed = 1.25f,
            loadedPath = "preview.wav",
        )
        val previewPartial = LivePartialDraft(
            chunkIndex = 2,
            startMs = 13_800L,
            endMs = 18_400L,
            text = "E enquanto eu continuo falando sem parar, este rascunho em itálico já vai antecipando",
        )
        val previewLiveWaveformBars = listOf(
            0.12f, 0.14f, 0.13f, 0.22f, 0.34f, 0.28f, 0.15f, 0.13f,
            0.26f, 0.48f, 0.62f, 0.55f, 0.38f, 0.20f, 0.14f, 0.30f,
            0.52f, 0.74f, 0.68f, 0.45f, 0.25f, 0.15f, 0.36f, 0.58f,
            0.82f, 0.70f, 0.46f, 0.32f, 0.18f, 0.42f, 0.66f, 0.78f,
            0.60f, 0.88f, 0.94f, 0.72f,
        )
        val previewDetailEnvelope = WaveformEnvelope(
            bucketMs = 250,
            durationMs = 180_000L,
            peaks = FloatArray(720) { i ->
                val phase = i * 0.37
                val phraseGate = if ((i % 23) in 20..22) 0.08f else 1f
                val wave = (
                    0.46 +
                        0.28 * kotlin.math.sin(phase) +
                        0.18 * kotlin.math.cos(phase * 2.3 + 0.7) +
                        0.10 * kotlin.math.sin(phase * 4.7)
                    ).toFloat()
                (wave * phraseGate).coerceIn(0.06f, 0.96f)
            },
        )

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            capture(scenario, "screen_library_light.png", ThemeMode.LIGHT) {
                LibraryScreen(
                    container = container,
                    onStartRecord = {},
                    onImportAudio = {},
                    onOpenDetail = { _, _ -> },
                    onOpenModels = {},
                )
            }

            capture(scenario, "screen_library_dark.png", ThemeMode.DARK) {
                LibraryScreen(
                    container = container,
                    onStartRecord = {},
                    onImportAudio = {},
                    onOpenDetail = { _, _ -> },
                    onOpenModels = {},
                )
            }

            capture(scenario, "screen_record_live_light.png", ThemeMode.LIGHT) {
                LiveRecordingScreen(
                    container = container,
                    transcriptionId = liveId,
                    previewPartialDraft = previewPartial,
                    previewElapsedMs = 18_400L,
                    previewWaveformBars = previewLiveWaveformBars,
                    onFinishedNavigateToDetail = {},
                )
            }

            capture(scenario, "screen_record_live_dark.png", ThemeMode.DARK) {
                LiveRecordingScreen(
                    container = container,
                    transcriptionId = liveId,
                    previewPartialDraft = previewPartial,
                    previewElapsedMs = 18_400L,
                    previewWaveformBars = previewLiveWaveformBars,
                    onFinishedNavigateToDetail = {},
                )
            }

            capture(scenario, "screen_detail_wordsync_light.png", ThemeMode.LIGHT) {
                TranscriptDetailScreen(
                    container = container,
                    transcriptionId = detailId,
                    initialEntity = detailEntity,
                    initialSegments = detailSegments,
                    initialAutoFollowEnabled = true,
                    previewPlaybackState = activeWordPlayback,
                    previewWaveformEnvelope = previewDetailEnvelope,
                    onBack = {},
                )
            }

            capture(scenario, "screen_detail_autofollow_pill_light.png", ThemeMode.LIGHT) {
                TranscriptDetailScreen(
                    container = container,
                    transcriptionId = detailId,
                    initialEntity = detailEntity,
                    initialSegments = detailSegments,
                    initialAutoFollowEnabled = false,
                    initialFirstVisibleItemIndex = 5,
                    previewPlaybackState = activeWordPlayback,
                    previewWaveformEnvelope = previewDetailEnvelope,
                    onBack = {},
                )
            }

            capture(scenario, "screen_detail_search_light.png", ThemeMode.LIGHT) {
                TranscriptDetailScreen(
                    container = container,
                    transcriptionId = detailId,
                    initialSearchQuery = "micro-respiro",
                    initialEntity = detailEntity,
                    initialSegments = detailSegments,
                    initialAutoFollowEnabled = false,
                    initialFirstVisibleItemIndex = 4,
                    previewPlaybackState = activeWordPlayback,
                    previewWaveformEnvelope = previewDetailEnvelope,
                    onBack = {},
                )
            }

            capture(scenario, "screen_detail_dark.png", ThemeMode.DARK) {
                TranscriptDetailScreen(
                    container = container,
                    transcriptionId = detailId,
                    initialEntity = detailEntity,
                    initialSegments = detailSegments,
                    initialAutoFollowEnabled = false,
                    previewPlaybackState = activeWordPlayback,
                    previewWaveformEnvelope = previewDetailEnvelope,
                    onBack = {},
                )
            }

            capture(scenario, "screen_models_settings_light.png", ThemeMode.LIGHT) {
                ModelsSettingsScreen(
                    container = container,
                    onBack = {},
                )
            }

            capture(scenario, "screen_models_advanced_light.png", ThemeMode.LIGHT) {
                ModelsSettingsScreen(
                    container = container,
                    onBack = {},
                    initialExpandedFamilyId = ModelCatalog.FAMILY_ID_COHERE_2,
                    initialDiagnosticsExpanded = true,
                )
            }

            capture(scenario, "screen_onboarding_welcome_light.png", ThemeMode.LIGHT) {
                OnboardingScreen(
                    container = container,
                    initialStep = OnboardingStep.WELCOME,
                    onFinish = {},
                )
            }

            capture(scenario, "screen_onboarding_model_light.png", ThemeMode.LIGHT) {
                OnboardingScreen(
                    container = container,
                    initialStep = OnboardingStep.MODEL,
                    onFinish = {},
                )
            }

            capture(scenario, "screen_onboarding_permissions_light.png", ThemeMode.LIGHT) {
                OnboardingScreen(
                    container = container,
                    initialStep = OnboardingStep.PERMISSIONS,
                    onFinish = {},
                )
            }

            capture(scenario, "screen_onboarding_ready_light.png", ThemeMode.LIGHT) {
                OnboardingScreen(
                    container = container,
                    initialStep = OnboardingStep.TRY_AND_READY,
                    onFinish = {},
                )
            }

            val previewImeState = VoiceImeUiState(
                phase = VoiceImePhase.LISTENING,
                elapsedMs = 6_400L,
                waveformBars = previewLiveWaveformBars.takeLast(VoiceImeUiState.WAVEFORM_BAR_COUNT),
                statusHint = "INSERINDO DIRETO NO CAMPO",
                activeModelShortLabel = "COHERE 2.0",
                languageCode = "pt",
                canUndo = true,
            )

            capture(scenario, "screen_voice_ime_light.png", ThemeMode.LIGHT) {
                VoiceImeShowcaseHost(
                    imeState = previewImeState,
                    actionType = VoiceImeActionType.SEND,
                    draftMessage = "Acabei de testar o Openstyle Voz no modo avião e a pontuação em português saiu certinha direto aqui no chat.",
                )
            }

            capture(scenario, "screen_voice_ime_dark.png", ThemeMode.DARK) {
                VoiceImeShowcaseHost(
                    imeState = previewImeState.copy(languageCode = "auto", statusHint = "FECHANDO FRASE..."),
                    actionType = VoiceImeActionType.SEND,
                    draftMessage = "Podemos revisar os pontos da reunião às 14h? Já separei os falantes e exportei o resumo em Markdown.",
                )
            }

            // Diarized transcript detail showcase (Nemotron-3-Diarization speaker badges)
            val diarizedId = "visual-detail-diarized"
            val diarizedEntity = detailEntity.copy(
                id = diarizedId,
                title = "Reunião de Produto · Diarização Local",
                speakerNamesJson = SpeakerNameCodec.encode(mapOf(1 to "Marcos", 2 to "Mari")),
            )
            val diarizedSegments = detailSegments.mapIndexed { idx, seg ->
                seg.copy(
                    id = 0L,
                    transcriptionId = diarizedId,
                    speakerId = if (idx % 2 == 0) 1 else 2,
                )
            }
            runBlocking {
                container.repository.permanentlyDelete(diarizedId)
                container.repository.create(
                    id = diarizedId,
                    title = diarizedEntity.title,
                    source = TranscriptionSource.LIVE,
                    status = TranscriptionStatus.DONE,
                    modelId = ModelCatalog.ID_COHERE_Q8_0,
                    modelLabel = "COHERE 2.0 Q8_0",
                    language = "pt",
                    cleanStyle = true,
                )
                container.repository.update(diarizedEntity)
                container.repository.applyDiarization(diarizedId, diarizedSegments)
            }
            val savedDiarizedSegments = runBlocking { container.repository.getSegmentsOnce(diarizedId) }
            capture(scenario, "screen_detail_diarization_light.png", ThemeMode.LIGHT) {
                TranscriptDetailScreen(
                    container = container,
                    transcriptionId = diarizedId,
                    initialEntity = diarizedEntity,
                    initialSegments = savedDiarizedSegments,
                    initialAutoFollowEnabled = true,
                    previewPlaybackState = activeWordPlayback,
                    previewWaveformEnvelope = previewDetailEnvelope,
                    onBack = {},
                )
            }
        }
    }

    @Composable
    private fun VoiceImeShowcaseHost(
        imeState: VoiceImeUiState,
        actionType: VoiceImeActionType,
        draftMessage: String,
    ) {
        val colors = OpenstyleTheme.colors
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
        ) {
            // Minimal realistic host chat header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.card)
                    .padding(top = 42.dp, bottom = 14.dp, start = 20.dp, end = 20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.accentPassiveBg)
                            .border(1.dp, colors.accentPassiveBorder, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "EQ",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = colors.accentPassiveInk,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Equipe Produto",
                            fontFamily = SpaceGroteskFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 17.sp,
                            color = colors.foreground,
                        )
                        MonoEyebrow("DITADO 100% OFFLINE EM QUALQUER APP")
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = colors.border)

            // Realistic chat messages above composer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.card)
                        .border(BorderStroke(1.dp, colors.border), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = "O teclado de voz funciona mesmo sem internet? Quero ditar mensagens no avião.",
                        fontFamily = UrbanistFamily,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = colors.foreground,
                    )
                }

                // Active host composer input receiving live dictated text
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.card)
                        .border(BorderStroke(1.5.dp, colors.ring), RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MonoEyebrow("CAMPO DE MENSAGEM · OPENSTYLE VOZ", color = colors.accentPassiveInk)
                    Text(
                        text = "$draftMessage│",
                        fontFamily = UrbanistFamily,
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        color = colors.foreground,
                    )
                }
            }

            VoiceKeyboardPanel(
                state = imeState,
                actionType = actionType,
                onToggleDictation = {},
                onSwitchKeyboard = {},
                onCycleLanguage = {},
                onOpenSettings = {},
                onDeleteChar = {},
                onDeleteWord = {},
                onInsertQuickToken = {},
                onUndo = {},
                onPerformAction = {},
                onSetupAction = {},
            )
        }
    }

    private fun capture(
        scenario: ActivityScenario<ComponentActivity>,
        fileName: String,
        themeMode: ThemeMode,
        content: @Composable () -> Unit,
    ) {
        val widthPx = 1080
        val heightPx = 2400
        var composeViewRef: ComposeView? = null

        scenario.onActivity { activity ->
            val cv = ComposeView(activity).apply {
                layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
                setContent {
                    OpenstyleTheme(themeMode = themeMode) {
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

        // Advance main looper by bounded virtual time (safe with infinite Compose pulse animations)
        repeat(6) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(40))
            Thread.sleep(50)
            scenario.onActivity {
                val view = composeViewRef ?: return@onActivity
                val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
                val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
                view.measure(wSpec, hSpec)
                view.layout(0, 0, widthPx, heightPx)
            }
        }

        var bmp: Bitmap? = null
        scenario.onActivity {
            val view = composeViewRef ?: return@onActivity
            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            bmp = bitmap
        }

        val rendered = requireNotNull(bmp) { "Failed to render $fileName" }
        val outFile = File(outputDir, fileName)
        FileOutputStream(outFile).use { fos ->
            rendered.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        rendered.recycle()
        assertTrue("Screenshot $fileName was empty", outFile.exists() && outFile.length() > 15_000L)
    }
}
