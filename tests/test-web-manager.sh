#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
cp tests/web-contract/* "$work/"; cp web-patches/borzux-manager.ts web-patches/borzux-personal.ts web-patches/borzux-personal.css "$work/"
# This checks the new module against small interface fixtures only; the full Vite build checks real imports.
"${TSC:-tsc}" --noEmit --target esnext --module preserve --moduleResolution bundler --lib esnext,dom,dom.iterable --strict --noUncheckedIndexedAccess --noUnusedLocals --noUnusedParameters --allowImportingTsExtensions "$work/borzux-manager.ts" "$work/borzux-personal.ts" "$work/raw.d.ts"
echo 'Web manager TypeScript interface fixture passed'
