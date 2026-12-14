package com.luckring.self.ui.motion

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Chrome / native Android layered-sheet Material 3 Expressive motion specs.
 *
 * Detail push and Predictive Back pop stay 100% opaque (zero fadeOut/fadeIn) so upper and lower
 * layers never bleed into a double-exposure and never flash when a gesture commits or cancels.
 */
object ExpressiveMotion {
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    private const val SHEET_DURATION_MS = 300

    /** Top-level tab switch: fast simultaneous fade without blank-frame gap. */
    fun tabContentTransform(): ContentTransform =
        fadeIn(animationSpec = tween(durationMillis = 160, easing = EmphasizedDecelerate)) togetherWith
            fadeOut(animationSpec = tween(durationMillis = 140, easing = EmphasizedAccelerate))

    /** Forward push: upper detail sheet slides in cleanly from the right edge at 100% opacity. */
    fun detailEnter(): EnterTransition =
        slideInHorizontally(
            initialOffsetX = { fullWidth -> fullWidth },
            animationSpec = tween(durationMillis = SHEET_DURATION_MS, easing = EmphasizedDecelerate),
        )

    /** Underlying root parallax slide during forward push (100% opaque). */
    fun rootExitOnPush(): ExitTransition =
        slideOutHorizontally(
            targetOffsetX = { fullWidth -> -(fullWidth * 0.25f).toInt() },
            animationSpec = tween(durationMillis = SHEET_DURATION_MS, easing = EmphasizedDecelerate),
        )

    /** Predictive Back pop enter: lower root parallax returns from -25% to 0% at 100% opacity. */
    fun rootPopEnter(): EnterTransition =
        slideInHorizontally(
            initialOffsetX = { fullWidth -> -(fullWidth * 0.25f).toInt() },
            animationSpec = tween(durationMillis = SHEET_DURATION_MS, easing = EmphasizedDecelerate),
        )

    /**
     * Predictive Back pop exit: upper detail sheet stays 100% opaque and tracks finger
     * horizontally to the right edge (+100%) — matching Chrome's layered sheet gesture.
     */
    fun detailPopExit(): ExitTransition =
        slideOutHorizontally(
            targetOffsetX = { fullWidth -> fullWidth },
            animationSpec = tween(durationMillis = SHEET_DURATION_MS, easing = EmphasizedDecelerate),
        )
}

@Composable
fun OpaqueScreenSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        color = MaterialTheme.colorScheme.background,
        content = content,
    )
}

/**
 * Upper-layer detail sheet container: always 100% opaque, gaining rounded left corners,
 * elevation shadow, and a subtle edge rim while sliding or scrubbed by Predictive Back.
 */
@Composable
fun DetailSheetSurface(
    isTransitioning: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = if (isTransitioning) {
        RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)
    } else {
        RectangleShape
    }
    val border = if (isTransitioning) {
        BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f))
    } else {
        null
    }
    Surface(
        modifier = modifier.fillMaxSize(),
        shape = shape,
        color = MaterialTheme.colorScheme.background,
        shadowElevation = if (isTransitioning) 24.dp else 0.dp,
        border = border,
        content = content,
    )
}

/**
 * Soft dark depth scrim cast onto the underlying root page while a detail sheet sits above it.
 */
@Composable
fun UnderlyingDepthScrim(
    dimmed: Boolean,
    modifier: Modifier = Modifier,
) {
    val alpha by animateFloatAsState(
        targetValue = if (dimmed) 0.36f else 0f,
        animationSpec = tween(durationMillis = 260, easing = ExpressiveMotion.EmphasizedDecelerate),
        label = "underlyingDepthScrim",
    )
    if (alpha > 0.001f) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = alpha)),
        )
    }
}
