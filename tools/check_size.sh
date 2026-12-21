#!/usr/bin/env bash
# يقيس حجم تنزيل الوحدة الأساسية من ملف AAB لهاتف arm64 نموذجي، ويفشل إن تجاوز الميزانية (40MB افتراضيًا)
# الاستخدام: tools/check_size.sh <bundletool.jar> <app.aab> [الميزانية بالميغابايت]
set -euo pipefail
BT="$1"; AAB="$2"; BUDGET_MB="${3:-40}"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
echo '{"supportedAbis":["arm64-v8a"],"supportedLocales":["ar"],"screenDensity":480,"sdkVersion":34}' > "$WORK/device.json"
java -jar "$BT" build-apks --bundle="$AAB" --output="$WORK/app.apks" --overwrite > /dev/null 2>&1
size() { java -jar "$BT" get-size total --apks="$WORK/app.apks" --device-spec="$WORK/device.json" --modules="$1" 2>/dev/null | tail -1 | cut -d, -f2 | tr -dc '0-9'; }
BASE=$(size base)
ALL=$(size base,headeye)
echo "base: $((BASE / 1024)) KB · headeye (on demand): $(((ALL - BASE) / 1024)) KB"
if [ "$BASE" -gt $((BUDGET_MB * 1024 * 1024)) ]; then
  echo "::error::حجم الوحدة الأساسية تجاوز ${BUDGET_MB}MB"
  exit 1
fi
