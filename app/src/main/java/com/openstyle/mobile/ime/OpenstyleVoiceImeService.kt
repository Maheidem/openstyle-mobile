package com.openstyle.mobile.ime

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.openstyle.mobile.MainActivity
import com.openstyle.mobile.OpenstyleApp
import com.openstyle.mobile.data.prefs.ThemeMode
import com.openstyle.mobile.data.prefs.UserSettings
import com.openstyle.mobile.ui.components.VoiceKeyboardPanel
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Android system-wide offline Voice Input Method (`InputMethodService`) powered by Openstyle's
 * local `transcribe.cpp` engine (Cohere 2.0 Nano Q8_0 preferred).
 *
 * Hosts Jetpack Compose via a service-scoped [LifecycleRegistry], [SavedStateRegistryController],
 * and [ViewModelStore] attached directly to the IME window's decorView.
 */
class OpenstyleVoiceImeService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private val textInserter by lazy {
        VoiceImeTextInserter(AndroidInputConnectionTarget { currentInputConnection })
    }

    private val currentAction = mutableStateOf(
        ResolvedImeAction(VoiceImeActionType.NEWLINE, EditorInfo.IME_ACTION_NONE),
    )

    private val bottomSystemOverlapPx = mutableIntStateOf(0)
    private var activeComposeView: ComposeView? = null

    private val container
        get() = (application as OpenstyleApp).container

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    override fun onCreateInputView(): View {
        val imeWindow = window?.window
        val decorView = imeWindow?.decorView
        if (decorView != null) {
            decorView.setViewTreeLifecycleOwner(this)
            decorView.setViewTreeViewModelStoreOwner(this)
            decorView.setViewTreeSavedStateRegistryOwner(this)
        }

        val appContainer = container
        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@OpenstyleVoiceImeService)
            setViewTreeViewModelStoreOwner(this@OpenstyleVoiceImeService)
            setViewTreeSavedStateRegistryOwner(this@OpenstyleVoiceImeService)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val settings by appContainer.preferences.settingsFlow.collectAsState(
                    initial = UserSettings(activeModelId = appContainer.recommendedModelId),
                )
                val imeState by appContainer.voiceImeController.state.collectAsState()
                val action by currentAction
                val overlapPx by bottomSystemOverlapPx
                val bottomSafeArea = with(LocalDensity.current) { overlapPx.toDp() }

                OpenstyleTheme(themeMode = settings.themeMode) {
                    val isDark = OpenstyleTheme.colors.isDark
                    SideEffect {
                        val w = window?.window
                        val d = w?.decorView
                        if (w != null && d != null) {
                            WindowInsetsControllerCompat(w, d).isAppearanceLightNavigationBars = !isDark
                        }
                    }

                    VoiceKeyboardPanel(
                        state = imeState,
                        actionType = action.type,
                        bottomSafeArea = bottomSafeArea,
                        onToggleDictation = { toggleDictation() },
                        onSwitchKeyboard = { switchBackToPreviousKeyboard() },
                        onCycleLanguage = { cycleQuickLanguage() },
                        onOpenSettings = { openOpenstyleSettings(openModels = true) },
                        onDeleteChar = {
                            textInserter.deleteOneChar()
                            appContainer.voiceImeController.updateCanUndo(textInserter.canUndo)
                        },
                        onDeleteWord = {
                            textInserter.deleteLastWord()
                            appContainer.voiceImeController.updateCanUndo(textInserter.canUndo)
                        },
                        onInsertQuickToken = { token ->
                            textInserter.insertQuickToken(token)
                            appContainer.voiceImeController.updateCanUndo(textInserter.canUndo)
                        },
                        onUndo = {
                            if (textInserter.undoLastCommit()) {
                                appContainer.voiceImeController.updateCanUndo(textInserter.canUndo)
                            }
                        },
                        onPerformAction = {
                            val act = currentAction.value
                            if (appContainer.voiceImeController.state.value.isActiveSession) {
                                appContainer.voiceImeController.stopDictation()
                            }
                            textInserter.performAction(act)
                            appContainer.voiceImeController.updateCanUndo(textInserter.canUndo)
                        },
                        onSetupAction = {
                            val phase = appContainer.voiceImeController.state.value.phase
                            openOpenstyleSettings(
                                openModels = phase == VoiceImePhase.SETUP_NO_MODEL,
                                requestMicPermission = phase == VoiceImePhase.SETUP_NO_MIC_PERMISSION,
                            )
                        },
                    )
                }
            }
        }
        activeComposeView = composeView

        if (decorView != null) {
            ViewCompat.setOnApplyWindowInsetsListener(decorView) { _, insets ->
                updateBottomSystemOverlap(composeView, decorView, insets)
                insets
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(composeView) { _, insets ->
            updateBottomSystemOverlap(composeView, decorView, insets)
            insets
        }
        composeView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val currentInsets = ViewCompat.getRootWindowInsets(composeView)
                ?: decorView?.let { ViewCompat.getRootWindowInsets(it) }
            if (currentInsets != null) {
                updateBottomSystemOverlap(composeView, decorView, currentInsets)
            }
        }
        return composeView
    }

    override fun onStartInputView(editorInfo: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(editorInfo, restarting)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        if (!restarting) {
            textInserter.resetSession()
        }
        window?.window?.decorView?.let { decor ->
            ViewCompat.requestApplyInsets(decor)
            activeComposeView?.let { cv ->
                ViewCompat.getRootWindowInsets(decor)?.let { insets ->
                    updateBottomSystemOverlap(cv, decor, insets)
                }
            }
        }
        currentAction.value = if (editorInfo != null) {
            VoiceImeTextInserter.resolveImeAction(editorInfo.imeOptions, editorInfo.inputType)
        } else {
            ResolvedImeAction(VoiceImeActionType.NEWLINE, EditorInfo.IME_ACTION_NONE)
        }

        serviceScope.launch {
            val settings = container.preferences.settingsFlow.first()
            container.modelDownloader.refreshInventory()
            val hasMic = hasMicPermission()
            val model = container.voiceImeController.refreshReadiness(
                hasMicPermission = hasMic,
                preferredAppModelId = settings.activeModelId,
                voiceImeModelId = settings.voiceImeModelId,
                languageCode = settings.effectiveVoiceImeLanguage,
                canUndo = textInserter.canUndo,
            )
            if (settings.voiceImeAutoStart && hasMic && model != null && !container.liveRecorder.state.value.isRecording) {
                startDictationWithSettings(settings)
            }
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        if (container.voiceImeController.state.value.isActiveSession) {
            container.voiceImeController.cancelImmediate()
        }
        textInserter.clearComposing()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    }

    override fun onDestroy() {
        container.voiceImeController.cancelImmediate()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun toggleDictation() {
        val controller = container.voiceImeController
        if (controller.state.value.isActiveSession) {
            controller.stopDictation()
            return
        }
        serviceScope.launch {
            val settings = container.preferences.settingsFlow.first()
            startDictationWithSettings(settings)
        }
    }

    private fun startDictationWithSettings(settings: UserSettings) {
        val hasMic = hasMicPermission()
        container.voiceImeController.startDictation(
            hasMicPermission = hasMic,
            preferredAppModelId = settings.activeModelId,
            voiceImeModelId = settings.voiceImeModelId,
            language = settings.effectiveVoiceImeLanguage,
            cleanStyle = settings.cleanStyle,
            threads = settings.threads,
            preferredAudioInput = settings.preferredAudioInput,
            onPartialText = { draft ->
                textInserter.updateComposing(draft)
                container.voiceImeController.updateCanUndo(textInserter.canUndo || textInserter.hasActiveComposing)
            },
            onCommitText = { committed ->
                textInserter.commitUtterance(committed)
                container.voiceImeController.updateCanUndo(textInserter.canUndo)
            },
            onSessionEnded = { committedAny ->
                textInserter.clearComposing()
                container.voiceImeController.updateCanUndo(textInserter.canUndo)
                if (committedAny && settings.voiceImeAutoReturnOnStop) {
                    switchBackToPreviousKeyboard()
                }
            },
        )
    }

    private fun cycleQuickLanguage() {
        serviceScope.launch {
            val settings = container.preferences.settingsFlow.first()
            val nextLang = VoiceImeController.nextQuickLanguage(settings.effectiveVoiceImeLanguage)
            container.preferences.setVoiceImeLanguage(nextLang)
            container.voiceImeController.updateLanguageDisplay(nextLang)
            if (container.voiceImeController.state.value.isListening) {
                container.voiceImeController.stopDictation()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun switchBackToPreviousKeyboard() {
        if (container.voiceImeController.state.value.isActiveSession) {
            container.voiceImeController.cancelImmediate()
        }
        textInserter.clearComposing()
        val switched = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            switchToPreviousInputMethod()
        } else {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            val token = window?.window?.attributes?.token
            if (imm != null && token != null) {
                imm.switchToLastInputMethod(token)
            } else {
                false
            }
        }
        if (!switched) {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }
    }

    private fun openOpenstyleSettings(
        openModels: Boolean = false,
        requestMicPermission: Boolean = false,
    ) {
        if (container.voiceImeController.state.value.isActiveSession) {
            container.voiceImeController.cancelImmediate()
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (openModels) putExtra(EXTRA_OPEN_MODELS, true)
            if (requestMicPermission) putExtra(EXTRA_REQUEST_MIC_PERMISSION, true)
        }
        startActivity(intent)
    }

    private fun updateBottomSystemOverlap(
        composeView: View,
        decorView: View?,
        insets: WindowInsetsCompat,
    ) {
        val barMask = WindowInsetsCompat.Type.navigationBars() or
            WindowInsetsCompat.Type.mandatorySystemGestures() or
            WindowInsetsCompat.Type.displayCutout()
        val directBottom = insets.getInsets(barMask).bottom
        val decorBottom = decorView?.let { ViewCompat.getRootWindowInsets(it)?.getInsets(barMask)?.bottom } ?: 0
        val systemBottom = maxOf(directBottom, decorBottom)

        val overlap = if (decorView != null && decorView.height > 0 && composeView.height > 0) {
            val loc = IntArray(2)
            composeView.getLocationInWindow(loc)
            val composeBottomInWindow = loc[1] + composeView.height
            val safeBottomInWindow = decorView.height - systemBottom
            (composeBottomInWindow - safeBottomInWindow).coerceAtLeast(0)
        } else {
            systemBottom
        }

        if (bottomSystemOverlapPx.intValue != overlap) {
            bottomSystemOverlapPx.intValue = overlap
        }
    }

    private fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
    }

    companion object {
        const val EXTRA_OPEN_MODELS = "openstyle_open_models"
        const val EXTRA_REQUEST_MIC_PERMISSION = "openstyle_request_mic_permission"
    }
}
