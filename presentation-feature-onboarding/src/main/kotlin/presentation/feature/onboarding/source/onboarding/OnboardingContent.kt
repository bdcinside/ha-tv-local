package presentation.feature.onboarding.source.onboarding

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import java.net.URI
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import domain.core.source.model.DashboardOriginPolicy
import presentation.core.localisation.R
import presentation.core.styling.core.Theme
import presentation.core.ui.core.ext.fillMaxSquare
import presentation.core.ui.source.kit.atom.container.SafeContainer
import presentation.core.ui.source.kit.atom.gradient.backgroundGradient
import presentation.core.ui.source.kit.atom.icon.IcLogo48
import presentation.core.ui.source.kit.atom.icon.IcSuccess24
import presentation.core.ui.source.kit.atom.icon.IcWeb24
import presentation.core.ui.source.kit.atom.snackbar.StackedSnakbarHostState
import presentation.core.ui.source.kit.atom.snackbar.rememberStackedSnackbarHostState
import presentation.core.ui.source.kit.molecule.item.TextInputListItem
import presentation.core.ui.source.kit.organism.animatedsequence.AnimatedItem
import presentation.core.ui.source.kit.organism.animatedsequence.AnimationSequenceHost
import presentation.feature.onboarding.core.composable.pager.WizardPageData
import presentation.feature.onboarding.core.composable.pager.WizardPager
import presentation.feature.onboarding.core.composable.pager.WizardPagerAction
import presentation.feature.onboarding.core.composable.shape.AnimatedCookieShape

/**
 * The main UI content for the Onboarding screen.
 *
 * This Composable orchestrates the multi-step wizard, including local URL configuration, and a final confirmation slide. It manages immersive mode
 * and delegates navigation logic to the [WizardPager].
 *
 * @param state The current [OnboardingState] providing the saved dashboard URL.
 * @param onIntent Callback for dispatching user intents back to the ViewModel. Supported
 *   actions include navigation and completion.
 * @param snackbarHostState State for the Design System snackbar host.
 * @see OnboardingScreen
 * @see OnboardingViewModel
 * @see <a href="https://www.figma.com/design/STUB_REPLACE_ME">Figma</a>
 * @since 0.0.1
 */
@Composable
internal fun OnboardingContent(
    state: OnboardingState,
    onIntent: (OnboardingIntent) -> Unit,
    snackbarHostState: StackedSnakbarHostState = rememberStackedSnackbarHostState(),
) {
    val activity = LocalActivity.current
    val window = (activity)?.window

    if (window != null) {
        val controller =
            remember(window, Unit) {
                WindowCompat.getInsetsController(window, window.decorView)
            }

        LaunchedEffect(Unit) {
            // Hide both status bar and navigation bar
            controller.hide(WindowInsetsCompat.Type.systemBars())
            // Set behavior to show bars on swipe
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val pagerState = rememberPagerState(pageCount = { 3 })

    // Force hide keyboard when moving to the last slide (index 2 = final confirmation page)
    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage == 2) {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }
    }

    var serverHost by remember { mutableStateOf("") }
    var serverPort by remember { mutableStateOf("8123") }
    var useHttps by remember { mutableStateOf(false) }

    LaunchedEffect(state.dashboardUrls) {
        state.dashboardUrls?.let {
            val uri = runCatching { URI(it.dashboardUrl) }.getOrNull()
            if (uri != null && uri.host != null) {
                serverHost = uri.host
                useHttps = uri.scheme == "https"
                serverPort = (if (uri.port > 0) uri.port else if (useHttps) 443 else 80).toString()
            }
        }
    }

    val candidate = DashboardOriginPolicy.serverCandidate(serverHost, serverPort, useHttps)
    val isUrlsValid = candidate != null

    val onboardingPages =
        listOf(
            // Slide 1: Welcome - Initial branding and introduction to the app.
            WizardPageData(
                title = stringResource(R.string.onboarding_slide_1_title),
                description = stringResource(R.string.onboarding_slide_1_description),
                backgroundColor = Theme.color.brandVariant,
            ) {
                BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
                    AnimatedCookieShape(
                        modifier = Modifier.fillMaxSquare(maxWidth, maxHeight),
                        color = Theme.color.warning,
                    )
                    Image(
                        modifier =
                        Modifier
                            .fillMaxSquare(maxWidth, maxHeight, 1f, 0.7f)
                            .align(Alignment.Center),
                        imageVector = IcLogo48,
                        contentDescription = null,
                    )
                }
            },
            // Slide 2: Configuration - Collect the local dashboard URL.
            WizardPageData(
                title = stringResource(R.string.onboarding_slide_3_title),
                description = stringResource(R.string.onboarding_slide_3_description),
                backgroundColor = Theme.color.brandVariant,
                isNextEnabled = { isUrlsValid },
            ) {
                UrlConfigurationFields(
                    serverHost = serverHost,
                    serverPort = serverPort,
                    useHttps = useHttps,
                    onHostChange = { serverHost = it },
                    onPortChange = { serverPort = it },
                    onHttpsChange = { useHttps = it },
                    enabled = pagerState.currentPage == 1,
                )
            },
            // Slide 3: Final - Successful completion slide with visual confirmation.
            WizardPageData(
                title = stringResource(R.string.onboarding_slide_4_title),
                description = stringResource(R.string.onboarding_slide_4_description),
                backgroundColor = Theme.color.warning,
            ) {
                BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
                    AnimatedCookieShape(
                        modifier = Modifier.fillMaxSquare(maxWidth, maxHeight),
                        color = Theme.color.brand,
                    )
                    Image(
                        modifier =
                        Modifier
                            .fillMaxSquare(maxWidth, maxHeight, 1f, 0.5f)
                            .align(Alignment.Center),
                        colorFilter = ColorFilter.tint(Theme.color.inkMain),
                        imageVector = IcSuccess24,
                        contentDescription = null,
                    )
                }
            },
        )

    SafeContainer(
        modifier =
        Modifier
            .fillMaxSize()
            .background(backgroundGradient()),
        snackbarHostState = snackbarHostState,
    ) {
        AnimationSequenceHost {
            AnimatedItem(
                index = 0,
                enter =
                fadeIn(
                    tween(
                        durationMillis = 250,
                    ),
                ),
            ) {
                WizardPager(
                    pages = onboardingPages,
                    pagerState = pagerState,
                    onAction = { action ->
                        // Always try to hide keyboard on any pager action to be safe on older devices
                        keyboardController?.hide()
                        focusManager.clearFocus(force = true)

                        when (action) {
                            WizardPagerAction.OnFinishClick -> {
                                candidate?.let { onIntent(OnboardingIntent.OnFinishIntent(it)) }
                            }

                            WizardPagerAction.OnNextClick,
                            WizardPagerAction.OnBackClick,
                            -> {
                                // Focus already cleared above
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun UrlConfigurationFields(
    serverHost: String,
    serverPort: String,
    useHttps: Boolean,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onHttpsChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.sizeL, Alignment.CenterVertically),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sizeL)) {
            Column(Modifier.weight(3f)) {
                Text("IP-Adresse / lokaler Hostname")
                TextInputListItem(
                    modifier = Modifier.fillMaxWidth(),
                    initialText = serverHost,
                    onTextChanged = onHostChange,
                    placeholder = "192.168.1.10 / homeassistant.local",
                    icon = IcWeb24,
                    iconBackgroundColor = Theme.color.brand,
                    iconForegroundColor = Theme.color.inkMain,
                    validationRegex = Regex("[a-zA-Z0-9.-]+"),
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = KeyboardType.Uri, autoCorrect = false),
                )
            }
            Column(Modifier.weight(1f)) {
                Text("Port")
                TextInputListItem(
                    modifier = Modifier.fillMaxWidth(),
                    initialText = serverPort,
                    onTextChanged = onPortChange,
                    placeholder = "Port (8123)",
                    icon = IcWeb24,
                    iconBackgroundColor = Theme.color.brand,
                    iconForegroundColor = Theme.color.inkMain,
                    validationRegex = Regex("[0-9]{1,5}"),
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = KeyboardType.Number, autoCorrect = false),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = useHttps, onCheckedChange = onHttpsChange, enabled = enabled)
            Text("HTTPS (gültiges Zertifikat)")
        }
    }
}
