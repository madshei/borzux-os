#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
"${TSC:-tsc}" --target es2022 --module commonjs --lib esnext,dom,dom.iterable --strict --noUncheckedIndexedAccess --noUnusedLocals --noUnusedParameters --outDir "$work" web-patches/borzux-auth.ts
cp web-patches/borzux-auth.css "$work/"
node - "$work/borzux-auth.js" <<'JS'
const assert = require('node:assert/strict');
require.extensions['.css'] = () => {};
const {loginEvents} = require(process.argv[2]);
let events=[]; let feed=loginEvents(e=>events.push(e));
feed('Password: '); assert.deepEqual(events, []);
feed('\r\nBORZUX_LOGIN_RE'); feed('QUIRED actualuser\r'); feed('\nWelcome to Debian\r\nPass'); feed('word: ');
assert.deepEqual(events,[{kind:'account',name:'actualuser'},{kind:'prompt'}]);
feed('\r\nPassword inco'); feed('rrect\r\nPassword: ');
assert.deepEqual(events.slice(-2),[{kind:'rejected'},{kind:'prompt'}]);
feed('\r\nLogin incorrect\r\nBORZUX_LOGIN_REQUIRED actualuser\r\nPassword: ');
assert.deepEqual(events.slice(-3),[{kind:'rejected'},{kind:'account',name:'actualuser'},{kind:'prompt'}]);
feed('\r\nBORZUX_SESSION_'); assert.equal(events.at(-1).kind,'prompt'); feed('READY\r\n');
assert.equal(events.at(-1).kind,'ready'); const n=events.length;
feed('\r\nBORZUX_LOGIN_REQUIRED root\r\nPassword: '); assert.equal(events.length,n);
events=[]; feed=loginEvents(e=>events.push(e)); feed('\r\nBORZUX_LOGIN_REQUIRED root\r\nPassword: '); assert.deepEqual(events,[]);
feed('\r\nBORZUX_LOGIN_REQUIRED othername\r\nPassword: '); assert.equal(events[0].name,'othername');
feed('\r\nborzux login: '); assert.equal(events.at(-1).kind,'unsupported');
events=[]; feed=loginEvents(e=>events.push(e)); feed('\r\nBORZUX_SESSION_READY\r\n'); assert.deepEqual(events,[{kind:'ready'}]);
console.log('Glass login stream tests passed: fragmented markers, prompt, wrong password, retries, actual user, root exclusion, bootstrap and readiness.');
JS
