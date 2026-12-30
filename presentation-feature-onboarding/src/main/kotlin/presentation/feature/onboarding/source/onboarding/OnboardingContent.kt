package presentation.feature.onboarding.source.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import presentation.core.styling.core.Theme
import presentation.core.ui.source.kit.atom.container.SafeContainer
import presentation.core.ui.source.kit.atom.gradient.backgroundGradient
import presentation.core.ui.source.kit.atom.snackbar.StackedSnakbarHostState
import presentation.core.ui.source.kit.atom.snackbar.rememberStackedSnackbarHostState
import presentation.core.ui.source.kit.organism.server.LocalServerEditor

/** A single local-server form — no welcome page, pager, keyboard focus trap or finish slide. */
@Composable
internal fun OnboardingContent(
    state: OnboardingState,
    onIntent: (OnboardingIntent) -> Unit,
    snackbarHostState: StackedSnakbarHostState = rememberStackedSnackbarHostState(),
) {
    SafeContainer(
        modifier = Modifier.fillMaxSize().background(backgroundGradient()),
        snackbarHostState = snackbarHostState,
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Home Assistant Server", style = Theme.typography.title, color = Theme.color.inkMain)
                Text(
                    "Mit OK das Feld bearbeiten. Fertig oder Zurück beendet die Tastatur.",
                    style = Theme.typography.body,
                    color = Theme.color.inkMain,
                )
                LocalServerEditor(
                    savedUrl = state.dashboardUrls?.dashboardUrl,
                    submitLabel = if (state.isConnecting) "Verbinde …" else "Verbinden",
                    enabled = !state.isConnecting,
                    initialFocus = true,
                    onSubmit = { onIntent(OnboardingIntent.OnFinishIntent(it)) },
                )
            }
        }
    }
}
