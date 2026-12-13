package com.openstyle.mobile.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

class OpenstyleHaptics(
    private val view: View,
) {
    /** Subtle light tick for word seek, filter chips, speed toggle, and search match stepping. */
    fun tick() {
        runCatching {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    /** Crisp confirmation pulse for recording start/pause/stop and clipboard copy. */
    fun confirm() {
        runCatching {
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.KEYBOARD_TAP
            }
            view.performHapticFeedback(code)
        }
    }
}

@Composable
fun rememberOpenstyleHaptics(): OpenstyleHaptics {
    val view = LocalView.current
    return remember(view) { OpenstyleHaptics(view) }
}
