#!/usr/bin/env python3
"""مولّد صور المتجر لـ OzTok (أداة بناء، خارج التطبيق).

- store/icon_512.png و store/experiments/icon_alt_512.png من docs/brand/oztok_logo.svg
- store/feature_graphic_1024x500.png
- store/<lang>/screenshots/<phone|tablet7|tablet10>/*.png: اللقطات الحقيقية من
  app/src/test/store (يسجلها StoreScreenshotTest) داخل إطار بألوان التطبيق مع تعليق قصير.
- docs/design_preview.png: لوحة معاينة لنظام التصميم من لقطات Roborazzi.

الاستخدام: python3 tools/store_assets.py   (يتطلب: pip install pillow cairosvg، وPillow مع raqm للعربية)
"""
import io
import pathlib

import cairosvg
from PIL import Image, ImageDraw, ImageFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
FONTS = ROOT / "designsystem/src/main/res/font"
PAPER, INK, VIOLET, VIOLET_LIGHT, SOFT = "#FFFDF7", "#16161A", "#5A3DB5", "#B9A6F5", "#ECE7FA"

CAPTIONS = {
    "ar": ["أزرار سيارتك تقلّب TikTok", "رصيد إضافي بمشاهدة إعلان", "خطط تناسب قيادتك", "اختبر أزرار سيارتك"],
    "en": ["Your car buttons scroll TikTok", "More scrolls with a short ad", "Plans for every drive", "Test your car buttons"],
}
# المقاس النهائي لكل جهاز (نسبة أبعاد ≤ 2 كما يشترط Play)
FRAMES = {"phone": (1080, 1920), "tablet7": (1200, 1920), "tablet10": (1600, 2560)}


def font(weight: str, size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(str(FONTS / f"ibm_plex_sans_arabic_{weight}.ttf"), size, layout_engine=ImageFont.Layout.RAQM)


def logo(size: int, crop: float = 0.70) -> Image.Image:
    # نقص هامش الـ viewBox حتى يملأ الرمز الأيقونة
    pad = 108 * (1 - crop) / 2
    svg = (ROOT / "docs/brand/oztok_logo.svg").read_text().replace('viewBox="0 0 108 108"', f'viewBox="{pad} {pad} {108 - 2 * pad} {108 - 2 * pad}"')
    return Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svg.encode(), output_width=size, output_height=size))).convert("RGBA")


def rivet(d: ImageDraw.ImageDraw, x: int, y: int, r: int, color: str = INK) -> None:
    d.ellipse((x - r, y - r, x + r, y + r), fill=color)


def icon(background: str, path: pathlib.Path) -> None:
    img = Image.new("RGBA", (512, 512), background)
    img.alpha_composite(logo(512))
    img.convert("RGB").save(path)


def text_center(d: ImageDraw.ImageDraw, box: tuple, text: str, f: ImageFont.FreeTypeFont, fill: str, lang: str) -> None:
    x0, y0, x1, y1 = box
    direction = "rtl" if lang == "ar" else "ltr"
    l, t, r, b = d.textbbox((0, 0), text, font=f, direction=direction)
    d.text(((x0 + x1 - (r - l)) / 2 - l, (y0 + y1 - (b - t)) / 2 - t), text, font=f, fill=fill, direction=direction)


def feature_graphic(path: pathlib.Path) -> None:
    img = Image.new("RGBA", (1024, 500), VIOLET)
    d = ImageDraw.Draw(img)
    # بطاقة ورقية مبرشمة بظل صلب، والرمز على اليسار
    d.rounded_rectangle((70, 90, 390, 410), 24, fill=INK)
    d.rounded_rectangle((58, 78, 378, 398), 24, fill=PAPER, outline=INK, width=6)
    rivet(d, 82, 102, 6)
    rivet(d, 354, 102, 6)
    img.alpha_composite(logo(300), (68, 88))
    text_center(d, (420, 120, 990, 250), "OzTok", font("bold", 120), PAPER, "en")
    text_center(d, (420, 250, 990, 320), "أزرار سيارتك تقلّب TikTok", font("semibold", 44), PAPER, "ar")
    text_center(d, (420, 320, 990, 380), "Your car buttons scroll TikTok", font("regular", 34), SOFT, "en")
    img.convert("RGB").save(path)


def framed(raw: Image.Image, size: tuple, caption: str, lang: str) -> Image.Image:
    w, h = size
    img = Image.new("RGBA", size, VIOLET)
    d = ImageDraw.Draw(img)
    cap_h = int(h * 0.16)
    text_center(d, (int(w * 0.06), 0, int(w * 0.94), cap_h), caption, font("bold", int(w * 0.06)), PAPER, lang)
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
            for i, raw in enumerate(sorted(src.glob("*.png"))):
                framed(Image.open(raw), size, captions[i], lang).save(out / raw.name)


def design_preview() -> None:
    names = ["home_ar_light", "home_ar_pureBlack", "home_ar_softBlack", "settings_en_pureBlack", "subscription_ar_light", "rewarded_ar_softBlack"]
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
    icon(VIOLET, ROOT / "store/icon_512.png")
    icon(PAPER, ROOT / "store/experiments/icon_alt_512.png")
    feature_graphic(ROOT / "store/feature_graphic_1024x500.png")
    screenshots()
    design_preview()
    print("done")
