#!/usr/bin/env python3
"""مجموعة أيقونات Mecha SM: ألواح بزوايا مقطوعة وخطوط 2px بلا تدوير، وطبقة ظل خفيفة داخل الشكل.

الرموز: s خط، f مصمت، t طبقة خفيفة (35%). اللوحة 24×24.
يُشغَّل: python3 tools/make_ui_icons.py
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "designsystem/src/main/res/drawable"
MIRROR = {"arrow_back", "open_in_new", "chevron"}

CAR = [("t", "M5,11H19V17H5Z"), ("s", "M3,17V12L5,10L7,5H17L19,10L21,12V17Z M5,10H19"), ("f", "M6,13H9V15H6Z M15,13H18V15H15Z M4,17H8V20H4Z M16,17H20V20H16Z")]
BOLT = [("t", "M13,2L5,13H11L9,22L19,10H13Z"), ("s", "M13,3L6,13H11.5L10,20.5L18,10.5H12.5Z")]
SHIELD = [("t", "M12,3L20,6V12L17,18L12,21Z"), ("s", "M12,3L20,6V12L17,18L12,21L7,18L4,12V6Z")]
DOC = [("t", "M5,3H14V21H5Z"), ("s", "M5,3H15L19,7V21H5Z M8,11H16 M8,15H16")]

ICONS = {
    "control": [("t", "M3,9L6,6H18L21,9V17L18,19L15,15H9L6,19L3,17Z"), ("s", "M3,9L6,6H18L21,9V17L18,19L15,15H9L6,19L3,17Z M7,10.5H11 M9,8.5V12.5"), ("f", "M14,9H16V11H14Z M16,11H18V13H16Z")],
    "bolt": BOLT,
    "store": [("t", "M5,11H19V20H5Z"), ("s", "M4,4H20L21,9L19,11H5L3,9Z M5,11V20H19V11"), ("f", "M10,14H14V20H10Z")],
    "settings": [("t", "M9,3H15L21,9V15L15,21H9L3,15V9Z"), ("s", "M9,3H15L16,6L18,8L21,9V15L18,16L16,18L15,21H9L8,18L6,16L3,15V9L6,8L8,6Z M10,9H14L15,10V14L14,15H10L9,14V10Z")],
    "search": [("t", "M7,4H13L16,7V13L13,16H7L4,13V7Z"), ("s", "M7,4H13L16,7V13L13,16H7L4,13V7Z M14.8,14.8L20.5,20.5"), ("f", "M10,6.5L11,9L13.5,10L11,11L10,13.5L9,11L6.5,10L9,9Z")],
    "home": [("t", "M5,11L12,5L19,11V20H5Z"), ("s", "M3,12L12,4L21,12 M5,11V20H19V11"), ("f", "M10,14H14V20H10Z")],
    "delete": [("t", "M6,8H18L17,21H7Z"), ("s", "M4,7H20 M9,7V4H15V7 M6,8L7,21H17L18,8 M10.5,11V17 M13.5,11V17")],
    "description": DOC,
    "policy": [*SHIELD, ("s", "M8.5,12L11,14.5L15.5,9.5")],
    "shield_lock": [*SHIELD, ("f", "M9,11H15V16H9Z"), ("s", "M10.5,11V8.5H13.5V11")],
    "favorite": [("t", "M12,8L15,5H18L21,8V12L12,20Z"), ("s", "M12,8L9,5H6L3,8V12L12,20L21,12V8L18,5H15Z")],
    "info": [("t", "M8,3H16L21,8V16L16,21H8L3,16V8Z"), ("s", "M8,3H16L21,8V16L16,21H8L3,16V8Z M12,11V17"), ("f", "M11,7H13V9H11Z")],
    "help": [("t", "M8,3H16L21,8V16L16,21H8L3,16V8Z"), ("s", "M8,3H16L21,8V16L16,21H8L3,16V8Z M9,10V8.5L10.5,7H13.5L15,8.5V10L12,12V14"), ("f", "M11,16H13V18H11Z")],
    "check_circle": [("t", "M8,3H16L21,8V16L16,21H8L3,16V8Z"), ("s", "M8,3H16L21,8V16L16,21H8L3,16V8Z M7.5,12L10.5,15L16.5,9")],
    "warning": [("t", "M12,3L22,20H2Z"), ("s", "M12,4L21,20H3Z M12,10V14.5"), ("f", "M11,16H13V18H11Z")],
    "mail": [("t", "M3,5H21L12,13Z"), ("s", "M3,5H21V17L19,19H3Z M3,6L12,13L21,6")],
    "share": [("s", "M7,12L17,6.5 M7,12L17,17.5"), ("f", "M3,9.5H7.5V14.5H3Z M16,3.5H20.5V8.5H16Z M16,15.5H20.5V20.5H16Z")],
    "open_in_new": [("t", "M4,6H18V20H4Z"), ("s", "M11,5H4V20H19V13 M14,4H20V10 M20,4L11,13")],
    "refresh": [("s", "M19.5,10L17,6L12.5,4L7,6L4,11V14 M19.5,4V10.5H13.5 M4.5,14L7,18L11.5,20L17,18L20,14")],
    "arrow_back": [("s", "M11,5L4,12L11,19 M4,12H20")],
    "chevron": [("s", "M9,5L16,12L9,19")],
    "apps": [("t", "M4,4H10V10H4Z M14,14H20V20H14Z"), ("s", "M4,4H10V10H4Z M14,4H18L20,6V10H14Z M4,14H10V20H6L4,18Z M14,14H20V20H14Z")],
    "ads_click": [("t", "M8,3H16L21,8V16L16,21H8L3,16V8Z"), ("s", "M8,3H16L21,8V16L16,21H8L3,16V8Z"), ("f", "M12,6.5L16,12L12,17.5L8,12Z")],
    "play_pause": [("f", "M3,5L12,12L3,19Z M14,5H17V19H14Z M19,5H22V19H19Z")],
    "palette": [("t", "M4,4H14V20H4Z"), ("s", "M4,4H14V20H4Z M14,8L20,10L17,20H14 M4,9H14 M4,14H14"), ("f", "M7,16H11V18H7Z")],
    "power": [("s", "M12,3V12 M7,6L4,10V14L8,19H16L20,14V10L17,6")],
}

ATTR = {
    "s": 'android:strokeColor="#FF000000" android:strokeWidth="1.8" android:strokeLineCap="square" android:strokeLineJoin="miter"',
    "f": 'android:fillColor="#FF000000"',
    "t": 'android:fillColor="#FF000000" android:fillAlpha="0.3"',
}


def vector(name: str, paths, color: str = "#FF000000") -> str:
    mirror = "true" if name in MIRROR else "false"
    body = "\n".join(f'    <path {ATTR[k].replace("#FF000000", color)} android:pathData="{d}"/>' for k, d in paths)
    return (
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24"\n'
        f'    android:autoMirrored="{mirror}">\n{body}\n</vector>\n'
    )


def main() -> None:
    for name, paths in ICONS.items():
        (OUT / f"ic_{name}.xml").write_text(vector(name, paths))
    missing = {p.stem[3:] for p in OUT.glob("ic_*.xml")} - ICONS.keys()
    print("missing:", missing or "none")


if __name__ == "__main__":
    main()
