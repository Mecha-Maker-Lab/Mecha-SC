#!/usr/bin/env python3
"""فحص CI لملفات المتجر: حدود الأحرف في Play ومقاسات الصور وعدد اللقطات. يفشل برمز خروج 1 عند أي خطأ."""
import pathlib
import sys

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent
STORE = ROOT / "store"
LIMITS = {"title.txt": 30, "short_description.txt": 80, "full_description.txt": 4000, "release_notes.txt": 500}
errors: list[str] = []


def length(path: pathlib.Path) -> int:
    return len(path.read_text(encoding="utf-8").rstrip("\n"))


def expect_size(path: pathlib.Path, size: tuple[int, int]) -> None:
    if not path.exists():
        errors.append(f"missing {path.relative_to(ROOT)}")
    elif Image.open(path).size != size:
        errors.append(f"{path.relative_to(ROOT)} is {Image.open(path).size}, expected {size}")


for lang in ("ar", "en"):
    for name, limit in LIMITS.items():
        f = STORE / lang / name
        if not f.exists() or length(f) == 0:
            errors.append(f"missing or empty {f.relative_to(ROOT)}")
        elif length(f) > limit:
            errors.append(f"{f.relative_to(ROOT)}: {length(f)} > {limit}")
        else:
            print(f"{f.relative_to(ROOT)}: {length(f)}/{limit}")
    if not (STORE / lang / "keywords.txt").exists():
        errors.append(f"missing store/{lang}/keywords.txt")
    for device in ("phone", "tablet7", "tablet10"):
        shots = sorted((STORE / lang / "screenshots" / device).glob("*.png"))
        if len(shots) < 2:
            errors.append(f"store/{lang}/screenshots/{device}: {len(shots)} < 2 screenshots")
        for s in shots:
            w, h = Image.open(s).size
            if not (320 <= min(w, h) and max(w, h) <= 3840 and max(w, h) <= 2 * min(w, h)):
                errors.append(f"{s.relative_to(ROOT)}: {w}x{h} breaks Play limits")
    exp = STORE / "experiments" / f"short_description_alt_{lang}.txt"
    if not exp.exists() or length(exp) > 80:
        errors.append(f"{exp.relative_to(ROOT)} missing or over 80")

expect_size(STORE / "icon_512.png", (512, 512))
expect_size(STORE / "experiments" / "icon_alt_512.png", (512, 512))
expect_size(STORE / "feature_graphic_1024x500.png", (1024, 500))
for extra in ("privacy_policy.md", "docs/privacy/supercontroller/index.html", "docs/app-ads.txt",
              "store/play_console_answers.md", "store/release_guide.md"):
    if not (ROOT / extra).exists():
        errors.append(f"missing {extra}")

if errors:
    print("\n".join("ERROR: " + e for e in errors))
    sys.exit(1)
print("store OK")
