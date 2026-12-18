#!/usr/bin/env python3
"""ينسخ ملفات المتجر من store/ إلى app/src/main/play بالتخطيط الذي يقرؤه Gradle Play Publisher.

يُشغَّل في CI قبل publishBundle/publishListing. المجلد الناتج مستثنى من git.
"""
import pathlib
import shutil

ROOT = pathlib.Path(__file__).resolve().parent.parent
STORE = ROOT / "store"
PLAY = ROOT / "app/src/main/play"
LOCALES = {"ar": "ar", "en": "en-US"}
SHOTS = {"phone": "phone-screenshots", "tablet7": "tablet-screenshots", "tablet10": "large-tablet-screenshots"}


def main() -> None:
    shutil.rmtree(PLAY, ignore_errors=True)
    (PLAY).mkdir(parents=True)
    (PLAY / "default-language.txt").write_text("ar")
    for lang, locale in LOCALES.items():
        src, listing = STORE / lang, PLAY / "listings" / locale
        listing.mkdir(parents=True)
        for name, target in (("title", "title"), ("short_description", "short-description"), ("full_description", "full-description")):
            shutil.copy(src / f"{name}.txt", listing / f"{target}.txt")
        graphics = listing / "graphics"
        (graphics / "icon").mkdir(parents=True)
        shutil.copy(STORE / "icon_512.png", graphics / "icon" / "icon.png")
        (graphics / "feature-graphic").mkdir()
        shutil.copy(STORE / "feature_graphic_1024x500.png", graphics / "feature-graphic" / "feature.png")
        for device, folder in SHOTS.items():
            shutil.copytree(src / "screenshots" / device, graphics / folder)
        notes = PLAY / "release-notes" / locale
        notes.mkdir(parents=True)
        shutil.copy(src / "release_notes.txt", notes / "default.txt")
    print(f"staged {PLAY.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
