package com.openstyle.mobile.ui.screens.onboarding

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.openstyle.mobile.AppContainer
import com.openstyle.mobile.asr.ChunkedTranscriber
import com.openstyle.mobile.audio.OnlineUtteranceDetector
import com.openstyle.mobile.data.prefs.UserSettings
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.model.ModelDownloader
import com.openstyle.mobile.model.ModelFamily
import com.openstyle.mobile.model.ModelInstallState
import com.openstyle.mobile.service.TranscriptionService
import com.openstyle.mobile.ui.components.CoralStopSquare
import com.openstyle.mobile.ui.components.EditorialButton
import com.openstyle.mobile.ui.components.EditorialButtonStyle
import com.openstyle.mobile.ui.components.EditorialCard
import com.openstyle.mobile.ui.components.EditorialProgressBar
import com.openstyle.mobile.ui.components.FiveDotMeter
import com.openstyle.mobile.ui.components.MonoEyebrow
import com.openstyle.mobile.ui.components.NeutralBadge
import com.openstyle.mobile.ui.components.OpenstyleBrandMark
import com.openstyle.mobile.ui.components.PassiveBadge
import com.openstyle.mobile.ui.components.formatDurationMs
import com.openstyle.mobile.ui.components.rememberOpenstyleHaptics
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import com.openstyle.mobile.ui.theme.SpaceGroteskFamily
import com.openstyle.mobile.ui.theme.UrbanistFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.max

enum class OnboardingStep {
    WELCOME,
    LANGUAGE,
    MODEL,
    PERMISSIONS,
    TRY_AND_READY,
}

private sealed interface VoiceTestState {
    data object Idle : VoiceTestState
    data class Recording(val elapsedMs: Long, val bars: List<Float>) : VoiceTestState
    data object Transcribing : VoiceTestState
    data class Success(val text: String, val wordCount: Int) : VoiceTestState
    data class Error(val message: String) : VoiceTestState
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    container: AppContainer,
    isReplay: Boolean = false,
    initialStep: OnboardingStep = OnboardingStep.WELCOME,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val colors = OpenstyleTheme.colors
    val haptics = rememberOpenstyleHaptics()
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by container.preferences.settingsFlow.collectAsState(
        initial = UserSettings(
            activeModelId = container.recommendedModelId,
            language = ModelCatalog.defaultLanguageForLocale(),
        ),
    )
    val installStates by container.modelDownloader.states.collectAsState()

    var currentStep by remember(initialStep) { mutableStateOf(initialStep) }
    var languageTouched by remember { mutableStateOf(false) }
    var showAllLanguages by remember { mutableStateOf(false) }
    var chooseOtherModel by remember { mutableStateOf(false) }

    val recommendedFamily = remember(container.totalRamBytes) {
        ModelCatalog.recommendedFamily(container.totalRamBytes)
    }
    var pickedFamilyId by remember(settings.activeModelId, recommendedFamily.id) {
        mutableStateOf(
            ModelCatalog.familyForSpecId(settings.activeModelId)?.id ?: recommendedFamily.id,
        )
    }

    var micGranted by remember { mutableStateOf(hasMicPermission(context)) }
    var micAskedOnce by remember { mutableStateOf(false) }
    var notifGranted by remember { mutableStateOf(hasNotifPermission(context)) }
    var notifAskedOnce by remember { mutableStateOf(false) }

    fun refreshPermissions() {
        micGranted = hasMicPermission(context)
        notifGranted = hasNotifPermission(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        micAskedOnce = true
        micGranted = granted || hasMicPermission(context)
        if (micGranted) haptics.confirm()
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notifAskedOnce = true
        notifGranted = granted || hasNotifPermission(context)
        if (notifGranted) haptics.confirm()
    }

    // Ephemeral in-memory voice tester state (never writes to Room DB or Biblioteca)
    var voiceTestState by remember { mutableStateOf<VoiceTestState>(VoiceTestState.Idle) }
    var voiceTestJob by remember { mutableStateOf<Job?>(null) }
    var stopVoiceTestRequested by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            stopVoiceTestRequested = true
            voiceTestJob?.cancel()
        }
    }

    fun finishOnboarding() {
        stopVoiceTestRequested = true
        voiceTestJob?.cancel()
        haptics.confirm()
        scope.launch {
            container.preferences.setOnboardingCompleted(true)
            onFinish()
        }
    }

    BackHandler(enabled = currentStep != OnboardingStep.WELCOME || isReplay) {
        when (currentStep) {
            OnboardingStep.WELCOME -> if (isReplay) onFinish()
            OnboardingStep.LANGUAGE -> currentStep = OnboardingStep.WELCOME
            OnboardingStep.MODEL -> currentStep = OnboardingStep.LANGUAGE
            OnboardingStep.PERMISSIONS -> currentStep = OnboardingStep.MODEL
            OnboardingStep.TRY_AND_READY -> {
                stopVoiceTestRequested = true
                currentStep = OnboardingStep.PERMISSIONS
            }
        }
    }

    val selectedFamily = remember(pickedFamilyId) {
        ModelCatalog.families.firstOrNull { it.id == pickedFamilyId } ?: recommendedFamily
    }
    val selectedSpec = remember(selectedFamily, settings.activeModelId, installStates) {
        ModelCatalog.effectiveSpecForFamily(selectedFamily, settings.activeModelId, installStates)
    }
    val selectedModelState = installStates[selectedSpec.id] ?: ModelInstallState.NotInstalled
    val anyInstalledAsr = remember(installStates) {
        ModelCatalog.asrModels.firstOrNull { installStates[it.id] is ModelInstallState.Installed }
    }
    val activeDownloadEntry = remember(installStates) {
        ModelCatalog.asrModels.firstNotNullOfOrNull { spec ->
            val st = installStates[spec.id]
            if (st is ModelInstallState.Downloading || st is ModelInstallState.Verifying || st is ModelInstallState.Failed) {
                spec to st
            } else {
                null
            }
        }
    }

    val osLocaleCode = remember { ModelCatalog.defaultLanguageForLocale() }
    val ramGb = container.totalRamBytes / (1024.0 * 1024.0 * 1024.0)
    val freeBytes = remember(installStates) { ModelDownloader.defaultAvailableBytes(container.modelsDir) }

    fun startEphemeralVoiceTest() {
        val modelSpec = ModelCatalog.findById(settings.activeModelId)
            ?.takeIf { installStates[it.id] is ModelInstallState.Installed }
            ?: anyInstalledAsr
            ?: return
        val modelFile = container.modelDownloader.fileFor(modelSpec)
        if (!modelFile.exists() || !micGranted) return

        stopVoiceTestRequested = false
        voiceTestJob?.cancel()
        voiceTestJob = scope.launch(Dispatchers.IO) {
            var audioRecord: AudioRecord? = null
            try {
                audioRecord = createPracticeAudioRecord()
                audioRecord.startRecording()
                val frameSamples = 320 // 20 ms at 16 kHz
                val frameBuf = ShortArray(frameSamples)
                val collected = ArrayList<Short>(16_000 * 6)
                var bars = List(24) { 0.12f }
                val startedNs = System.nanoTime()

                withContext(Dispatchers.Main) {
                    voiceTestState = VoiceTestState.Recording(0L, bars)
                }

                while (isActive && !stopVoiceTestRequested) {
                    val read = audioRecord.read(frameBuf, 0, frameSamples)
                    if (read > 0) {
                        for (i in 0 until read) collected.add(frameBuf[i])
                        val rmsDb = OnlineUtteranceDetector.computeRmsDb(
                            if (read == frameSamples) frameBuf else frameBuf.copyOf(read),
                        )
                        val bar = OnlineUtteranceDetector.rmsDbToBarHeight(rmsDb)
                        bars = bars.drop(1) + bar
                        val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
                        withContext(Dispatchers.Main) {
                            voiceTestState = VoiceTestState.Recording(elapsedMs, bars)
                        }
                        if (elapsedMs >= 12_000L) break
                    }
                }
                runCatching { audioRecord.stop() }
                runCatching { audioRecord.release() }
                audioRecord = null

                if (collected.size < 4_800) {
                    withContext(Dispatchers.Main) {
                        voiceTestState = VoiceTestState.Error("Fale por pelo menos 1 segundo para testar.")
                    }
                    return@launch
                }

                withContext(Dispatchers.Main) {
                    voiceTestState = VoiceTestState.Transcribing
                }

                val pcmFloat = FloatArray(collected.size) { collected[it] / 32768f }
                val langHint = settings.language.takeIf { it.isNotBlank() && it != "auto" }
                val text = container.asrEngineManager.withActiveJob { engine ->
                    val (_, loadMs) = engine.ensureAsrLoaded(modelFile, settings.threads)
                    container.asrEngineManager.markModelLoaded(modelFile, settings.threads, loadMs)
                    val res = engine.transcribe(
                        pcm = pcmFloat,
                        language = langHint,
                        cleanStyle = settings.cleanStyle,
                        wordTimestamps = false,
                    )
                    ChunkedTranscriber.collapseLoopRepeats(res.text.trim())
                }

                withContext(Dispatchers.Main) {
                    if (text.isBlank()) {
                        voiceTestState = VoiceTestState.Error("Nenhuma fala detectada. Tente falar um pouco mais perto do microfone.")
                    } else {
                        haptics.confirm()
                        val words = text.split(Regex("\\s+")).count { it.isNotBlank() }
                        voiceTestState = VoiceTestState.Success(text, words)
                    }
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    voiceTestState = VoiceTestState.Error(t.message ?: "Não foi possível testar o microfone.")
                }
            } finally {
                runCatching { audioRecord?.stop() }
                runCatching { audioRecord?.release() }
            }
        }
    }

    Scaffold(
        containerColor = colors.background,
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
                    .navigationBarsPadding(),
            ) {
                if (currentStep != OnboardingStep.WELCOME && currentStep != OnboardingStep.LANGUAGE && activeDownloadEntry != null) {
                    OnboardingDownloadFooter(
                        spec = activeDownloadEntry.first,
                        state = activeDownloadEntry.second,
                        onRetry = { TranscriptionService.startModelDownload(context, activeDownloadEntry.first.id) },
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = colors.border)

                when (currentStep) {
                    OnboardingStep.WELCOME -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (isReplay) {
                                    EditorialButton(
                                        text = "Fechar",
                                        onClick = onFinish,
                                        style = EditorialButtonStyle.OUTLINE,
                                        modifier = Modifier.weight(0.7f),
                                    )
                                }
                                EditorialButton(
                                    text = "Iniciar configuração",
                                    onClick = {
                                        haptics.tick()
                                        currentStep = OnboardingStep.LANGUAGE
                                    },
                                    style = EditorialButtonStyle.PRIMARY,
                                    modifier = Modifier.weight(1f),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    },
                                )
                            }
                            if (!isReplay && anyInstalledAsr != null && micGranted) {
                                Text(
                                    text = "Já configurado neste aparelho · Pular para a Biblioteca",
                                    fontFamily = UrbanistFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.5.sp,
                                    color = colors.mutedForeground,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { finishOnboarding() }
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    OnboardingStep.LANGUAGE -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            EditorialButton(
                                text = "Voltar",
                                onClick = { currentStep = OnboardingStep.WELCOME },
                                style = EditorialButtonStyle.OUTLINE,
                                modifier = Modifier.weight(0.72f),
                            )
                            EditorialButton(
                                text = "Continuar",
                                onClick = {
                                    haptics.tick()
                                    currentStep = OnboardingStep.MODEL
                                },
                                style = EditorialButtonStyle.PRIMARY,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    OnboardingStep.MODEL -> {
                        val needsDownload = selectedModelState is ModelInstallState.NotInstalled ||
                            selectedModelState is ModelInstallState.Failed
                        val enoughSpace = freeBytes >= selectedSpec.expectedSizeBytes + (256L * 1024L * 1024L)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                EditorialButton(
                                    text = "Voltar",
                                    onClick = { currentStep = OnboardingStep.LANGUAGE },
                                    style = EditorialButtonStyle.OUTLINE,
                                    modifier = Modifier.weight(0.65f),
                                )
                                EditorialButton(
                                    text = if (needsDownload) {
                                        "Baixar ${ModelCatalog.formatBytes(selectedSpec.expectedSizeBytes)} e continuar"
                                    } else {
                                        "Continuar"
                                    },
                                    onClick = {
                                        haptics.confirm()
                                        scope.launch { container.preferences.setActiveModelId(selectedSpec.id) }
                                        if (needsDownload) {
                                            if (!container.modelDownloader.isInstalled(ModelCatalog.ID_SILERO_VAD)) {
                                                TranscriptionService.startModelDownload(context, ModelCatalog.ID_SILERO_VAD)
                                            }
                                            TranscriptionService.startModelDownload(context, selectedSpec.id)
                                        }
                                        currentStep = OnboardingStep.PERMISSIONS
                                    },
                                    style = EditorialButtonStyle.PRIMARY,
                                    enabled = !needsDownload || enoughSpace,
                                    modifier = Modifier.weight(1.35f),
                                )
                            }
                            if (needsDownload && !isReplay) {
                                Text(
                                    text = "Decidir depois",
                                    fontFamily = UrbanistFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.5.sp,
                                    color = colors.mutedForeground,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { currentStep = OnboardingStep.PERMISSIONS }
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    OnboardingStep.PERMISSIONS -> {
                        val allGranted = micGranted && notifGranted
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                EditorialButton(
                                    text = "Voltar",
                                    onClick = { currentStep = OnboardingStep.MODEL },
                                    style = EditorialButtonStyle.OUTLINE,
                                    modifier = Modifier.weight(0.72f),
                                )
                                EditorialButton(
                                    text = "Continuar",
                                    onClick = {
                                        haptics.tick()
                                        currentStep = OnboardingStep.TRY_AND_READY
                                    },
                                    style = EditorialButtonStyle.PRIMARY,
                                    enabled = allGranted,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (!allGranted) {
                                Text(
                                    text = "Continuar sem estas permissões",
                                    fontFamily = UrbanistFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.5.sp,
                                    color = colors.mutedForeground,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { currentStep = OnboardingStep.TRY_AND_READY }
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    OnboardingStep.TRY_AND_READY -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            EditorialButton(
                                text = "Voltar",
                                onClick = {
                                    stopVoiceTestRequested = true
                                    currentStep = OnboardingStep.PERMISSIONS
                                },
                                style = EditorialButtonStyle.OUTLINE,
                                modifier = Modifier.weight(0.68f),
                            )
                            EditorialButton(
                                text = if (isReplay) "Salvar e fechar" else "Abrir o Openstyle",
                                onClick = { finishOnboarding() },
                                style = EditorialButtonStyle.PRIMARY,
                                modifier = Modifier.weight(1.32f),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 20.dp),
        ) {
            when (currentStep) {
                OnboardingStep.WELCOME -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OpenstyleBrandMark(size = 34.dp)
                        MonoEyebrow("OPENSTYLE · 100% LOCAL")
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                    Text(
                        text = "Você fala.\nO Openstyle escreve.",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 34.sp,
                        lineHeight = 38.sp,
                        letterSpacing = (-0.68).sp,
                        color = colors.foreground,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Grave conversas ao vivo mesmo com a tela bloqueada ou compartilhe áudios do WhatsApp. Tudo roda localmente no seu celular, sem nuvem.",
                        fontFamily = UrbanistFamily,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = colors.mutedForeground,
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                    EditorialCard(padding = PaddingValues(18.dp)) {
                        Text(
                            text = "A configuração leva cerca de 2 minutos",
                            fontFamily = UrbanistFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.5.sp,
                            color = colors.foreground,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        val steps = listOf(
                            "1. Escolha seu idioma" to "rápido",
                            "2. Configure o motor de voz local" to "no aparelho",
                            "3. Permita microfone e segundo plano" to "2 toques",
                            "4. Experimente uma vez" to "opcional",
                        )
                        steps.forEachIndexed { idx, (label, meta) ->
                            if (idx > 0) Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = UrbanistFamily,
                                    fontSize = 14.sp,
                                    color = colors.foreground,
                                )
                                Text(
                                    text = meta,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp,
                                    color = colors.mutedForeground,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Você pode mudar tudo depois em Modelos & Ajustes. Nada é baixado sem a sua permissão.",
                        fontFamily = UrbanistFamily,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = colors.mutedForeground,
                    )
                }

                OnboardingStep.LANGUAGE -> {
                    OnboardingStepHeader(stepIndex = 1, totalSteps = 4, label = "IDIOMA")
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Que idioma você fala?",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 28.sp,
                        lineHeight = 32.sp,
                        letterSpacing = (-0.56).sp,
                        color = colors.foreground,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Escolher seu idioma principal melhora a pontuação e termos locais. Se você alterna entre idiomas, use Detecção automática.",
                        fontFamily = UrbanistFamily,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = colors.mutedForeground,
                    )
                    Spacer(modifier = Modifier.height(20.dp))

                    val primaryCodes = remember { listOf("auto", "pt", "en", "es", "fr", "de", "it", "ja") }
                    val displayedLanguages = remember(showAllLanguages) {
                        if (showAllLanguages) {
                            ModelCatalog.supportedLanguages
                        } else {
                            ModelCatalog.supportedLanguages.filter { it.code in primaryCodes }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        displayedLanguages.forEach { lang ->
                            val selected = settings.language == lang.code
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) colors.foreground else colors.card)
                                    .border(
                                        1.dp,
                                        if (selected) colors.foreground else colors.border,
                                        RoundedCornerShape(999.dp),
                                    )
                                    .clickable {
                                        haptics.tick()
                                        languageTouched = true
                                        scope.launch { container.preferences.setLanguage(lang.code) }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                            ) {
                                Text(
                                    text = if (lang.code == "auto") "Detecção automática" else lang.label,
                                    fontFamily = UrbanistFamily,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    fontSize = 13.5.sp,
                                    color = if (selected) colors.background else colors.foreground,
                                )
                            }
                        }

                        if (!showAllLanguages) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(colors.secondary)
                                    .clickable {
                                        haptics.tick()
                                        showAllLanguages = true
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                            ) {
                                Text(
                                    text = "Ver todos",
                                    fontFamily = UrbanistFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.5.sp,
                                    color = colors.mutedForeground,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    val note = when {
                        !languageTouched && osLocaleCode != "auto" && settings.language == osLocaleCode ->
                            "O idioma do seu celular é ${ModelCatalog.languageLabel(osLocaleCode)}. Nós o selecionamos."
                        settings.language == "auto" ->
                            "A detecção automática está ativa. O Openstyle identifica o idioma de cada trecho."
                        else ->
                            "Idioma selecionado: ${ModelCatalog.languageLabel(settings.language)}."
                    }
                    Text(
                        text = note,
                        fontFamily = UrbanistFamily,
                        fontSize = 13.sp,
                        color = colors.mutedForeground,
                    )
                }

                OnboardingStep.MODEL -> {
                    OnboardingStepHeader(stepIndex = 2, totalSteps = 4, label = "COMO O OPENSTYLE OUVE")
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Recomendado para o seu celular",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 28.sp,
                        lineHeight = 32.sp,
                        letterSpacing = (-0.56).sp,
                        color = colors.foreground,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = String.format(
                            Locale.US,
                            "Detectamos %.1f GB de RAM · O modelo roda 100%% offline e privado neste aparelho.",
                            ramGb,
                        ),
                        fontFamily = UrbanistFamily,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = colors.mutedForeground,
                    )
                    Spacer(modifier = Modifier.height(18.dp))

                    val familiesToDisplay = if (chooseOtherModel) ModelCatalog.families else listOf(selectedFamily)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        familiesToDisplay.forEach { family ->
                            val spec = ModelCatalog.effectiveSpecForFamily(family, settings.activeModelId, installStates)
                            val st = installStates[spec.id] ?: ModelInstallState.NotInstalled
                            val isPicked = family.id == selectedFamily.id
                            val isRec = family.id == recommendedFamily.id

                            EditorialCard(
                                highlighted = isPicked,
                                onClick = {
                                    haptics.tick()
                                    pickedFamilyId = family.id
                                },
                                padding = PaddingValues(16.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (isRec) {
                                            PassiveBadge("RECOMENDADO", showDot = true)
                                        } else {
                                            NeutralBadge(family.badge)
                                        }
                                        NeutralBadge(ModelCatalog.formatBytes(spec.expectedSizeBytes))
                                    }
                                    if (st is ModelInstallState.Installed) {
                                        PassiveBadge("INSTALADO")
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = family.title,
                                    fontFamily = SpaceGroteskFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 21.sp,
                                    color = colors.foreground,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = family.description,
                                    fontFamily = UrbanistFamily,
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.sp,
                                    color = colors.mutedForeground,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        MonoEyebrow("QUALIDADE")
                                        FiveDotMeter(filled = spec.qualityDots)
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        MonoEyebrow("VELOCIDADE")
                                        FiveDotMeter(filled = spec.speedDots)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (chooseOtherModel) "Mostrar apenas o recomendado" else "Escolher outro modelo",
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = colors.accentPassiveInk,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                haptics.tick()
                                chooseOtherModel = !chooseOtherModel
                            }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                    )

                    val needsDownload = selectedModelState is ModelInstallState.NotInstalled ||
                        selectedModelState is ModelInstallState.Failed
                    val neededWithMargin = selectedSpec.expectedSizeBytes + (256L * 1024L * 1024L)
                    if (needsDownload && freeBytes < neededWithMargin) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.destructive.copy(alpha = 0.10f))
                                .padding(12.dp),
                        ) {
                            Text(
                                text = "Espaço insuficiente no aparelho. Precisa de ${ModelCatalog.formatBytes(neededWithMargin)}, disponíveis ${ModelCatalog.formatBytes(freeBytes)}.",
                                fontFamily = UrbanistFamily,
                                fontSize = 13.sp,
                                color = colors.destructive,
                            )
                        }
                    }
                }

                OnboardingStep.PERMISSIONS -> {
                    OnboardingStepHeader(stepIndex = 3, totalSteps = 4, label = "PERMITIR NO ANDROID")
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Permita no seu Android",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 28.sp,
                        lineHeight = 32.sp,
                        letterSpacing = (-0.56).sp,
                        color = colors.foreground,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "O sistema pede confirmação para cada item. Explicamos o motivo antes. Você pode pular e ativar depois.",
                        fontFamily = UrbanistFamily,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = colors.mutedForeground,
                    )
                    Spacer(modifier = Modifier.height(18.dp))

                    OnboardingPermissionCard(
                        icon = Icons.Outlined.Mic,
                        title = "Microfone",
                        description = "Para ouvir sua voz e transcrever ao vivo no aparelho.",
                        granted = micGranted,
                        showSettingsLink = micAskedOnce && !micGranted,
                        onAllow = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onOpenSettings = { openAppSettings(context) },
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OnboardingPermissionCard(
                        icon = Icons.Outlined.Notifications,
                        title = "Notificações em 2º plano",
                        description = "Para manter a transcrição ativa com a tela bloqueada e avisar quando áudios longos terminarem.",
                        granted = notifGranted,
                        showSettingsLink = notifAskedOnce && !notifGranted,
                        onAllow = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onOpenSettings = { openAppSettings(context) },
                    )
                }

                OnboardingStep.TRY_AND_READY -> {
                    OnboardingStepHeader(stepIndex = 4, totalSteps = 4, label = "PRONTO PARA USAR")
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Tudo pronto para transcrever",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 28.sp,
                        lineHeight = 32.sp,
                        letterSpacing = (-0.56).sp,
                        color = colors.foreground,
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PassiveBadge(ModelCatalog.languageLabel(settings.language))
                        if (anyInstalledAsr != null) {
                            PassiveBadge(selectedSpec.shortLabel, showDot = true)
                        } else if (activeDownloadEntry != null) {
                            NeutralBadge("BAIXANDO MODELO...")
                        } else {
                            NeutralBadge("MODELO PENDENTE")
                        }
                        if (micGranted) {
                            PassiveBadge("MICROFONE ATIVO")
                        } else {
                            NeutralBadge("MICROFONE DESLIGADO")
                        }
                        NeutralBadge("100% LOCAL")
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Ephemeral practice card ("Experimente uma vez") — zero Room DB pollution
                    EditorialCard(
                        highlighted = voiceTestState is VoiceTestState.Success,
                        liveHighlighted = voiceTestState is VoiceTestState.Recording,
                        padding = PaddingValues(16.dp),
                    ) {
                        MonoEyebrow(
                            text = "TESTE RÁPIDO OPCIONAL · NÃO SALVA NA BIBLIOTECA",
                            color = if (voiceTestState is VoiceTestState.Recording) colors.live else colors.mutedForeground,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Experimente uma vez",
                            fontFamily = SpaceGroteskFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 20.sp,
                            color = colors.foreground,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.background)
                                .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                                .padding(12.dp),
                        ) {
                            Text(
                                text = "“Bom dia! O Openstyle já está transcrevendo minha voz localmente.”",
                                fontFamily = UrbanistFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = colors.foreground,
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        when {
                            !micGranted -> {
                                Text(
                                    text = "Conceda acesso ao microfone se quiser testar sua voz agora.",
                                    fontFamily = UrbanistFamily,
                                    fontSize = 13.sp,
                                    color = colors.mutedForeground,
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                EditorialButton(
                                    text = "Permitir microfone",
                                    onClick = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    style = EditorialButtonStyle.OUTLINE,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            anyInstalledAsr == null && activeDownloadEntry != null -> {
                                Text(
                                    text = "Seu modelo de voz está baixando em segundo plano. Você já pode abrir o app ou aguardar aqui para testar.",
                                    fontFamily = UrbanistFamily,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = colors.mutedForeground,
                                )
                            }

                            anyInstalledAsr == null -> {
                                Text(
                                    text = "Nenhum modelo instalado ainda. Você pode baixar quando quiser na aba Modelos.",
                                    fontFamily = UrbanistFamily,
                                    fontSize = 13.sp,
                                    color = colors.mutedForeground,
                                )
                            }

                            else -> {
                                when (val st = voiceTestState) {
                                    is VoiceTestState.Recording -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(34.dp),
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            st.bars.forEach { amp ->
                                                val frac = amp.coerceIn(0.10f, 1.0f)
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height((32f * frac).dp)
                                                        .clip(RoundedCornerShape(999.dp))
                                                        .background(if (frac > 0.16f) colors.live else colors.border),
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        EditorialButton(
                                            text = "Parar e transcrever · ${formatDurationMs(st.elapsedMs)}",
                                            onClick = {
                                                haptics.confirm()
                                                stopVoiceTestRequested = true
                                            },
                                            style = EditorialButtonStyle.PRIMARY,
                                            modifier = Modifier.fillMaxWidth(),
                                            leadingIcon = {
                                                CoralStopSquare()
                                            },
                                        )
                                    }

                                    is VoiceTestState.Transcribing -> {
                                        MonoEyebrow("TRANSCREVENDO LOCALMENTE...", color = colors.accentPassiveInk)
                                        Spacer(modifier = Modifier.height(8.dp))
                                        EditorialProgressBar(progress = 0.72f)
                                    }

                                    is VoiceTestState.Success -> {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(colors.accentPassiveBg)
                                                .border(1.dp, colors.accentPassiveBorder, RoundedCornerShape(8.dp))
                                                .padding(12.dp),
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                MonoEyebrow(
                                                    text = "✓ FUNCIONOU · ${st.wordCount} ${if (st.wordCount == 1) "PALAVRA" else "PALAVRAS"}",
                                                    color = colors.accentPassiveInk,
                                                )
                                                Text(
                                                    text = st.text,
                                                    fontFamily = UrbanistFamily,
                                                    fontSize = 14.5.sp,
                                                    lineHeight = 21.sp,
                                                    color = colors.foreground,
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(10.dp))
                                        EditorialButton(
                                            text = "Testar outra frase",
                                            onClick = {
                                                haptics.confirm()
                                                startEphemeralVoiceTest()
                                            },
                                            style = EditorialButtonStyle.OUTLINE,
                                            modifier = Modifier.fillMaxWidth(),
                                            leadingIcon = {
                                                Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(17.dp))
                                            },
                                        )
                                    }

                                    is VoiceTestState.Error -> {
                                        Text(
                                            text = st.message,
                                            fontFamily = UrbanistFamily,
                                            fontSize = 13.sp,
                                            color = colors.destructive,
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        EditorialButton(
                                            text = "Tentar novamente",
                                            onClick = {
                                                haptics.confirm()
                                                startEphemeralVoiceTest()
                                            },
                                            style = EditorialButtonStyle.OUTLINE,
                                            modifier = Modifier.fillMaxWidth(),
                                            leadingIcon = {
                                                Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(17.dp))
                                            },
                                        )
                                    }

                                    VoiceTestState.Idle -> {
                                        EditorialButton(
                                            text = "Testar minha voz",
                                            onClick = {
                                                haptics.confirm()
                                                startEphemeralVoiceTest()
                                            },
                                            style = EditorialButtonStyle.OUTLINE,
                                            modifier = Modifier.fillMaxWidth(),
                                            leadingIcon = {
                                                Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(17.dp))
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingStepHeader(
    stepIndex: Int,
    totalSteps: Int,
    label: String,
) {
    val colors = OpenstyleTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 1..totalSteps) {
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (i <= stepIndex) colors.foreground else colors.border),
                )
            }
        }
        MonoEyebrow("PASSO $stepIndex DE $totalSteps · $label")
    }
}

@Composable
private fun OnboardingPermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    showSettingsLink: Boolean,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    EditorialCard(
        highlighted = granted,
        padding = PaddingValues(15.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (granted) colors.accentPassiveBg else colors.background)
                    .border(
                        1.dp,
                        if (granted) colors.accentPassiveBorder else colors.border,
                        RoundedCornerShape(9.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) colors.accentPassiveInk else colors.mutedForeground,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = UrbanistFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp,
                    color = colors.foreground,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    fontFamily = UrbanistFamily,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.mutedForeground,
                )
                if (showSettingsLink) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Abrir Ajustes do App",
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = colors.accentPassiveInk,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenSettings)
                            .padding(vertical = 2.dp),
                    )
                }
            }
            if (granted) {
                PassiveBadge("CONCEDIDO", showDot = true)
            } else {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.primary)
                        .clickable(onClick = onAllow)
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "Permitir",
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = colors.primaryForeground,
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingDownloadFooter(
    spec: com.openstyle.mobile.model.ModelSpec,
    state: ModelInstallState,
    onRetry: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.card)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        when (state) {
            is ModelInstallState.Downloading -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Baixando ${spec.title} · ${(state.progress * 100).toInt()}%",
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp,
                        color = colors.foreground,
                    )
                    if (state.bytesPerSec > 0L) {
                        Text(
                            text = "${ModelCatalog.formatBytes(state.bytesPerSec)}/s",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            color = colors.accentPassiveInk,
                        )
                    }
                }
                EditorialProgressBar(progress = state.progress)
            }

            is ModelInstallState.Verifying -> {
                MonoEyebrow("VERIFICANDO INTEGRIDADE DO MODELO...", color = colors.accentPassiveInk)
                EditorialProgressBar(progress = 1f)
            }

            is ModelInstallState.Failed -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.message,
                        fontFamily = UrbanistFamily,
                        fontSize = 12.sp,
                        color = colors.destructive,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Tentar de novo",
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = colors.accentPassiveInk,
                        modifier = Modifier.clickable(onClick = onRetry),
                    )
                }
            }

            else -> Unit
        }
    }
}

private fun hasMicPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private fun hasNotifPermission(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

@SuppressLint("MissingPermission")
private fun createPracticeAudioRecord(): AudioRecord {
    val sampleRate = 16_000
    val minBuf = AudioRecord.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
    ).coerceAtLeast(320 * 4)
    val bufBytes = max(minBuf * 2, sampleRate * 2)
    val preferred = AudioRecord(
        MediaRecorder.AudioSource.VOICE_RECOGNITION,
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        bufBytes,
    )
    if (preferred.state == AudioRecord.STATE_INITIALIZED) return preferred
    preferred.release()
    val fallback = AudioRecord(
        MediaRecorder.AudioSource.MIC,
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        bufBytes,
    )
    if (fallback.state != AudioRecord.STATE_INITIALIZED) {
        fallback.release()
        throw IllegalStateException("Não foi possível iniciar o microfone.")
    }
    return fallback
}
