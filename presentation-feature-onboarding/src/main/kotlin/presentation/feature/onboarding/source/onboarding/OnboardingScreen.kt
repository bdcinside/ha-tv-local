package presentation.feature.onboarding.source.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.orbitmvi.orbit.compose.collectAsState
import org.orbitmvi.orbit.compose.collectSideEffect
import presentation.core.navigation.api.core.composition.LocalAppNavigator
import presentation.core.navigation.api.source.destination.Destination
import presentation.core.ui.source.kit.atom.snackbar.rememberStackedSnackbarHostState

/** Local onboarding: no runtime or special permission requests. */
@Composable
public fun OnboardingScreen(viewModel: OnboardingViewModel = koinViewModel()) {
    val context = LocalContext.current
    val appNavigator = LocalAppNavigator.current
    val state by viewModel.collectAsState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    val snackbarHostState = rememberStackedSnackbarHostState()

    viewModel.collectSideEffect { effect ->
        when (effect) {
            OnboardingSideEffect.GoToMainEffect -> {
                keyboardController?.hide()
                focusManager.clearFocus()
                // Small delay to let the system hide the keyboard before navigation
                // This is crucial for older Android versions (API 26-28)
                scope.launch {
                    kotlinx.coroutines.delay(100)
                    appNavigator?.navigate(Destination.Main)
                }
            }
            is OnboardingSideEffect.ShowError -> {
                snackbarHostState.showSnackbar(
                    title = context.getString(effect.messageId),
                )
            }
        }
    }

    OnboardingContent(
        state = state,
        onIntent = viewModel::handleIntent,
        snackbarHostState = snackbarHostState,
    )
}
