package com.openstyle.mobile.ui.screens.models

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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openstyle.mobile.AppContainer
import com.openstyle.mobile.data.prefs.ThemeMode
import com.openstyle.mobile.data.prefs.UserSettings
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.model.ModelDownloader
import com.openstyle.mobile.model.ModelInstallState
import com.openstyle.mobile.model.ModelSpec
import com.openstyle.mobile.ui.components.EditorialButton
import com.openstyle.mobile.ui.components.EditorialButtonStyle
import com.openstyle.mobile.ui.components.EditorialCard
import com.openstyle.mobile.ui.components.EditorialProgressBar
import com.openstyle.mobile.ui.components.FiveDotMeter
import com.openstyle.mobile.ui.components.MonoEyebrow
import com.openstyle.mobile.ui.components.NeutralBadge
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
) {
    val colors = OpenstyleTheme.colors
    val scope = rememberCoroutineScope()

    val installStates by container.modelDownloader.states.collectAsState()
    val settings by container.preferences.settingsFlow.collectAsState(
        initial = UserSettings(container.recommendedModelId),
    )
    val engineState by container.asrEngineManager.runtimeState.collectAsState()

    val visibleModels = remember(installStates) {
        ModelCatalog.visibleAsrModels(installStates)
    }
    val vadState = installStates[ModelCatalog.ID_SILERO_VAD] ?: ModelInstallState.NotInstalled
    val ramGb = container.totalRamBytes / (1024.0 * 1024.0 * 1024.0)
    val ramTier = if (container.totalRamBytes >= 9_500_000_000L) "FAIXA 12 GB+" else "FAIXA 8 GB"
    val usedBytes = remember(installStates) { container.modelDownloader.totalInstalledBytes() }
    val freeBytes = remember(installStates) { ModelDownloader.defaultAvailableBytes(container.modelsDir) }

    Scaffold(
        containerColor = colors.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "top_nav") {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onBack)
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Voltar",
                        tint = colors.foreground,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    MonoEyebrow("BIBLIOTECA", color = colors.foreground)
                }

                Spacer(modifier = Modifier.height(10.dp))
                MonoEyebrow("MOTOR LOCAL · TRANSCRIBE.CPP ${container.asrEngineManager.libraryVersion()}")
                Spacer(modifier = Modifier.height(6.dp))
                PageHeader(
                    title = "Modelos",
                    subtitle = "Pesos GGUF executados 100% no aparelho com timestamps nativos de 10 ms.",
                )
            }

            item(key = "device_diag") {
                EditorialCard(padding = PaddingValues(16.dp)) {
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
                                fontSize = 24.sp,
                                color = colors.foreground,
                            )
                            MonoEyebrow("RAM ÚTIL")
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = ModelCatalog.formatBytes(usedBytes),
                                fontFamily = SpaceGroteskFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 24.sp,
                                color = colors.foreground,
                            )
                            MonoEyebrow("EM MODELOS")
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = ModelCatalog.formatBytes(freeBytes),
                                fontFamily = SpaceGroteskFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 24.sp,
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
                                    text = "${ModelCatalog.findById(engineState.loadedModelId ?: "")?.shortLabel ?: "ASR"} · ${engineState.loadedThreads}T",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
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
                }
            }

            item(key = "catalog_eyebrow") {
                MonoEyebrow("FAMÍLIA COHERE TRANSCRIBE 2.0")
            }

            items(visibleModels, key = { it.id }) { spec ->
                val state = installStates[spec.id] ?: ModelInstallState.NotInstalled
                val isSelected = settings.activeModelId == spec.id
                val isRecommended = container.recommendedModelId == spec.id

                ModelSpecCard(
                    spec = spec,
                    state = state,
                    isSelected = isSelected,
                    isRecommended = isRecommended,
                    onDownload = { container.modelDownloader.startDownload(spec.id) },
                    onCancel = { container.modelDownloader.cancelDownload(spec.id) },
                    onSelect = {
                        scope.launch { container.preferences.setActiveModelId(spec.id) }
                    },
                    onDelete = {
                        scope.launch { container.modelDownloader.deleteModel(spec.id) }
                    },
                )
            }

            item(key = "vad_helper") {
                EditorialCard(padding = PaddingValues(14.dp)) {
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
                                fontSize = 14.sp,
                                color = colors.foreground,
                            )
                        }
                        when (vadState) {
                            is ModelInstallState.Installed -> PassiveBadge("PRONTO", showDot = true)
                            is ModelInstallState.Downloading -> NeutralBadge("BAIXANDO...")
                            else -> NeutralBadge("AUTOMÁTICO")
                        }
                    }
                }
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

                    MonoEyebrow("APARÊNCIA")
                    Spacer(modifier = Modifier.height(8.dp))
                    SegmentedControl(
                        options = ThemeMode.entries.map { it to it.label },
                        selected = settings.themeMode,
                        onSelect = { mode -> scope.launch { container.preferences.setThemeMode(mode) } },
                    )
                }
            }

            item(key = "end_pad") { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ModelSpecCard(
    spec: ModelSpec,
    state: ModelInstallState,
    isSelected: Boolean,
    isRecommended: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val isInstalled = state is ModelInstallState.Installed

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
                    NeutralBadge(spec.badge)
                }
                NeutralBadge(ModelCatalog.formatBytes(spec.expectedSizeBytes))
            }
            if (isInstalled && isSelected) {
                PassiveBadge("ATIVO")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = spec.title,
            fontFamily = SpaceGroteskFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 21.sp,
            lineHeight = 25.sp,
            letterSpacing = (-0.3).sp,
            color = colors.foreground,
        )
        Text(
            text = spec.subtitle,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 11.sp,
            color = colors.mutedForeground,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = spec.description,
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
                FiveDotMeter(filled = spec.qualityDots)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MonoEyebrow("VELOCIDADE")
                FiveDotMeter(filled = spec.speedDots)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MonoEyebrow("RAM MÍN.")
                Text(
                    text = "${spec.minRamGb} GB+",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = colors.foreground,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        when (state) {
            is ModelInstallState.NotInstalled -> {
                EditorialButton(
                    text = "Baixar (${ModelCatalog.formatBytes(spec.expectedSizeBytes)})",
                    onClick = onDownload,
                    style = EditorialButtonStyle.OUTLINE,
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                    },
                )
            }

            is ModelInstallState.Downloading -> {
                EditorialProgressBar(progress = state.progress)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val speedStr = if (state.bytesPerSec > 0L) " · ${ModelCatalog.formatBytes(state.bytesPerSec)}/s" else ""
                    Text(
                        text = "${ModelCatalog.formatBytes(state.downloadedBytes)} / ${ModelCatalog.formatBytes(state.totalBytes)}$speedStr",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = colors.accentPassiveInk,
                    )
                    Text(
                        text = "Cancelar",
                        fontFamily = UrbanistFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = colors.destructive,
                        modifier = Modifier.clickable(onClick = onCancel),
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
                        onClick = onSelect,
                        style = if (isSelected) EditorialButtonStyle.SECONDARY else EditorialButtonStyle.PRIMARY,
                        modifier = Modifier.weight(1f),
                        leadingIcon = if (isSelected) {
                            { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(17.dp)) }
                        } else {
                            null
                        },
                    )
                    IconButton(
                        onClick = onDelete,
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
                    text = state.message,
                    fontFamily = UrbanistFamily,
                    fontSize = 12.sp,
                    color = colors.destructive,
                )
                Spacer(modifier = Modifier.height(8.dp))
                EditorialButton(
                    text = "Tentar baixar novamente",
                    onClick = onDownload,
                    style = EditorialButtonStyle.DESTRUCTIVE_OUTLINE,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
