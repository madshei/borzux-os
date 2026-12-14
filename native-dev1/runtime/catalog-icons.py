"""Bundle matching Debian AppStream icons for the offline Android catalogue."""
import sys
import tarfile
from pathlib import Path
from PIL import Image
from io import BytesIO

archive, catalog, destination = map(Path, sys.argv[1:])
destination.mkdir(parents=True, exist_ok=True)
packages = [line.split('\t')[1] for line in catalog.read_text().splitlines()]
with tarfile.open(archive, 'r:gz') as icons:
    members = [m for m in icons if m.isfile() and m.size <= 1024 * 1024 and m.name.endswith('.png')]
    for index, package in enumerate(packages):
        matches = [m for m in members if Path(m.name).name.startswith(package + '_')]
        if not matches:
            continue
        def rank(member):
            name = Path(member.name).stem.split('_', 1)[-1].lower()
            return (name != package, name.split('.')[-1] != package, len(name), name)
        selected = min(matches, key=rank)
        with icons.extractfile(selected) as file, Image.open(BytesIO(file.read())) as img:
            img.convert('RGBA').save(destination / f'upstream_{index}.png')
        print(package, selected.name)
