#!/usr/bin/env python3
# يبني قاعدة أكواد الأشعة تحت الحمراء المضمّنة من Flipper-IRDB (CC0 1.0).
# الترخيص يغطي فقط ما أُضيف بعد الالتزام 2319685، لذا نأخذ الملفات التي أُنشئت بعده
# ولم يكن لها أي تاريخ قبله (مع كشف إعادة التسمية)، ونتحقق من ذلك من سجل git نفسه.
#
# الاستعمال:
#   git clone --filter=blob:none https://github.com/Lucaslhm/Flipper-IRDB.git /tmp/fl
#   python3 -I tools/ir/build_ir_db.py /tmp/fl 677dcea60a8bcfb4071062bbb6bf518768505628
import json, subprocess, sys

LICENSE_COMMIT = "2319685f2cbf0cd3f809609622cade14d24fb819"
OUT = "core/devices/src/main/assets/ir/codes.json"
PROTOCOLS = {"NEC", "NECext", "NEC42", "NEC42ext", "Samsung32", "RC5", "RC5X", "RC6", "SIRC", "SIRC15", "SIRC20", "Kaseikyo", "Pioneer"}


def git(repo, *args):
    return subprocess.run(["git", "-C", repo, "-c", "diff.renameLimit=30000", *args], check=True, capture_output=True, text=True).stdout


def covered(repo, commit):
    """ملفات .ir الموجودة في [commit] التي أُنشئت كلها بعد التزام الترخيص."""
    present = set(git(repo, "ls-tree", "-r", "--name-only", commit).splitlines())
    added = set(git(repo, "log", "-M", "--format=", "--name-only", "--diff-filter=A", f"{LICENSE_COMMIT}..{commit}", "--", "*.ir").splitlines())
    before = set(git(repo, "log", "--format=", "--name-only", LICENSE_COMMIT, "--", "*.ir").splitlines())
    return sorted(f for f in added - before if f in present and f.endswith(".ir"))


def le(hexbytes):
    # «07 00 00 00» ← عدد صحيح بترتيب صغير
    return int.from_bytes(bytes.fromhex(hexbytes.replace(" ", "")), "little")


def parse(text):
    """أزرار الملف: [الاسم، البروتوكول، العنوان، الأمر] أو [الاسم، التردد، النمط]."""
    buttons, cur = [], {}

    def flush():
        if "name" not in cur:
            return
        if cur.get("type") == "parsed" and cur.get("protocol") in PROTOCOLS:
            buttons.append([cur["name"], cur["protocol"], le(cur["address"]), le(cur["command"])])
        elif cur.get("type") == "raw" and "data" in cur:
            pattern = [int(x) for x in cur["data"].split()]
            # النمط يبدأ بنبضة وينتهي بنبضة؛ Android يرفض ما يزيد على ثانيتين
            if len(pattern) % 2 == 0:
                pattern = pattern[:-1]
            if pattern and sum(pattern) <= 2_000_000:
                buttons.append([cur["name"], int(cur.get("frequency", 38000)), pattern])

    for line in text.splitlines():
        line = line.strip()
        if line.startswith("#"):
            flush()
            cur = {}
        elif ":" in line:
            k, v = line.split(":", 1)
            cur[k.strip()] = v.strip()
    flush()
    return buttons


def main():
    repo, commit = sys.argv[1], sys.argv[2]
    remotes = []
    for path in covered(repo, commit):
        parts = path.split("/")
        buttons = parse(git(repo, "show", f"{commit}:{path}"))
        if buttons:
            remotes.append({"c": parts[0], "b": parts[1] if len(parts) > 2 else "", "m": parts[-1][:-3], "k": buttons})
    db = {"source": f"Flipper-IRDB@{commit}", "license": "CC0-1.0", "remotes": remotes}
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(db, f, ensure_ascii=False, separators=(",", ":"))
    print(len(remotes), "remotes,", sum(len(r["k"]) for r in remotes), "buttons")


main()
