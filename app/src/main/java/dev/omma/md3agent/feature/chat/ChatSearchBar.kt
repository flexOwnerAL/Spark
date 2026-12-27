package dev.omma.md3agent.feature.chat

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Close
import com.composables.icons.materialsymbols.rounded.Keyboard_arrow_down
import com.composables.icons.materialsymbols.rounded.Keyboard_arrow_up
import com.composables.icons.materialsymbols.rounded.Search
import dev.omma.md3agent.R
import dev.omma.md3agent.ui.components.morphPress

/**
 * In-chat search bar: query, "n of m" counter, previous/next (wrapping) and
 * close. The current match is highlighted in the message list itself.
 */
@Composable
fun ChatSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    current: Int,
    count: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 3.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Icon(MaterialSymbols.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text(stringResource(R.string.chat_search_hint)) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onNext() }),
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).focusRequester(focus),
            )
            Text(
                text = when {
                    query.isBlank() -> ""
                    count == 0 -> stringResource(R.string.chat_search_none)
                    else -> stringResource(R.string.chat_search_counter, current + 1, count)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(onClick = onPrevious, enabled = count > 0, modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f)) {
                Icon(MaterialSymbols.Rounded.Keyboard_arrow_up, contentDescription = stringResource(R.string.chat_search_previous))
            }
            IconButton(onClick = onNext, enabled = count > 0, modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f)) {
                Icon(MaterialSymbols.Rounded.Keyboard_arrow_down, contentDescription = stringResource(R.string.chat_search_next))
            }
            IconButton(onClick = onClose, modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f)) {
                Icon(MaterialSymbols.Rounded.Close, contentDescription = stringResource(R.string.chat_search_close))
            }
        }
    }
}
