#!/usr/bin/env python3
"""Rasterize vendored SVG paths to density-independent local PNG assets."""
from pathlib import Path
import xml.etree.ElementTree as ET
import subprocess
import tempfile
res=Path("app/src/main/res")
android="{http://schemas.android.com/apk/res/android}"
out=res/"drawable-nodpi"
out.mkdir(exist_ok=True)
for path in sorted((res/"drawable").glob("distro_*.xml")):
    root=ET.parse(path).getroot()
    svg=ET.Element("svg",xmlns="http://www.w3.org/2000/svg",viewBox="0 0 24 24",width="144",height="144")
    for item in root.findall("path"):
        ET.SubElement(svg,"path",d=item.attrib[android+"pathData"],fill=item.attrib[android+"fillColor"])
    with tempfile.TemporaryDirectory() as work:
        source=Path(work)/"icon.svg"
        ET.ElementTree(svg).write(source,encoding="utf-8")
        target=out/(path.stem+".png")
        subprocess.run(["rsvg-convert","-w","144","-h","144","-o",str(target),str(source)],check=True)
        from PIL import Image
        im=Image.open(target).convert("RGBA")
        assert im.getchannel("A").getbbox(), f"Blank icon: {path.name}"
        print(path.name,im.getchannel("A").getbbox(),target.stat().st_size)
    # Avoid resource name collision; use only tested raster output in the APK.
    path.unlink()
assert len(list(out.glob("distro_*.png")))==7
