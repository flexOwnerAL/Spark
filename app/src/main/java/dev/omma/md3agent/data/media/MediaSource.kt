package dev.omma.md3agent.data.media

import java.io.File
import java.net.URLDecoder

data class MediaSource(val location: String) {
    val file: File? = localFile(location)

    val isPlayable: Boolean = file != null || location.startsWith("http://") || location.startsWith("https://")

    private companion object {
        const val FILE_URL_PREFIX = "file://"

        /** Same rule as RemoteImages.localFile, which is private upstream now. */
        fun localFile(url: String): File? = when {
            url.startsWith(FILE_URL_PREFIX) -> File(
                runCatching { URLDecoder.decode(url.removePrefix(FILE_URL_PREFIX), Charsets.UTF_8.name()) }
                    .getOrDefault(url.removePrefix(FILE_URL_PREFIX)),
            )
            url.startsWith("/") && !url.startsWith("//") -> File(url)
            else -> null
        }
    }
}
