package dev.omma.md3agent.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Press feedback used to be a spring scale-down; that read as a plain zoom,
 * so scale press feedback is gone centrally: this is now a no-op and every
 * caller keeps its ripple/selection feedback. Use [morphPress] for the
 * MD3 Expressive shape morph instead. Visual only, never haptics.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun Modifier.pressedScale(
    interactions: MutableInteractionSource,
    pressedScale: Float = 0.96f,
): Modifier = this

/**
 * One-shot entrance: fade + slight rise + settle scale, optionally staggered
 * by [delayMillis]. For static columns/rows; lazy lists should prefer
 * `Modifier.animateItem()` so scrolling does not replay it.
 */
@Composable
fun Modifier.appear(delayMillis: Int = 0): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (delayMillis > 0) delay(delayMillis.toLong())
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }
    val risePx = with(LocalDensity.current) { APPEAR_RISE.toPx() }
    val value = progress.value
    return graphicsLayer {
        alpha = value.coerceIn(0f, 1f)
        translationY = (1f - value) * risePx
        val scale = APPEAR_START_SCALE + (1f - APPEAR_START_SCALE) * value
        scaleX = scale
        scaleY = scale
    }
}

/** Fade spec shared by lazy-list item entrances on the touched screens. */
val ItemFadeSpec = tween<Float>(durationMillis = 260)

private val APPEAR_RISE = 14.dp
private const val APPEAR_START_SCALE = 0.97f

/**
 * Pressed corner radius for the morph: a rounded square, never a sharp box
 * and never a subtle change. About 28% of the resting radius (28.dp pill ->
 * ~8.dp, 24.dp circle -> ~7.dp), honouring a larger explicit [pressedRadius]
 * up to 45% of rest so the morph always stays clearly visible.
 */
private fun pressedTargetRadius(restRadius: Dp, pressedRadius: Dp): Dp =
    maxOf(pressedRadius, restRadius * 0.28f).coerceAtMost(restRadius * 0.45f)

/** MD3 Expressive spatial spring for the press morph: fast, slight overshoot. */
private fun <T> morphSpring() = spring<T>(dampingRatio = 0.75f, stiffness = 650f)

/**
 * MD3 Expressive press morph shape: corner radius springs from fully rounded
 * (pill/circle) to a rounded square while pressed and back on release.
 * Visual only, never haptics. Pass the same [interactions] to the clickable
 * so the morph follows the real press/long-press.
 */
@Composable
fun pressMorphShape(
    interactions: MutableInteractionSource,
    restRadius: Dp = 28.dp,
    pressedRadius: Dp = 4.dp,
): Shape {
    val pressed by interactions.collectIsPressedAsState()
    val target = pressedTargetRadius(restRadius, pressedRadius)
    val radius by animateFloatAsState(
        targetValue = if (pressed) target.value else restRadius.value,
        animationSpec = morphSpring(),
        label = "pressMorphRadius",
    )
    return RoundedCornerShape(radius.dp.coerceAtLeast(2.dp))
}

/**
 * Real MD3 Expressive shape morph for any clickable element, without needing
 * its interaction source: observes the pointer in the Initial pass (never
 * consumes it, so clicks/ripples/scrolls behave as before) and springs the
 * component's own outline from the resting pill/circle ([restRadius]) to a
 * rounded square ([pressedTargetRadius]) and back.
 *
 * There is deliberately no scale/zoom at all: [pressedScale] is accepted for
 * call-site compatibility and ignored. The outline morphs because the clip
 * radius animates, and on API 33+ a small shader fills only the corner
 * crescents that the squarer outline exposes (sampling just inside the
 * resting outline, where the flat container colour is) while every interior
 * pixel — text, icon, ripple — stays exactly where it was. No overlay and
 * no outline stroke is drawn. Below API 33 the clip morph alone still shows
 * on components that morph their own container shape (M3 buttons).
 * Visual only, never haptics.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun Modifier.morphPress(
    restRadius: Dp = 28.dp,
    pressedRadius: Dp = 4.dp,
    pressedScale: Float = 0.92f,
    clip: Boolean = true,
): Modifier {
    var pressed by remember { mutableStateOf(false) }
    val fraction = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = morphSpring(),
        label = "morphPressFraction",
    )
    val density = LocalDensity.current
    val restRadiusPx = with(density) { restRadius.toPx() }
    val targetRadius = pressedTargetRadius(restRadius, pressedRadius)
    // Compiled once per element; if the shader ever fails to compile the
    // morph degrades to clip-only instead of crashing the press.
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(MORPH_SHADER) }.getOrNull()
        } else {
            null
        }
    }
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                pressed = event.changes.any { it.pressed }
            }
        }
    }.graphicsLayer {
        // Read inside the layer block: animation frames invalidate only this
        // layer, not the composition. No scaleX/scaleY anywhere.
        val value = fraction.value
        if (clip) {
            this.clip = true
            val radius = restRadius + (targetRadius - restRadius) * value
            shape = RoundedCornerShape(radius.coerceIn(2.dp, restRadius + 4.dp))
        }
        renderEffect = if (shader != null && clip && value > 0.001f && size.width > 0f && size.height > 0f) {
            shader.setFloatUniform("uSize", size.width, size.height)
            shader.setFloatUniform("uRestRadius", restRadiusPx)
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "uContent").asComposeRenderEffect()
        } else {
            null
        }
    }
}

/**
 * Fills the corner crescents between the resting rounded outline and the
 * morphed squarer clip. Pixels inside the resting outline are sampled
 * unchanged, so the content never zooms or distorts; only the newly exposed
 * corner area takes the container colour from just inside the resting edge.
 */
private const val MORPH_SHADER = """
    uniform shader uContent;
    uniform float2 uSize;
    uniform float uRestRadius;

    half4 main(float2 fragCoord) {
        float2 halfSize = uSize * 0.5;
        float radius = min(uRestRadius, min(halfSize.x, halfSize.y));
        float2 p = fragCoord - halfSize;
        float2 q = abs(p) - halfSize + float2(radius);
        float2 corner = max(q, float2(0.0));
        float dist = length(corner) + min(max(q.x, q.y), 0.0) - radius;
        if (dist <= 0.0) {
            return uContent.eval(fragCoord);
        }
        float2 grad = sign(p) * (corner / max(length(corner), 0.001));
        float2 src = clamp(fragCoord - grad * (dist + 1.5), float2(0.5), uSize - float2(0.5));
        return uContent.eval(src);
    }
"""

/**
 * Morphs an existing [shape] (e.g. a segmented settings-card shape) toward
 * squarer corners while [interactions] is pressed, keeping each corner's
 * proportion. Non-rounded shapes pass through unchanged.
 */
@Composable
fun morphShape(
    shape: Shape,
    interactions: MutableInteractionSource,
    pressedFactor: Float = 0.3f,
): Shape {
    val pressed by interactions.collectIsPressedAsState()
    val factor by animateFloatAsState(
        targetValue = if (pressed) pressedFactor else 1f,
        animationSpec = morphSpring(),
        label = "morphShapeFactor",
    )
    if (shape !is RoundedCornerShape || factor == 1f) return shape
    fun scaled(corner: androidx.compose.foundation.shape.CornerSize) =
        object : androidx.compose.foundation.shape.CornerSize {
            override fun toPx(shapeSize: androidx.compose.ui.geometry.Size, density: androidx.compose.ui.unit.Density): Float =
                corner.toPx(shapeSize, density) * factor
        }
    return RoundedCornerShape(
        topStart = scaled(shape.topStart),
        topEnd = scaled(shape.topEnd),
        bottomEnd = scaled(shape.bottomEnd),
        bottomStart = scaled(shape.bottomStart),
    )
}
