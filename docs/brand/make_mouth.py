"""يستبدل فم ميكا وذقنه بصفيحة فيها 5 فتحات عمودية (كأنها مكبّر صوت) بأسلوب الرسم الأصلي نفسه.

المدخل mika_face_original.png، والمخرجات: mika_face.png ونسخة التطبيق mika_face.webp.
إحداثيات SLOTS مكررة في MikaMouth (Mika.kt) لأن التطبيق يضيئها فوق الوجه.
"""
from io import BytesIO
from pathlib import Path

import cairosvg
from PIL import Image

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
# كل فتحة: مركز أفقي، أعلى، أسفل (على لوحة 1024)
SLOTS = [(432, 752, 868), (472, 740, 888), (512, 734, 896), (552, 740, 888), (592, 752, 868)]
HALF = 11


def slot(cx, top, bottom, grow=0):
    h = HALF + grow
    t, b = top - grow, bottom + grow
    return f"M{cx-h},{t+8} L{cx-h+6},{t} L{cx+h-6},{t} L{cx+h},{t+8} L{cx+h},{b-8} L{cx+h-6},{b} L{cx-h+6},{b} L{cx-h},{b-8} Z"


PLATE = "M376,716 L420,694 L604,694 L648,716 L654,790 L622,900 L606,946 L418,946 L402,900 L370,790 Z"
SVG = f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1024 1024">
<defs><linearGradient id="m" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#33527a"/><stop offset=".5" stop-color="#243d5f"/><stop offset="1" stop-color="#182943"/></linearGradient>
<clipPath id="p"><path d="{PLATE}"/></clipPath></defs>
<path d="{PLATE}" fill="url(#m)" stroke="#05070b" stroke-width="12" stroke-linejoin="round"/>
<g clip-path="url(#p)">
<path d="M560,690 L660,690 L660,950 L600,950 L618,800 Z" fill="#101d33" opacity=".45"/>
<path d="M370,905 L654,905 L654,950 L370,950 Z" fill="#101d33" opacity=".6"/>
<path d="M382,722 L423,702 L601,702 L641,721" fill="none" stroke="#6d8fb8" stroke-width="4"/>
<path d="M379,730 L378,788 L410,898" fill="none" stroke="#56779f" stroke-width="3"/>
<path d="M402,908 L622,908" stroke="#05070b" stroke-width="7"/>
<path d="M412,916 L612,916" stroke="#56779f" stroke-width="3"/>
<path d="M600,792 l14,18 m-6,-4 l2,12" stroke="#05070b" stroke-width="3" fill="none"/>
</g>
<path d="{' '.join(slot(*s, grow=6) for s in SLOTS)}" fill="#16263f" stroke="#5f82ab" stroke-width="2.5"/>
<path d="{' '.join(slot(*s) for s in SLOTS)}" fill="#020306" stroke="#05070b" stroke-width="5"/>
""" + "".join(
    f'<circle cx="{x}" cy="{y}" r="8" fill="#a59c8b" stroke="#05070b" stroke-width="4"/><circle cx="{x-2}" cy="{y-2}" r="3" fill="#efe8d8"/>'
    for x, y in [(398, 728), (626, 728), (436, 929), (588, 929)]
) + "</svg>"


def main():
    face = Image.open(HERE / "mika_face_original.png").convert("RGBA")
    plate = Image.open(BytesIO(cairosvg.svg2png(bytestring=SVG.encode(), output_width=face.width, output_height=face.height))).convert("RGBA")
    face.alpha_composite(plate)
    face.save(HERE / "mika_face.png")
    app = ROOT / "designsystem/src/main/res/drawable-nodpi/mika_face.webp"
    size = Image.open(app).size
    face.resize(size, Image.LANCZOS).save(app, "WEBP", quality=90, method=6)
    print(size)


if __name__ == "__main__":
    main()
