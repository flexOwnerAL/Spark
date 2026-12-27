package dev.omma.md3agent.feature.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

/**
 * Parts of the real header / composer the visual editor can select by
 * tapping the part itself in its preview. In the real chat
 * [LocalEditorPartTap] is null and nothing changes; the editor provides
 * a handler and every wrapped part gets an inert tap overlay, so the
 * preview components keep their real layout while each part (title,
 * model, back, menu, attach, input, mic, send) is individually tappable.
 */
enum class EditorPart {
    HEADER_BACK,
    HEADER_TITLE,
    HEADER_MODEL,
    HEADER_MENU,
    HEADER_CONTEXT,
    HEADER_SUBTITLE,
    COMPOSER_ATTACH,
    COMPOSER_INPUT,
    COMPOSER_MIC,
    COMPOSER_SEND,
}

val LocalEditorPartTap = compositionLocalOf<((EditorPart) -> Unit)?> { null }

/** Wraps [content]; in the editor preview a tap selects [part] instead of acting. */
@Composable
internal fun EditorPartTap(
    part: EditorPart,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val onTap = LocalEditorPartTap.current
    if (onTap == null) {
        Box(modifier) { content() }
        return
    }
    Box(modifier) {
        content()
        Box(
            Modifier
                .matchParentSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onTap(part) },
        )
    }
}
