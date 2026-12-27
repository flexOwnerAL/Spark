package dev.omma.md3agent.feature.chat.lightbox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Close
import dev.omma.md3agent.App
import dev.omma.md3agent.R
import dev.omma.md3agent.data.media.MediaSource
import dev.omma.md3agent.feature.chat.VideoSurface
import dev.omma.md3agent.ui.components.morphPress
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.ui.graphics.vector.ImageVector

@Composable
internal fun VideoViewer(location: String, title: String, onDismiss: () -> Unit) {
    val media = (LocalContext.current.applicationContext as App).container.inlineMedia
    val source = remember(location) { MediaSource(location) }
    var failed by remember(location) { mutableStateOf(!source.isPlayable) }
    LaunchedEffect(location) { media.audio.stop() }

    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {}) {
        if (failed) {
            Text(stringResource(R.string.media_unavailable), color = Color.White, modifier = Modifier.align(Alignment.Center))
        } else {
            Box(Modifier.fillMaxSize().navigationBarsPadding()) {
                VideoSurface(source, media, onFailed = { failed = true })
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().systemBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            VideoChromeButton(MaterialSymbols.Rounded.Close, stringResource(R.string.lightbox_close), onDismiss)
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, modifier = Modifier.weight(1f))
        }
    }
}

/** Same chrome button as the image lightbox (theirs is private to that file). */
@Composable
private fun VideoChromeButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = BUTTON_CONTAINER, contentColor = Color.White),
        modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f),
    ) { Icon(icon, contentDescription = label) }
}

private val BUTTON_CONTAINER = Color.White.copy(alpha = 0.14f)
