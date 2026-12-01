package com.example.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.domain.ThemeMode

@Composable
fun rememberGlassEnabled(
    reduceEffectsSetting: Boolean,
    themeMode: ThemeMode = ThemeMode.DARK,
): Boolean {
    val context = LocalContext.current
    return remember(reduceEffectsSetting, themeMode) {
        if (reduceEffectsSetting) return@remember false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return@remember false

        val isLowRam = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.isLowRamDevice ?: false
        }.getOrDefault(false)
        if (isLowRam) return@remember false

        val animScale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
        }.getOrDefault(1.0f)
        if (animScale == 0f) return@remember false

        true
    }
}

/**
 * Solid, minimal card surface (replaces the liquid glass look with a clean 20dp card + 1dp hairline border).
 * Preserves exact function signature for zero breakage across all screens.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape = RoundedCornerShape(20.dp),
    isGlassEnabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.surfaceContainer,
    borderAlpha: Float = 1.0f,
): Modifier {
    return this
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainer)
        .border(1.dp, MaterialTheme.colorScheme.outline, shape)
}

/**
 * No-op background container (removes the drifting neon radial blobs).
 */
@Composable
fun DriftingBackgroundBlobs(
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
) {
    // Intentionally empty: removed neon background blobs for a clean, minimal look.
}

/**
 * Subtle button press scale animation helper (0.97 scale, low bouncy spring, gentle haptic).
 */
@Composable
fun Modifier.pressScale(
    enabled: Boolean = true,
    hapticsEnabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "press_scale",
    )

    LaunchedEffect(isPressed) {
        if (isPressed && hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
