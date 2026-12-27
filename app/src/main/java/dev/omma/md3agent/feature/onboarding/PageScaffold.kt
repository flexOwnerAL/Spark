package dev.omma.md3agent.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/**
 * One onboarding step: an expressive header (squircle icon badge, big
 * title, plain-language description) over the step's own content. Every
 * step gets a title and a description — no bare grids. The header rides
 * the pager parallax via [reveal], so it trails the content on swipes.
 */
@Composable
fun PageScaffold(
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    icon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = OnboardingMotion.ContentPadding, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(OnboardingMotion.SectionGap),
    ) {
        StepHeader(title = title, body = body, icon = icon)
        Column(verticalArrangement = Arrangement.spacedBy(OnboardingMotion.ItemGap), content = content)
    }
}

/** The shared step header, also used by steps with a custom layout. */
@Composable
fun StepHeader(title: String, body: String? = null, icon: ImageVector? = null, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(OnboardingMotion.TextGap)) {
        icon?.let { StepBadge(it, Modifier.reveal(0)) }
        Text(title, style = MaterialTheme.typography.headlineLargeEmphasized, modifier = Modifier.reveal(0))
        body?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.reveal(1),
            )
        }
    }
}

/** M3E squircle badge holding a step's icon. */
@Composable
fun StepBadge(icon: ImageVector, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(BADGE_CORNER),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier.size(BADGE_SIZE),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(BADGE_ICON_SIZE))
        }
    }
}

private val BADGE_SIZE = 56.dp
private val BADGE_CORNER = 18.dp
private val BADGE_ICON_SIZE = 28.dp
