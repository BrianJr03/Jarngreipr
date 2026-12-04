#!/usr/bin/env bash
# #670: the Card File's Drawer companion on the Deck.
#
#   JARNFE_GFX_LIB=<Varl's lib> scripts/jarnfe-verify/verify-670-card-file-drawer.sh [options]
#
#   --install APK           Install this APK first, only when it changed (never uninstalls).
#   --out DIR               Where screenshots and logs go (default: a new temp folder).
#   --allow-app-focus-sync  Run even if the app's Focus Lock mode could rewrite screen_focus_lock
#                           when Jarn FE restarts. It is recorded first and put back on exit.
#
# Debug builds only (run-as). With Jarn FE stopped it saves the Card File layout
# (active_theme_id=template.card-file) and the Layout companion option (layout_companion=true),
# starts Stage and steps to All games with the shoulders, so the drum shows games in Name order.
#   1. Both screens are framed: the Stage's A to Z rail should be gone, the Deck's Now tab should
#      show the Drawer (card back on the left, A to Z grid on the right).
#   2. X hands control to the Deck. When the UI can be read, focus must be on Play.
#   3. Right enters the grid: focus must be on the drum's letter ("N games under X").
#   4. Only with a letter confirmed in focus, A jumps the drum there: focus must stay on the letter.
#   5. B hands control back to the Stage, and X brings it back to that same letter (spec rule 1),
#      then B again.
#   6. layout_companion is turned off and the same view framed again: the Now panel is back on
#      the Deck and the rail is back on the Stage.
# Every step frames both screens, for the flip, the pill and the focus ring. When uiautomator
# can't read the screens (they keep animating), the focus checks skip and A is never pressed.
# The Deck is put on Now through its saved tab (jarnfe_session_prefs deck_tab) before each start.
# The saved layout, the companion option, the Deck's tab and screen_focus_lock are put back on exit.
#
# Safety: never uninstalls, clears data or launches a game. A is pressed only on a letter cell.
#
# Exit codes: 0 no failures, 1 at least one failure, 2 could not run.
set -uo pipefail

VERIFY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=run.sh
source "$VERIFY_DIR/run.sh"
# shellcheck source=lib/prefs.sh
source "$LIB_DIR/prefs.sh"
if [ -n "${JARNFE_GFX_LIB:-}" ]; then
  # shellcheck source=/dev/null
  source "$JARNFE_GFX_LIB/fastrun.sh"
fi

KEY_A=96
LOOK_PREFS=jarnfe_look_prefs
THEME_KEY=active_theme_id
COMPANION_KEY=layout_companion
SESSION_PREFS=jarnfe_session_prefs
DECK_TAB_KEY=deck_tab
CARD_FILE_ID=template.card-file
ALL_TABS=5
ALL_GAMES_TAB=1
LAST_LETTER=""
ORIG_DECK_TAB=""
INSTALL_APK="" ORIG_THEME="" ORIG_COMPANION="" CHANGED=0 RESTORED_670=0 ON_DECK=0 ORIG_LOCK=""

usage_670() { sed -n '2,30p' "$VERIFY_DIR/verify-670-card-file-drawer.sh" | sed 's/^# \{0,1\}//'; }

parse_670_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --install) INSTALL_APK="${2:?--install needs a path}"; shift ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      -h|--help) usage_670; exit 0 ;;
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
  else
    adb install -r "$INSTALL_APK" || { echo "adb install failed (signature mismatch? not uninstalling)" >&2; exit 2; }
  fi
}

# Writes string pref $1 as $2, or removes it when $2 is empty, with the app stopped.
write_string() { write_string_in "$LOOK_PREFS" "$1" "$2"; }

# Writes string pref $2 as $3 (or removes it when empty) in prefs file $1, with the app stopped.
write_string_in() {
  local file="$1" name="$2" value="$3" script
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
' "$name" "$value" <<<"$(read_prefs "$file")")" || return 1
  printf '%s\n' "$script" | adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat > shared_prefs/$file.xml'" || return 1
  [ "$(read_prefs "$file" | parse_pref "$name")" = "$value" ]
}

deck_tab_pref() { read_prefs "$SESSION_PREFS" | parse_pref "$DECK_TAB_KEY"; }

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

restore_670() {
  [ "$RESTORED_670" = 0 ] || return 0
  RESTORED_670=1
  if [ "$ON_DECK" = 1 ] && [ "$ABORTED" = 0 ]; then key "$KEY_B" || true; fi
  section "Restore"
  if [ "$CHANGED" = 1 ]; then
    write_string "$THEME_KEY" "$ORIG_THEME" && write_bool "$COMPANION_KEY" "$ORIG_COMPANION" \
      && write_string_in "$SESSION_PREFS" "$DECK_TAB_KEY" "$ORIG_DECK_TAB" \
      && echo "  info  restored layout '${ORIG_THEME:-built-in}', layout_companion '${ORIG_COMPANION:-unset}', Deck tab '${ORIG_DECK_TAB:-unset}'" \
      || echo "  WARN  could not restore: $THEME_KEY was '${ORIG_THEME:-unset}', $COMPANION_KEY '${ORIG_COMPANION:-unset}', $DECK_TAB_KEY '${ORIG_DECK_TAB:-unset}'"
    sh_dev am start --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
  fi
  restore_focus_lock
}

frame_both() {
  shot "$STAGE_PHYSICAL" "$OUT_DIR/670-$1-stage.png" || true
  [ -n "$DECK_PHYSICAL" ] && { shot "$DECK_PHYSICAL" "$OUT_DIR/670-$1-deck.png" || true; }
  return 0
}

# The Deck's focused label, or nothing when uiautomator can't read it.
deck_focus() { ui_wait_role deck >/dev/null && ui_focused | awk -F' [|] ' '{ print $1 }'; }
is_letter_label() { text_matches "$1" '^[0-9]+ games? under .$'; }

start_drawer() {
  section "Card File with the Drawer"
  ORIG_THEME="$(look_pref "$THEME_KEY")" ORIG_COMPANION="$(look_pref "$COMPANION_KEY")" ORIG_DECK_TAB="$(deck_tab_pref)"
  echo "  info  before: layout '${ORIG_THEME:-built-in}', layout_companion '${ORIG_COMPANION:-unset}', Deck tab '${ORIG_DECK_TAB:-unset}'"
  CHANGED=1
  write_string_in "$SESSION_PREFS" "$DECK_TAB_KEY" Now || { fail "could not put the Deck on Now"; return 1; }
  write_string "$THEME_KEY" "$CARD_FILE_ID" || { fail "could not save layout $CARD_FILE_ID"; return 1; }
  write_bool "$COMPANION_KEY" true || { fail "could not save $COMPANION_KEY=true"; return 1; }
  sh_dev am start -W --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
  pause 7
  START_PID="$(sh_dev pidof "$PKG")"
  wait_top_display "$STAGE_DISPLAY" || activate_display "$STAGE_DISPLAY"
  tab_keys_for "$STAGE_DISPLAY"
  press_times "$TAB_PREV" $((ALL_TABS - 1)) && press_times "$TAB_NEXT" "$ALL_GAMES_TAB" || return 1
  pause 2
  if [ "$(look_pref "$COMPANION_KEY")" = true ]; then pass "layout_companion is still on after the restart"
  else fail "layout_companion reset to '$(look_pref "$COMPANION_KEY")'"; fi
  frame_both resting
  echo "  look  670-resting-stage.png has no A to Z rail; 670-resting-deck.png shows the Drawer"
}

check_deck_entry() {
  section "X to the Deck"
  key "$KEY_X" || return 1
  ON_DECK=1
  pause 1.5
  frame_both deck-entry
  local focused
  focused="$(deck_focus)"
  if [ -z "$focused" ]; then skip "Deck focus can't be read, Play is checked by eye in 670-deck-entry-deck.png"; return 0; fi
  if [ "$focused" = Play ]; then pass "X landed on Play"; else fail "X landed on '$focused', wanted Play"; fi
}

check_grid() {
  section "Into the letter grid"
  key "$KEY_RIGHT" || return 1
  pause 0.8
  frame_both grid
  local focused after
  focused="$(deck_focus)"
  if [ -z "$focused" ]; then skip "grid focus can't be read, A is not pressed"; return 0; fi
  if ! is_letter_label "$focused"; then fail "Right from Play landed on '$focused', not a letter"; return 0; fi
  pass "Right from Play entered the grid at '$focused'"
  key "$KEY_DOWN" || return 1
  pause 0.6
  focused="$(deck_focus)"
  is_letter_label "$focused" || { skip "focus left the grid on Down ('$focused'), A is not pressed"; return 0; }
  EXTRA_KEYS="$KEY_A"
  key "$KEY_A" || return 1
  EXTRA_KEYS=""
  pause 1.6
  frame_both jump
  after="$(deck_focus)"
  if [ "$after" = "$focused" ]; then pass "A on '$focused' kept focus on the letter"; else fail "A on '$focused' moved focus to '$after'"; fi
  LAST_LETTER="$after"
  echo "  look  670-jump-stage.png: the drum spun to that letter; 670-jump-deck.png: the pill moved there"
}

check_back() {
  section "B back to the Stage"
  key "$KEY_B" || return 1
  ON_DECK=0
  pause 1.2
  frame_both back
  if [ "$(top_display)" = "$STAGE_DISPLAY" ]; then pass "B handed control back to the Stage"; else fail "control is not on the Stage after B"; fi
  [ -n "$LAST_LETTER" ] || { skip "no letter was confirmed in focus, the return to it is not checked"; return 0; }
  key "$KEY_X" || return 1
  ON_DECK=1
  pause 1.5
  frame_both return
  local back
  back="$(deck_focus)"
  if [ "$back" = "$LAST_LETTER" ]; then pass "X came back to '$LAST_LETTER'"; else fail "X came back to '${back:-nothing}', wanted '$LAST_LETTER'"; fi
  key "$KEY_B" || return 1
  ON_DECK=0
  pause 1
}

check_pref_off() {
  section "Layout companion off"
  write_bool "$COMPANION_KEY" false || { fail "could not save $COMPANION_KEY=false"; return 1; }
  write_string_in "$SESSION_PREFS" "$DECK_TAB_KEY" Now || { fail "could not put the Deck on Now"; return 1; }
  sh_dev am start -W --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
  pause 7
  START_PID="$(sh_dev pidof "$PKG")"
  wait_top_display "$STAGE_DISPLAY" || activate_display "$STAGE_DISPLAY"
  tab_keys_for "$STAGE_DISPLAY"
  press_times "$TAB_PREV" $((ALL_TABS - 1)) && press_times "$TAB_NEXT" "$ALL_GAMES_TAB" || return 1
  pause 2
  frame_both pref-off
  if [ "$(look_pref "$COMPANION_KEY")" = false ]; then pass "layout_companion is off"; else fail "layout_companion reads '$(look_pref "$COMPANION_KEY")'"; fi
  echo "  look  670-pref-off-deck.png shows the Now panel; 670-pref-off-stage.png has its A to Z rail back"
}

preflight_670() {
  section "Preflight"
  [ "$PKG" != "$RELEASE_PKG" ] || { echo "debug builds only, $PKG is the release package" >&2; return 1; }
  text_matches "$(sh_dev pm path "$PKG")" '^package:' || { echo "$PKG is not installed" >&2; return 1; }
  read_prefs "$LOOK_PREFS" >/dev/null || { echo "run-as is unavailable for $PKG, debug builds only" >&2; return 1; }
  read_roles
  read_focus_lock_gate
  [ "$HANDOFF_OK" = 1 ] || { echo "Not running: $HANDOFF_REASON" >&2; return 1; }
  [ -n "$DECK_PHYSICAL" ] || { echo "no second screen, the Drawer needs the Deck" >&2; return 1; }
  LOG_START="$(sh_dev date +%s).000"
  echo "  info  $PKG, Stage on display $STAGE_DISPLAY, output in $OUT_DIR"
}

run_670() {
  start_drawer || return 0
  check_deck_entry || return 0
  check_grid
  check_back
  check_pref_off
}

main_670() {
  parse_670_args "$@"
  [ -n "$OUT_DIR" ] || OUT_DIR="$(mktemp -d -t jarnfe-verify-670)"
  mkdir -p "$OUT_DIR"
  UI_XML="$OUT_DIR/ui.xml"
  select_device
  install_if_asked
  ORIG_LOCK="$(focus_lock_value)"
  echo "  info  screen_focus_lock ${ORIG_LOCK:-unset}"
  trap restore_670 EXIT
  trap 'restore_670; exit 130' INT TERM
  preflight_670 || { echo "Preflight failed, nothing was changed." >&2; exit 2; }
  run_670
  check_no_crashes
  restore_670
  check_lock_unchanged
  summary
  echo "Screenshots: $OUT_DIR"
}

main_670 "$@"
