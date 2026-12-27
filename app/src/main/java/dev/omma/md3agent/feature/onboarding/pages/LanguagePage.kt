package dev.omma.md3agent.feature.onboarding.pages

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Translate
import dev.omma.md3agent.R
import dev.omma.md3agent.feature.onboarding.ChoiceCard
import dev.omma.md3agent.feature.onboarding.PageScaffold
import dev.omma.md3agent.feature.onboarding.reveal
import dev.omma.md3agent.ui.locale.AppLanguage

/**
 * Language step, right after Welcome: one card per supported language,
 * named in itself. Picking one re-localises the whole onboarding live
 * (LocalizedContent) and is applied for real when onboarding finishes;
 * it can be changed later in Settings › Appearance › Language.
 */
@Composable
fun LanguagePage(language: AppLanguage, onLanguage: (AppLanguage) -> Unit) {
    PageScaffold(
        title = stringResource(R.string.onboarding_language_title),
        body = stringResource(R.string.onboarding_language_body),
        icon = MaterialSymbols.Rounded.Translate,
    ) {
        AppLanguage.entries.forEachIndexed { index, option ->
            ChoiceCard(
                icon = MaterialSymbols.Rounded.Translate,
                label = option.nativeName,
                selected = option == language,
                onClick = { onLanguage(option) },
                modifier = Modifier.reveal(index + 2),
            )
        }
    }
}
