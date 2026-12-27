package dev.omma.md3agent.feature.settings

import dev.omma.md3agent.ui.components.morphPress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.omma.md3agent.R
import dev.omma.md3agent.ui.components.AppBottomSheet
import kotlin.math.roundToInt

/** "#RRGGBB" for an opaque colour. */
internal fun Color.toHexString(): String = "#%06X".format(toArgb() and RGB_MASK)

/** Parses RRGGBB / #RRGGBB / AARRGGBB / #AARRGGBB; null when it is not a colour. */
internal fun parseHexColor(text: String): Color? {
    val digits = text.trim().removePrefix("#")
    if (digits.length != 6 && digits.length != 8) return null
    val value = digits.toLongOrNull(16) ?: return null
    return Color(if (digits.length == 6) value or OPAQUE_ALPHA else value or OPAQUE_ALPHA)
}

private fun hsvOf(color: Color): FloatArray {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    return hsv
}

/**
 * HSV picker: saturation/value square, hue strip, ready palette and hex input.
 * Keeps its own HSV state (seeded from [color]) so dragging through grey/black
 * does not lose the hue; every change is reported through [onColorChange].
 */
@Composable
internal fun ColorPicker(color: Color, onColorChange: (Color) -> Unit, modifier: Modifier = Modifier) {
    val initial = remember { hsvOf(color) }
    var hue by remember { mutableFloatStateOf(initial[0]) }
    var saturation by remember { mutableFloatStateOf(initial[1]) }
    var value by remember { mutableFloatStateOf(initial[2]) }
    var hex by remember { mutableStateOf(color.toHexString()) }
    var hexFocused by remember { mutableStateOf(false) }

    fun emit(h: Float, s: Float, v: Float) {
        hue = h
        saturation = s
        value = v
        onColorChange(Color.hsv(h, s, v))
    }

    LaunchedEffect(color) {
        if (!hexFocused && parseHexColor(hex) != color) hex = color.toHexString()
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(SV_HEIGHT)
                .clip(RoundedCornerShape(20.dp))
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        emit(hue, (offset.x / size.width).coerceIn(0f, 1f), 1f - (offset.y / size.height).coerceIn(0f, 1f))
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            emit(hue, (offset.x / size.width).coerceIn(0f, 1f), 1f - (offset.y / size.height).coerceIn(0f, 1f))
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            emit(
                                hue,
                                (change.position.x / size.width).coerceIn(0f, 1f),
                                1f - (change.position.y / size.height).coerceIn(0f, 1f),
                            )
                        },
                    )
                },
        ) {
            Canvas(Modifier.matchParentSize()) {
                drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                val center = Offset(saturation * size.width, (1f - value) * size.height)
                drawCircle(Color.White, radius = THUMB_RADIUS, center = center)
                drawCircle(color, radius = THUMB_RADIUS - THUMB_RING, center = center)
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(HUE_HEIGHT)
                .clip(CircleShape)
                .pointerInput(Unit) {
                    detectTapGestures { offset -> emit((offset.x / size.width).coerceIn(0f, 1f) * FULL_TURN, saturation, value) }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset -> emit((offset.x / size.width).coerceIn(0f, 1f) * FULL_TURN, saturation, value) },
                        onDrag = { change, _ ->
                            change.consume()
                            emit((change.position.x / size.width).coerceIn(0f, 1f) * FULL_TURN, saturation, value)
                        },
                    )
                },
        ) {
            Canvas(Modifier.matchParentSize()) {
                drawRect(
                    Brush.horizontalGradient(
                        (0..HUE_STOPS).map { Color.hsv(it * FULL_TURN / HUE_STOPS, 1f, 1f) },
                    ),
                )
                val x = hue / FULL_TURN * size.width
                drawCircle(Color.White, radius = HUE_THUMB_RADIUS, center = Offset(x, size.height / 2f))
                drawCircle(Color.hsv(hue, 1f, 1f), radius = HUE_THUMB_RADIUS - THUMB_RING, center = Offset(x, size.height / 2f))
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PALETTE.forEach { swatch ->
                val selected = swatch.toArgb() == color.toArgb()
                Box(
                    Modifier
                        .size(SWATCH_SIZE)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                        )
                        .semantics {
                            contentDescription = swatch.toHexString()
                            role = Role.RadioButton
                            this.selected = selected
                        }
                        .morphPress(restRadius = SWATCH_SIZE / 2, pressedRadius = 4.dp, pressedScale = 0.94f).clickable {
                            val hsv = hsvOf(swatch)
                            emit(hsv[0], hsv[1], hsv[2])
                        },
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(PREVIEW_SIZE)
                    .clip(RoundedCornerShape(14.dp))
                    .background(color)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
            )
            OutlinedTextField(
                value = hex,
                onValueChange = { text ->
                    hex = text
                    parseHexColor(text)?.let { parsed ->
                        val hsv = hsvOf(parsed)
                        emit(hsv[0], hsv[1], hsv[2])
                    }
                },
                label = { Text(stringResource(R.string.color_picker_hex)) },
                singleLine = true,
                isError = hex.isNotBlank() && parseHexColor(hex) == null,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { hexFocused = it.isFocused },
            )
        }
    }
}

/** Bottom sheet wrapping [ColorPicker] with Cancel / Done. */
@Composable
internal fun ColorPickerSheet(
    title: String,
    initial: Color,
    onDismiss: () -> Unit,
    onPick: (Color) -> Unit,
) {
    var picked by remember { mutableStateOf(initial) }
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLargeEmphasized)
            ColorPicker(color = picked, onColorChange = { picked = it })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss, modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f)) { Text(stringResource(R.string.common_cancel)) }
                Button(onClick = { onPick(picked) }, modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f)) { Text(stringResource(R.string.common_done)) }
            }
        }
    }
}

internal fun argbOf(color: Color): Long = color.toArgb().toLong() and ARGB_MASK

internal fun colorOfArgb(argb: Long?): Color? = argb?.let { Color(it or OPAQUE_ALPHA) }

private val PALETTE = listOf(
    0xFFB3261E, 0xFFE4572E, 0xFFF2994A, 0xFFB26A00, 0xFFF2C94C, 0xFF8A9A00,
    0xFF5B7A00, 0xFF2E7D32, 0xFF1E7A5A, 0xFF006A66, 0xFF0077A8, 0xFF1565C0,
    0xFF3F51B5, 0xFF6750A4, 0xFF8E24AA, 0xFFA61C8C, 0xFF9C4068, 0xFFD81B60,
    0xFF7A4A21, 0xFF5A6672, 0xFF37474F, 0xFF212121, 0xFFFAFAFA, 0xFF455D93,
).map { Color(it) }

private val SV_HEIGHT = 180.dp
private val HUE_HEIGHT = 28.dp
private val SWATCH_SIZE = 48.dp
private val PREVIEW_SIZE = 52.dp
private const val THUMB_RADIUS = 14f
private const val HUE_THUMB_RADIUS = 12f
private const val THUMB_RING = 3f
private const val FULL_TURN = 360f
private const val HUE_STOPS = 12
private const val RGB_MASK = 0xFFFFFF
private const val ARGB_MASK = 0xFFFFFFFFL
private const val OPAQUE_ALPHA = 0xFF000000L

/** Rounded percent label helper shared by the settings sliders. */
internal fun percentLabel(fraction: Float): String = "${(fraction * 100).roundToInt()}%"
