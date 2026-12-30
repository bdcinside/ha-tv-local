package presentation.feature.main.source.playlist

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import domain.core.source.model.DashboardOriginPolicy
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import presentation.feature.main.source.webview.KioskEngineState
import kotlin.coroutines.resume

internal data class TvDashboard(val path: String, val title: String)

internal data class TvPlaylist(
    val paths: List<String> = emptyList(),
    val interval: Int = 30,
    val rotate: Boolean = true,
    val hideSidebar: Boolean = false,
)

private val intervals = listOf(10, 15, 30, 60, 120, 300)
private val panelPath = Regex("/[a-zA-Z0-9][a-zA-Z0-9_-]{0,127}")

/** Only names and relative paths are read from the signed-in HA frontend. No token, service
 * call, credential, entity state, JavaScript bridge, or additional HTTP client is used. */
internal const val DISCOVER_DASHBOARDS = """
(function () {
    const hass = document.querySelector('home-assistant')?.hass;
    if (!hass || !hass.user || !hass.panels || hass.connected === false) return null;
    const panels = Object.entries(hass.panels)
        .filter(([, p]) => p && p.component_name === 'lovelace' &&
            (!p.require_admin || hass.user.is_admin))
        .slice(0, 500)
        .map(([key, p]) => ({
            path: '/' + (p.url_path || key),
            title: typeof p.title === 'string' ? p.title : (p.url_path || key)
        }));
    return {panels};
})()
"""

/** Lovelace route change without a new document or auth/WebSocket session. */
internal const val NAVIGATE_DASHBOARD = """
(function (path) {
    const hass = document.querySelector('home-assistant')?.hass;
    if (!hass?.user || !hass.panels || hass.connected === false ||
        !/^\/[a-zA-Z0-9][a-zA-Z0-9_-]{0,127}$/.test(path)) return false;
    const key = path.slice(1);
    const panel = Object.entries(hass.panels).find(([name, p]) =>
        p && (p.url_path || name) === key && p.component_name === 'lovelace' &&
        (!p.require_admin || hass.user.is_admin));
    if (!panel) return false;
    if (location.pathname.split('/')[1] === key && hass.panelUrl === key) return true;
    history.replaceState(history.state, '', path);
    window.dispatchEvent(new CustomEvent('location-changed', {
        detail: { replace: true }, bubbles: true, composed: true
    }));
    return true;
})
"""

internal const val CHECK_DASHBOARD_ROUTE = """
(function (path) {
    const hass = document.querySelector('home-assistant')?.hass;
    return Boolean(hass?.user && hass.connected !== false &&
        hass.panelUrl === path.slice(1) &&
        location.pathname.split('/')[1] === path.slice(1));
})
"""

/** Local-only CSS. The HA layout reflows; no HA profile or server setting is modified.
 * Style nodes are scoped to the specific shadow roots and are reversible. */
internal const val SET_DASHBOARD_CHROME = """
(function (hide) {
    const app = document.querySelector('home-assistant');
    const main = app?.shadowRoot?.querySelector('home-assistant-main');
    const root = main?.shadowRoot;
    if (!root) return false;
    const drawer = root.querySelector('ha-drawer')?.shadowRoot;
    const resolver = root.querySelector('partial-panel-resolver');
    const lovelace = resolver?.querySelector('ha-panel-lovelace');
    const dashboard = lovelace?.shadowRoot?.querySelector('hui-root')?.shadowRoot;
    const hass = app.hass;
    const key = location.pathname.split('/')[1];
    const isDashboard = Object.entries(hass?.panels || {}).some(([name, p]) =>
        p && (p.url_path || name) === key && p.component_name === 'lovelace' &&
        (!p.require_admin || hass.user?.is_admin));
    const active = hide && Boolean(hass?.user) && isDashboard;
    const setStyle = (target, id, css) => {
        if (!target) return;
        const old = target.querySelector('#' + id);
        if (!active) {
            old?.remove();
        } else if (!old) {
            const style = document.createElement('style');
            style.id = id;
            style.textContent = css;
            target.appendChild(style);
        }
    };
    setStyle(root, 'ha-tv-local-sidebar', ':host { --ha-sidebar-width: 0px !important; --ha-top-app-bar-width: 100% !important; } ha-sidebar { display: none !important; }');
    setStyle(drawer, 'ha-tv-local-drawer', '.sidebar-shell { display: none !important; } .app-content { padding-inline-start: 0 !important; width: 100% !important; }');
    // The toolbar is fixed; its separate view padding must also be removed.
    // Keep edit controls visible if HA enters edit mode. No profile setting changes.
    setStyle(dashboard, 'ha-tv-local-header',
        'div:not(.edit-mode) > .header { display: none !important; } ' +
        'div:not(.edit-mode) > hui-view-container { padding-top: 0 !important; --header-height: 0px; }');
    return true;
})
"""

private suspend fun readJs(state: KioskEngineState, script: String): String? =
    withTimeoutOrNull(2_000L) {
        suspendCancellableCoroutine<String?> { continuation ->
            state.evaluateJsResult(script) { value ->
                if (continuation.isActive) continuation.resume(value)
            }
        }
    }

private suspend fun readCatalog(state: KioskEngineState): List<TvDashboard>? {
    val result = readJs(state, DISCOVER_DASHBOARDS) ?: return null
    if (result == "null" || result.length > 200_000) return null
    return runCatching {
        val panels = JSONObject(result).getJSONArray("panels")
        (0 until minOf(panels.length(), 500)).mapNotNull { i ->
            val panel = panels.getJSONObject(i)
            val path = panel.optString("path")
            if (!panelPath.matches(path)) null
            else TvDashboard(path, panel.optString("title").take(100).ifBlank { path.removePrefix("/") })
        }.distinctBy { it.path }
    }.getOrNull()
}

private class PlaylistStore(context: Context, private val origin: String) {
    private val prefs = context.getSharedPreferences("ha_tv_playlists", Context.MODE_PRIVATE)

    fun read(): TvPlaylist = runCatching {
        val json = JSONObject(prefs.getString(origin, "{}") ?: "{}")
        val array = json.optJSONArray("paths") ?: JSONArray()
        TvPlaylist(
            paths = (0 until minOf(array.length(), 500)).map { array.optString(it) }
                .filter { panelPath.matches(it) }.distinct(),
            interval = json.optInt("interval", 30).takeIf { it in intervals } ?: 30,
            rotate = json.optBoolean("rotate", true),
            hideSidebar = json.optBoolean("hideSidebar", false),
        )
    }.getOrDefault(TvPlaylist())

    fun save(playlist: TvPlaylist) {
        val json = JSONObject()
            .put("paths", JSONArray(playlist.paths))
            .put("interval", playlist.interval)
            .put("rotate", playlist.rotate)
            .put("hideSidebar", playlist.hideSidebar)
        prefs.edit().putString(origin, json.toString()).apply()
    }
}

private fun panelOf(url: String): String? =
    runCatching { Uri.parse(url).pathSegments.firstOrNull()?.let { "/$it" } }.getOrNull()

/** TV-only presentation logic, using one WebView and its existing HA login session. */
@Composable
internal fun TvPlaylistPresentation(
    webViewState: KioskEngineState,
    configuredUrl: String,
    openTrigger: Int,
    interactions: Flow<Unit>,
    occupied: Boolean,
    onSettings: () -> Unit,
) {
    val origin = DashboardOriginPolicy.origin(configuredUrl) ?: return
    val context = LocalContext.current
    val store = remember(origin, context) { PlaylistStore(context, origin) }
    var config by remember(store) { mutableStateOf(store.read()) }
    var catalog by remember(origin) { mutableStateOf(emptyList<TvDashboard>()) }
    var ready by remember(origin) { mutableStateOf(false) }
    var opened by remember(origin) { mutableStateOf(false) }
    var started by remember(origin) { mutableStateOf(false) }
    var paused by remember(origin) { mutableStateOf(false) }
    var switching by remember(origin) { mutableStateOf(false) }
    var refreshing by remember(origin) { mutableStateOf(false) }
    var refreshRevision by remember(origin) { mutableLongStateOf(0L) }
    val scope = rememberCoroutineScope()
    var interactionRevision by remember { mutableLongStateOf(0L) }
    val owner = LocalLifecycleOwner.current
    var foreground by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            foreground = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    fun save(newConfig: TvPlaylist) {
        config = newConfig
        store.save(newConfig)
    }

    val available = catalog.map { it.path }.toSet()
    val activePaths = config.paths.filter { it in available }
    val currentPanel = panelOf(webViewState.currentUrl)

    fun show(path: String) {
        if (!ready || switching || refreshing || path !in available || !panelPath.matches(path)) return
        val target = origin + path
        if (!DashboardOriginPolicy.allows(origin, target) ||
            !DashboardOriginPolicy.allows(origin, webViewState.currentUrl)) return
        interactionRevision++
        if (panelOf(webViewState.currentUrl) == path) return
        val previousPanel = panelOf(webViewState.currentUrl)
        val generation = webViewState.rendererGeneration
        switching = true
        scope.launch {
            try {
                if (!DashboardOriginPolicy.allows(origin, webViewState.url)) return@launch
                val argument = JSONObject.quote(path)
                val sent = readJs(webViewState, "$NAVIGATE_DASHBOARD($argument)") == "true"
                // A stale or inaccessible panel is rejected by the page (no reload fallback).
                if (!sent) return@launch
                // Confirm HA's own route state, rather than only the changed browser URL.
                val confirmed = withTimeoutOrNull(3_500L) {
                    var accepted = false
                    repeat(8) {
                        if (readJs(webViewState, "$CHECK_DASHBOARD_ROUTE($argument)") == "true") {
                            accepted = true
                            return@withTimeoutOrNull accepted
                        }
                        delay(250)
                    }
                    accepted
                } == true
                if (confirmed) {
                    if (DashboardOriginPolicy.allows(origin, webViewState.currentUrl) &&
                        webViewState.rendererGeneration == generation &&
                        panelOf(webViewState.currentUrl) != path) webViewState.currentUrl = target
                    return@launch
                }
                // Compatibility fallback only if still on the same origin and no unrelated
                // navigation, login, renderer restart or connection failure intervened.
                val current = panelOf(webViewState.currentUrl)
                if (ready && foreground && !webViewState.isLoading && !webViewState.isError &&
                    webViewState.rendererGeneration == generation &&
                    DashboardOriginPolicy.allows(origin, webViewState.currentUrl) &&
                    DashboardOriginPolicy.allows(origin, webViewState.url) &&
                    (current == previousPanel || current == path)) {
                    webViewState.navigateTo(target)
                }
            } finally {
                switching = false
            }
        }
    }

    fun refresh() {
        if (!ready || switching || refreshing || webViewState.isLoading ||
            !DashboardOriginPolicy.allows(origin, webViewState.currentUrl)) return
        refreshing = true
        ready = false
        refreshRevision++
        // Explicit refresh only: HA re-fetches its panel registry in the existing login session.
        // Keep the native menu, selected paths and order intact.
        webViewState.reload()
    }

    fun next(direction: Int) {
        if (activePaths.isEmpty()) return
        val index = activePaths.indexOf(currentPanel)
        val next = if (index < 0) 0 else (index + direction + activePaths.size) % activePaths.size
        show(activePaths[next])
    }

    // Poll local in-memory frontend metadata; on login, redirects and page loads, do not rotate.
    LaunchedEffect(origin, webViewState.rendererGeneration, webViewState.isLoading, webViewState.isError, foreground, refreshRevision) {
        ready = false
        if (!foreground || webViewState.isLoading || webViewState.isError) return@LaunchedEffect
        // Allow the reload callback to start before reading the old document.
        if (refreshing) delay(400)
        while (true) {
            if (webViewState.isLoading || webViewState.isError) break
            val result = readCatalog(webViewState)
            ready = result != null
            if (result != null) {
                catalog = result
                refreshing = false
                // Also reapplies the preference after HA reconstructs its layout.
                readJs(webViewState, "$SET_DASHBOARD_CHROME(${config.hideSidebar})")
            }
            delay(2_000)
        }
    }

    LaunchedEffect(config.hideSidebar, ready, currentPanel, webViewState.rendererGeneration) {
        if (ready) readJs(webViewState, "$SET_DASHBOARD_CHROME(${config.hideSidebar})")
    }
    LaunchedEffect(refreshing) {
        if (refreshing) {
            delay(15_000)
            refreshing = false
        }
    }

    LaunchedEffect(ready, activePaths, started) {
        if (ready && !started) {
            started = true
            if (activePaths.isNotEmpty()) show(activePaths.first())
            else opened = true
        }
    }

    LaunchedEffect(openTrigger) { if (openTrigger > 0) opened = true }
    LaunchedEffect(interactions) { interactions.collect { interactionRevision++ } }
    // A normal BACK on an authenticated dashboard opens the native menu. It does not intercept
    // HA sign-in. MENU and the original D-pad combo are alternate routes.
    BackHandler(enabled = ready && !opened) { opened = true }

    LaunchedEffect(
        ready, foreground, occupied, opened, paused, switching, refreshing, config, activePaths, currentPanel,
        webViewState.isLoading, webViewState.isError, interactionRevision,
    ) {
        if (!ready || !foreground || occupied || opened || paused || switching || refreshing || !config.rotate ||
            activePaths.size < 2 || webViewState.isLoading || webViewState.isError) return@LaunchedEffect
        delay(config.interval * 1_000L)
        next(1)
    }

    if (opened) {
        TvPlaylistDialog(
            catalog = catalog,
            config = config,
            ready = ready && !switching && !refreshing,
            refreshing = refreshing,
            switching = switching,
            paused = paused,
            currentPanel = currentPanel,
            onConfig = ::save,
            onPause = { paused = !paused },
            onRefresh = ::refresh,
            onShow = { path -> show(path); opened = false },
            onStep = { direction -> next(direction); opened = false },
            onStart = {
                paused = false
                activePaths.firstOrNull()?.let { show(it) }
                opened = false
            },
            onSettings = { opened = false; onSettings() },
            onClose = { opened = false },
        )
    }
}

@Composable
private fun TvPlaylistDialog(
    catalog: List<TvDashboard>,
    config: TvPlaylist,
    ready: Boolean,
    refreshing: Boolean,
    switching: Boolean,
    paused: Boolean,
    currentPanel: String?,
    onConfig: (TvPlaylist) -> Unit,
    onPause: () -> Unit,
    onRefresh: () -> Unit,
    onShow: (String) -> Unit,
    onStep: (Int) -> Unit,
    onStart: () -> Unit,
    onSettings: () -> Unit,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val byPath = catalog.associateBy { it.path }
    val selected = config.paths.toSet()
    val active = config.paths.filter { it in byPath }
    val listed = (config.paths.map { byPath[it] ?: TvDashboard(it, it.removePrefix("/")) } +
        catalog.filterNot { it.path in selected }).distinctBy { it.path }

    fun move(path: String, direction: Int) {
        val list = config.paths.toMutableList()
        val index = list.indexOf(path)
        val target = index + direction
        if (index >= 0 && target in list.indices) {
            list[index] = list[target]
            list[target] = path
            onConfig(config.copy(paths = list))
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.9f),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("HA TV Local · Dashboards", style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onRefresh, enabled = ready, modifier = Modifier.remoteFocus()) { Text("Aktualisieren") }
                    OutlinedButton(onClick = onSettings, modifier = Modifier.remoteFocus()) { Text("Einstellungen") }
                    OutlinedButton(onClick = onClose, modifier = Modifier.focusRequester(focus).remoteFocus()) { Text("Schließen") }
                }
                if (refreshing) Text("Dashboard-Liste wird aktualisiert …")
                else if (switching) Text("Dashboard wird gewechselt …")
                else if (!ready) Text("Warte auf die Verbindung zu Home Assistant. Die Liste wird automatisch aktualisiert.")
                else if (catalog.isEmpty()) Text("Keine zugänglichen HA-Dashboards gefunden.")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Checkbox(checked = config.rotate, onCheckedChange = { onConfig(config.copy(rotate = it)) }, modifier = Modifier.remoteFocus())
                    Text("Rotation")
                    OutlinedButton(onClick = {
                        val index = intervals.indexOf(config.interval)
                        onConfig(config.copy(interval = intervals[(index + intervals.size - 1) % intervals.size]))
                    }, modifier = Modifier.remoteFocus()) { Text("−") }
                    Text("${config.interval} s")
                    OutlinedButton(onClick = {
                        val index = intervals.indexOf(config.interval)
                        onConfig(config.copy(interval = intervals[(index + 1) % intervals.size]))
                    }, modifier = Modifier.remoteFocus()) { Text("+") }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(onClick = onPause, modifier = Modifier.remoteFocus(), enabled = config.rotate) {
                        Text(if (paused) "Fortsetzen" else "Pause")
                    }
                }
                Text("${active.size} ausgewählt · Reihenfolge von oben nach unten", style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(listed, key = { it.path }) { dashboard ->
                        val index = config.paths.indexOf(dashboard.path)
                        val available = dashboard.path in byPath
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Checkbox(checked = index >= 0, onCheckedChange = { checked ->
                                val paths = if (checked) (config.paths + dashboard.path).distinct()
                                    else config.paths.filterNot { it == dashboard.path }
                                onConfig(config.copy(paths = paths))
                            }, modifier = Modifier.remoteFocus(), enabled = available || index >= 0)
                            Column(Modifier.weight(1f)) {
                                Text((if (index >= 0) "${index + 1}. " else "") + dashboard.title)
                                if (!available) Text("Derzeit nicht verfügbar", style = MaterialTheme.typography.bodySmall)
                                else if (currentPanel == dashboard.path) Text("Aktuell", style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(onClick = { move(dashboard.path, -1) }, enabled = index > 0, modifier = Modifier.remoteFocus()) { Text("↑") }
                            OutlinedButton(onClick = { move(dashboard.path, 1) },
                                enabled = index >= 0 && index < config.paths.lastIndex, modifier = Modifier.remoteFocus()) { Text("↓") }
                            OutlinedButton(onClick = { onShow(dashboard.path) }, enabled = available && ready, modifier = Modifier.remoteFocus()) { Text("Anzeigen") }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onStep(-1) }, enabled = ready && active.isNotEmpty(), modifier = Modifier.remoteFocus()) { Text("Zurück") }
                    OutlinedButton(onClick = { onStep(1) }, enabled = ready && active.isNotEmpty(), modifier = Modifier.remoteFocus()) { Text("Weiter") }
                    Checkbox(checked = config.hideSidebar,
                        onCheckedChange = { onConfig(config.copy(hideSidebar = it)) },
                        modifier = Modifier.remoteFocus())
                    Text("Nur Dashboard anzeigen", modifier = Modifier.weight(1f))
                    Button(onClick = onStart, enabled = ready && active.isNotEmpty(), modifier = Modifier.remoteFocus()) { Text("Playlist starten") }
                }
            }
        }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    }
}


/** Clear outline even at TV viewing distance; standard buttons retain their own input semantics. */
@Composable
private fun Modifier.remoteFocus(): Modifier {
    var focused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { focused = it.hasFocus }
        .border(2.dp, if (focused) Color(0xFF25C5F5) else Color.Transparent, RoundedCornerShape(24.dp))
}
