#!/usr/bin/env bash
# #659: the Stacks, Lanes and Card file layouts can be picked and draw their stand-in lists.
#
#   scripts/jarnfe-verify/verify-659-layout-templates.sh [options]
#
#   --install APK           adb install -r this APK first (never uninstalls).
#   --only a,b              Only these templates: stacks, lanes, card-file (default: all three).
#   --out DIR               Where screenshots and logs go (default: a new temp folder).
#   --allow-app-focus-sync  Run even if the app's Focus Lock mode could rewrite screen_focus_lock
#                           when Jarn FE restarts. The script never writes it.
#
# Debug builds only (run-as). For each template, with Jarn FE stopped, the saved layout is set to
# its id (what picking its card in Look > Layout saves), then Jarn FE restarts on Stage, B backs
# out of Settings if the Stage was left there, and the Library steps to Systems. It checks the layout is still the saved one after the restart (an unknown or
# broken layout falls back to the built-in), that a list item takes focus (the stand-in list drew),
# and takes a frame of every screen. A opens the focused system, only after a fresh dump shows a
# system from the library database focused, then the games view gets the same checks and B goes
# back. Until the renderers land, Stacks draws as a plain shelf, Lanes as a shelf and Card file as
# a grid. The saved layout, reduced motion and video previews are put back on exit.
#
# Safety: never uninstalls, clears data or launches a game. A is pressed on a system only.
#
# Exit codes: 0 no failures, 1 at least one failure, 2 could not run.
set -uo pipefail

VERIFY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=run.sh
source "$VERIFY_DIR/run.sh"
# shellcheck source=lib/prefs.sh
source "$LIB_DIR/prefs.sh"

KEY_A=96
LOOK_PREFS=jarnfe_look_prefs
THEME_KEY=active_theme_id
REDUCED_KEY=reduced_motion
VIDEO_KEY=video_previews
DB_NAME=jarngreipr_library
LIBRARY_TAB=Favorites
MAX_BACKS=3
TEMPLATES="stacks:template.stacks lanes:template.lanes card-file:template.card-file"
INSTALL_APK="" LAYOUT="" PREF_CHANGED=0 OPENED_SYSTEM=0 WANTED=""
ORIG_THEME="" ORIG_REDUCED="" ORIG_VIDEO="" FOCUSED_NOW=""

usage_659() { sed -n '2,22p' "$VERIFY_DIR/verify-659-layout-templates.sh" | sed 's/^# \{0,1\}//'; }

parse_659_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --install) INSTALL_APK="${2:?--install needs a path}"; shift ;;
      --only) WANTED="${2:?--only needs a list}"; shift ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      -h|--help) usage_659; exit 0 ;;
      *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
  done
}

template_wanted() { [ -z "$WANTED" ] || text_has ",$WANTED," ",$1,"; }

install_if_asked() {
  [ -n "$INSTALL_APK" ] || return 0
  [ -f "$INSTALL_APK" ] || { echo "no such APK: $INSTALL_APK" >&2; exit 2; }
  echo "Installing $INSTALL_APK"
  adb install -r "$INSTALL_APK" || { echo "adb install failed (signature mismatch? not uninstalling)" >&2; exit 2; }
}

# Writes string pref $1 as $2, or removes it when $2 is empty, with the app stopped.
write_string() {
  local name="$1" value="$2" script
  sh_dev am force-stop "$PKG" >/dev/null
  script="$(python3 -I -c '
import sys
import xml.etree.ElementTree as ET
raw, key, value = sys.stdin.read(), sys.argv[1], sys.argv[2]
try:
    root = ET.fromstring(raw) if raw.strip() else ET.Element("map")
except ET.ParseError:
    root = ET.Element("map")
for item in list(root):
    if item.get("name") == key:
        root.remove(item)
if value:
    ET.SubElement(root, "string", name=key).text = value
print("<?xml version=\x271.0\x27 encoding=\x27utf-8\x27 standalone=\x27yes\x27 ?>")
print(ET.tostring(root, encoding="unicode"))
' "$name" "$value" <<<"$(read_prefs "$LOOK_PREFS")")" || return 1
  printf '%s\n' "$script" | adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat > shared_prefs/$LOOK_PREFS.xml'" || return 1
  [ "$(look_pref "$name")" = "$value" ]
}

detect_layout() {
  if text_has "$(sh_dev dumpsys display)" "local:$BOTTOM_PHYSICAL"; then LAYOUT=dual; else LAYOUT=single; fi
}

screens() {
  if [ "$LAYOUT" = dual ]; then echo "top:$TOP_PHYSICAL bottom:$BOTTOM_PHYSICAL"; else echo "single:"; fi
}

shot_screen() {
  local physical="$1" file="$2"
  if [ -n "$physical" ]; then shot "$physical" "$file"; return; fi
  adb exec-out screencap -p >"$file" 2>/dev/null
  [ "$(head -c 4 "$file" 2>/dev/null | tail -c 3)" = "PNG" ]
}

capture() {
  local prefix="$1" entry name physical
  pause 2
  for entry in $(screens); do
    name="${entry%%:*}" physical="${entry#*:}"
    shot_screen "$physical" "$OUT_DIR/$prefix-$name.png" || { fail "could not capture $prefix on $name"; return 1; }
  done
}

copy_library_db() {
  local dir="$OUT_DIR/db" part
  mkdir -p "$dir"
  for part in "" -wal -shm; do
    adb exec-out run-as "$PKG" cat "databases/$DB_NAME$part" >"$dir/$DB_NAME$part" 2>/dev/null || rm -f "$dir/$DB_NAME$part"
  done
}

system_titles() {
  python3 -I -c '
import sqlite3, sys
for (name,) in sqlite3.connect(sys.argv[1]).execute("select displayName from systems"):
    print(name)
' "$OUT_DIR/db/$DB_NAME" 2>/dev/null
}

# True when the focused label starts with a system title, so A opens a list and never launches.
focus_is_system() {
  local title
  while IFS= read -r title; do
    [ -n "$title" ] || continue
    case "$FOCUSED_NOW" in "$title"|"$title |"*) return 0 ;; esac
  done <<<"$(system_titles)"
  return 1
}

read_focus() { ui_wait_role stage && FOCUSED_NOW="$(ui_focused)"; }

# A Stage left on another route, such as Settings, gets B until the Library's tab row shows.
# "Settings" alone can't tell, since the Library's hint bar names it for Start.
leave_settings() {
  local i
  for ((i = 0; i < MAX_BACKS; i++)); do
    ui_wait_role stage || return 1
    ui_has "$LIBRARY_TAB" && return 0
    key "$KEY_B" || return 1
    pause 1.5
  done
  ui_wait_role stage && ui_has "$LIBRARY_TAB"
}

start_stage() {
  sh_dev am start -W --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
  pause 7
  wait_top_display "$STAGE_DISPLAY" || activate_display "$STAGE_DISPLAY"
}

# Saves the original layout and motion prefs once, then turns motion and video off for steady frames.
quiet_motion() {
  ORIG_THEME="$(look_pref "$THEME_KEY")" ORIG_REDUCED="$(look_pref "$REDUCED_KEY")" ORIG_VIDEO="$(look_pref "$VIDEO_KEY")"
  PREF_CHANGED=1
  write_bool "$REDUCED_KEY" true && write_bool "$VIDEO_KEY" false
}

# Checks the saved layout survived the restart and a list item has focus, then frames the screens.
check_view() {
  local name="$1" id="$2" page="$3"
  read_focus || { fail "$name $page: Stage did not show"; return 1; }
  if [ "$(look_pref "$THEME_KEY")" = "$id" ]; then pass "$name $page: layout is still $id"; else fail "$name $page: layout reset to '$(look_pref "$THEME_KEY")'"; fi
  if [ -n "$FOCUSED_NOW" ]; then pass "$name $page: focus on '$FOCUSED_NOW'"; else fail "$name $page: nothing has focus, the stand-in list may not have drawn"; fi
  capture "$name-$page"
}

check_template() {
  local name="$1" id="$2"
  section "$name ($id)"
  write_string "$THEME_KEY" "$id" || { fail "$name: could not save layout $id"; return 1; }
  start_stage || { fail "$name: could not bring Stage to the front"; return 1; }
  ui_wait_role stage || { fail "$name: Stage did not show"; return 1; }
  leave_settings || { fail "$name: Stage is not on the Library after $MAX_BACKS presses of B"; return 1; }
  step_to_tab 0 "${#LIBRARY_TABS[@]}" "$STAGE_DISPLAY" || return 1
  check_view "$name" "$id" systems || return 1
  focus_is_system || { skip "$name games: focus is not on a system ('$FOCUSED_NOW'), A is not pressed"; return 0; }
  EXTRA_KEYS="$KEY_A"
  key "$KEY_A" || return 1
  EXTRA_KEYS=""
  OPENED_SYSTEM=1
  pause 2
  check_view "$name" "$id" games
  key "$KEY_B" && OPENED_SYSTEM=0
}

restore_659() {
  if [ "$OPENED_SYSTEM" = 1 ] && [ "$ABORTED" = 0 ]; then
    OPENED_SYSTEM=0
    key "$KEY_B" || true
  fi
  [ "$PREF_CHANGED" = 1 ] || return 0
  PREF_CHANGED=0
  section "Restore"
  write_string "$THEME_KEY" "$ORIG_THEME" && write_bool "$REDUCED_KEY" "$ORIG_REDUCED" && write_bool "$VIDEO_KEY" "$ORIG_VIDEO" \
    && echo "  info  layout, reduced motion and video previews restored" \
    || echo "  WARN  could not restore: $THEME_KEY was '${ORIG_THEME:-unset}', reduced_motion '${ORIG_REDUCED:-unset}', video_previews '${ORIG_VIDEO:-unset}'"
  sh_dev am start --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
}

preflight_659() {
  section "Preflight"
  [ "$PKG" != "$RELEASE_PKG" ] || { echo "debug builds only, $PKG is the release package" >&2; return 1; }
  text_matches "$(sh_dev pm path "$PKG")" '^package:' || { echo "$PKG is not installed" >&2; return 1; }
  read_prefs "$LOOK_PREFS" >/dev/null || { echo "run-as is unavailable for $PKG, debug builds only" >&2; return 1; }
  detect_layout
  read_roles
  read_focus_lock_gate
  [ "$HANDOFF_OK" = 1 ] || { echo "Not running: $HANDOFF_REASON" >&2; return 1; }
  LOG_START="$(sh_dev date +%s).000"
  copy_library_db
  echo "  info  $PKG, $LAYOUT screen, Stage on display $STAGE_DISPLAY, output in $OUT_DIR"
}

run_659() {
  local entry name id
  quiet_motion || { fail "could not turn reduced motion on and video previews off"; return 0; }
  START_PID=""
  for entry in $TEMPLATES; do
    name="${entry%%:*}" id="${entry#*:}"
    template_wanted "$name" || continue
    check_template "$name" "$id"
  done
  START_PID="$(sh_dev pidof "$PKG")"
}

main_659() {
  parse_659_args "$@"
  [ -n "$OUT_DIR" ] || OUT_DIR="$(mktemp -d -t jarnfe-verify-659)"
  mkdir -p "$OUT_DIR"
  UI_XML="$OUT_DIR/ui.xml"
  select_device
  install_if_asked
  trap restore_659 EXIT
  trap 'restore_659; exit 130' INT TERM
  preflight_659 || { echo "Preflight failed, nothing was changed." >&2; exit 2; }
  run_659
  check_no_crashes
  check_lock_unchanged
  restore_659
  section "For a human"
  echo "  look  $OUT_DIR/*-systems-*.png and *-games-*.png: Stacks and Lanes as a shelf, Card file as a grid"
  echo "  look  Look > Layout: the Stacks, Lanes and Card file cards and their sketches"
  echo "  look  Select on each new card: no Edit or Duplicate and edit rows, Share still there"
  summary
}

main_659 "$@"
