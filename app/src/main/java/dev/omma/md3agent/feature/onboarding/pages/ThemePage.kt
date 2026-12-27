package dev.omma.md3agent.feature.onboarding.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Palette
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.ThemeAccent
import dev.omma.md3agent.data.settings.ThemeMode
import dev.omma.md3agent.feature.onboarding.OnboardingState
import dev.omma.md3agent.feature.onboarding.PageScaffold
import dev.omma.md3agent.feature.onboarding.reveal
import dev.omma.md3agent.feature.settings.ThemeAccentPicker
import dev.omma.md3agent.feature.settings.ThemeModePicker

/**
 * Theme step: a proper header, then two labelled cards — mode first,
 * accent second. Both apply immediately through the view model, exactly
 * as before; only the presentation changed.
 */
@Composable
fun ThemePage(state: OnboardingState, onMode: (ThemeMode) -> Unit, onAccent: (ThemeAccent) -> Unit) {
    PageScaffold(
        title = stringResource(R.string.onboarding_theme_title),
        body = stringResource(R.string.onboarding_theme_body),
        icon = MaterialSymbols.Rounded.Palette,
    ) {
        ThemeSection(
            title = stringResource(R.string.onboarding_theme_mode),
            body = stringResource(R.string.onboarding_theme_mode_body),
            modifier = Modifier.reveal(2),
        ) {
            ThemeModePicker(selected = state.themeMode, onSelect = onMode)
        }
        ThemeSection(
            title = stringResource(R.string.onboarding_theme_accent),
            body = stringResource(R.string.onboarding_theme_accent_body),
            modifier = Modifier.reveal(3),
        ) {
            ThemeAccentPicker(selected = state.themeAccent, onSelect = onAccent)
        }
    }
}

@Composable
private fun ThemeSection(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLargeEmphasized)
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            content()
        }
    }
}
