// SPDX-License-Identifier: GPL-2.0-or-later
// Optional browser-contract tests. No Node dependency in the OSGi build.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const script = new vm.Script(fs.readFileSync(path.join(__dirname, '../../com.cdsoftware.base/home/mode.js'), 'utf8'));

function page({ mode, globalDark = false, systemDark = false, blocked = false, legacy = false } = {}) {
    const events = {};
    const mq = { matches: systemDark };
    let dark;
    if (legacy) mq.addListener = fn => { events.change = fn; };
    else mq.addEventListener = (name, fn) => { events[name] = fn; };
    const window = {
        get localStorage() {
            if (blocked) throw new Error('SecurityError');
            return { getItem(key) { assert.equal(key, 'prim.theme.mode'); return mode; } };
        },
        matchMedia(query) { assert.equal(query, '(prefers-color-scheme: dark)'); return mq; },
        addEventListener(name, fn) { events[name] = fn; }
    };
    const document = {
        currentScript: { dataset: { globalDark: String(globalDark) } },
        documentElement: { classList: { toggle(name, value) { assert.equal(name, 'cds-dark'); dark = value; } } }
    };
    script.runInNewContext({ window, document });
    return {
        get dark() { return dark; },
        system(value) { mq.matches = value; events.change(); },
        select(value, key = 'prim.theme.mode') { mode = value; events.storage({ key }); },
        restore(value) { mode = value; events.pageshow({ persisted: true }); }
    };
}

test('the first render honors explicit preferences over global and OS values', () => {
    for (const globalDark of [false, true]) for (const systemDark of [false, true]) {
        for (const mode of ['light', 'dark', 'auto', null, 'unknown']) {
            const p = page({ mode, globalDark, systemDark });
            const expected = { light: false, dark: true, auto: systemDark }[mode] ?? globalDark;
            assert.equal(p.dark, expected);
            p.system(!systemDark);
            assert.equal(p.dark, mode === 'auto' ? !systemDark : expected);
        }
    }
});

test('unavailable storage uses the global mode, defaulting to light', () => {
    assert.equal(page({ blocked: true, systemDark: true }).dark, false);
    assert.equal(page({ blocked: true, globalDark: true }).dark, true);
});

test('tabs, clear, cached return and legacy system events re-evaluate the preference', () => {
    const p = page({ legacy: true });
    p.select('dark');
    assert.equal(p.dark, true);
    p.select('light', 'prim.theme.density');
    assert.equal(p.dark, true);
    p.restore('auto');
    assert.equal(p.dark, false);
    p.system(true);
    assert.equal(p.dark, true);
    p.select(null, null);
    assert.equal(p.dark, false);
});
