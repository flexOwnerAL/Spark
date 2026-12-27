package dev.omma.md3agent.ui.media

import dev.omma.md3agent.ui.pictures.Picture
import dev.omma.md3agent.ui.pictures.PictureSyntax

data class MediaItem(
    val kind: MediaKind,
    val location: String,
    val title: String,
    val subtitle: String?,
    val compact: Boolean,
    val cover: String?,
)

object MediaSyntax {
    fun line(line: String): MediaItem? {
        val single = PictureSyntax.line(line)?.singleOrNull() ?: return null
        val kind = MediaKind.ofLocation(single.url) ?: return null
        return item(kind, single)
    }

    private fun item(kind: MediaKind, picture: Picture): MediaItem {
        // Our PictureSyntax already split the markdown title into picture
        // options + caption; media options (compact / cover=) are not
        // picture options, so they survive inside the caption text and are
        // parsed back out here, mirroring the upstream titled() shape:
        // "compact | subtitle", "cover=<url> | subtitle", or plain subtitle.
        val whole = picture.caption.orEmpty().trim()
        val bar = whole.indexOf(SUBTITLE_SEPARATOR)
        val head = if (bar >= 0) whole.substring(0, bar) else whole
        val options = Options.parse(head)
        val subtitle = when {
            options == null -> whole.ifEmpty { null }
            bar >= 0 -> whole.substring(bar + 1).trim().ifEmpty { null }
            else -> null
        }
        val applied = options ?: Options()
        return MediaItem(kind, picture.url, picture.description, subtitle, applied.compact, applied.cover)
    }

    private data class Options(val compact: Boolean = false, val cover: String? = null) {
        companion object {
            private val SEPARATORS = Regex("""[\s,;]+""")
            private const val COMPACT = "compact"
            private val COVER_KEYS = listOf("cover=", "poster=")

            fun parse(text: String): Options? {
                var options = Options()
                for (token in text.split(SEPARATORS).filter { it.isNotEmpty() }) {
                    val coverKey = COVER_KEYS.firstOrNull { token.startsWith(it, ignoreCase = true) }
                    options = when {
                        token.equals(COMPACT, ignoreCase = true) -> options.copy(compact = true)
                        coverKey != null && token.length > coverKey.length -> options.copy(cover = token.substring(coverKey.length))
                        else -> return null
                    }
                }
                return options
            }
        }
    }

    private const val SUBTITLE_SEPARATOR = '|'
}
