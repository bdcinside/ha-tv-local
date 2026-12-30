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
