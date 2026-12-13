#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
rev=35188f8a8b57989a4a4ec9485e11187b46be26d9
repo=build/upstream-terminal
if [[ ! -d "$repo/.git" ]]; then git init -q "$repo"; fi
git -C "$repo" fetch -q --depth=1 https://github.com/jackpal/Android-Terminal-Emulator.git "$rev"
git -C "$repo" checkout -q --detach "$rev"
dst=build/terminal
mkdir -p "$dst"
cp -R "$repo/emulatorview/src/main/"{java,res} "$dst/"
find "$dst/java" -name "*.java" -exec sed -i "s/jackpal.androidterm.emulatorview.R\\b/dev.borzux.lab.R/g" {} +
for src in $(grep -rlE "\\bR\\.(drawable|styleable|string|id|attr|raw)" "$dst/java"); do if ! grep -q "import dev.borzux.lab.R;" "$src"; then sed -i "/^package /a import dev.borzux.lab.R;" "$src"; fi; done
sed -i "s/FloatMath.ceil(/Math.ceil(/g" "$dst/java/jackpal/androidterm/emulatorview/PaintRenderer.java"
mkdir -p app/src/main/assets
cp "$repo/NOTICE" app/src/main/assets/Android-Terminal-NOTICE.txt
python3 - "$dst/java/jackpal/androidterm/emulatorview/EmulatorView.java" <<'PY'
from pathlib import Path
import sys
p=Path(sys.argv[1])
s=p.read_text()
pos=s.index('    public String getSelectedText() {')
p.write_text(s[:pos]+Path('selection-api.java.inc').read_text()+s[pos:])
PY
