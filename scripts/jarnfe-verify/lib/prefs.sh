#!/usr/bin/env bash
# Jarn FE look prefs through run-as (debug builds only). Callers set PKG and LOOK_PREFS.

look_pref() { read_prefs "$LOOK_PREFS" | parse_pref "$1"; }

# Writes pref $2 of type $1 (boolean or string) as $3, or removes it when $3 is empty, with the
# app stopped.
write_pref() {
  local kind="$1" name="$2" value="$3" script
  sh_dev am force-stop "$PKG" >/dev/null
  script="$(python3 -I -c '
import sys
import xml.etree.ElementTree as ET
raw, kind, key, value = sys.stdin.read(), sys.argv[1], sys.argv[2], sys.argv[3]
try:
    root = ET.fromstring(raw) if raw.strip() else ET.Element("map")
except ET.ParseError:
    root = ET.Element("map")
for item in list(root):
    if item.get("name") == key:
        root.remove(item)
if value and kind == "boolean":
    ET.SubElement(root, "boolean", name=key, value=value)
elif value:
    ET.SubElement(root, "string", name=key).text = value
print("<?xml version=\x271.0\x27 encoding=\x27utf-8\x27 standalone=\x27yes\x27 ?>")
print(ET.tostring(root, encoding="unicode"))
' "$kind" "$name" "$value" <<<"$(read_prefs "$LOOK_PREFS")")" || return 1
  printf '%s\n' "$script" | adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat > shared_prefs/$LOOK_PREFS.xml'" || return 1
  [ "$(look_pref "$name")" = "$value" ]
}

write_bool() { write_pref boolean "$1" "$2"; }
write_string() { write_pref string "$1" "$2"; }
