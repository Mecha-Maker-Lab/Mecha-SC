#!/usr/bin/env python3
"""يبني أيقونات التشغيل والإشعارات من وجه ميكا (docs/brand/mika_face.png).

- الواجهة (foreground): الوجه يملأ الشكل الظاهر كله بلا فراغ، والزوايا كحلي الليل #0B1120.
- الأيقونة أحادية اللون (Android 13+) وأيقونة الإشعارات: الوجه نفسه مبسطًا.
- نسخة المالك: نفس الواجهة مع شارة صغيرة.
يُشغَّل: python3 tools/make_icons.py
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
FACE = ROOT / "docs/brand/mika_face.png"
# كثافات mipmap: حجم لوحة 108dp بالبكسل لكل كثافة
DENSITIES = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}
NAVY_INK = (20, 35, 58, 255)
NAVY_NIGHT = (11, 17, 32, 255)
YELLOW = (255, 201, 40, 255)
# الجزء الظاهر من لوحة 108dp هو 72dp؛ الوجه أعرض منه فلا يبقى فراغ حوله
FACE_WIDTH_DP = 77


def simplified(face: Image.Image, size: tuple[int, int]) -> Image.Image:
    """وجه بلون واحد: الألواح مصمتة، والخطوط السوداء والعينان والفتحات مفرغة."""
    flat = Image.new("RGBA", face.size, (0, 0, 0, 255))
    flat.alpha_composite(face)
    lum = flat.convert("L").filter(ImageFilter.MedianFilter(7))
    solid = lum.point(lambda v: 255 if 26 < v < 150 else 0).filter(ImageFilter.MedianFilter(9)).resize(size, Image.LANCZOS)
    out = Image.new("RGBA", size, (255, 255, 255, 255))
    out.putalpha(solid)
    return out


def foreground(size: int, mono: bool = False, owner: bool = False) -> Image.Image:
    """يرسم لوحة 108dp: الوجه يملأ الشكل كله، وتُقص أطراف الخوذة حسب قناع الهاتف."""
    face = Image.open(FACE).convert("RGBA")
    face = face.crop(face.getchannel("A").getbbox())
    width = round(size * (FACE_WIDTH_DP if not mono else 62) / 108)
    dims = (width, round(face.height * width / face.width))
    face = simplified(face, dims) if mono else face.resize(dims, Image.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(face, ((size - face.width) // 2, (size - face.height) // 2))
    if owner:
        # شارة المالك: دائرة صفراء بإطار حبري أسفل اليمين
        draw = ImageDraw.Draw(canvas)
        r = size * 7 / 108
        cx = cy = size * 74 / 108
        draw.ellipse([cx - r, cy - r, cx + r, cy + r], fill=YELLOW, outline=NAVY_INK, width=max(1, size // 54))
    return canvas


def write(res: Path, name: str, **kw) -> None:
    """يكتب الصورة بصيغة WebP لكل كثافة."""
    for d, px in DENSITIES.items():
        out = res / f"mipmap-{d}" / f"{name}.webp"
        out.parent.mkdir(parents=True, exist_ok=True)
        foreground(px, **kw).save(out, "WEBP", lossless=True, quality=100, method=6)


def notification() -> None:
    """أيقونة الإشعارات: الخوذة نفسها بيضاء مبسطة (24dp)."""
    face = Image.open(FACE).convert("RGBA")
    face = face.crop(face.getchannel("A").getbbox())
    for d, px in {"mdpi": 24, "hdpi": 36, "xhdpi": 48, "xxhdpi": 72, "xxxhdpi": 96}.items():
        h = round(px * 22 / 24)
        icon = simplified(face, (round(face.width * h / face.height), h))
        canvas = Image.new("RGBA", (px, px), (0, 0, 0, 0))
        canvas.alpha_composite(icon, ((px - icon.width) // 2, (px - h) // 2))
        out = ROOT / f"core/control/src/main/res/drawable-{d}/ic_mecha_notification.png"
        out.parent.mkdir(parents=True, exist_ok=True)
        canvas.save(out, optimize=True)


def main() -> None:
    main_res = ROOT / "app/src/main/res"
    write(main_res, "ic_launcher_foreground")
    write(main_res, "ic_launcher_monochrome", mono=True)
    write(ROOT / "app/src/owner/res", "ic_launcher_foreground", owner=True)
    notification()
    # أيقونة المتجر 512: الجزء الظاهر نفسه (72 من 108) على كحلي الليل
    store = Image.new("RGBA", (512, 512), NAVY_NIGHT)
    fg = foreground(768)
    store.alpha_composite(fg.crop((128, 128, 640, 640)))
    store.convert("RGB").save(ROOT / "store/icon_512.png")


if __name__ == "__main__":
    main()
