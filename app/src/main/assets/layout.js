(function (hide, expected) {
    // Persistent only in this WebView document; no HA preferences, network or credentials.
    // Watch only the known shadow-root chain so replacements are styled before paint.
    const state = window.__haTvLocalLayout || (window.__haTvLocalLayout = {
        enabled: false, observers: new Map(), styled: new Set(), lastView: null, lastKey: ''
    });
    state.enabled = Boolean(hide);
    function scan() {
        const app = document.querySelector('home-assistant');
        const main = app?.shadowRoot?.querySelector('home-assistant-main');
        const root = main?.shadowRoot;
        const drawer = root?.querySelector('ha-drawer')?.shadowRoot;
        const resolver = root?.querySelector('partial-panel-resolver');
        const lovelace = resolver?.querySelector('ha-panel-lovelace');
        const hui = lovelace?.shadowRoot?.querySelector('hui-root');
        const dashboard = hui?.shadowRoot;
        const container = dashboard?.querySelector('hui-view-container') || dashboard?.querySelector('#view');
        const view = container?.querySelector('hui-view') || container?.querySelector('hui-panel-view') ||
            container?.querySelector('hui-sections-view') || container?.querySelector('hui-masonry-view');
        const hass = app?.hass;
        const key = location.pathname.split('/')[1];
        const isDashboard = Object.entries(hass?.panels || {}).some(([name, p]) =>
            p && (p.url_path || name) === key && p.component_name === 'lovelace' &&
            (!p.require_admin || hass.user?.is_admin));
        const active = state.enabled && Boolean(hass?.user) && isDashboard;
        const current = new Set([root, drawer, dashboard].filter(Boolean));
        const ids = ['ha-tv-local-sidebar', 'ha-tv-local-drawer', 'ha-tv-local-header'];
        for (const oldRoot of state.styled) {
            if (!active || !current.has(oldRoot)) for (const id of ids) oldRoot.querySelector('#' + id)?.remove();
        }
        state.styled = active ? current : new Set();
        const setStyle = (target, id, css) => {
            if (!target) return;
            const old = target.querySelector('#' + id);
            if (!active) old?.remove();
            else if (!old) {
                const style = document.createElement('style');
                style.id = id;
                style.textContent = css;
                target.appendChild(style);
            }
        };
        setStyle(root, ids[0], ':host { --ha-sidebar-width: 0px !important; --ha-top-app-bar-width: 100% !important; } ha-sidebar { display: none !important; }');
        setStyle(drawer, ids[1], '.sidebar-shell { display: none !important; } .app-content { padding-inline-start: 0 !important; width: 100% !important; }');
        // Header height must propagate into the actual view and its nested cards before they measure.
        // Do not change HA edit controls or overwrite any dashboard/card sizes.
        setStyle(dashboard, ids[2],
            'div:not(.edit-mode) > .header { display: none !important; } ' +
            'div:not(.edit-mode) > hui-view-container, div:not(.edit-mode) > #view { ' +
            'padding-top: 0 !important; padding-block-start: 0 !important; margin-top: 0 !important; ' +
            '--header-height: 0px !important; --ha-top-app-bar-height: 0px !important; ' +
            '--view-container-padding-top: 0px !important; min-height: 100vh !important; box-sizing: border-box !important; } ' +
            'div:not(.edit-mode) > hui-view-container { padding-top: 0 !important; }');
        if (typeof MutationObserver !== 'undefined') {
            const targets = new Set(state.enabled ? [document, app?.shadowRoot, root, drawer, resolver,
                lovelace?.shadowRoot, dashboard, container].filter(Boolean) : []);
            for (const [target, observer] of state.observers) {
                if (!targets.has(target)) { observer.disconnect(); state.observers.delete(target); }
            }
            for (const target of targets) if (!state.observers.has(target)) {
                const observer = new MutationObserver(() => state.scan());
                observer.observe(target, { childList: true, subtree: target === root || target === resolver || target === dashboard });
                state.observers.set(target, observer);
            }
        }
        // Trigger a measurement only once for a newly rendered clean dashboard/view.
        // Resizing repeatedly would cause needless chart rendering on the Shield.
        const measurement = view || container;
        if (active && measurement && (measurement !== state.lastView || key !== state.lastKey)) {
            state.lastView = measurement; state.lastKey = key;
            if (typeof window.requestAnimationFrame === 'function') window.requestAnimationFrame(() => {
                if (state.enabled && measurement.isConnected && state.lastView === measurement && state.lastKey === key) {
                    window.scrollTo(0, 0);
                    window.dispatchEvent(new Event('resize'));
                }
            });
        } else if (!active) { state.lastView = null; state.lastKey = ''; }
        if (!expected) return Boolean(root);
        if (!isDashboard || !hass?.user || hass.connected === false || ('/' + key) !== expected || hass.panelUrl !== key || !container) return false;
        // Never uncover a previous dashboard merely because history changed.
        const panelKey = hui?.panel?.url_path || lovelace?.panel?.url_path;
        if (panelKey && panelKey !== key) return false;
        if (!view) return false;
        if (active && typeof getComputedStyle === 'function') {
            const header = dashboard?.querySelector('.header');
            const editing = header?.parentElement?.classList?.contains('edit-mode');
            if (!editing) {
                if (header && getComputedStyle(header).display !== 'none') return false;
                if (parseFloat(getComputedStyle(container).paddingTop) > 1) return false;
            }
        }
        return true;
    }
    state.scan = scan;
    return scan();
})
