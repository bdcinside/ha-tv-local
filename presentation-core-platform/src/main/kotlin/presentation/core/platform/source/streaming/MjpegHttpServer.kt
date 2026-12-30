package presentation.core.platform.source.streaming

import kotlinx.coroutines.flow.SharedFlow
import org.koin.core.annotation.Single

/** Camera HTTP serving is disabled in HA TV Local. Keep the DI contract for now. */
@Single
public class MjpegHttpServer {
    public suspend fun start(port: Int, frames: SharedFlow<ByteArray>): Unit = Unit
    public suspend fun stop(): Unit = Unit
}
