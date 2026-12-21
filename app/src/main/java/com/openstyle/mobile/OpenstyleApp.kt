package com.openstyle.mobile

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.openstyle.mobile.asr.AsrEngineManager
import com.openstyle.mobile.audio.AudioInputRouter
import com.openstyle.mobile.audio.LiveRecorder
import com.openstyle.mobile.ime.VoiceImeController
import com.openstyle.mobile.data.db.OpenstyleDatabase
import com.openstyle.mobile.data.db.TranscriptionRepository
import com.openstyle.mobile.data.prefs.AppPreferences
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.model.ModelDownloader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val startedActivities = AtomicInteger(0)

    @Volatile
    var foregroundOverrideForTest: Boolean? = null

    val isAppInForeground: Boolean
        get() = foregroundOverrideForTest ?: (startedActivities.get() > 0)

    internal fun onActivityStarted() {
        startedActivities.incrementAndGet()
    }

    internal fun onActivityStopped() {
        startedActivities.updateAndGet { (it - 1).coerceAtLeast(0) }
    }

    val totalRamBytes: Long = run {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        mi.totalMem
    }

    val recommendedModelId: String = ModelCatalog.recommendedDefaultModelId(totalRamBytes)

    val modelsDir: File = (context.getExternalFilesDir("models") ?: File(context.filesDir, "models")).apply {
        mkdirs()
    }
    val audioDir: File = File(context.filesDir, "audio").apply { mkdirs() }
    val incomingDir: File = File(context.cacheDir, "incoming").apply { mkdirs() }

    val preferences = AppPreferences(context, defaultModelId = recommendedModelId)
    val asrEngineManager = AsrEngineManager(appScope)
    val modelDownloader = ModelDownloader(
        modelsDir = modelsDir,
        scope = appScope,
        onBeforeDeleteModel = { file -> asrEngineManager.unloadIfMatches(file) },
    )
    val database = OpenstyleDatabase.build(context)
    val repository = TranscriptionRepository(database.transcriptionDao())
    val audioInputRouter = AudioInputRouter(context)
    val liveRecorder = LiveRecorder(
        scope = appScope,
        asrEngineManager = asrEngineManager,
        repository = repository,
        audioInputRouter = audioInputRouter,
    )
    val voiceImeController = VoiceImeController(
        scope = appScope,
        asrEngineManager = asrEngineManager,
        modelDownloader = modelDownloader,
        liveRecorder = liveRecorder,
        audioInputRouter = audioInputRouter,
    )
}

class OpenstyleApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityStarted(activity: Activity) {
                    container.onActivityStarted()
                }
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivityStopped(activity: Activity) {
                    container.onActivityStopped()
                }
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
        container.appScope.launch(Dispatchers.IO) {
            runCatching { container.repository.recoverInterruptedOnStartup() }
                .onFailure { err -> Log.w("OpenstyleApp", "Failed to recover interrupted transcriptions", err) }
            runCatching { container.repository.purgeExpiredTrash() }
                .onFailure { err -> Log.w("OpenstyleApp", "Failed to purge expired trash", err) }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::container.isInitialized) {
            container.asrEngineManager.onTrimMemory(level)
        }
    }
}
