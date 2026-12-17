// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
import test from 'node:test';
import assert from 'node:assert/strict';
import {mkdtempSync, writeFileSync, rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {createSmokeRegistry} from './smoke.mjs';

const config = {online: false};
const paths = {native: process.env.BX_H3_NATIVE, qemu: process.env.BX_H3_QEMU, image: process.env.BX_H3_IMAGE};
test('real native and QEMU TCG fixture execution', async () => {
    const r = createSmokeRegistry(paths);
    assert.equal(process.arch, 'arm64', 'qualification requires a real ARM64 host');
    assert.deepEqual((await r.list()).map(x => [x.id, x.available]), [['native-smoke', true], ['qemu-tcg-smoke', true]]);
    for (const id of ['native-smoke', 'qemu-tcg-smoke']) {
        const session = await r.start(id, config);
        const result = await session.wait();
        assert.equal(result.clean, true, JSON.stringify(result));
        assert.equal(result.ended, true);
        assert.equal(session.read(), 'BORZUX_H3_OK\n');
        assert.equal(session.read(), '');
        console.log(id + ': real execution and clean process exit PASS');
    }
});
test('offline-only and unavailable are fail-closed', async () => {
    const r = createSmokeRegistry(paths);
    for (const config of [{}, {online: true}, {online: false, directory: '/tmp/forbidden'}, {online: false, diskGiB: 4}])
        await assert.rejects(r.start('native-smoke', config), /explicit offline/);
    const unavailable = createSmokeRegistry({native: '/nonexistent/borzux'});
    assert.equal((await unavailable.list())[0].available, false);
    await assert.rejects(unavailable.start('native-smoke', config), /Unavailable/);
    const noImage = createSmokeRegistry({qemu: paths.qemu});
    assert.equal((await noImage.list())[1].available, false);
    await assert.rejects(noImage.start('qemu-tcg-smoke', config), /Unavailable/);
});
test('shared lease, timeout, force-stop, bad exit and output limit', async t => {
    const dir = mkdtempSync(join(tmpdir(), 'bx-h3-'));
    t.after(() => rmSync(dir, {recursive: true, force: true}));
    function fixture(name, script) {
        const p = join(dir, name);
        writeFileSync(p, '#!/bin/sh\n' + script, {mode: 0o700});
        return p;
    }
    const hang = fixture('hang', 'while :; do :; done\n');
    const bad = fixture('bad', 'printf "BORZUX_H3_OK\\n"; exit 1\n');
    const flood = fixture('flood', 'while :; do printf "0123456789"; done\n');
    const r = createSmokeRegistry({native: hang, qemu: paths.qemu, image: paths.image, timeoutMs: 200});
    const first = await r.start('native-smoke', config);
    await assert.rejects(r.start('qemu-tcg-smoke', config), /already active/);
    assert.throws(() => first.sync(), /no persistent storage/);
    assert.equal(first.requestPoweroff(), false);
    first.stop();
    assert.equal((await first.wait()).reason, 'force-stop');
    assert.equal(first.status().clean, false);
    const next = await r.start('native-smoke', config);
    assert.equal((await next.wait()).reason, 'timeout');
    for (const [native, reason] of [[bad, 'unexpected-exit-or-output'], [flood, 'output-limit']]) {
        const s = await createSmokeRegistry({native}).start('native-smoke', config);
        assert.equal((await s.wait()).reason, reason);
        assert.equal(s.status().failed, true);
        assert.ok(s.diagnostics().stdoutBytes + s.diagnostics().stderrBytes <= 8192);
    }
});
