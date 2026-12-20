package com.openstyle.mobile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.openstyle.mobile.data.db.TranscriptionSource
import com.openstyle.mobile.data.db.TranscriptionStatus
import com.openstyle.mobile.data.prefs.ThemeMode
import com.openstyle.mobile.data.prefs.UserSettings
import com.openstyle.mobile.ime.OpenstyleVoiceImeService
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.service.TranscriptionService
import com.openstyle.mobile.ui.screens.detail.TranscriptDetailScreen
import com.openstyle.mobile.ui.screens.library.LibraryScreen
import com.openstyle.mobile.ui.screens.models.ModelsSettingsScreen
import com.openstyle.mobile.ui.screens.onboarding.OnboardingScreen
import com.openstyle.mobile.ui.screens.record.LiveRecordingScreen
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import com.openstyle.mobile.widget.RecordLaunchContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {
    private val pendingNavigationRoute = mutableStateOf<String?>(null)
    private val pendingSeekMs = mutableLongStateOf(-1L)
    private val pendingRecordShortcut = mutableStateOf(false)
    private val pendingImportShortcut = mutableStateOf(false)
    private val pendingMicPermissionOnly = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as OpenstyleApp).container

        handleIncomingIntent(intent, container)

        setContent {
            val settingsState by container.preferences.settingsFlow.collectAsState(initial = null)
            val settings = settingsState

            if (settings == null) {
                OpenstyleTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(OpenstyleTheme.colors.background),
                    )
                }
                return@setContent
            }

            OpenstyleTheme(themeMode = settings.themeMode) {
                val navController = rememberNavController()
                val routeTarget by pendingNavigationRoute
                var pendingUndoDeleteIds by remember { mutableStateOf<List<String>>(emptyList()) }
                val startDestination = remember {
                    if (settings.onboardingCompleted) "library" else "onboarding?replay=false"
                }

                LaunchedEffect(routeTarget) {
                    val target = routeTarget ?: return@LaunchedEffect
                    pendingNavigationRoute.value = null
                    if (target == "library") {
                        if (!navController.popBackStack("library", inclusive = false)) {
                            navController.navigate("library") {
                                launchSingleTop = true
                            }
                        }
                    } else {
                        navController.navigate(target) {
                            launchSingleTop = true
                        }
                    }
                }

                val openDocLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        importContentUri(
                            uri = uri,
                            source = TranscriptionSource.IMPORT,
                            container = container,
                        )
                    }
                }

                val micPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) { grants ->
                    val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
                        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (micOk) {
                        startLiveSession(container)
                    }
                }

                val triggerRecordFlow: () -> Unit = {
                    val hasModel = container.modelDownloader.installedAsrModels().isNotEmpty()
                    if (!hasModel) {
                        navController.navigate("models") { launchSingleTop = true }
                    } else {
                        val hasMic = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) {
                            startLiveSession(container)
                        } else {
                            val perms = buildList {
                                add(Manifest.permission.RECORD_AUDIO)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }.toTypedArray()
                            micPermissionLauncher.launch(perms)
                        }
                    }
                }

                val recordShortcutFlag by pendingRecordShortcut
                LaunchedEffect(recordShortcutFlag) {
                    if (recordShortcutFlag) {
                        pendingRecordShortcut.value = false
                        triggerRecordFlow()
                    }
                }

                val voiceImeMicPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { /* User can now return directly to Openstyle Voz keyboard */ }

                val micPermissionOnlyFlag by pendingMicPermissionOnly
                LaunchedEffect(micPermissionOnlyFlag) {
                    if (micPermissionOnlyFlag) {
                        pendingMicPermissionOnly.value = false
                        val hasMic = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!hasMic) {
                            voiceImeMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                }

                val importShortcutFlag by pendingImportShortcut
                LaunchedEffect(importShortcutFlag) {
                    if (importShortcutFlag) {
                        pendingImportShortcut.value = false
                        if (container.modelDownloader.installedAsrModels().isNotEmpty()) {
                            openDocLauncher.launch(arrayOf("audio/*", "application/ogg", "application/opus"))
                        } else {
                            navController.navigate("models") { launchSingleTop = true }
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                ) {
                    composable(
                        route = "onboarding?replay={replay}",
                        arguments = listOf(
                            navArgument("replay") {
                                type = NavType.BoolType
                                defaultValue = false
                            },
                        ),
                    ) { entry ->
                        val isReplay = entry.arguments?.getBoolean("replay") ?: false
                        OnboardingScreen(
                            container = container,
                            isReplay = isReplay,
                            onFinish = {
                                if (isReplay) {
                                    if (!navController.popBackStack()) {
                                        navController.navigate("library") {
                                            popUpTo("onboarding?replay={replay}") { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    }
                                } else {
                                    navController.navigate("library") {
                                        popUpTo("onboarding?replay={replay}") { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            },
                        )
                    }

                    composable("library") {
                        LibraryScreen(
                            container = container,
                            pendingUndoDeleteIds = pendingUndoDeleteIds,
                            onConsumePendingUndo = { pendingUndoDeleteIds = emptyList() },
                            onStartRecord = triggerRecordFlow,
                            onImportAudio = {
                                openDocLauncher.launch(arrayOf("audio/*", "application/ogg", "application/opus"))
                            },
                            onOpenDetail = { id, searchQuery ->
                                pendingSeekMs.longValue = -1L
                                val route = if (searchQuery.isBlank()) {
                                    "detail/$id"
                                } else {
                                    "detail/$id?q=${Uri.encode(searchQuery)}"
                                }
                                navController.navigate(route)
                            },
                            onOpenModels = {
                                navController.navigate("models")
                            },
                        )
                    }

                    composable(
                        route = "record/{id}",
                        arguments = listOf(navArgument("id") { type = NavType.StringType }),
                    ) { entry ->
                        val id = entry.arguments?.getString("id") ?: return@composable
                        LiveRecordingScreen(
                            container = container,
                            transcriptionId = id,
                            onKeepInBackground = {
                                if (!navController.popBackStack("library", inclusive = false)) {
                                    navController.navigate("library") { launchSingleTop = true }
                                }
                            },
                            onFinishedNavigateToDetail = { finishedId ->
                                navController.navigate("detail/$finishedId") {
                                    popUpTo("library") { inclusive = false }
                                    launchSingleTop = true
                                }
                            },
                        )
                    }

                    composable(
                        route = "detail/{id}?q={q}",
                        arguments = listOf(
                            navArgument("id") { type = NavType.StringType },
                            navArgument("q") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                    ) { entry ->
                        val id = entry.arguments?.getString("id") ?: return@composable
                        val initialQuery = entry.arguments?.getString("q").orEmpty()
                        TranscriptDetailScreen(
                            container = container,
                            transcriptionId = id,
                            initialSeekMs = pendingSeekMs.longValue,
                            initialSearchQuery = initialQuery,
                            onBack = {
                                if (!navController.popBackStack()) {
                                    navController.navigate("library")
                                }
                            },
                            onDeleted = { deletedId ->
                                pendingUndoDeleteIds = listOf(deletedId)
                                if (!navController.popBackStack()) {
                                    navController.navigate("library")
                                }
                            },
                        )
                    }

                    composable("models") {
                        ModelsSettingsScreen(
                            container = container,
                            onBack = {
                                if (!navController.popBackStack()) {
                                    navController.navigate("library")
                                }
                            },
                            onOpenOnboarding = {
                                navController.navigate("onboarding?replay=true") {
                                    launchSingleTop = true
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val container = (application as OpenstyleApp).container
        handleIncomingIntent(intent, container)
    }

    private fun handleIncomingIntent(intent: Intent?, container: AppContainer) {
        if (intent == null) return

        if (BuildConfig.DEBUG) {
            intent.getStringExtra(EXTRA_THEME)?.let { themeWire ->
                lifecycleScope.launch {
                    container.preferences.setThemeMode(ThemeMode.fromWire(themeWire))
                }
            }
        }

        val seekExtra = intent.getLongExtra(EXTRA_SEEK_MS, -1L)
        if (seekExtra >= 0L) {
            pendingSeekMs.longValue = seekExtra
        }

        // Launcher long-press App Shortcuts, Home-screen Widget, and Quick Settings Tile
        if (intent.action == ACTION_SHORTCUT_RECORD || RecordLaunchContract.isAutoStartRecordIntent(intent)) {
            intent.action = Intent.ACTION_MAIN
            intent.removeExtra(RecordLaunchContract.EXTRA_AUTO_START_RECORDING)
            pendingRecordShortcut.value = true
            return
        }
        if (intent.action == ACTION_SHORTCUT_IMPORT) {
            intent.action = Intent.ACTION_MAIN
            pendingImportShortcut.value = true
            return
        }
        if (intent.getBooleanExtra(OpenstyleVoiceImeService.EXTRA_OPEN_MODELS, false)) {
            intent.removeExtra(OpenstyleVoiceImeService.EXTRA_OPEN_MODELS)
            pendingNavigationRoute.value = "models"
            return
        }
        if (intent.getBooleanExtra(OpenstyleVoiceImeService.EXTRA_REQUEST_MIC_PERMISSION, false)) {
            intent.removeExtra(OpenstyleVoiceImeService.EXTRA_REQUEST_MIC_PERMISSION)
            pendingMicPermissionOnly.value = true
            return
        }

        // Standard Android Share Sheet (WhatsApp, Telegram, Files, Voice Recorder)
        if (intent.action == Intent.ACTION_SEND) {
            val sharedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            } ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri

            if (sharedUri != null) {
                importContentUri(
                    uri = sharedUri,
                    source = TranscriptionSource.SHARE,
                    container = container,
                )
                return
            }
        }

        // Debug-only local file import & live start hooks (used by deterministic E2E verification)
        if (BuildConfig.DEBUG) {
            val localImportPath = intent.getStringExtra(EXTRA_IMPORT_PATH)?.takeIf { it.isNotBlank() }
            if (localImportPath != null) {
                val source = intent.getStringExtra(EXTRA_SOURCE) ?: TranscriptionSource.IMPORT
                val customTitle = intent.getStringExtra(EXTRA_TITLE)
                importLocalFile(
                    sourceFile = File(localImportPath),
                    source = source,
                    customTitle = customTitle,
                    container = container,
                )
                return
            }

            if (intent.getBooleanExtra(EXTRA_START_LIVE, false)) {
                val hasMic = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMic) {
                    startLiveSession(container)
                    return
                }
            }
        }

        // Direct route navigation (notifications & verification)
        intent.getStringExtra(EXTRA_ROUTE)?.takeIf { it.isNotBlank() }?.let { route ->
            pendingNavigationRoute.value = route
        }
    }

    private fun startLiveSession(container: AppContainer) {
        lifecycleScope.launch {
            val existingLive = container.liveRecorder.state.value
            if (existingLive.isRecording && existingLive.transcriptionId != null) {
                pendingNavigationRoute.value = "record/${existingLive.transcriptionId}"
                return@launch
            }
            val settings = container.preferences.settingsFlow.first()
            val modelSpec = ModelCatalog.findById(settings.activeModelId)
                ?: container.modelDownloader.installedAsrModels().firstOrNull()
            val fmt = SimpleDateFormat("dd MMM · HH:mm", Locale("pt", "BR"))
            val entity = container.repository.create(
                title = "Gravação · ${fmt.format(Date())}",
                source = TranscriptionSource.LIVE,
                status = TranscriptionStatus.RECORDING,
                modelId = modelSpec?.id ?: settings.activeModelId,
                modelLabel = modelSpec?.shortLabel ?: "COHERE 2.0",
                language = settings.language,
                cleanStyle = settings.cleanStyle,
            )
            TranscriptionService.startLiveRecording(this@MainActivity, entity.id)
            pendingNavigationRoute.value = "record/${entity.id}"
        }
    }

    private fun importContentUri(uri: Uri, source: String, container: AppContainer) {
        lifecycleScope.launch {
            val id = UUID.randomUUID().toString()
            val displayName = queryDisplayName(uri)
            val ext = displayName?.substringAfterLast('.', "")?.takeIf { it.length in 1..6 } ?: "bin"
            val destRaw = File(container.incomingDir.apply { mkdirs() }, "$id.$ext")

            val copied = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(destRaw).use { output ->
                            input.copyTo(output, 64 * 1024)
                        }
                    } ?: error("Não foi possível abrir o arquivo compartilhado.")
                }.isSuccess
            }
            if (!copied) return@launch

            val title = buildDefaultTitle(displayName, source)
            val settings = container.preferences.settingsFlow.first()
            val modelSpec = ModelCatalog.findById(settings.activeModelId)
                ?: container.modelDownloader.installedAsrModels().firstOrNull()
            container.repository.create(
                id = id,
                title = title,
                source = source,
                status = TranscriptionStatus.QUEUED,
                modelId = modelSpec?.id ?: settings.activeModelId,
                modelLabel = modelSpec?.shortLabel ?: "COHERE 2.0",
                language = settings.language,
                cleanStyle = settings.cleanStyle,
            )
            TranscriptionService.enqueueImportJob(this@MainActivity, id, destRaw.absolutePath)
            pendingSeekMs.longValue = -1L
            pendingNavigationRoute.value = "detail/$id"
        }
    }

    private fun importLocalFile(
        sourceFile: File,
        source: String,
        customTitle: String?,
        container: AppContainer,
    ) {
        if (!sourceFile.exists()) return
        lifecycleScope.launch {
            val id = UUID.randomUUID().toString()
            val ext = sourceFile.extension.ifBlank { "bin" }
            val destRaw = File(container.incomingDir.apply { mkdirs() }, "$id.$ext")
            withContext(Dispatchers.IO) {
                sourceFile.copyTo(destRaw, overwrite = true)
            }
            val title = customTitle?.takeIf { it.isNotBlank() } ?: buildDefaultTitle(sourceFile.name, source)
            val settings = container.preferences.settingsFlow.first()
            val modelSpec = ModelCatalog.findById(settings.activeModelId)
                ?: container.modelDownloader.installedAsrModels().firstOrNull()
            container.repository.create(
                id = id,
                title = title,
                source = source,
                status = TranscriptionStatus.QUEUED,
                modelId = modelSpec?.id ?: settings.activeModelId,
                modelLabel = modelSpec?.shortLabel ?: "COHERE 2.0",
                language = settings.language,
                cleanStyle = settings.cleanStyle,
            )
            TranscriptionService.enqueueImportJob(this@MainActivity, id, destRaw.absolutePath)
            pendingSeekMs.longValue = -1L
            pendingNavigationRoute.value = "detail/$id"
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }

    private fun buildDefaultTitle(fileName: String?, source: String): String {
        val cleanName = fileName?.substringBeforeLast('.')?.replace('_', ' ')?.trim()
        if (!cleanName.isNullOrBlank() && !cleanName.startsWith("PTT-", ignoreCase = true)) {
            return cleanName
        }
        val fmt = SimpleDateFormat("HH:mm", Locale("pt", "BR"))
        val prefix = if (source == TranscriptionSource.SHARE) "Áudio do WhatsApp" else "Áudio importado"
        return "$prefix · ${fmt.format(Date())}"
    }

    companion object {
        const val EXTRA_ROUTE = "openstyle.EXTRA_ROUTE"
        const val EXTRA_THEME = "openstyle.EXTRA_THEME"
        const val EXTRA_IMPORT_PATH = "openstyle.EXTRA_IMPORT_PATH"
        const val EXTRA_SOURCE = "openstyle.EXTRA_SOURCE"
        const val EXTRA_TITLE = "openstyle.EXTRA_TITLE"
        const val EXTRA_SEEK_MS = "openstyle.EXTRA_SEEK_MS"
        const val EXTRA_START_LIVE = "openstyle.EXTRA_START_LIVE"
        const val ACTION_SHORTCUT_RECORD = "com.openstyle.mobile.action.SHORTCUT_RECORD"
        const val ACTION_SHORTCUT_IMPORT = "com.openstyle.mobile.action.SHORTCUT_IMPORT"
    }
}
