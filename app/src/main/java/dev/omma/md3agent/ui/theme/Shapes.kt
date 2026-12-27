package dev.omma.md3agent.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import dev.omma.md3agent.data.settings.UiShapeStyle

/**
 * The stock M3E shapes, with every corner radius multiplied by [cornerScale]
 * (the «Внешний вид» → corner roundness setting; 1 = stock). [style] changes
 * the character on top: PILL makes every corner fully round, SQUARE flattens
 * the radii to a small fixed corner.
 */
fun assistantShapes(cornerScale: Float, style: UiShapeStyle = UiShapeStyle.ROUNDED): Shapes {
    val scale = cornerScale.coerceIn(MIN_CORNER_SCALE, MAX_CORNER_SCALE)
    fun radius(base: Float) = when (style) {
        UiShapeStyle.ROUNDED -> RoundedCornerShape((base * scale).dp)
        UiShapeStyle.PILL -> RoundedCornerShape(percent = 50)
        UiShapeStyle.SQUARE -> RoundedCornerShape((base * SQUARE_FACTOR * scale).dp)
    }
    return Shapes(
        extraSmall = radius(12f),
        small = radius(18f),
        medium = radius(26f),
        large = radius(32f),
        extraLarge = radius(40f),
        largeIncreased = radius(36f),
        extraLargeIncreased = radius(44f),
        extraExtraLarge = radius(48f),
    )
}

val AssistantShapes: Shapes = assistantShapes(1f)

private const val MIN_CORNER_SCALE = 0.4f
private const val MAX_CORNER_SCALE = 1.6f
private const val SQUARE_FACTOR = 0.18f
