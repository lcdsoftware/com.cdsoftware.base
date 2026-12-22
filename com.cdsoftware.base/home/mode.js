// Synchronous in <head>. Prim owns the preference. This page only reads it.
(function () {
    'use strict';
    const key = 'prim.theme.mode';
    const globalDark = document.currentScript.dataset.globalDark === 'true';
    const system = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)');

    function apply() {
        let mode;
        try {
            mode = window.localStorage.getItem(key);
        } catch (ignored) {
            // Storage can be inaccessible even when the browser exposes localStorage.
        }
        const dark = mode === 'auto' ? !!(system && system.matches)
            : mode === 'light' ? false : mode === 'dark' || globalDark;
        document.documentElement.classList.toggle('cds-dark', dark);
    }

    apply();
    window.addEventListener('pageshow', apply);
    window.addEventListener('storage', function (event) {
        if (event.key === key || event.key === null) apply();
    });
    if (system && system.addEventListener) system.addEventListener('change', apply);
    else if (system && system.addListener) system.addListener(apply);
})();
