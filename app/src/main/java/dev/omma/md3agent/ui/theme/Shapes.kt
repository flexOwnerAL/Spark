package dev.omma.md3agent.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * The stock M3E shapes, with every corner radius multiplied by [cornerScale]
 * (the «Внешний вид» → corner roundness setting; 1 = stock).
 */
fun assistantShapes(cornerScale: Float): Shapes {
    val scale = cornerScale.coerceIn(MIN_CORNER_SCALE, MAX_CORNER_SCALE)
    fun radius(base: Float) = RoundedCornerShape((base * scale).dp)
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
