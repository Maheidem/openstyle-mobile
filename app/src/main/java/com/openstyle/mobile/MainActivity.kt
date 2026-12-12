package com.openstyle.mobile

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val assetsState = mutableStateOf<DiscoveredAssets?>(null)
    private val selectedModelState = mutableStateOf<File?>(null)
    private val selectedAudioState = mutableStateOf<File?>(null)
    private val selectedLangState = mutableStateOf("pt")
    private val cleanStyleState = mutableStateOf(true)
    private val threadsState = mutableIntStateOf(4)
    private val wordTimestampsState = mutableStateOf(true)
    private val vadGateState = mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialAssets = BenchmarkRunner.discoverAssets(this)
        assetsState.value = initialAssets
        selectedModelState.value = initialAssets.asrModels.firstOrNull()
        selectedAudioState.value = initialAssets.audioFiles.firstOrNull()

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val liveState by BenchmarkService.state.collectAsState()
                    LaunchedEffect(liveState.isRunning) {
                        if (liveState.isRunning) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }

                    val assets = assetsState.value ?: initialAssets
                    Phase0BenchmarkScreen(
                        assets = assets,
                        selectedModel = selectedModelState.value,
                        selectedAudio = selectedAudioState.value,
                        selectedLanguage = selectedLangState.value,
                        cleanStyle = cleanStyleState.value,
                        threads = threadsState.intValue,
                        wordTimestamps = wordTimestampsState.value,
                        vadGate = vadGateState.value,
                        liveState = liveState,
                        onSelectModel = { selectedModelState.value = it },
                        onSelectAudio = { selectedAudioState.value = it },
                        onSelectLang = { selectedLangState.value = it },
                        onToggleClean = { cleanStyleState.value = it },
                        onSelectThreads = { threadsState.intValue = it },
                        onToggleTimestamps = { wordTimestampsState.value = it },
                        onToggleVad = { vadGateState.value = it },
                        onRefresh = {
                            val refreshed = BenchmarkRunner.discoverAssets(this)
                            assetsState.value = refreshed
                            selectedModelState.value = selectedModelState.value
                                ?.takeIf { it.exists() } ?: refreshed.asrModels.firstOrNull()
                            selectedAudioState.value = selectedAudioState.value
                                ?.takeIf { it.exists() } ?: refreshed.audioFiles.firstOrNull()
                        },
                        onRun = { model, audio ->
                            BenchmarkService.start(
                                context = this,
                                modelName = model.name,
                                audioName = audio.name,
                                language = selectedLangState.value,
                                cleanStyle = cleanStyleState.value,
                                threads = threadsState.intValue,
                                wordTimestamps = wordTimestampsState.value,
                                vadGate = vadGateState.value,
                            )
                        },
                    )
                }
            }
        }

        handleBenchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleBenchIntent(intent)
    }

    private fun handleBenchIntent(intent: Intent?) {
        val modelName = intent?.getStringExtra(BenchmarkService.EXTRA_MODEL)
            ?.takeIf { it.isNotBlank() } ?: return
        val audioName = intent.getStringExtra(BenchmarkService.EXTRA_AUDIO)
            ?.takeIf { it.isNotBlank() } ?: return
        val refreshed = BenchmarkRunner.discoverAssets(this)
        assetsState.value = refreshed
        selectedModelState.value = refreshed.asrModels.firstOrNull { it.name == modelName }
            ?: File(refreshed.modelsDir, modelName)
        selectedAudioState.value = refreshed.audioFiles.firstOrNull { it.name == audioName }
            ?: File(refreshed.audioDir, audioName)

        val language = intent.getStringExtra(BenchmarkService.EXTRA_LANG) ?: "pt"
        val clean = (intent.getStringExtra(BenchmarkService.EXTRA_STYLE) ?: "clean") != "verbatim"
        val threads = intent.getIntExtra(BenchmarkService.EXTRA_THREADS, 4)
        val timestamps = intent.getBooleanExtra(BenchmarkService.EXTRA_TIMESTAMPS, true)
        val vad = intent.getBooleanExtra(BenchmarkService.EXTRA_VAD, true)
        val outName = intent.getStringExtra(BenchmarkService.EXTRA_OUT)

        selectedLangState.value = language
        cleanStyleState.value = clean
        threadsState.intValue = threads
        wordTimestampsState.value = timestamps
        vadGateState.value = vad

        BenchmarkService.start(
            context = this,
            modelName = modelName,
            audioName = audioName,
            language = language,
            cleanStyle = clean,
            threads = threads,
            wordTimestamps = timestamps,
            vadGate = vad,
            outFileName = outName,
        )
    }
}

@Composable
private fun Phase0BenchmarkScreen(
    assets: DiscoveredAssets,
    selectedModel: File?,
    selectedAudio: File?,
    selectedLanguage: String,
    cleanStyle: Boolean,
    threads: Int,
    wordTimestamps: Boolean,
    vadGate: Boolean,
    liveState: BenchmarkLiveState,
    onSelectModel: (File) -> Unit,
    onSelectAudio: (File) -> Unit,
    onSelectLang: (String) -> Unit,
    onToggleClean: (Boolean) -> Unit,
    onSelectThreads: (Int) -> Unit,
    onToggleTimestamps: (Boolean) -> Unit,
    onToggleVad: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onRun: (File, File) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val libVersion = remember {
        try {
            EngineHolder.engine.libraryVersion()
        } catch (t: Throwable) {
            "JNI load error: ${t.message}"
        }
    }
    var showWords by remember { mutableStateOf(false) }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Openstyle Mobile — Phase 0 Benchmark",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Engine: transcribe.cpp $libVersion",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !liveState.isRunning,
                ) {
                    Text("Refresh Assets")
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            EngineHolder.engine.unloadAsr()
                            EngineHolder.engine.unloadVad()
                            BenchmarkService.setStatus("Models unloaded from RAM")
                        }
                    },
                    enabled = !liveState.isRunning,
                ) {
                    Text("Unload RAM")
                }
            }

            Card(colors = CardDefaults.cardColors()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("ASR Model (GGUF in files/models)", fontWeight = FontWeight.SemiBold)
                    if (assets.asrModels.isEmpty()) {
                        Text(
                            "No GGUF models found in ${assets.modelsDir.absolutePath}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            assets.asrModels.forEach { file ->
                                FilterChip(
                                    selected = selectedModel == file,
                                    onClick = { if (!liveState.isRunning) onSelectModel(file) },
                                    label = { Text(file.name) },
                                )
                            }
                        }
                    }

                    Text(
                        text = "Silero VAD: ${assets.vadModel?.name ?: "Not found (energy gate only)"}",
                        style = MaterialTheme.typography.bodySmall,
                    )

                    HorizontalDivider()

                    Text("Audio (16 kHz WAV in files/bench_audio)", fontWeight = FontWeight.SemiBold)
                    if (assets.audioFiles.isEmpty()) {
                        Text(
                            "No WAV files found in ${assets.audioDir.absolutePath}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            assets.audioFiles.forEach { file ->
                                FilterChip(
                                    selected = selectedAudio == file,
                                    onClick = { if (!liveState.isRunning) onSelectAudio(file) },
                                    label = { Text(file.name) },
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    Text("Language / Threads", fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("pt", "en", "auto").forEach { lang ->
                            FilterChip(
                                selected = selectedLanguage == lang,
                                onClick = { if (!liveState.isRunning) onSelectLang(lang) },
                                label = { Text(lang.uppercase(Locale.US)) },
                            )
                        }
                        listOf(2, 4, 6).forEach { t ->
                            FilterChip(
                                selected = threads == t,
                                onClick = { if (!liveState.isRunning) onSelectThreads(t) },
                                label = { Text("${t}T") },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Clean style (vs verbatim)")
                        Switch(
                            checked = cleanStyle,
                            onCheckedChange = { if (!liveState.isRunning) onToggleClean(it) },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Native 10 ms Word Timestamps")
                        Switch(
                            checked = wordTimestamps,
                            onCheckedChange = { if (!liveState.isRunning) onToggleTimestamps(it) },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Silero VAD v6.2 Pre-ASR Gate")
                        Switch(
                            checked = vadGate,
                            onCheckedChange = { if (!liveState.isRunning) onToggleVad(it) },
                        )
                    }

                    Button(
                        onClick = {
                            if (selectedModel != null && selectedAudio != null) {
                                onRun(selectedModel, selectedAudio)
                            }
                        },
                        enabled = !liveState.isRunning && selectedModel != null && selectedAudio != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (liveState.isRunning) "Running (ForegroundService)..." else "Run Benchmark")
                    }
                }
            }

            Text(
                text = "Status: ${liveState.statusText}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )

            liveState.errorText?.let { err ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    SelectionContainer {
                        Text(
                            text = err,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }

            liveState.lastResult?.let { res ->
                val s = res.summary
                val m = res.memory
                Card {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("Benchmark Metrics", fontWeight = FontWeight.Bold)
                        Text(
                            text = String.format(
                                Locale.US,
                                "Arch: %s / %s (%s)\n" +
                                    "Audio: %.2f s | Load: %d ms | Tx Wall: %d ms | RTF: %.3fx\n" +
                                    "Chunks: %d total (%d ok, %d vadSkip, %d silSkip)\n" +
                                    "RAM Total PSS: %.1f MB | Native PSS: %.1f MB | VmHWM: %.1f MB\n" +
                                    "Words: %d | Report: %s",
                                s.modelInfo.arch,
                                s.modelInfo.variant,
                                s.modelInfo.backend,
                                s.audioDurationMs / 1000.0,
                                s.modelLoadWallMs,
                                s.transcriptionWallMs,
                                s.rtf,
                                s.totalSegments,
                                s.transcribedSegments,
                                s.vadSkippedSegments,
                                s.silenceSkippedSegments,
                                m.totalPssKb / 1024.0,
                                m.nativePssKb / 1024.0,
                                m.vmHwmKb / 1024.0,
                                s.words.size,
                                res.jsonReportFile.name,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                        )

                        HorizontalDivider()
                        Text("Transcript", fontWeight = FontWeight.SemiBold)
                        SelectionContainer {
                            Text(
                                text = s.fullText.ifEmpty { "(empty)" },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }

                        HorizontalDivider()
                        Text("Chunks (${s.chunks.size})", fontWeight = FontWeight.SemiBold)
                        s.chunks.forEach { c ->
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "#%d [%.2f-%.2fs] %s (%d ms, enc=%.0f dec=%.0f): %s",
                                    c.index,
                                    c.startMs / 1000.0,
                                    c.endMs / 1000.0,
                                    c.status.name,
                                    c.wallMs,
                                    c.encodeMs,
                                    c.decodeMs,
                                    c.skippedReason ?: c.text.take(120),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                            )
                        }

                        if (s.words.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedButton(onClick = { showWords = !showWords }) {
                                Text(if (showWords) "Hide Word Timestamps" else "Show Word Timestamps (${s.words.size})")
                            }
                            if (showWords) {
                                SelectionContainer {
                                    Text(
                                        text = s.words.take(120).joinToString("\n") { w ->
                                            "[${w.t0Ms}..${w.t1Ms} ms] ${w.text}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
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
