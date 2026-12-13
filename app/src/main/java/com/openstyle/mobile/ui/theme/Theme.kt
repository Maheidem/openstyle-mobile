package com.openstyle.mobile.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.openstyle.mobile.data.prefs.ThemeMode

val LocalOpenstyleColors = staticCompositionLocalOf { MacLightColors }
val LocalAnimationsEnabled = staticCompositionLocalOf { true }

object OpenstyleTheme {
    val colors: OpenstyleColors
        @Composable get() = LocalOpenstyleColors.current
}

@Composable
fun OpenstyleTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    animationsEnabled: Boolean = !android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true) &&
        runCatching { android.animation.ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true),
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (useDark) MacDarkColors else MacLightColors

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = palette.primaryForeground,
            secondary = palette.secondary,
            onSecondary = palette.foreground,
            background = palette.background,
            onBackground = palette.foreground,
            surface = palette.card,
            onSurface = palette.foreground,
            surfaceVariant = palette.secondary,
            onSurfaceVariant = palette.mutedForeground,
            outline = palette.border,
            error = palette.destructive,
            onError = palette.primaryForeground,
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = palette.primaryForeground,
            secondary = palette.secondary,
            onSecondary = palette.foreground,
            background = palette.background,
            onBackground = palette.foreground,
            surface = palette.card,
            onSurface = palette.foreground,
            surfaceVariant = palette.secondary,
            onSurfaceVariant = palette.mutedForeground,
            outline = palette.border,
            error = palette.destructive,
            onError = palette.primaryForeground,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    CompositionLocalProvider(
        LocalOpenstyleColors provides palette,
        LocalAnimationsEnabled provides animationsEnabled,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = OpenstyleTypography,
            content = content,
        )
    }
}
