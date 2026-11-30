"""Converts the iOS app's single-path 24x24 SVG icons into Android VectorDrawable XML.

Usage: python svg2vector.py <out_dir> <svg files...>
Names: icon-fire -> ic_category_fire, tab-now-bold -> ic_tab_now_bold, wx-partly-night -> ic_wx_partly_night.
Colors are black; Compose tints them (Icon/painterResource with a tint).
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

NS = "{http://www.w3.org/2000/svg}"
CAPS = {"round": "round", "butt": "butt", "square": "square"}
JOINS = {"round": "round", "miter": "miter", "bevel": "bevel"}


def android_name(stem: str) -> str:
    if stem.startswith("icon-"):
        stem = "category-" + stem[len("icon-"):]
    return "ic_" + re.sub(r"[^a-z0-9]+", "_", stem.lower()).strip("_")


def color(value: str | None) -> str | None:
    if not value or value == "none":
        return None
    value = value.strip()
    if value.startswith("#") and len(value) == 4:
        value = "#" + "".join(c * 2 for c in value[1:])
    if not re.fullmatch(r"#[0-9a-fA-F]{6}", value):
        raise ValueError(f"unsupported color {value!r}")
    return "#FF" + value[1:].upper()


def convert(svg_path: Path) -> str:
    root = ET.parse(svg_path).getroot()
    vb = [float(v) for v in root.get("viewBox", "0 0 24 24").split()]
    if vb[0] or vb[1]:
        raise ValueError(f"{svg_path.name}: viewBox must start at 0 0")
    width = root.get("width", vb[2]); height = root.get("height", vb[3])
    paths = [el for el in root.iter() if el.tag == NS + "path"]
    others = [el.tag for el in root.iter() if el.tag not in (NS + "svg", NS + "path")]
    if others or not paths:
        raise ValueError(f"{svg_path.name}: only <path> elements are supported, found {others}")
    out = [
        '<?xml version="1.0" encoding="utf-8"?>',
        f"<!-- Generated from the iOS app's {svg_path.name} by tools/svg2vector.py. Do not edit by hand. -->",
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        f'    android:width="{float(width):g}dp"',
        f'    android:height="{float(height):g}dp"',
        f'    android:viewportWidth="{vb[2]:g}"',
        f'    android:viewportHeight="{vb[3]:g}">',
    ]
    for p in paths:
        if p.get("transform"):
            raise ValueError(f"{svg_path.name}: transforms are not supported")
        attrs = [f'android:pathData="{" ".join(p.get("d").split())}"']
        fill = color(p.get("fill", "#000"))
        stroke = color(p.get("stroke"))
        if fill:
            attrs.append(f'android:fillColor="{fill}"')
            if p.get("fill-rule") == "evenodd":
                attrs.append('android:fillType="evenOdd"')
        if stroke:
            attrs.append(f'android:strokeColor="{stroke}"')
            attrs.append(f'android:strokeWidth="{float(p.get("stroke-width", "1")):g}"')
            if p.get("stroke-linecap") in CAPS:
                attrs.append(f'android:strokeLineCap="{CAPS[p.get("stroke-linecap")]}"')
            if p.get("stroke-linejoin") in JOINS:
                attrs.append(f'android:strokeLineJoin="{JOINS[p.get("stroke-linejoin")]}"')
        out.append("    <path\n        " + "\n        ".join(attrs) + " />")
    out.append("</vector>")
    return "\n".join(out) + "\n"


if __name__ == "__main__":
    out_dir = Path(sys.argv[1])
    for name in sys.argv[2:]:
        src = Path(name)
        (out_dir / f"{android_name(src.stem)}.xml").write_text(convert(src), encoding="utf-8")
        print(f"{src.name} -> {android_name(src.stem)}.xml")
