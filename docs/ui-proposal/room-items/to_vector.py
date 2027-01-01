"""room-items/*.svg を Android の VectorDrawable（app の drawable/room_*.xml）に変換する。

    python docs/ui-proposal/room-items/to_vector.py

変換の中身は characters/to_vector.py と同じ。大きさは SVG の width / height をそのまま dp にする。
絵を直すときは SVG を直してから、これを実行する。drawable を直接は直さない。
"""
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "characters"))
from to_vector import OUT, emit, n  # noqa: E402

# SVG で書かなかった属性の既定値（塗りは必ず書く。書かなければ塗らない）
DEFAULTS = {"fill": "none", "stroke": "none", "stroke-width": "1",
            "stroke-linecap": "butt", "stroke-linejoin": "miter"}


def convert(svg):
    root = ET.parse(svg).getroot()
    _, _, w, h = root.get("viewBox").split()
    lines = []
    emit(root, dict(DEFAULTS), {}, lines)
    body = "\n".join("    " + x for x in lines)
    return (f'<?xml version="1.0" encoding="utf-8"?>\n'
            f"<!-- {root.get('aria-label')}。docs/ui-proposal/room-items/{svg.name} から to_vector.py で変換（直接は直さない） -->\n"
            f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            f'    android:width="{n(root.get("width"))}dp" android:height="{n(root.get("height"))}dp"\n'
            f'    android:viewportWidth="{w}" android:viewportHeight="{h}">\n{body}\n</vector>\n')


if __name__ == "__main__":
    files = sorted(HERE.glob("*.svg"))
    for svg in files:
        (OUT / f"room_{svg.stem}.xml").write_text(convert(svg), encoding="utf-8", newline="\n")
    print(f"{len(files)} 枚を {OUT} に書きました")
