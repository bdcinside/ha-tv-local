package presentation.feature.onboarding.source.onboarding

public sealed class OnboardingIntent {
    public data object GoToMainIntent : OnboardingIntent()
    public data class OnFinishIntent(val dashboardUrl: String) : OnboardingIntent()
}
