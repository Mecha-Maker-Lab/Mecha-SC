#!/usr/bin/env python3
"""يكتب docs/voice_lines.md: جمل ميكا الثابتة التي يسجّلها الممثل الصوتي، باللغات العشر، من نصوص التطبيق نفسها.

الاستخدام: python3 tools/voice_lines.py
"""
import pathlib
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
KEYS = """mika_voice_sample mika_ok mika_cancelled mika_sure mika_which mika_unknown mika_not_heard mika_needs_access
mika_device_failed mika_no_tokens mika_run_failed mika_create mika_no_voice_purchase mika_paused mika_resumed
mika_needs_internet mika_no_speech_service mika_mic_needed""".split()

HEAD = """# جمل ميكا للتسجيل الصوتي

مولّد من نصوص التطبيق بـ `tools/voice_lines.py`؛ لا تعدّله يدويًا.

- **الصوت:** رجل، عميق وواثق وهادئ، بنبرة قائد مختصر. العربية فصحى بيضاء قريبة من الخليجي.
- **الملف:** أحادي القناة، 48kHz، بصيغة Ogg Vorbis أو Opus، بلا موسيقى ولا مؤثرات، وصمت لا يزيد عن 0.1 ثانية في الطرفين.
- **المكان:** `app/src/main/assets/voice/<رمز اللغة>/<اسم الجملة>.ogg`. يستخدمه التطبيق وحده؛ والجملة التي لا ملف لها ينطقها صوت الهاتف.
- **العقد:** يلزم إذن مكتوب بالاستخدام التجاري داخل التطبيق وإعلاناته.
"""


def strings(folder: pathlib.Path) -> dict:
    # Android يهرّب الفواصل بشرطة مائلة
    return {e.get("name"): "".join(e.itertext()).replace("\\", "") for e in ET.parse(folder / "strings.xml").getroot().iter("string")}


def main() -> None:
    out = [HEAD]
    folders = {"en": RES / "values"} | {d.name.split("-", 1)[1]: d for d in sorted(RES.glob("values-*")) if (d / "strings.xml").exists()}
    for lang in ["ar", *sorted(l for l in folders if l != "ar")]:
        texts = strings(folders[lang])
        # Java يستخدم id للإندونيسية بينما المورد in
        code = {"in": "id"}.get(lang, lang)
        out += [f"\n## {code}\n", "| اسم الملف | الجملة |", "|---|---|"]
        out += [f"| `{k}.ogg` | {texts[k]} |" for k in KEYS]
    (ROOT / "docs/voice_lines.md").write_text("\n".join(out) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
