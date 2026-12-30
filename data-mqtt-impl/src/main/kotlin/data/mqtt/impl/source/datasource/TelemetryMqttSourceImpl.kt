package data.mqtt.impl.source.datasource

import data.mqtt.api.source.datasource.TelemetryMqttSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.koin.core.annotation.Single

/** Compatibility adapter; no broker client, connections, telemetry, or remote commands. */
@Single(binds = [TelemetryMqttSource::class])
internal class TelemetryMqttSourceImpl : TelemetryMqttSource {
    private val commands = MutableSharedFlow<Pair<String, String>>()

    override suspend fun connect(
        server: String,
        port: Int,
        clientId: String,
        username: String,
        password: String,
        friendlyName: String,
        model: String,
        diagnostics: Set<String>,
    ): Unit = Unit

    override suspend fun disconnect(): Unit = Unit
    override suspend fun purgeDiscovery(): Unit = Unit
    override suspend fun sendMotion(isDetected: Boolean): Unit = Unit
    override suspend fun sendBatteryLevel(level: Int): Unit = Unit
    override suspend fun sendVolume(level: Int): Unit = Unit
    override suspend fun sendBrightness(level: Int): Unit = Unit
    override suspend fun sendUrl(url: String): Unit = Unit
    override suspend fun sendScreenState(isOn: Boolean): Unit = Unit
    override suspend fun sendWatchdogState(state: String): Unit = Unit
    override suspend fun sendNetworkState(isOnline: Boolean): Unit = Unit
    override suspend fun sendCameraUrl(url: String): Unit = Unit
    override suspend fun sendDashboardState(isReachable: Boolean): Unit = Unit
    override suspend fun sendCompanionTelemetry(
        uptimeSeconds: Long,
        appVersion: String,
        ipAddress: String,
        ramUsagePercent: Int,
    ): Unit = Unit

    override fun observeCommands(): Flow<Pair<String, String>> = commands.asSharedFlow()
}
