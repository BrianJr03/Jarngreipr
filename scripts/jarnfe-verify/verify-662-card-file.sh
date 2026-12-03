#!/usr/bin/env bash
# #662: the Card File layout turns, jumps by letter, keeps focus and stays smooth.
#
#   scripts/jarnfe-verify/verify-662-card-file.sh [options]
#
#   --install APK           adb install -r this APK first (never uninstalls).
#   --out DIR               Where screenshots and logs go (default: a new temp folder).
#   --steps N               Down presses for the frame check (default 20).
#   --allow-app-focus-sync  Run even if the app's Focus Lock mode could rewrite screen_focus_lock
#                           when Jarn FE restarts. It is recorded first and put back on exit.
#
# Debug builds only (run-as). With Jarn FE stopped the saved layout is set to template.card-file
# (what picking Card File in Look > Layout saves), then Stage restarts on the Library's Systems
# tab. The drum's focused node is labelled with the front card's title, so uiautomator reads it:
#   Systems: the layout survived the restart, Down turns to another system and Up turns back.
#   Games (A on a system from the library database, never on a game):
#     1. Down turns one card, Up turns back to the same title.
#     2. Right jumps to a later first letter, Left comes back to the start one.
#     3. N quick Downs: gfxinfo janky frames under 5% (the Carousel budget), on systems too. With
#        JARNFE_GFX_LIB pointing at Varl's #664 helpers, gfx_jank measures Stage's own frames.
#     4. Up from the first card leaves for the tab row, and Down comes back to it.
# Screenshots of each step go to --out, to compare with the design (flip, tabs, pill, side panel).
# The saved layout and screen_focus_lock are put back on exit.
#
# Safety: never uninstalls, clears data or launches a game. A is pressed on a system only, and
# input stops as soon as Jarn FE loses focus.
#
# Exit codes: 0 no failures, 1 at least one failure, 2 could not run.
set -uo pipefail

VERIFY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=run.sh
source "$VERIFY_DIR/run.sh"
# shellcheck source=lib/prefs.sh
source "$LIB_DIR/prefs.sh"
# Varl's #664 helpers, after common.sh: gfx_jank, a one-shot ui_probe that makes later focus reads
# return at once when the UI can't be read, and install_if_changed.
if [ -n "${JARNFE_GFX_LIB:-}" ]; then
  # shellcheck source=/dev/null
  source "$JARNFE_GFX_LIB/fastrun.sh"
  # shellcheck source=/dev/null
  source "$JARNFE_GFX_LIB/gfx.sh"
  gfx_py() { python3 -I "$JARNFE_GFX_LIB/gfxjank.py" "$@"; }
fi

KEY_A=96
LOOK_PREFS=jarnfe_look_prefs
THEME_KEY=active_theme_id
CARD_FILE_ID=template.card-file
DB_NAME=jarngreipr_library
LIBRARY_TAB=Favorites
MAX_BACKS=3
JANK_BUDGET=5
STEPS=20
INSTALL_APK="" ORIG_THEME="" THEME_CHANGED=0 OPENED_SYSTEM=0 RESTORED_662=0
ORIG_LOCK="" FOCUSED_NOW=""

usage_662() { sed -n '2,27p' "$VERIFY_DIR/verify-662-card-file.sh" | sed 's/^# \{0,1\}//'; }

parse_662_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --install) INSTALL_APK="${2:?--install needs a path}"; shift ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      --steps) STEPS="${2:?--steps needs a number}"; shift ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      -h|--help) usage_662; exit 0 ;;
      *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
  done
}

install_if_asked() {
  [ -n "$INSTALL_APK" ] || return 0
  [ -f "$INSTALL_APK" ] || { echo "no such APK: $INSTALL_APK" >&2; exit 2; }
  if declare -f install_if_changed >/dev/null; then
    install_if_changed "$INSTALL_APK" || exit 2
    return 0
  fi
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

record_focus_lock() {
  ORIG_LOCK="$(focus_lock_value)"
  echo "  info  screen_focus_lock ${ORIG_LOCK:-unset}"
}

# Puts screen_focus_lock back only if the run changed it. "null" means it was never set.
restore_focus_lock() {
  local now
  now="$(focus_lock_value)"
  [ "$now" = "$ORIG_LOCK" ] && return 0
  case "$ORIG_LOCK" in
    ""|null) sh_dev settings delete system screen_focus_lock >/dev/null ;;
    *) sh_dev settings put system screen_focus_lock "$ORIG_LOCK" >/dev/null ;;
  esac
  echo "  info  screen_focus_lock put back to ${ORIG_LOCK:-unset} (was ${now:-unset})"
}

restore_662() {
  [ "$RESTORED_662" = 0 ] || return 0
  RESTORED_662=1
  if [ "$OPENED_SYSTEM" = 1 ] && [ "$ABORTED" = 0 ]; then key "$KEY_B" || true; fi
  section "Restore"
  if [ "$THEME_CHANGED" = 1 ]; then
    write_string "$THEME_KEY" "$ORIG_THEME" \
      && echo "  info  layout restored to '${ORIG_THEME:-built-in}'" \
      || echo "  WARN  could not restore $THEME_KEY, it was '${ORIG_THEME:-unset}'"
    sh_dev am start --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
  fi
  restore_focus_lock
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

front_title() { ui_wait_role stage >/dev/null && ui_focused | awk -F' [|] ' '{ print $1 }'; }
first_letter() { printf '%s' "$1" | cut -c1 | tr '[:lower:]' '[:upper:]'; }
snap() { shot "$STAGE_PHYSICAL" "$OUT_DIR/662-$1.png" && { cp "$UI_XML" "$OUT_DIR/662-$1.xml" 2>/dev/null || true; }; }

# True when the front card is a system from the library database, so A opens a list and never launches.
front_is_system() {
  local front title
  front="$(front_title)"
  while IFS= read -r title; do
    [ -n "$title" ] && [ "$front" = "$title" ] && return 0
  done <<<"$(system_titles)"
  return 1
}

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

start_card_file() {
  section "Card File on Systems"
  ORIG_THEME="$(look_pref "$THEME_KEY")"
  THEME_CHANGED=1
  write_string "$THEME_KEY" "$CARD_FILE_ID" || { fail "could not save layout $CARD_FILE_ID"; return 1; }
  sh_dev am start -W --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
  pause 7
  wait_top_display "$STAGE_DISPLAY" || activate_display "$STAGE_DISPLAY"
  START_PID="$(sh_dev pidof "$PKG")"
  if ui_wait_role stage; then
    leave_settings || { fail "Stage is not on the Library after $MAX_BACKS presses of B"; return 1; }
  else
    skip "uiautomator cannot read Stage (it keeps animating), so B is not pressed and focus checks skip"
  fi
  step_to_tab 0 "${#LIBRARY_TABS[@]}" "$STAGE_DISPLAY" || return 1
  echo "  info  layout before: '${ORIG_THEME:-built-in}'"
  if [ "$(look_pref "$THEME_KEY")" = "$CARD_FILE_ID" ]; then pass "layout is still $CARD_FILE_ID after the restart"
  else fail "layout reset to '$(look_pref "$THEME_KEY")'"; return 1; fi
  snap systems
}

# Down then Up on the drum: the title changes, then comes back. $1 names the view.
check_turn() {
  local what="$1" start next back
  start="$(front_title)"
  [ -n "$start" ] || { skip "$what: uiautomator could not read the focused card"; snap "$what-unread"; return 0; }
  key "$KEY_DOWN" || return 1
  pause 0.6
  next="$(front_title)"
  snap "$what-down"
  if [ -n "$next" ] && [ "$next" != "$start" ]; then pass "$what: Down turned to $next"; else fail "$what: Down left the front card at ${next:-nothing}"; fi
  key "$KEY_UP" || return 1
  pause 0.6
  back="$(front_title)"
  if [ "$back" = "$start" ]; then pass "$what: Up turned back to $start"; else fail "$what: Up landed on ${back:-nothing}, wanted $start"; fi
}

open_games() {
  section "Card File on a system's games"
  front_is_system || { skip "the front card is not a system from the library, A is not pressed"; return 1; }
  EXTRA_KEYS="$KEY_A"
  key "$KEY_A" || return 1
  EXTRA_KEYS=""
  OPENED_SYSTEM=1
  pause 2
  snap games
}

check_letters() {
  local start ahead back
  start="$(front_title)"
  [ -n "$start" ] || { skip "letter jumps: uiautomator could not read the focused card"; return 0; }
  key "$KEY_RIGHT" || return 1
  pause 1.4
  ahead="$(front_title)"
  snap letter-right
  if [[ "$(first_letter "$ahead")" > "$(first_letter "$start")" ]]; then
    pass "Right jumped from $(first_letter "$start") to $(first_letter "$ahead")"
  else
    fail "Right went from $start to ${ahead:-nothing}"
  fi
  key "$KEY_LEFT" || return 1
  pause 1.4
  back="$(front_title)"
  snap letter-left
  if [ "$(first_letter "$back")" = "$(first_letter "$start")" ]; then pass "Left came back to $(first_letter "$start")"; else fail "Left landed on ${back:-nothing}"; fi
}

# With JARNFE_GFX_LIB (Varl's #664 helpers) the verdict is gfx_jank's Stage-window frames; otherwise
# the process totals from gfxinfo. $1 names the run.
check_frames() {
  local label="$1" janky
  if declare -f gfx_jank >/dev/null; then
    gfx_jank "$label" taps "$KEY_DOWN" "$KEY_UP"
    snap "$label-burst"
    return 0
  fi
  sh_dev dumpsys gfxinfo "$PKG" reset >/dev/null
  press_times "$KEY_DOWN" "$STEPS" || return 1
  pause 1
  snap "$label-burst"
  sh_dev dumpsys gfxinfo "$PKG" >"$OUT_DIR/662-gfxinfo.txt"
  janky="$(grep -m1 'Janky frames:' "$OUT_DIR/662-gfxinfo.txt" | sed -E 's/.*\(([0-9.]+)%\).*/\1/')"
  if [ -z "$janky" ]; then skip "no gfxinfo frame stats"
  elif awk "BEGIN { exit !($janky < $JANK_BUDGET) }"; then pass "janky frames $janky% over $STEPS turns (budget under $JANK_BUDGET%)"
  else fail "janky frames $janky% over $STEPS turns, budget under $JANK_BUDGET% (see 662-gfxinfo.txt)"; fi
}

check_leave_and_return() {
  local first now
  [ -n "$(front_title)" ] || { skip "leave and return: uiautomator could not read the focused card"; return 0; }
  press_times "$KEY_LEFT" 30 || return 1
  pause 1.4
  press_times "$KEY_UP" 3 || return 1
  pause 0.6
  first="$(front_title)"
  key "$KEY_UP" || return 1
  pause 0.6
  now="$(front_title)"
  snap left-drum
  if [ -n "$now" ] && [ "$now" = "$first" ]; then fail "Up on the first card stayed on $now"; else pass "Up on the first card left for ${now:-the tab row}"; fi
  key "$KEY_DOWN" || return 1
  pause 0.8
  now="$(front_title)"
  if [ "$now" = "$first" ]; then pass "Down came back to $first"; else fail "Down came back to ${now:-nothing}, wanted $first"; fi
}

preflight_662() {
  section "Preflight"
  [ "$PKG" != "$RELEASE_PKG" ] || { echo "debug builds only, $PKG is the release package" >&2; return 1; }
  text_matches "$(sh_dev pm path "$PKG")" '^package:' || { echo "$PKG is not installed" >&2; return 1; }
  read_prefs "$LOOK_PREFS" >/dev/null || { echo "run-as is unavailable for $PKG, debug builds only" >&2; return 1; }
  read_roles
  read_focus_lock_gate
  [ "$HANDOFF_OK" = 1 ] || { echo "Not running: $HANDOFF_REASON" >&2; return 1; }
  LOG_START="$(sh_dev date +%s).000"
  copy_library_db
  echo "  info  $PKG, Stage on display $STAGE_DISPLAY, output in $OUT_DIR"
}

run_662() {
  start_card_file || return 0
  check_turn systems
  check_frames card-file-systems
  open_games || return 0
  check_turn games
  check_letters
  check_frames card-file-games
  check_leave_and_return
}

main_662() {
  parse_662_args "$@"
  [ -n "$OUT_DIR" ] || OUT_DIR="$(mktemp -d -t jarnfe-verify-662)"
  mkdir -p "$OUT_DIR"
  UI_XML="$OUT_DIR/ui.xml"
  select_device
  install_if_asked
  record_focus_lock
  trap restore_662 EXIT
  trap 'restore_662; exit 130' INT TERM
  preflight_662 || { echo "Preflight failed, nothing was changed." >&2; exit 2; }
  run_662
  check_no_crashes
  restore_662
  check_lock_unchanged
  summary
  echo "Screenshots: $OUT_DIR"
}

main_662 "$@"
