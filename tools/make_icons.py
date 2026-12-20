#!/usr/bin/env python3
"""يبني أيقونات التشغيل من وجه ميكا المعتمد (docs/brand/mika_face.png) دون إعادة رسمه.

- الواجهة (foreground): الوجه داخل منطقة الأمان (66 من 108dp) + برشامة العائلة في الزاوية العليا اليسرى.
- الخلفية: كحلي الليل #0B1120 (ملف XML منفصل).
- الأيقونة أحادية اللون (Android 13+): ظل ميكا (من قناة الشفافية) + البرشامة.
- نسخة المالك: نفس الواجهة مع شارة صغيرة.
يُشغَّل: python3 tools/make_icons.py
"""
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
FACE = ROOT / "docs/brand/mika_face.png"
# كثافات mipmap: حجم لوحة 108dp بالبكسل لكل كثافة
DENSITIES = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}
NAVY_INK = (20, 35, 58, 255)
YELLOW = (255, 201, 40, 255)


def rivet(draw: ImageDraw.ImageDraw, size: int, color) -> None:
    """برشامة العائلة: دائرة صغيرة ثابتة في الزاوية العليا اليسرى داخل منطقة الأمان."""
    r = size * 2.2 / 108
    cx = cy = size * 27 / 108
    draw.ellipse([cx - r, cy - r, cx + r, cy + r], fill=color)


def foreground(size: int, mono: bool = False, owner: bool = False) -> Image.Image:
    """يرسم لوحة 108dp: الوجه مقصوصًا على حدوده ومحجّمًا ليملأ 60dp في المنتصف."""
    face = Image.open(FACE).convert("RGBA")
    face = face.crop(face.getbbox())
    target = round(size * 60 / 108)
    face.thumbnail((target, target), Image.LANCZOS)
    if mono:
        # ظل أحادي: نأخذ الشفافية فقط ونملؤها بلون واحد (النظام يلوّنها حسب السمة)
        alpha = face.split()[3]
        face = Image.new("RGBA", face.size, (255, 255, 255, 255))
        face.putalpha(alpha)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(face, ((size - face.width) // 2, (size - face.height) // 2))
    draw = ImageDraw.Draw(canvas)
    # البرشامة: بيضاء على الخلفية الكحلية (الحبر الكحلي لا يُرى عليها)، وبيضاء في الأحادية
    rivet(draw, size, (255, 253, 247, 255))
    if owner:
        # شارة المالك: دائرة صفراء بإطار حبري أسفل اليمين
        r = size * 7 / 108
        cx = cy = size * 76 / 108
        draw.ellipse([cx - r, cy - r, cx + r, cy + r], fill=YELLOW, outline=NAVY_INK, width=max(1, size // 54))
    return canvas


def write(res: Path, name: str, **kw) -> None:
    """يكتب الصورة بصيغة WebP بلا فقد لكل كثافة."""
    for d, px in DENSITIES.items():
        out = res / f"mipmap-{d}" / f"{name}.webp"
        out.parent.mkdir(parents=True, exist_ok=True)
        foreground(px, **kw).save(out, "WEBP", lossless=True, quality=100, method=6)


def main() -> None:
    main_res = ROOT / "app/src/main/res"
    write(main_res, "ic_launcher_foreground")
    write(main_res, "ic_launcher_monochrome", mono=True)
    write(ROOT / "app/src/owner/res", "ic_launcher_foreground", owner=True)
    # أيقونة المتجر 512: الوجه على كحلي الليل مع البرشامة (من نفس الدالة)
    store = Image.new("RGBA", (512, 512), (11, 17, 32, 255))
    fg = foreground(512 * 108 // 66)
    off = (fg.width - 512) // 2
    store.alpha_composite(fg.crop((off, off, off + 512, off + 512)))
    store.convert("RGB").save(ROOT / "store/icon_512.png")


if __name__ == "__main__":
    main()
