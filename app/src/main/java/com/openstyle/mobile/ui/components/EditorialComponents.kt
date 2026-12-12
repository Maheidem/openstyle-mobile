package com.openstyle.mobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openstyle.mobile.ui.theme.DmSansFamily
import com.openstyle.mobile.ui.theme.InstrumentSerifFamily
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleTheme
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
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 1.6.sp,
    )
}

@Composable
fun EditorialTitle(
    accentWord: String,
    modifier: Modifier = Modifier,
    prefix: String? = null,
    subtitle: String? = null,
) {
    val colors = OpenstyleTheme.colors
    Column(modifier = modifier) {
        Text(
            text = buildAnnotatedString {
                if (!prefix.isNullOrBlank()) {
                    withStyle(SpanStyle(color = colors.foreground)) {
                        append(prefix)
                        append(" ")
                    }
                }
                withStyle(SpanStyle(color = colors.primary, fontStyle = FontStyle.Italic)) {
                    append(accentWord)
                }
                withStyle(SpanStyle(color = colors.foreground, fontStyle = FontStyle.Normal)) {
                    append(".")
                }
            },
            fontFamily = InstrumentSerifFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 42.sp,
            lineHeight = 42.sp,
            letterSpacing = (-0.8).sp,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                color = colors.mutedForeground,
                fontFamily = DmSansFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }
    }
}

@Composable
fun EditorialCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = OpenstyleTheme.colors
    val shape = RoundedCornerShape(14.dp)
    val bg = if (highlighted) {
        colors.primary.copy(alpha = 0.06f)
    } else {
        colors.card
    }
    val borderColor = if (highlighted) colors.primary.copy(alpha = 0.45f) else colors.border

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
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
            .clip(RoundedCornerShape(14.dp))
            .background(colors.card)
            .drawBehind {
                val stroke = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
                )
                drawRoundRect(
                    color = colors.border,
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                    style = stroke,
                )
            }
            .padding(horizontal = 24.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

@Composable
fun OliveBadge(
    text: String,
    modifier: Modifier = Modifier,
    showDot: Boolean = false,
) {
    val colors = OpenstyleTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(colors.accent)
            .border(1.dp, colors.primary.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text.uppercase(Locale.getDefault()),
            color = colors.accentForeground,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            letterSpacing = 0.8.sp,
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
    val bg = if (isDestructive) colors.destructive.copy(alpha = 0.14f) else colors.secondary
    val fg = if (isDestructive) colors.destructive else colors.mutedForeground
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = text.uppercase(Locale.getDefault()),
            color = fg,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            letterSpacing = 0.8.sp,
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
                    .background(if (i <= filled) colors.primary else colors.border),
            )
        }
    }
}

@Composable
fun EditorialProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val colors = OpenstyleTheme.colors
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(colors.muted),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.primary),
        )
    }
}

enum class EditorialButtonStyle {
    INK,
    OLIVE,
    OUTLINE,
    DESTRUCTIVE_OUTLINE,
}

@Composable
fun EditorialButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: EditorialButtonStyle = EditorialButtonStyle.INK,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = OpenstyleTheme.colors
    val shape = RoundedCornerShape(8.dp)
    val contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)

    when (style) {
        EditorialButtonStyle.INK, EditorialButtonStyle.OLIVE -> {
            val container = if (style == EditorialButtonStyle.INK) colors.foreground else colors.primary
            val content = if (style == EditorialButtonStyle.INK) colors.background else colors.primaryForeground
            Button(
                onClick = onClick,
                modifier = modifier,
                enabled = enabled,
                shape = shape,
                contentPadding = contentPadding,
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = container,
                    contentColor = content,
                    disabledContainerColor = colors.muted,
                    disabledContentColor = colors.mutedForeground,
                ),
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    fontFamily = DmSansFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                )
            }
        }

        EditorialButtonStyle.OUTLINE, EditorialButtonStyle.DESTRUCTIVE_OUTLINE -> {
            val fg = if (style == EditorialButtonStyle.DESTRUCTIVE_OUTLINE) colors.destructive else colors.foreground
            val br = if (style == EditorialButtonStyle.DESTRUCTIVE_OUTLINE) colors.destructive.copy(alpha = 0.5f) else colors.border
            OutlinedButton(
                onClick = onClick,
                modifier = modifier,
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
                    fontFamily = DmSansFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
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
