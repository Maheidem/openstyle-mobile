package com.openstyle.mobile.ui.screens.models

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.openstyle.mobile.AppContainer
import com.openstyle.mobile.audio.AudioInputPreference
import com.openstyle.mobile.data.prefs.ThemeMode
import com.openstyle.mobile.data.prefs.UserSettings
import com.openstyle.mobile.ime.VoiceImeController
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.model.ModelDownloader
import com.openstyle.mobile.model.ModelFamily
import com.openstyle.mobile.model.ModelInstallState
import com.openstyle.mobile.model.ModelSpec
import com.openstyle.mobile.service.TranscriptionService
import com.openstyle.mobile.ui.components.AudioInputPill
import com.openstyle.mobile.ui.components.AudioInputSelectorSheet
import com.openstyle.mobile.ui.components.EditorialButton
import com.openstyle.mobile.ui.components.EditorialButtonStyle
import com.openstyle.mobile.ui.components.EditorialCard
import com.openstyle.mobile.ui.components.EditorialProgressBar
import com.openstyle.mobile.ui.components.FiveDotMeter
import com.openstyle.mobile.ui.components.MonoEyebrow
import com.openstyle.mobile.ui.components.NeutralBadge
import com.openstyle.mobile.ui.components.OpenstyleTopNavBar
import com.openstyle.mobile.ui.components.PageHeader
import com.openstyle.mobile.ui.components.PassiveBadge
import com.openstyle.mobile.ui.components.SegmentedControl
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import com.openstyle.mobile.ui.theme.SpaceGroteskFamily
import com.openstyle.mobile.ui.theme.UrbanistFamily
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun ModelsSettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenOnboarding: () -> Unit = {},
    initialExpandedFamilyId: String? = null,
    initialDiagnosticsExpanded: Boolean = false,
) {
    val colors = OpenstyleTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var voiceImeEnabled by remember { mutableStateOf(isOpenstyleVoiceImeEnabled(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        voiceImeEnabled = isOpenstyleVoiceImeEnabled(context)
    }

    val installStates by container.modelDownloader.states.collectAsState()
    val settings by container.preferences.settingsFlow.collectAsState(
        initial = UserSettings(container.recommendedModelId),
    )
    val engineState by container.asrEngineManager.runtimeState.collectAsState()

    val recommendedFamily = remember(container.totalRamBytes) {
        ModelCatalog.recommendedFamily(container.totalRamBytes)
    }
    val vadState = installStates[ModelCatalog.ID_SILERO_VAD] ?: ModelInstallState.NotInstalled
    val ramGb = container.totalRamBytes / (1024.0 * 1024.0 * 1024.0)
    val ramTier = if (container.totalRamBytes >= 9_500_000_000L) "FAIXA 12 GB+" else "FAIXA 8 GB"
    val usedBytes = remember(installStates) { container.modelDownloader.totalInstalledBytes() }
    val freeBytes = remember(installStates) { ModelDownloader.defaultAvailableBytes(container.modelsDir) }

    var diagnosticsExpanded by remember(initialDiagnosticsExpanded) {
        mutableStateOf(initialDiagnosticsExpanded)
    }
    var showAudioInputSheet by remember { mutableStateOf(false) }
    val audioInputState by container.audioInputRouter.state.collectAsState()
    LaunchedEffect(settings.preferredAudioInput) {
        container.audioInputRouter.refreshDevices(settings.preferredAudioInput)
    }

    Scaffold(
        containerColor = colors.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(innerPadding),
        ) {
            OpenstyleTopNavBar(
                onBack = onBack,
                backContentDescription = "Voltar para a biblioteca",
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "top_nav") {
                    MonoEyebrow("100% LOCAL · SEM NUVEM")
                    Spacer(modifier = Modifier.height(6.dp))
                    PageHeader(
                        title = "Modelos",
                        subtitle = "Escolha seu modelo de transcrição. Todo o processamento acontece no seu aparelho.",
                    )
                }

            item(key = "catalog_eyebrow") {
                MonoEyebrow("MODELOS DE TRANSCRIÇÃO")
            }

            items(ModelCatalog.families, key = { it.id }) { family ->
                val variants = remember(family.id, installStates) {
                    ModelCatalog.visibleVariantsForFamily(family, installStates)
                }
                val effectiveSpec = remember(family.id, settings.activeModelId, installStates) {
                    ModelCatalog.effectiveSpecForFamily(family, settings.activeModelId, installStates)
                }
                val effectiveState = installStates[effectiveSpec.id] ?: ModelInstallState.NotInstalled
                val isSelected = settings.activeModelId in family.variantIds
                val isRecommended = recommendedFamily.id == family.id

                ModelFamilyCard(
                    family = family,
                    effectiveSpec = effectiveSpec,
                    effectiveState = effectiveState,
                    variants = variants,
                    installStates = installStates,
                    activeModelId = settings.activeModelId,
                    isSelected = isSelected,
                    isRecommended = isRecommended,
                    initialAdvancedExpanded = initialExpandedFamilyId == family.id,
                    onDownload = { specId -> TranscriptionService.startModelDownload(context, specId) },
                    onCancel = { specId -> TranscriptionService.cancelModelDownload(context, specId) },
                    onSelect = { specId ->
                        scope.launch { container.preferences.setActiveModelId(specId) }
                    },
                    onDelete = { specId ->
                        scope.launch { container.modelDownloader.deleteModel(specId) }
                    },
                )
            }

            item(key = "settings_section") {
                Spacer(modifier = Modifier.height(6.dp))
                MonoEyebrow("PREFERÊNCIAS DE TRANSCRIÇÃO")
                Spacer(modifier = Modifier.height(10.dp))

                EditorialCard(padding = PaddingValues(16.dp)) {
                    MonoEyebrow("IDIOMA PADRÃO")
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ModelCatalog.supportedLanguages.forEach { lang ->
                            val selected = settings.language == lang.code
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) colors.accentPassiveBg else colors.background)
                                    .border(
                                        1.dp,
                                        if (selected) colors.accentPassiveBorder else colors.border,
                                        RoundedCornerShape(999.dp),
                                    )
                                    .clickable {
                                        scope.launch { container.preferences.setLanguage(lang.code) }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = lang.label,
                                    fontFamily = UrbanistFamily,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = 13.sp,
                                    color = if (selected) colors.accentPassiveInk else colors.foreground,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Estilo limpo e pontuado (Clean)",
                                fontFamily = UrbanistFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                color = colors.foreground,
                            )
                            Text(
                                text = "Desative para manter hesitações literais (Verbatim).",
                                fontFamily = UrbanistFamily,
                                fontSize = 12.sp,
                                color = colors.mutedForeground,
                            )
                        }
                        Switch(
                            checked = settings.cleanStyle,
                            onCheckedChange = { v -> scope.launch { container.preferences.setCleanStyle(v) } },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.background,
                                checkedTrackColor = colors.foreground,
                            ),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Manter áudio para replay e retranscrição",
                                fontFamily = UrbanistFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                color = colors.foreground,
                            )
                            Text(
                                text = "Permite tocar com destaque palavra a palavra de 10 ms.",
                                fontFamily = UrbanistFamily,
                                fontSize = 12.sp,
                                color = colors.mutedForeground,
                            )
                        }
                        Switch(
                            checked = settings.keepAudioFiles,
                            onCheckedChange = { v -> scope.launch { container.preferences.setKeepAudioFiles(v) } },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.background,
                                checkedTrackColor = colors.foreground,
                            ),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                    Spacer(modifier = Modifier.height(14.dp))

                    MonoEyebrow("MICROFONE DE ENTRADA")
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AudioInputPreference.labelFor(settings.preferredAudioInput),
                                fontFamily = UrbanistFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                color = colors.foreground,
                            )
                            Text(
                                text = "Ativo agora: ${audioInputState.activeLabel}",
                                fontFamily = UrbanistFamily,
                                fontSize = 12.sp,
                                color = colors.mutedForeground,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        AudioInputPill(
                            inputState = audioInputState,
                            preferredMode = settings.preferredAudioInput,
                            onClick = {
                                container.audioInputRouter.refreshDevices(settings.preferredAudioInput)
                                showAudioInputSheet = true
                            },
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                    Spacer(modifier = Modifier.height(14.dp))

                    MonoEyebrow("APARÊNCIA")
                    Spacer(modifier = Modifier.height(8.dp))
                    SegmentedControl(
                        options = ThemeMode.entries.map { it to it.label },
                        selected = settings.themeMode,
                        onSelect = { mode -> scope.launch { container.preferences.setThemeMode(mode) } },
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenOnboarding)
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Rever guia de configuração inicial",
                                fontFamily = UrbanistFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                color = colors.foreground,
                            )
                            Text(
                                text = "Revisar idioma, modelo, permissões e teste de voz.",
                                fontFamily = UrbanistFamily,
                                fontSize = 12.sp,
                                color = colors.mutedForeground,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = "Abrir guia inicial",
                            tint = colors.mutedForeground,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            item(key = "voice_keyboard_ime") {
                val installedModels = ModelCatalog.asrModels.filter { spec ->
                    installStates[spec.id] is ModelInstallState.Installed
                }
                val imeModel = VoiceImeController.resolveVoiceImeModel(
                    states = installStates,
                    voiceImeModelId = settings.voiceImeModelId,
                    preferredAppModelId = settings.activeModelId,
                )
                val selectedImeOption = if (
                    settings.voiceImeModelId.isNotBlank() &&
                    installedModels.any { it.id == settings.voiceImeModelId }
                ) {
                    settings.voiceImeModelId
                } else {
                    ""
                }
                Spacer(modifier = Modifier.height(6.dp))
                MonoEyebrow("TECLADO DE VOZ (OFFLINE)")
                Spacer(modifier = Modifier.height(10.dp))
                EditorialCard(padding = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Keyboard,
                                contentDescription = null,
                                tint = colors.foreground,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Openstyle Voz",
                                fontFamily = SpaceGroteskFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp,
                                color = colors.foreground,
                            )
                        }
                        if (voiceImeEnabled) {
                            PassiveBadge(text = "ATIVADO", showDot = true)
                        } else {
                            NeutralBadge(text = "DESATIVADO")
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Dite por voz em qualquer app (WhatsApp, Gmail, Notas) 100% offline. No seu teclado atual, toque no ícone de teclado da barra inferior para alternar.",
                        fontFamily = UrbanistFamily,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = colors.mutedForeground,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    MonoEyebrow(
                        text = if (imeModel != null) {
                            "MODELO DO TECLADO · ${imeModel.shortLabel}"
                        } else {
                            "BAIXE UM MODELO ACIMA PARA USAR O TECLADO"
                        },
                        color = if (imeModel != null) colors.accentPassiveInk else colors.mutedForeground,
                    )
                    if (installedModels.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val options = buildList {
                                add("" to "Mesmo do app")
                                installedModels.forEach { spec ->
                                    val label = when (spec.id) {
                                        ModelCatalog.ID_COHERE_Q8_0 -> "Cohere 2.0 (Full)"
                                        ModelCatalog.ID_COHERE_NANO_Q8_0 -> "Cohere 2.0 Nano"
                                        else -> spec.shortLabel
                                    }
                                    add(spec.id to label)
                                }
                            }
                            options.forEach { (optionId, label) ->
                                val selected = selectedImeOption == optionId
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (selected) colors.accentPassiveBg else colors.background)
                                        .border(
                                            BorderStroke(
                                                1.dp,
                                                if (selected) colors.accentPassiveBorder else colors.border,
                                            ),
                                            RoundedCornerShape(999.dp),
                                        )
                                        .clickable {
                                            scope.launch { container.preferences.setVoiceImeModelId(optionId) }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        text = label,
                                        fontFamily = UrbanistFamily,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        fontSize = 12.5.sp,
                                        color = if (selected) colors.accentPassiveInk else colors.foreground,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    if (!voiceImeEnabled) {
                        EditorialButton(
                            text = "Ativar teclado nas configurações",
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            },
                            style = EditorialButtonStyle.PRIMARY,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            EditorialButton(
                                text = "Selecionar teclado",
                                onClick = {
                                    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                    imm?.showInputMethodPicker()
                                },
                                style = EditorialButtonStyle.OUTLINE,
                                modifier = Modifier.weight(1f),
                            )
                            EditorialButton(
                                text = "Configurações",
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }
                                },
                                style = EditorialButtonStyle.OUTLINE,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Começar a ouvir ao abrir",
                                fontFamily = UrbanistFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                color = colors.foreground,
                            )
                            Text(
                                text = "Inicia o ditado assim que você alterna para o Openstyle Voz.",
                                fontFamily = UrbanistFamily,
                                fontSize = 12.sp,
                                color = colors.mutedForeground,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = settings.voiceImeAutoStart,
                            onCheckedChange = { checked ->
                                scope.launch { container.preferences.setVoiceImeAutoStart(checked) }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.primaryForeground,
                                checkedTrackColor = colors.foreground,
                            ),
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Voltar ao teclado anterior ao parar",
                                fontFamily = UrbanistFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                color = colors.foreground,
                            )
                            Text(
                                text = "Retorna automaticamente ao Gboard/Samsung depois de fechar a frase.",
                                fontFamily = UrbanistFamily,
                                fontSize = 12.sp,
                                color = colors.mutedForeground,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = settings.voiceImeAutoReturnOnStop,
                            onCheckedChange = { checked ->
                                scope.launch { container.preferences.setVoiceImeAutoReturnOnStop(checked) }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.primaryForeground,
                                checkedTrackColor = colors.foreground,
                            ),
                        )
                    }
                }
            }

            item(key = "diarization_model") {
                val diarSpec = ModelCatalog.nemotronDiarizer
                val diarState = installStates[diarSpec.id] ?: ModelInstallState.NotInstalled
                Spacer(modifier = Modifier.height(6.dp))
                MonoEyebrow("DIARIZAÇÃO DE FALANTES (OPCIONAL)")
                Spacer(modifier = Modifier.height(10.dp))
                EditorialCard(padding = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Groups,
                                contentDescription = null,
                                tint = colors.foreground,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = diarSpec.title,
                                fontFamily = SpaceGroteskFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp,
                                color = colors.foreground,
                            )
                        }
                        when (diarState) {
                            is ModelInstallState.Installed -> PassiveBadge("PRONTO", showDot = true)
                            is ModelInstallState.Downloading,
                            is ModelInstallState.Verifying -> PassiveBadge("BAIXANDO")
                            else -> NeutralBadge(ModelCatalog.formatBytes(diarSpec.expectedSizeBytes))
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = diarSpec.description,
                        fontFamily = UrbanistFamily,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = colors.mutedForeground,
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    when (diarState) {
                        is ModelInstallState.Downloading -> {
                            val pct = (diarState.progress * 100f).toInt().coerceIn(0, 100)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                MonoEyebrow(
                                    "${ModelCatalog.formatBytes(diarState.downloadedBytes)} / ${ModelCatalog.formatBytes(diarState.totalBytes)}",
                                    color = colors.accentPassiveInk,
                                )
                                MonoEyebrow("$pct%", color = colors.accentPassiveInk)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            EditorialProgressBar(progress = diarState.progress)
                            Spacer(modifier = Modifier.height(10.dp))
                            EditorialButton(
                                text = "Cancelar download",
                                onClick = { TranscriptionService.cancelModelDownload(context, diarSpec.id) },
                                style = EditorialButtonStyle.DESTRUCTIVE_OUTLINE,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        is ModelInstallState.Verifying -> {
                            MonoEyebrow("VERIFICANDO SHA-256...", color = colors.accentPassiveInk)
                            Spacer(modifier = Modifier.height(8.dp))
                            EditorialProgressBar(progress = 0.96f)
                        }

                        is ModelInstallState.Installed -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${ModelCatalog.formatBytes(diarState.sizeBytes)} · Use “Identificar falantes” no menu da gravação.",
                                    fontFamily = UrbanistFamily,
                                    fontSize = 12.5.sp,
                                    color = colors.mutedForeground,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                EditorialButton(
                                    text = "Remover",
                                    onClick = {
                                        scope.launch {
                                            container.modelDownloader.deleteModel(diarSpec.id)
                                        }
                                    },
                                    style = EditorialButtonStyle.DESTRUCTIVE_OUTLINE,
                                )
                            }
                        }

                        is ModelInstallState.Failed -> {
                            Text(
                                text = diarState.message,
                                fontFamily = UrbanistFamily,
                                fontSize = 12.5.sp,
                                color = colors.destructive,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            EditorialButton(
                                text = "Tentar baixar novamente",
                                onClick = { TranscriptionService.startModelDownload(context, diarSpec.id) },
                                style = EditorialButtonStyle.PRIMARY,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        ModelInstallState.NotInstalled -> {
                            EditorialButton(
                                text = "Baixar (${ModelCatalog.formatBytes(diarSpec.expectedSizeBytes)})",
                                onClick = { TranscriptionService.startModelDownload(context, diarSpec.id) },
                                style = EditorialButtonStyle.OUTLINE,
                                modifier = Modifier.fillMaxWidth(),
                                leadingIcon = {
                                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                            )
                        }
                    }
                }
            }

            item(key = "advanced_diagnostics") {
                Spacer(modifier = Modifier.height(4.dp))
                EditorialCard(padding = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { diagnosticsExpanded = !diagnosticsExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = null,
                                    tint = colors.mutedForeground,
                                    modifier = Modifier.size(14.dp),
                                )
                                MonoEyebrow("DIAGNÓSTICO & MOTOR AVANÇADO")
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${String.format(Locale.US, "%.1f GB", ramGb)} RAM · ${settings.threads}T · ${ModelCatalog.formatBytes(usedBytes)} em modelos",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                color = colors.mutedForeground,
                            )
                        }
                        Icon(
                            imageVector = if (diagnosticsExpanded) {
                                Icons.Outlined.KeyboardArrowUp
                            } else {
                                Icons.Outlined.KeyboardArrowDown
                            },
                            contentDescription = if (diagnosticsExpanded) "Recolher" else "Expandir",
                            tint = colors.mutedForeground,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    if (diagnosticsExpanded) {
                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(thickness = 1.dp, color = colors.border)
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MonoEyebrow("HARDWARE DETECTADO")
                            PassiveBadge(text = ramTier)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    text = String.format(Locale.US, "%.1f GB", ramGb),
                                    fontFamily = SpaceGroteskFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 22.sp,
                                    color = colors.foreground,
                                )
                                MonoEyebrow("RAM ÚTIL")
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = ModelCatalog.formatBytes(usedBytes),
                                    fontFamily = SpaceGroteskFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 22.sp,
                                    color = colors.foreground,
                                )
                                MonoEyebrow("EM MODELOS")
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = ModelCatalog.formatBytes(freeBytes),
                                    fontFamily = SpaceGroteskFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 22.sp,
                                    color = colors.foreground,
                                )
                                MonoEyebrow("LIVRES")
                            }
                        }

                        if (engineState.loadedModelPath != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(thickness = 1.dp, color = colors.border)
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    MonoEyebrow("CARREGADO EM RAM", color = colors.accentPassiveInk)
                                    Text(
                                        text = "${ModelCatalog.findById(engineState.loadedModelId ?: "")?.technicalLabel ?: "ASR"} · ${engineState.loadedThreads}T",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        color = colors.foreground,
                                    )
                                }
                                EditorialButton(
                                    text = "Liberar RAM",
                                    onClick = {
                                        scope.launch { container.asrEngineManager.unloadIfIdle() }
                                    },
                                    style = EditorialButtonStyle.OUTLINE,
                                    enabled = !engineState.isBusy,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(thickness = 1.dp, color = colors.border)
                        Spacer(modifier = Modifier.height(14.dp))

                        MonoEyebrow("THREADS DE CPU (4T RECOMENDADO)")
                        Spacer(modifier = Modifier.height(8.dp))
                        SegmentedControl(
                            options = listOf(2 to "2T · Frio", 4 to "4T · Ideal", 6 to "6T · Pico"),
                            selected = settings.threads,
                            onSelect = { t -> scope.launch { container.preferences.setThreads(t) } },
                            monoLabels = true,
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(thickness = 1.dp, color = colors.border)
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                MonoEyebrow("DETECTOR DE VOZ PRÉ-ASR")
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Silero VAD v6.2 (${ModelCatalog.formatBytes(ModelCatalog.sileroVad.expectedSizeBytes)})",
                                    fontFamily = UrbanistFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.5.sp,
                                    color = colors.foreground,
                                )
                            }
                            when (vadState) {
                                is ModelInstallState.Installed -> PassiveBadge("PRONTO", showDot = true)
                                is ModelInstallState.Downloading -> NeutralBadge("BAIXANDO...")
                                else -> NeutralBadge("AUTOMÁTICO")
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        MonoEyebrow("MOTOR · TRANSCRIBE.CPP ${container.asrEngineManager.libraryVersion()}")
                    }
                }
            }

            item(key = "end_pad") { Spacer(modifier = Modifier.height(16.dp)) }
        }
        }
    }

    if (showAudioInputSheet) {
        AudioInputSelectorSheet(
            inputState = audioInputState,
            preferredMode = settings.preferredAudioInput,
            onSelectMode = { mode ->
                scope.launch {
                    container.preferences.setPreferredAudioInput(mode)
                    container.audioInputRouter.refreshDevices(mode)
                }
            },
            onBluetoothPermissionResult = {
                container.audioInputRouter.refreshDevices(settings.preferredAudioInput)
            },
            onDismiss = { showAudioInputSheet = false },
        )
    }
}

@Composable
private fun ModelFamilyCard(
    family: ModelFamily,
    effectiveSpec: ModelSpec,
    effectiveState: ModelInstallState,
    variants: List<ModelSpec>,
    installStates: Map<String, ModelInstallState>,
    activeModelId: String,
    isSelected: Boolean,
    isRecommended: Boolean,
    initialAdvancedExpanded: Boolean,
    onDownload: (String) -> Unit,
    onCancel: (String) -> Unit,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val isInstalled = effectiveState is ModelInstallState.Installed
    var advancedExpanded by remember(family.id, initialAdvancedExpanded) {
        mutableStateOf(initialAdvancedExpanded)
    }

    EditorialCard(
        highlighted = isSelected && isInstalled,
        padding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isRecommended) {
                    PassiveBadge("RECOMENDADO", showDot = true)
                } else {
                    NeutralBadge(family.badge)
                }
                NeutralBadge(ModelCatalog.formatBytes(effectiveSpec.expectedSizeBytes))
                if (!effectiveSpec.isDefaultVariant) {
                    NeutralBadge(effectiveSpec.quantizationCode)
                }
            }
            if (isInstalled && isSelected) {
                PassiveBadge("ATIVO")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = family.title,
            fontFamily = SpaceGroteskFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 21.sp,
            lineHeight = 25.sp,
            letterSpacing = (-0.3).sp,
            color = colors.foreground,
        )
        Text(
            text = family.subtitle,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = colors.mutedForeground,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = family.description,
            fontFamily = UrbanistFamily,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = colors.mutedForeground,
        )

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MonoEyebrow("QUALIDADE PT-BR")
                FiveDotMeter(filled = effectiveSpec.qualityDots)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MonoEyebrow("VELOCIDADE")
                FiveDotMeter(filled = effectiveSpec.speedDots)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MonoEyebrow("RAM MÍN.")
                Text(
                    text = "${effectiveSpec.minRamGb} GB+",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = colors.foreground,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        when (effectiveState) {
            is ModelInstallState.NotInstalled -> {
                EditorialButton(
                    text = "Baixar (${ModelCatalog.formatBytes(effectiveSpec.expectedSizeBytes)})",
                    onClick = { onDownload(effectiveSpec.id) },
                    style = EditorialButtonStyle.OUTLINE,
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                    },
                )
            }

            is ModelInstallState.Downloading -> {
                EditorialProgressBar(progress = effectiveState.progress)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val speedStr = if (effectiveState.bytesPerSec > 0L) {
                        " · ${ModelCatalog.formatBytes(effectiveState.bytesPerSec)}/s"
                    } else {
                        ""
                    }
                    Text(
                        text = "${ModelCatalog.formatBytes(effectiveState.downloadedBytes)} / ${ModelCatalog.formatBytes(effectiveState.totalBytes)}$speedStr",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        color = colors.accentPassiveInk,
                    )
                    Text(
                        text = "Cancelar",
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = colors.destructive,
                        modifier = Modifier.clickable { onCancel(effectiveSpec.id) },
                    )
                }
            }

            is ModelInstallState.Verifying -> {
                EditorialProgressBar(progress = 1f)
                Spacer(modifier = Modifier.height(6.dp))
                MonoEyebrow("VERIFICANDO INTEGRIDADE SHA-256...", color = colors.accentPassiveInk)
            }

            is ModelInstallState.Installed -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EditorialButton(
                        text = if (isSelected) "Selecionado" else "Usar este modelo",
                        onClick = { onSelect(effectiveSpec.id) },
                        style = if (isSelected) EditorialButtonStyle.SECONDARY else EditorialButtonStyle.PRIMARY,
                        modifier = Modifier.weight(1f),
                        leadingIcon = if (isSelected) {
                            { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(17.dp)) }
                        } else {
                            null
                        },
                    )
                    IconButton(
                        onClick = { onDelete(effectiveSpec.id) },
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .border(BorderStroke(1.dp, colors.border), CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Remover modelo",
                            tint = colors.destructive,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            is ModelInstallState.Failed -> {
                Text(
                    text = effectiveState.message,
                    fontFamily = UrbanistFamily,
                    fontSize = 12.sp,
                    color = colors.destructive,
                )
                Spacer(modifier = Modifier.height(8.dp))
                EditorialButton(
                    text = "Tentar baixar novamente",
                    onClick = { onDownload(effectiveSpec.id) },
                    style = EditorialButtonStyle.DESTRUCTIVE_OUTLINE,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (variants.size > 1) {
            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { advancedExpanded = !advancedExpanded }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Avançado · Quantização",
                    fontFamily = UrbanistFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = colors.mutedForeground,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (effectiveSpec.isDefaultVariant) "Padrão" else effectiveSpec.quantizationCode,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        color = colors.mutedForeground,
                    )
                    Icon(
                        imageVector = if (advancedExpanded) {
                            Icons.Outlined.KeyboardArrowUp
                        } else {
                            Icons.Outlined.KeyboardArrowDown
                        },
                        contentDescription = if (advancedExpanded) "Recolher quantizações" else "Expandir quantizações",
                        tint = colors.mutedForeground,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (advancedExpanded) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Por padrão o Openstyle usa Q8_0 (maior fidelidade e ~3× mais rápida em ARM). Troque apenas se precisar economizar espaço.",
                    fontFamily = UrbanistFamily,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = colors.mutedForeground,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    variants.forEach { variant ->
                        QuantizationVariantRow(
                            spec = variant,
                            state = installStates[variant.id] ?: ModelInstallState.NotInstalled,
                            isActive = activeModelId == variant.id,
                            onDownload = { onDownload(variant.id) },
                            onCancel = { onCancel(variant.id) },
                            onSelect = { onSelect(variant.id) },
                            onDelete = { onDelete(variant.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuantizationVariantRow(
    spec: ModelSpec,
    state: ModelInstallState,
    isActive: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val isInstalled = state is ModelInstallState.Installed

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isActive && isInstalled) colors.accentPassiveBg else colors.background)
            .border(
                BorderStroke(1.dp, if (isActive && isInstalled) colors.accentPassiveBorder else colors.border),
                RoundedCornerShape(10.dp),
            )
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = spec.variantTitle,
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        color = colors.foreground,
                    )
                    Text(
                        text = ModelCatalog.formatBytes(spec.expectedSizeBytes),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        color = colors.mutedForeground,
                    )
                }
                if (spec.variantDescription.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = spec.variantDescription,
                        fontFamily = UrbanistFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = colors.mutedForeground,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            when (state) {
                is ModelInstallState.NotInstalled -> {
                    Text(
                        text = "Baixar",
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = colors.accentPassiveInk,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.accentPassiveBg)
                            .border(1.dp, colors.accentPassiveBorder, RoundedCornerShape(999.dp))
                            .clickable(onClick = onDownload)
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }

                is ModelInstallState.Installed -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isActive) {
                            PassiveBadge("ATIVO")
                        } else {
                            Text(
                                text = "Usar",
                                fontFamily = UrbanistFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp,
                                color = colors.foreground,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(colors.card)
                                    .border(1.dp, colors.border, RoundedCornerShape(999.dp))
                                    .clickable(onClick = onSelect)
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Remover ${spec.quantizationCode}",
                                tint = colors.destructive,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                is ModelInstallState.Downloading -> {
                    Text(
                        text = "Cancelar",
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = colors.destructive,
                        modifier = Modifier.clickable(onClick = onCancel),
                    )
                }

                is ModelInstallState.Verifying -> {
                    NeutralBadge("VERIFICANDO")
                }

                is ModelInstallState.Failed -> {
                    Text(
                        text = "Tentar",
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = colors.destructive,
                        modifier = Modifier.clickable(onClick = onDownload),
                    )
                }
            }
        }

        if (state is ModelInstallState.Downloading) {
            Spacer(modifier = Modifier.height(8.dp))
            EditorialProgressBar(progress = state.progress)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${ModelCatalog.formatBytes(state.downloadedBytes)} / ${ModelCatalog.formatBytes(state.totalBytes)}",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                color = colors.accentPassiveInk,
            )
        }
    }
}

private fun isOpenstyleVoiceImeEnabled(context: Context): Boolean = runCatching {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return false
    imm.enabledInputMethodList.any { info ->
        info.packageName == context.packageName &&
            info.serviceName.endsWith("OpenstyleVoiceImeService")
    }
}.getOrDefault(false)
