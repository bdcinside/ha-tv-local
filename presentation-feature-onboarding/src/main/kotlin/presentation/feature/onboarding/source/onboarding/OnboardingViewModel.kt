package presentation.feature.onboarding.source.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import common.core.core.execute.executeResult
import domain.core.source.model.DashboardModel
import domain.core.source.model.DashboardOriginPolicy
import domain.core.source.monad.Failure
import domain.usecase.api.source.usecase.configuration.GetDashboardUseCase
import domain.usecase.api.source.usecase.configuration.SetDashboardUseCase
import domain.usecase.api.source.usecase.configuration.SetOnboardingStatusUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import org.koin.android.annotation.KoinViewModel
import org.orbitmvi.orbit.Container
import org.orbitmvi.orbit.ContainerHost
import org.orbitmvi.orbit.viewmodel.container
import presentation.core.localisation.R

/** Persists the local dashboard URL and onboarding completion. */
@KoinViewModel
public class OnboardingViewModel(
    private val setOnboardingStatusUseCase: SetOnboardingStatusUseCase,
    private val setDashboardUseCase: SetDashboardUseCase,
    private val getDashboardUseCase: GetDashboardUseCase,
) : ContainerHost<OnboardingState, OnboardingSideEffect>,
    ViewModel() {
    public override val container: Container<OnboardingState, OnboardingSideEffect> =
        container(
            OnboardingState(dashboardUrls = null),
        )

    private fun mapError(failure: Throwable): Int = when (failure) {
        is Failure.Technical.Network -> R.string.error_network
        is Failure.Technical.Database -> R.string.error_database
        is Failure.Technical.Preference -> R.string.error_preference
        is Failure.Logic.NotFound -> R.string.error_not_found
        is Failure.Logic.Business -> R.string.error_unknown
        else -> R.string.error_unknown
    }

    init {
        loadDashboardUrls()
    }

    /**
     * Navigates to the main dashboard by posting the [OnboardingSideEffect.GoToMainEffect].
     *
     * @return The [Job] associated with the intent coroutine.
     * @since 0.0.1
     */
    public fun onGoToMain(): Job = intent {
        postSideEffect(OnboardingSideEffect.GoToMainEffect)
    }

    public fun onFinish(dashboardUrl: String): Job = intent {
        if (state.isConnecting) return@intent
        reduce { state.copy(isConnecting = true) }
        try {
            val url = withContext(Dispatchers.IO) { DashboardOriginPolicy.resolveServer(dashboardUrl.trim()) }
            if (url == null) {
                reduce { state.copy(isConnecting = false) }
                postSideEffect(OnboardingSideEffect.ShowError(R.string.error_local_dashboard_url))
                return@intent
            }
            // Both writes must succeed before the HA login screen opens.
            setDashboardUseCase(DashboardModel(url, "")).getOrThrow()
            setOnboardingStatusUseCase(true).getOrThrow()
            postSideEffect(OnboardingSideEffect.GoToMainEffect)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            reduce { state.copy(isConnecting = false) }
            postSideEffect(OnboardingSideEffect.ShowError(mapError(failure)))
        }
    }

    private fun loadDashboardUrls(): Job = executeResult(
        scope = viewModelScope,
        request = {
            getDashboardUseCase()
        },
        result = { dashboardModel ->
            intent {
                reduce {
                    state.copy(dashboardUrls = dashboardModel)
                }
            }
        },
        errorBlock = { failure ->
            intent {
                reduce {
                    state.copy(dashboardUrls = null)
                }
                postSideEffect(OnboardingSideEffect.ShowError(mapError(failure)))
            }
        },
    )

    /**
     * Entry point for user actions from the UI.
     *
     * Routes each [OnboardingIntent] to the corresponding handler method.
     *
     * @param intent The user action to process.
     * @see OnboardingIntent
     * @since 0.0.1
     */
    public fun handleIntent(intent: OnboardingIntent) {
        when (intent) {
            is OnboardingIntent.GoToMainIntent -> onGoToMain()
            is OnboardingIntent.OnFinishIntent -> onFinish(intent.dashboardUrl)
        }
    }
}
