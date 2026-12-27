package dev.omma.md3agent.system.share

import android.content.Intent
import android.net.Uri
import android.os.Build

/**
 * Content another app handed to Spark through the share sheet
 * (ACTION_SEND / ACTION_SEND_MULTIPLE) or the text-selection menu
 * (ACTION_PROCESS_TEXT). Parsed in MainActivity, consumed by the nav host,
 * which drops it into the new-chat composer as a draft: the user sees and
 * can edit it before anything is sent to a model.
 */
data class SharedIntake(
    val text: String = "",
    val imageUris: List<Uri> = emptyList(),
) {
    val isEmpty: Boolean get() = text.isBlank() && imageUris.isEmpty()

    companion object {
        fun parse(intent: Intent?): SharedIntake? {
            intent ?: return null
            return when (intent.action) {
                Intent.ACTION_SEND -> {
                    val text = listOfNotNull(
                        intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()?.takeIf { it.isNotEmpty() },
                        intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim()?.takeIf { it.isNotEmpty() },
                    ).distinct().joinToString("\n")
                    val stream = intent.streamUri()
                    SharedIntake(text, listOfNotNull(stream)).takeUnless { it.isEmpty }
                }
                Intent.ACTION_SEND_MULTIPLE -> {
                    val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                    SharedIntake(text, intent.streamUris()).takeUnless { it.isEmpty }
                }
                Intent.ACTION_PROCESS_TEXT -> {
                    val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
                    SharedIntake(text).takeUnless { it.isEmpty }
                }
                else -> null
            }
        }

        @Suppress("DEPRECATION")
        private fun Intent.streamUri(): Uri? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
            }

        @Suppress("DEPRECATION")
        private fun Intent.streamUris(): List<Uri> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            } else {
                getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
            }
    }
}
