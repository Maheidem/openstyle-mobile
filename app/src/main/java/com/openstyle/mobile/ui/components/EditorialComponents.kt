package com.openstyle.mobile.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.LocalAnimationsEnabled
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import com.openstyle.mobile.ui.theme.SpaceGroteskFamily
import com.openstyle.mobile.ui.theme.UrbanistFamily
import java.util.Locale

@Composable
fun MonoEyebrow(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = OpenstyleTheme.colors.mutedForeground,
) {
    Text(
        text = text.uppercase(Locale.getDefault()),
        modifier = modifier,
        color = color,
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.9.sp,
    )
}

/**
 * Openstyle Mac v3.3 PageHeader: Space Grotesk Medium, single-color ink,
 * no italic pairing, no decorative trailing period.
 */
@Composable
fun PageHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val colors = OpenstyleTheme.colors
    Column(modifier = modifier) {
        Text(
            text = title,
            color = colors.foreground,
            fontFamily = SpaceGroteskFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 32.sp,
            lineHeight = 40.sp,
            letterSpacing = (-0.64).sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = subtitle,
                color = colors.mutedForeground,
                fontFamily = UrbanistFamily,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EditorialCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    liveHighlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val shape = RoundedCornerShape(10.dp)
    val bg = when {
        liveHighlighted -> colors.card
        highlighted -> colors.card
        else -> colors.card
    }
    val borderColor = when {
        liveHighlighted -> colors.liveBorder
        highlighted -> colors.accentPassiveBorder
        else -> colors.border
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                when {
                    onClick != null && onLongClick != null ->
                        Modifier.combinedClickable(
                            role = Role.Button,
                            onClick = onClick,
                            onLongClick = onLongClick,
                        )
                    onClick != null -> Modifier.clickable(role = Role.Button, onClick = onClick)
                    else -> Modifier
                },
            ),
        shape = shape,
        color = bg,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(padding),
            content = content,
        )
    }
}

@Composable
fun DashedEmptyState(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = OpenstyleTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.card)
            .drawBehind {
                val stroke = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                )
                drawRoundRect(
                    color = colors.border,
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                    style = stroke,
                )
            }
            .padding(horizontal = 24.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

/**
 * Blue Fence badge (`--accent-passive`): active selection, active model, non-live progress.
 * Uses Mac v3.3 5.dp mono badge geometry.
 */
@Composable
fun PassiveBadge(
    text: String,
    modifier: Modifier = Modifier,
    showDot: Boolean = false,
) {
    val colors = OpenstyleTheme.colors
    val shape = RoundedCornerShape(5.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(colors.accentPassiveBg)
            .border(1.dp, colors.accentPassiveBorder, shape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(colors.accentPassiveInk),
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = text.uppercase(Locale.getDefault()),
            color = colors.accentPassiveInk,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            letterSpacing = 0.7.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Compact editorial speaker attribution chip (Design System `speaker-badge`).
 * Uses `OpenstyleTheme.colors.speaker1..speaker4` (never Coral Fence or Blue Focus wash).
 * Tapping opens the rename-speaker dialog to label all turns of this speaker.
 */
@Composable
fun SpeakerBadge(
    speakerId: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenstyleTheme.colors
    val accent = colors.speakerAccent(speakerId)
    val shape = RoundedCornerShape(5.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(accent.copy(alpha = if (colors.isDark) 0.16f else 0.10f))
            .border(1.dp, accent.copy(alpha = if (colors.isDark) 0.34f else 0.26f), shape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = if (label.startsWith("Falante", ignoreCase = true)) {
                    "$label. Toque para renomear."
                } else {
                    "Falante $label. Toque para renomear."
                }
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = accent,
            fontFamily = UrbanistFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Mini Openstyle Mac v3.3 brand mark: rounded ink tile with 5 symmetric waveform bars
 * and the coral accent-live peak on the center bar.
 */
@Composable
fun OpenstyleBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    val colors = OpenstyleTheme.colors
    val tileColor = Color(0xFF1D2129)
    val borderColor = if (colors.isDark) colors.border else Color.Transparent
    val barColor = Color.White
    val coralColor = Color(0xFFE4574D)

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(6.dp))
            .background(tileColor)
            .border(if (colors.isDark) 1.dp else 0.dp, borderColor, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val s = this.size.minDimension / 512f
            // 5 bars scaled slightly inside the small 22dp tile for crisp legibility
            val barWidth = 34f * s
            val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
            val centersX = floatArrayOf(128f, 192f, 256f, 320f, 384f)
            val heights = floatArrayOf(110f, 190f, 250f, 190f, 110f)
            centersX.forEachIndexed { idx, cx ->
                val h = heights[idx] * s
                val top = (this.size.height - h) / 2f
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(cx * s - barWidth / 2f, top),
                    size = Size(barWidth, h),
                    cornerRadius = radius,
                )
            }
            // Coral peak dot on center bar
            val centerTop = (this.size.height - 250f * s) / 2f
            drawCircle(
                color = coralColor,
                radius = barWidth / 2f,
                center = Offset(256f * s, centerTop + barWidth / 2f),
            )
        }
    }
}

/**
 * Coral Fence badge (`--live`): EXCLUSIVELY for active live recording state.
 * Uses Mac v3.3 5.dp mono badge geometry with a subtle pulsing dot.
 */
@Composable
fun LiveBadge(
    text: String,
    modifier: Modifier = Modifier,
    showDot: Boolean = true,
) {
    val colors = OpenstyleTheme.colors
    val shape = RoundedCornerShape(5.dp)
    val animateDot = showDot && LocalAnimationsEnabled.current
    val dotAlpha = if (animateDot) {
        val pulseTransition = rememberInfiniteTransition(label = "live_dot_pulse")
        val animated by pulseTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "live_dot_alpha",
        )
        animated
    } else {
        1.0f
    }
    Row(
        modifier = modifier
            .clip(shape)
            .background(colors.liveTint)
            .border(1.dp, colors.liveBorder, shape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .alpha(dotAlpha)
                    .clip(CircleShape)
                    .background(colors.live),
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = text.uppercase(Locale.getDefault()),
            color = colors.live,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            letterSpacing = 0.7.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun NeutralBadge(
    text: String,
    modifier: Modifier = Modifier,
    isDestructive: Boolean = false,
) {
    val colors = OpenstyleTheme.colors
    val shape = RoundedCornerShape(5.dp)
    val bg = if (isDestructive) colors.destructive.copy(alpha = 0.12f) else colors.secondary
    val fg = if (isDestructive) colors.destructive else colors.mutedForeground
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = text.uppercase(Locale.getDefault()),
            color = fg,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun FiveDotMeter(
    filled: Int,
    total: Int = 5,
    dotSize: Dp = 6.dp,
) {
    val colors = OpenstyleTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..total) {
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(if (i <= filled) colors.foreground else colors.border),
            )
        }
    }
}

@Composable
fun EditorialProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    isLive: Boolean = false,
) {
    val colors = OpenstyleTheme.colors
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(colors.secondary),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (isLive) colors.live else colors.accentPassiveInk),
        )
    }
}

enum class EditorialButtonStyle {
    PRIMARY,
    SECONDARY,
    OUTLINE,
    DESTRUCTIVE_OUTLINE,
}

/**
 * Standardized Level 1 global navigation bar (Openstyle Design System v1.0).
 * Minimum height 56.dp + crisp 1.dp bottom hairline + generous 48.dp circular Back affordance
 * (never renders a misleading "BIBLIOTECA" text label beside the back arrow).
 */
@Composable
fun OpenstyleTopNavBar(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backContentDescription: String = "Voltar para a biblioteca",
    contextContent: (@Composable RowScope.() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    showBottomDivider: Boolean = true,
) {
    val colors = OpenstyleTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f, fill = false),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = backContentDescription
                        }
                        .clickable(role = Role.Button, onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.card)
                            .border(1.dp, colors.border, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = null,
                            tint = colors.foreground,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (contextContent != null) {
                    contextContent()
                }
            }
            if (actions != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    content = actions,
                )
            }
        }
        if (showBottomDivider) {
            HorizontalDivider(
                thickness = 1.dp,
                color = colors.border.copy(alpha = 0.72f),
            )
        }
    }
}

/**
 * Coral Fence live recording pulsing dot for dark-ink PRIMARY CTAs and live status headers.
 */
@Composable
fun CoralSignalDot(
    modifier: Modifier = Modifier,
    size: Dp = 8.dp,
    pulsing: Boolean = true,
) {
    val colors = OpenstyleTheme.colors
    val animate = pulsing && LocalAnimationsEnabled.current
    val alphaValue = if (animate) {
        val transition = rememberInfiniteTransition(label = "coral_signal_dot")
        val animated by transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "coral_dot_alpha",
        )
        animated
    } else {
        1.0f
    }
    Box(
        modifier = modifier
            .size(size)
            .alpha(alphaValue)
            .clip(CircleShape)
            .background(colors.brandCoral),
    )
}

/**
 * Coral Fence rounded stop square for dark-ink PRIMARY "Finalizar" buttons (never full-width red).
 */
@Composable
fun CoralStopSquare(
    modifier: Modifier = Modifier,
    size: Dp = 10.dp,
) {
    val colors = OpenstyleTheme.colors
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(2.dp))
            .background(colors.brandCoral),
    )
}

/**
 * Animated 5-bar Coral mini-equalizer for calm white background-recording banner.
 * Respects LocalAnimationsEnabled for reduced-motion and deterministic tests.
 */
@Composable
fun LiveEqualizer(
    modifier: Modifier = Modifier,
    active: Boolean = true,
) {
    val colors = OpenstyleTheme.colors
    val animate = active && LocalAnimationsEnabled.current
    val baseHeights = listOf(0.42f, 0.85f, 0.58f, 0.96f, 0.48f)
    val transition = if (animate) rememberInfiniteTransition(label = "live_eq") else null
    val phases = baseHeights.mapIndexed { idx, base ->
        if (transition != null) {
            val animated by transition.animateFloat(
                initialValue = (base * 0.48f).coerceAtLeast(0.25f),
                targetValue = base,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 520 + idx * 95),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "live_eq_bar_$idx",
            )
            animated
        } else {
            if (active) base else 0.32f
        }
    }
    Row(
        modifier = modifier.height(22.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        phases.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((22f * frac).dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (active) colors.brandCoral else colors.mutedForeground),
            )
        }
    }
}

@Composable
fun EditorialButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: EditorialButtonStyle = EditorialButtonStyle.PRIMARY,
    enabled: Boolean = true,
    contentDescription: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = OpenstyleTheme.colors
    val shape = RoundedCornerShape(999.dp)
    val contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp)
    val buttonModifier = modifier
        .heightIn(min = 48.dp)
        .then(
            if (contentDescription != null) {
                Modifier.semantics {
                    this.contentDescription = contentDescription
                }
            } else {
                Modifier
            },
        )

    when (style) {
        EditorialButtonStyle.PRIMARY, EditorialButtonStyle.SECONDARY -> {
            val (container, content) = when (style) {
                EditorialButtonStyle.PRIMARY -> colors.primary to colors.primaryForeground
                EditorialButtonStyle.SECONDARY -> colors.secondary to colors.foreground
                else -> colors.primary to colors.primaryForeground
            }
            Button(
                onClick = onClick,
                modifier = buttonModifier,
                enabled = enabled,
                shape = shape,
                contentPadding = contentPadding,
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = container,
                    contentColor = content,
                    disabledContainerColor = colors.secondary,
                    disabledContentColor = colors.mutedForeground,
                ),
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    fontFamily = UrbanistFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    softWrap = true,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        EditorialButtonStyle.OUTLINE, EditorialButtonStyle.DESTRUCTIVE_OUTLINE -> {
            val fg = if (style == EditorialButtonStyle.DESTRUCTIVE_OUTLINE) colors.destructive else colors.foreground
            val br = if (style == EditorialButtonStyle.DESTRUCTIVE_OUTLINE) {
                colors.destructive.copy(alpha = 0.45f)
            } else {
                colors.border
            }
            OutlinedButton(
                onClick = onClick,
                modifier = buttonModifier,
                enabled = enabled,
                shape = shape,
                contentPadding = contentPadding,
                border = BorderStroke(1.dp, if (enabled) br else colors.border.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = colors.card,
                    contentColor = fg,
                    disabledContentColor = colors.mutedForeground,
                ),
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    fontFamily = UrbanistFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    softWrap = true,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Openstyle Mac v3.3 pill-track segmented control (`999.dp` track in `secondary`
 * with `foreground`/`background` active pill).
 */
@Composable
fun <T> SegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    monoLabels: Boolean = false,
) {
    val colors = OpenstyleTheme.colors
    val trackShape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(colors.secondary)
            .border(1.dp, colors.border, trackShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(trackShape)
                    .background(if (isSelected) colors.foreground else Color.Transparent)
                    .semantics(mergeDescendants = true) {
                        role = Role.Tab
                        this.selected = isSelected
                    }
                    .clickable(role = Role.Tab) { onSelect(value) }
                    .padding(vertical = 8.dp, horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (isSelected) colors.background else colors.mutedForeground,
                    fontFamily = if (monoLabels) JetBrainsMonoFamily else UrbanistFamily,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = if (monoLabels) 12.sp else 12.5.sp,
                    lineHeight = if (monoLabels) 16.sp else 16.5.sp,
                    maxLines = 2,
                    softWrap = true,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

fun formatDurationMs(durationMs: Long): String {
    val totalSec = (durationMs.coerceAtLeast(0L) / 1000L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
