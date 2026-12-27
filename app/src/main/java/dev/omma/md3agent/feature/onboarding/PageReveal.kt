package dev.omma.md3agent.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs

const val LATE_ORDER = 6

val LocalPageOffset = compositionLocalOf<() -> Float> { { 0f } }

/**
 * Page-transition motion: elements trail the pager by [order] (parallax),
 * fade and settle slightly while their page is off-centre, so steps
 * cross-fade into each other instead of sliding as one stiff sheet.
 * Visual only — never haptics.
 */
@Composable
fun Modifier.reveal(order: Int): Modifier {
    val offset = LocalPageOffset.current
    return graphicsLayer {
        val distance = abs(offset()).coerceAtMost(1f)
        translationX = offset() * order * OnboardingMotion.TRAIL.toPx()
        alpha = 1f - distance * OFF_CENTRE_FADE
        val scale = 1f - distance * OFF_CENTRE_SHRINK
        scaleX = scale
        scaleY = scale
    }
}

private const val OFF_CENTRE_FADE = 0.45f
private const val OFF_CENTRE_SHRINK = 0.03f
