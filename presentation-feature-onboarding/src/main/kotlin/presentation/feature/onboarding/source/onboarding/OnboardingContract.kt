package presentation.feature.onboarding.source.onboarding

import domain.core.source.model.DashboardModel

/** Local dashboard URL loaded from storage. */
public data class OnboardingState(val dashboardUrls: DashboardModel?, val isConnecting: Boolean = false)

public sealed class OnboardingSideEffect {
    public data object GoToMainEffect : OnboardingSideEffect()
    public data class ShowError(val messageId: Int) : OnboardingSideEffect()
}
