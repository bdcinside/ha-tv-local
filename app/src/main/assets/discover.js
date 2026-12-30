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
