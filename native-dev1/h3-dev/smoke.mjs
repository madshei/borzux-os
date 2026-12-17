// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
// Developer-only, fixed trusted fixtures. Never expose this factory to guest or UI input.
import {spawn} from 'node:child_process';
import {accessSync, constants, statSync} from 'node:fs';
import {isAbsolute} from 'node:path';
import {EngineRegistry} from '../hyperengine/engine.mjs';

const marker = 'BORZUX_H3_OK\n';
const maxBytes = 8192;
function fileAvailable(path, executable) {
    try {
        if (typeof path !== 'string' || !isAbsolute(path) || !statSync(path).isFile()) return false;
        accessSync(path, executable ? constants.X_OK : constants.R_OK);
        return true;
    } catch { return false; }
}

export function createSmokeAdapters({native, qemu, image, linuxKernel, initrd, timeoutMs = 20000}) {
    if (!Number.isSafeInteger(timeoutMs) || timeoutMs < 1 || timeoutMs > 120000)
        throw new RangeError('Invalid smoke timeout');
    const adapters = [];
    // Single in-process lease for this development registry. No disk ownership
    // is claimed: fixtures cannot attach any disk, directory, or network device.
    let active = false;
    function adapter(id, executable, args, images, architecture, linux = false) {
        return {
            id,
            capabilities: () => ({
                architecture, hostArchitecture: process.arch, isolation: 'unqualified',
                display: false, network: [], storage: false, scope: 'trusted-smoke-only'
            }),
            probe: () => {
                if (process.platform !== 'linux')
                    return {available: false, reason: 'Linux development host only'};
                const available = fileAvailable(executable, true) &&
                    images.every(path => fileAvailable(path, false));
                return {available, reason: available ? 'Trusted fixture present; execution not yet verified' : 'Missing trusted fixture or executable'};
            },
            start(config) {
                if (!config || Object.keys(config).length !== 1 || config.online !== false ||
                    !Object.hasOwn(config, 'online'))
                    throw new TypeError('Only explicit offline, diskless fixture configuration is accepted');
                if (active) throw new Error('A smoke session is already active');
                active = true;
                let child;
                try {
                    child = spawn(executable, args, {shell: false, stdio: ['ignore', 'pipe', 'pipe'],
                        env: {PATH: '/usr/bin:/bin', LANG: 'C', LC_ALL: 'C'}});
                } catch (error) {
                    active = false;
                    throw error;
                }
                let stdout = Buffer.alloc(0), stderr = Buffer.alloc(0), cursor = 0;
                let ended = false, clean = false, reason = '', exitCode = null, exitSignal = null;
                function status() {
                    return {ready: false, ended, clean, failed: ended && !clean, reason, exitCode, exitSignal};
                }
                function force(reasonText) {
                    if (ended) return;
                    reason ||= reasonText;
                    child.kill('SIGKILL');
                }
                function capture(stream, chunk) {
                    const remaining = (linux ? 131072 : maxBytes) - stdout.length - stderr.length;
                    const accepted = chunk.subarray(0, Math.max(0, remaining));
                    if (stream === 'stdout') stdout = Buffer.concat([stdout, accepted]);
                    else stderr = Buffer.concat([stderr, accepted]);
                    if (chunk.length > remaining) force('output-limit');
                }
                child.stdout.on('data', chunk => capture('stdout', chunk));
                child.stderr.on('data', chunk => capture('stderr', chunk));
                child.on('error', () => { reason ||= 'process-error'; });
                const timer = setTimeout(() => force('timeout'), timeoutMs);
                const done = new Promise(resolve => child.once('close', (code, signal) => {
                    clearTimeout(timer);
                    exitCode = code; exitSignal = signal;
                    const output = stdout.toString().replace(/\r\n/g, '\n');
                    const success = linux ? output.split('\n').includes('BORZUX_H3_LINUX_OK') && !output.includes('BORZUX_H3_LINUX_FAIL') && !output.includes('Kernel panic') : stdout.toString() === marker;
                    clean = !reason && code === 0 && signal === null && success;
                    if (!clean) reason ||= 'unexpected-exit-or-output';
                    ended = true; active = false;
                    resolve(status());
                }));
                return Object.freeze({
                    engine: id,
                    send() { throw new Error('Fixture is not interactive'); },
                    read() { const output = stdout.subarray(cursor).toString(); cursor = stdout.length; return output; },
                    status, wait: () => done,
                    diagnostics: () => ({...status(), stderrBytes: stderr.length, stdoutBytes: stdout.length}),
                    sync() { throw new Error('Fixture has no persistent storage'); },
                    requestPoweroff: () => false, // one-shot fixture shuts itself down
                    stop: () => force('force-stop')
                });
            }
        };
    }
    adapters.push(adapter('native-smoke', native, [], [], process.arch));
    adapters.push(adapter('qemu-tcg-smoke', qemu, [
        '-no-user-config', '-nodefaults', '-machine', 'virt', '-cpu', 'cortex-a57',
        '-accel', 'tcg', '-smp', '1', '-m', '128M', '-display', 'none',
        '-monitor', 'none', '-serial', 'stdio', '-nic', 'none', '-no-reboot',
        '-kernel', image
    ], [image], 'aarch64'));
    if (linuxKernel !== undefined || initrd !== undefined) adapters.push(adapter('qemu-linux-smoke', qemu, [
        '-no-user-config', '-nodefaults', '-machine', 'virt', '-cpu', 'cortex-a57',
        '-accel', 'tcg', '-smp', '1', '-m', '512M', '-display', 'none',
        '-monitor', 'none', '-serial', 'stdio', '-nic', 'none', '-no-reboot',
        '-kernel', linuxKernel, '-initrd', initrd,
        '-append', 'console=ttyAMA0 rdinit=/init quiet panic=0'
    ], [linuxKernel, initrd], 'aarch64', true));
    return adapters;
}

// Compatibility entry point for the existing standalone fixture tests.
export function createSmokeRegistry(options) {
    const registry = new EngineRegistry();
    for (const adapter of createSmokeAdapters(options)) registry.register(adapter);
    return registry;
}
