#!/usr/bin/env python3
"""مولّد صور المتجر لـ Super Controller (أداة بناء، خارج التطبيق).

- store/icon_512.png من docs/brand/mika_store_512.png (الأيقونة المعتمدة)، والبديلة للتجارب على خلفية ورقية
- store/feature_graphic_1024x500.png: وجه ميكا على كحلي الليل مع الاسم والوصف
- store/<lang>/screenshots/<phone|tablet7|tablet10>/*.png: اللقطات الحقيقية من
  app/src/test/store (يسجلها StoreScreenshotTest) داخل إطار بألوان الهوية مع تعليق قصير.
- docs/design_preview.png: لوحة معاينة لنظام التصميم من لقطات Roborazzi.

الاستخدام: python3 tools/store_assets.py   (يتطلب: pip install pillow، وPillow مع raqm للعربية)
"""
import pathlib

from PIL import Image, ImageDraw, ImageFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
FONTS = ROOT / "designsystem/src/main/res/font"
BRAND = ROOT / "docs/brand"
# كحلي الليل للخلفية، وورقي للنص والبطاقات، وحبري للحدود والظلال، وعنابي للتمييز (الأصفر لعيني ميكا فقط)
PAPER, INK, NAVY, MAROON, SOFT = "#FFFDF7", "#16161A", "#0B1120", "#6A2436", "#C9CEDB"

CAPTIONS = {
    "ar": ["تحكم بالتطبيقات بأزرارك وصوتك", "أتمتة على هاتفك: إذا حدث هذا فافعل ذاك", "رصيد مجاني يوميًا واشتراكات اختيارية", "عشر لغات وسمات مريحة للعين"],
    "en": ["Control apps with buttons and voice", "On-phone automations: if this, then that", "Free daily tokens, optional plans", "10 languages, eye-friendly themes"],
}
# المقاس النهائي لكل جهاز (نسبة أبعاد ≤ 2 كما يشترط Play)
FRAMES = {"phone": (1080, 1920), "tablet7": (1200, 1920), "tablet10": (1600, 2560)}


def font(weight: str, size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(str(FONTS / f"ibm_plex_sans_arabic_{weight}.ttf"), size, layout_engine=ImageFont.Layout.RAQM)


def face(size: int) -> Image.Image:
    return Image.open(BRAND / "mika_face.png").convert("RGBA").resize((size, size), Image.LANCZOS)


def rivet(d: ImageDraw.ImageDraw, x: int, y: int, r: int, color: str = INK) -> None:
    d.ellipse((x - r, y - r, x + r, y + r), fill=color)


def icon_alt(path: pathlib.Path) -> None:
    # بديل لتجربة الأيقونة في Play: الوجه نفسه على الخلفية الورقية
    img = Image.new("RGBA", (512, 512), PAPER)
    img.alpha_composite(face(440), (36, 36))
    img.convert("RGB").save(path)


def text_center(d: ImageDraw.ImageDraw, box: tuple, text: str, f: ImageFont.FreeTypeFont, fill: str, lang: str) -> None:
    x0, y0, x1, y1 = box
    direction = "rtl" if lang == "ar" else "ltr"
    l, t, r, b = d.textbbox((0, 0), text, font=f, direction=direction)
    d.text(((x0 + x1 - (r - l)) / 2 - l, (y0 + y1 - (b - t)) / 2 - t), text, font=f, fill=fill, direction=direction)


def feature_graphic(path: pathlib.Path) -> None:
    img = Image.new("RGBA", (1024, 500), NAVY)
    d = ImageDraw.Draw(img)
    # بطاقة ورقية مبرشمة بظل صلب، ووجه ميكا على اليسار
    d.rounded_rectangle((70, 90, 390, 410), 24, fill=INK)
    d.rounded_rectangle((58, 78, 378, 398), 24, fill=PAPER, outline=INK, width=6)
    rivet(d, 82, 102, 6)
    rivet(d, 354, 102, 6)
    img.alpha_composite(face(290), (73, 93))
    text_center(d, (420, 110, 990, 230), "Super Controller", font("bold", 76), PAPER, "en")
    d.rounded_rectangle((560, 236, 850, 242), 3, fill=MAROON)
    text_center(d, (420, 255, 990, 325), "تحكم وأتمتة بأزرارك وصوتك", font("semibold", 44), PAPER, "ar")
    text_center(d, (420, 325, 990, 385), "Control and automate with buttons and voice", font("regular", 30), SOFT, "en")
    img.convert("RGB").save(path)


def framed(raw: Image.Image, size: tuple, caption: str, lang: str) -> Image.Image:
    w, h = size
    img = Image.new("RGBA", size, NAVY)
    d = ImageDraw.Draw(img)
    cap_h = int(h * 0.16)
    # نصغّر الخط حتى يتسع التعليق لعرض الإطار
    size = int(w * 0.06)
    direction = "rtl" if lang == "ar" else "ltr"
    while size > 20 and d.textlength(caption, font=font("bold", size), direction=direction) > w * 0.88:
        size -= 2
    text_center(d, (int(w * 0.06), 0, int(w * 0.94), cap_h), caption, font("bold", size), PAPER, lang)
    # اللقطة كما هي (تصغير فقط) داخل إطار حبري مبرشم بظل صلب
    avail_w, avail_h = int(w * 0.84), h - cap_h - int(h * 0.05)
    scale = min(avail_w / raw.width, avail_h / raw.height)
    shot = raw.convert("RGB").resize((int(raw.width * scale), int(raw.height * scale)), Image.LANCZOS)
    x, y = (w - shot.width) // 2, cap_h
    b, s = max(4, w // 180), max(8, w // 90)
    d.rounded_rectangle((x - b + s, y - b + s, x + shot.width + b + s, y + shot.height + b + s), 18, fill=INK)
    d.rounded_rectangle((x - b, y - b, x + shot.width + b, y + shot.height + b), 18, fill=INK)
    img.paste(shot, (x, y))
    for rx in (x + 3 * b, x + shot.width - 3 * b):
        rivet(d, rx, y - b // 2 - 1, max(3, b // 2 + 1), PAPER)
    return img.convert("RGB")


def screenshots() -> None:
    for lang, captions in CAPTIONS.items():
        for device, size in FRAMES.items():
            src = ROOT / "app/src/test/store" / lang / device
            out = ROOT / "store" / lang / "screenshots" / device
            out.mkdir(parents=True, exist_ok=True)
            # نحذف اللقطات القديمة حتى لا تبقى صور شاشات أُزيلت
            for old in out.glob("*.png"):
                old.unlink()
            for i, raw in enumerate(sorted(src.glob("*.png"))):
                framed(Image.open(raw), size, captions[i], lang).save(out / raw.name)


def design_preview() -> None:
    names = ["home_ar_light", "home_ar_navy", "home_ar_pureBlack", "automations_ar_light", "devices_en_navy", "store_ar_light"]
    shots = [Image.open(ROOT / "app/src/test/screenshots" / f"{n}.png").convert("RGB") for n in names]
    tw = 400
    thumbs = [s.resize((tw, int(s.height * tw / s.width))) for s in shots]
    th = max(t.height for t in thumbs)
    sheet = Image.new("RGB", (tw * 3 + 80, th * 2 + 60), PAPER)
    for i, t in enumerate(thumbs):
        sheet.paste(t, (20 + (i % 3) * (tw + 20), 20 + (i // 3) * (th + 20)))
    sheet.save(ROOT / "docs/design_preview.png")


if __name__ == "__main__":
    (ROOT / "store/experiments").mkdir(parents=True, exist_ok=True)
    Image.open(BRAND / "mika_store_512.png").convert("RGB").save(ROOT / "store/icon_512.png")
    icon_alt(ROOT / "store/experiments/icon_alt_512.png")
    feature_graphic(ROOT / "store/feature_graphic_1024x500.png")
    screenshots()
    design_preview()
    print("done")
