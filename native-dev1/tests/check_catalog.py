"""Check the exact suggestions shown by Android against Debian's ARM64 index."""
import lzma
from pathlib import Path
import sys

rows = [line.split('\t') for line in Path('runtime/apps.tsv').read_text().splitlines()]
assert len(rows) >= 117 and all(len(row) == 7 for row in rows)
packages = {row[1] for row in rows}
assert len(packages) == len(rows)
with lzma.open(sys.argv[1], 'rt') as index:
    available = {line[9:].strip() for line in index if line.startswith('Package: ')}
missing = packages - available
assert not missing, sorted(missing)
print(f"PASS {len(packages)} unique suggestions available in trixie/main for ARM64")
