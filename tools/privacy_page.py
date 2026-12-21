#!/usr/bin/env python3
"""يولّد docs/privacy/supercontroller/index.html من privacy_policy.md (عربي ثم إنجليزي، مفصولان بـ ---)."""
import html
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parent.parent


def md(text: str) -> str:
    out, table = [], False
    for line in text.strip().splitlines():
        line = html.escape(line, quote=False)
        line = re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", line)
        line = re.sub(r"\[(.+?)\]\((.+?)\)", r'<a href="\2">\1</a>', line)
        if line.startswith("|"):
            cells = [c.strip() for c in line.strip("|").split("|")]
            if set("".join(cells)) <= set("-"):
                continue
            tag = "td" if table else "th"
            if not table:
                out.append("<table>")
                table = True
            out.append("<tr>" + "".join(f"<{tag}>{c}</{tag}>" for c in cells) + "</tr>")
            continue
        if table:
            out.append("</table>")
            table = False
        if line.startswith("## "):
            out.append(f"<h2>{line[3:]}</h2>")
        elif line.startswith("# "):
            out.append(f"<h1>{line[2:]}</h1>")
        elif line.strip():
            out.append(f"<p>{line}</p>")
    if table:
        out.append("</table>")
    return "\n".join(out)


CSS = """body{margin:0;background:#FFFDF7;color:#16161A;font:16px/1.7 "IBM Plex Sans Arabic",system-ui,sans-serif}
main{max-width:760px;margin:0 auto;padding:24px 16px}
section{border:2px solid #16161A;border-radius:12px;box-shadow:4px 4px 0 #16161A;padding:8px 20px;margin:24px 0;background:#fff}
section[dir=rtl]{box-shadow:-4px 4px 0 #16161A}
h1,a{color:#6A2436}
table{border-collapse:collapse;width:100%;font-size:14px}td,th{border:1px solid #16161A;padding:6px;text-align:start;vertical-align:top}
@media (prefers-color-scheme:dark){body{background:#0B1120;color:#F2F0EA}section{background:#16161A;border-color:#F2F0EA;box-shadow:4px 4px 0 #F2F0EA}section[dir=rtl]{box-shadow:-4px 4px 0 #F2F0EA}h1,a{color:#E7A1B2}td,th{border-color:#F2F0EA}}"""

if __name__ == "__main__":
    ar, en = (ROOT / "privacy_policy.md").read_text(encoding="utf-8").split("\n---\n")
    page = f"""<!DOCTYPE html>
<html lang="ar" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Super Controller — سياسة الخصوصية · Privacy Policy</title>
<style>
{CSS}
</style></head><body><main>
<section dir="rtl" lang="ar">
{md(ar)}
</section>
<section dir="ltr" lang="en">
{md(en)}
</section>
</main></body></html>
"""
    out = ROOT / "docs/privacy/supercontroller/index.html"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(page, encoding="utf-8")
    print(out.relative_to(ROOT))
