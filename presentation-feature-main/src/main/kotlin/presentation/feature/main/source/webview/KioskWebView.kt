package presentation.feature.main.source.webview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import domain.core.source.model.WebEngineModel
import presentation.feature.main.source.webview.engine.AndroidWebViewEngine

/**
 * Creates and remembers a [KioskEngineState] instance across recompositions.
 *
 * @param url The initial URL to load.
 * @param whitelist The list of allowed domains for URL navigation.
 * @return A remembered [KioskEngineState] instance.
 * @since 0.0.4
 */
@Composable
public fun rememberKioskEngineState(
    url: String = "",
    whitelist: List<String> = emptyList(),
): KioskEngineState = remember {
    KioskEngineState(url, whitelist)
}

/**
 * Engine-routing composable for the kiosk browser.
 *
 * Uses the system WebView exclusively; the legacy engine preference is ignored.
 * The legacy engine parameter is retained to keep existing callers compatible.
 *
 * @param state The [KioskEngineState] managing URL, whitelist, and navigation state.
 * @param engineType Which browser engine to use.
 * @param modifier Modifier applied to the root container.
 * @see KioskEngineState
 * @since 0.0.4
 */
@Composable
public fun KioskWebView(
    state: KioskEngineState,
    engineType: WebEngineModel,
    modifier: Modifier = Modifier,
) {
    // Recreate the engine from scratch after its renderer process died (see rendererGeneration).
    key(state.rendererGeneration) {
        AndroidWebViewEngine(state, modifier)
    }
}
