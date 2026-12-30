(function (path) {
    const hass = document.querySelector('home-assistant')?.hass;
    return Boolean(hass?.user && hass.connected !== false &&
        hass.panelUrl === path.slice(1) &&
        location.pathname.split('/')[1] === path.slice(1));
})
