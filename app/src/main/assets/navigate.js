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
