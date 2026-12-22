"""يرسم اسم Mecha 0 بحروف شعار MMLAB: كحلي معدني بحد أسود وظل عنابي، وضوء أصفر داخل الصفر.

المخرجات: mecha0_wordmark.svg/png ونسخة التطبيق mecha0_wordmark.webp.
"""
from io import BytesIO
from pathlib import Path

import cairosvg
from PIL import Image

HERE = Path(__file__).resolve().parent
APP = HERE.parent.parent / "designsystem/src/main/res/drawable-nodpi/mecha0_wordmark.webp"

GLYPHS = {
    "M": [[(0, 100), (0, 12), (12, 0), (34, 0), (50, 30), (66, 0), (88, 0), (100, 12), (100, 100), (76, 100), (76, 46), (58, 76), (42, 76), (24, 46), (24, 100)]],
    "e": [[(12, 28), (62, 28), (74, 40), (74, 72), (23, 72), (23, 80), (72, 80), (72, 100), (12, 100), (0, 88), (0, 40)], [(23, 46), (51, 46), (51, 56), (23, 56)]],
    "c": [[(12, 28), (66, 28), (66, 49), (23, 49), (23, 79), (66, 79), (66, 100), (12, 100), (0, 88), (0, 40)]],
    "h": [[(0, 0), (23, 0), (23, 28), (62, 28), (74, 40), (74, 100), (51, 100), (51, 49), (23, 49), (23, 100), (0, 100)]],
    "a": [[(6, 28), (62, 28), (74, 40), (74, 100), (12, 100), (0, 88), (0, 66), (12, 55), (51, 55), (51, 47), (6, 47)], [(23, 71), (51, 71), (51, 83), (23, 83)]],
    "0": [[(22, 0), (70, 0), (92, 22), (92, 78), (70, 100), (22, 100), (0, 78), (0, 22)], [(26, 25), (66, 25), (66, 75), (26, 75)]],
}
LAYOUT = [("M", 0), ("e", 116), ("c", 206), ("h", 288), ("a", 378), ("0", 494)]


def path(points, dx):
    return "M" + " L".join(f"{x + dx},{y}" for x, y in points) + " Z"


LETTERS = "".join(path(poly, dx) for g, dx in LAYOUT for poly in GLYPHS[g])
HOLE = path(GLYPHS["0"][1], 494)
LIGHT = path([(38, 35), (54, 35), (54, 65), (38, 65)], 494)
CORE = path([(43, 40), (49, 40), (49, 60), (43, 60)], 494)
SVG = f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 660 160">
<defs>
<linearGradient id="nav" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#3E63A8"/><stop offset=".48" stop-color="#23407A"/><stop offset=".5" stop-color="#182E5C"/><stop offset="1" stop-color="#0F1F45"/></linearGradient>
<radialGradient id="lamp"><stop offset="0" stop-color="#FFC928"/><stop offset=".45" stop-color="#A8760F"/><stop offset="1" stop-color="#120B04"/></radialGradient>
</defs>
<g transform="translate(40 28) skewX(-8)">
<path d="{LETTERS}" transform="translate(8 8)" fill="#5A1424" fill-rule="evenodd" stroke="#5A1424" stroke-width="6"/>
<path d="{LETTERS}" fill="none" fill-rule="evenodd" stroke="#7E9FDB" stroke-width="12"/>
<path d="{LETTERS}" fill="url(#nav)" fill-rule="evenodd" stroke="#000" stroke-width="6"/>
<path d="{LETTERS}" fill="url(#nav)" fill-rule="evenodd" stroke="#86A6DE" stroke-width="1.5"/>
<path d="{HOLE}" fill="url(#lamp)" stroke="#000" stroke-width="4"/>
<path d="{LIGHT}" fill="#FFC928"/><path d="{CORE}" fill="#FFF7C9"/>
</g></svg>"""

if __name__ == "__main__":
    (HERE / "mecha0_wordmark.svg").write_text(SVG)
    png = cairosvg.svg2png(bytestring=SVG.encode(), output_width=1320)
    img = Image.open(BytesIO(png))
    img = img.crop(img.getchannel("A").getbbox())
    img.save(HERE / "mecha0_wordmark.png", optimize=True)
    img.save(APP, "WEBP", quality=90, method=6)
    print(img.size)
