package com.openstyle.mobile

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import com.openstyle.mobile.asr.AsrEngineManager
import com.openstyle.mobile.audio.LiveRecorder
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

class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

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
    val liveRecorder = LiveRecorder(
        scope = appScope,
        asrEngineManager = asrEngineManager,
        repository = repository,
    )
}

class OpenstyleApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.appScope.launch(Dispatchers.IO) {
            container.repository.recoverInterruptedOnStartup()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::container.isInitialized) {
            container.asrEngineManager.onTrimMemory(level)
        }
    }
}
