package common.core.analytics.provider.console.source

import common.core.analytics.api.source.AnalyticsEvent
import common.core.analytics.api.source.AnalyticsProvider
import org.koin.core.annotation.Single

/** Local no-op provider: never records or transmits analytics events. */
@Single(binds = [AnalyticsProvider::class])
internal class ConsoleAnalyticsProvider : AnalyticsProvider {

    override fun track(event: AnalyticsEvent) = Unit
}
