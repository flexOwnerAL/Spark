package dev.omma.md3agent.feature.chat.lightbox

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.omma.md3agent.data.files.ViewableFile
import dev.omma.md3agent.ui.files.openFile

fun Lightbox?.open(context: Context, file: ViewableFile) = when {
    this != null && file.isImage -> show(listOf(file), 0)
    // The merged Lightbox has no showDocument yet, so documents still open
    // in an external app; DocumentViewer is ready once the host grows one.
    else -> context.openFile(file)
}

@Composable
fun rememberFileOpener(): (ViewableFile) -> Unit {
    val context = LocalContext.current
    val lightbox = LocalLightbox.current
    return remember(context, lightbox) { { file -> lightbox.open(context, file) } }
}
