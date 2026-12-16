"""characters/*.svg を Android の VectorDrawable（app の drawable/pet_*.xml）に変換する。

    python docs/ui-proposal/characters/to_vector.py

この SVG が使う要素（ellipse, circle, rect, path, g, clipPath と rotate/translate/scale）だけに対応する。
絵を直すときは SVG を直してから、これを実行する。drawable を直接は直さない。
"""
import re
import xml.etree.ElementTree as ET
from pathlib import Path

HERE = Path(__file__).resolve().parent
OUT = HERE.parents[2] / "app/src/main/res/drawable"
INHERITED = ("fill", "stroke", "stroke-width", "stroke-linecap", "stroke-linejoin", "fill-opacity")
KNOWN = {"svg", "g", "defs", "clipPath", "ellipse", "circle", "rect", "path"}


def tag(e):
    return e.tag.split("}")[-1]


def n(v):
    return f"{float(v):.3f}".rstrip("0").rstrip(".")


def outline(e):
    a = {k: e.get(k) for k in e.keys()}
    t = tag(e)
    if t == "path":
        return a["d"]
    if t in ("ellipse", "circle"):
        cx, cy = float(a.get("cx", 0)), float(a.get("cy", 0))
        rx = float(a.get("rx") or a["r"])
        ry = float(a.get("ry") or a["r"])
        return f"M{n(cx - rx)},{n(cy)}a{n(rx)},{n(ry)} 0 1,0 {n(2 * rx)},0a{n(rx)},{n(ry)} 0 1,0 {n(-2 * rx)},0Z"
    x, y, w, h = (float(a.get(k, 0)) for k in ("x", "y", "width", "height"))
    r = float(a.get("rx", 0))
    if r == 0:
        return f"M{n(x)},{n(y)}h{n(w)}v{n(h)}h{n(-w)}Z"
    c = lambda dx, dy: f"a{n(r)},{n(r)} 0 0,1 {n(dx)},{n(dy)}"
    return (f"M{n(x + r)},{n(y)}h{n(w - 2 * r)}{c(r, r)}v{n(h - 2 * r)}{c(-r, r)}"
            f"h{n(2 * r - w)}{c(-r, -r)}v{n(2 * r - h)}{c(r, -r)}Z")


def groups(transform):
    """transform を左から順に、入れ子の group の属性にする"""
    out = []
    for name, args in re.findall(r"(\w+)\(([^)]*)\)", transform or ""):
        v = [n(x) for x in re.split(r"[ ,]+", args.strip())]
        if name == "rotate":
            s = f'android:rotation="{v[0]}"'
            if len(v) == 3:
                s += f' android:pivotX="{v[1]}" android:pivotY="{v[2]}"'
        elif name == "translate":
            s = f'android:translateX="{v[0]}" android:translateY="{v[1] if len(v) > 1 else 0}"'
        elif name == "scale":
            s = f'android:scaleX="{v[0]}" android:scaleY="{v[-1]}"'
        else:
            raise ValueError(f"未対応の transform: {name}")
        out.append(s)
    return out


def emit(e, style, clips, lines):
    t = tag(e)
    if t not in KNOWN:
        raise ValueError(f"未対応の要素: {t}")
    if t == "defs":
        return
    style = {**style, **{k: e.get(k) for k in INHERITED if e.get(k) is not None}}
    wraps = groups(e.get("transform"))
    clip = e.get("clip-path")
    if clip:
        wraps.append("")
    for w in wraps:
        lines.append(f"<group {w}>" if w else "<group>")
    if clip:
        lines.append(f'<clip-path android:pathData="{clips[clip[5:-1]]}"/>')
    if t in ("svg", "g"):
        for child in e:
            emit(child, style, clips, lines)
    else:
        p = []
        if style["fill"] != "none":
            p.append(f'android:fillColor="{style["fill"]}"')
            if "fill-opacity" in style:
                p.append(f'android:fillAlpha="{style["fill-opacity"]}"')
        if style["stroke"] != "none":
            p.append(f'android:strokeColor="{style["stroke"]}" android:strokeWidth="{style["stroke-width"]}" '
                     f'android:strokeLineCap="{style["stroke-linecap"]}" android:strokeLineJoin="{style["stroke-linejoin"]}"')
        lines.append(f'<path {" ".join(p)}\n        android:pathData="{outline(e)}"/>')
    lines.extend("</group>" for _ in wraps)


def convert(svg):
    root = ET.parse(svg).getroot()
    _, _, w, h = root.get("viewBox").split()
    clips = {c.get("id"): outline(c[0]) for c in root.iter() if tag(c) == "clipPath"}
    lines = []
    emit(root, {}, clips, lines)
    body = "\n".join("    " + x for x in lines)
    return (f'<?xml version="1.0" encoding="utf-8"?>\n'
            f"<!-- {root.get('aria-label')}。docs/ui-proposal/characters/{svg.name} から to_vector.py で変換（直接は直さない） -->\n"
            f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            f'    android:width="180dp" android:height="{n(180 * float(h) / float(w))}dp"\n'
            f'    android:viewportWidth="{w}" android:viewportHeight="{h}">\n{body}\n</vector>\n')


if __name__ == "__main__":
    files = sorted(HERE.glob("*.svg"))
    for svg in files:
        (OUT / f"pet_{svg.stem}.xml").write_text(convert(svg), encoding="utf-8", newline="\n")
    print(f"{len(files)} 枚を {OUT} に書きました")
