#!/usr/bin/env bash
# Generate release notes from changelog.json, build the signed APK and publish it.
set -euo pipefail

cd "$(dirname "$0")"

VERSION=$(grep -oP 'val appVersion = "\K[^"]+' app/build.gradle.kts || true)
if [[ -z "$VERSION" ]]; then
  echo "ERROR: cannot read appVersion from app/build.gradle.kts" >&2
  exit 1
fi

if ! grep -q "\"version\"[[:space:]]*:[[:space:]]*\"$VERSION\"" app/src/main/assets/changelog.json; then
  echo "ERROR: changelog.json has no entry for $VERSION — add it first" >&2
  exit 1
fi

NOTES=$(mktemp /tmp/diwani-release-notes.XXXXXX.md)
trap 'rm -f "$NOTES"' EXIT
python3 - "$VERSION" "$NOTES" <<'PY'
import json, sys
version, out = sys.argv[1], sys.argv[2]
data = json.load(open("app/src/main/assets/changelog.json", encoding="utf-8"))
entry = next((v for v in data["versions"] if v["version"] == version), None)
lines = [f"#{version}", ""]
for key, heading in (("added", "إضافات"), ("fixed", "إصلاحات"), ("improved", "تحسينات")):
    items = entry.get(key, []) if entry else []
    if items:
        lines.append(f"## {heading}")
        lines += [f"- {item}" for item in items]
        lines.append("")
open(out, "w", encoding="utf-8").write("\n".join(lines))
PY

./gradlew :app:assembleRelease
APK="app/build/outputs/apk/release/app-release.apk"
[[ -f "$APK" ]] || { echo "ERROR: signed APK not found" >&2; exit 1; }

gh release create "v$VERSION" "$APK" --title "v$VERSION" --notes-file "$NOTES"
echo "Released v$VERSION"
