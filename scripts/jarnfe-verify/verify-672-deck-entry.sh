#!/usr/bin/env bash
# #672: X to the Deck lands on Now's Play, and coming back keeps the Deck's last focus.
#
#   JARNFE_GFX_LIB=<Varl's lib> scripts/jarnfe-verify/verify-672-deck-entry.sh [options]
#
#   --install APK           Install this APK first, only when it changed (never uninstalls).
#   --out DIR               Where screenshots and logs go (default: a new temp folder).
#   --allow-app-focus-sync  Run even if the app's Focus Lock mode could rewrite screen_focus_lock
#                           when Jarn FE restarts. It is recorded first and put back on exit.
#
# Debug builds only (run-as). With Jarn FE stopped it records the Deck's saved tab (deck_tab in
# jarnfe_session_prefs) and saves Now, then starts Stage on the Library with a game focused
# (All games), so Now shows Play.
#   1. X hands control to the Deck: focus must be on Play, not the Now tab.
#   2. Right moves focus to Favourite (never A), B hands control back to the Stage.
#   3. X again: focus must still be on Favourite. Then B.
# Every step frames both screens, so the ring can be checked by eye when uiautomator can't read
# the screens (they keep animating); those checks then skip. The Deck's tab and screen_focus_lock
# are put back on exit.
#
# Safety: never uninstalls, clears data or launches a game. A is never pressed.
#
# Exit codes: 0 no failures, 1 at least one failure, 2 could not run.
set -uo pipefail

VERIFY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=run.sh
source "$VERIFY_DIR/run.sh"
if [ -n "${JARNFE_GFX_LIB:-}" ]; then
  # shellcheck source=/dev/null
  source "$JARNFE_GFX_LIB/fastrun.sh"
fi

SESSION_PREFS=jarnfe_session_prefs
DECK_TAB_KEY=deck_tab
ALL_TABS=5
ALL_GAMES_TAB=1
INSTALL_APK="" ORIG_DECK_TAB="" CHANGED=0 RESTORED_672=0 ON_DECK=0 ORIG_LOCK=""

usage_672() { sed -n '2,23p' "$VERIFY_DIR/verify-672-deck-entry.sh" | sed 's/^# \{0,1\}//'; }

parse_672_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --install) INSTALL_APK="${2:?--install needs a path}"; shift ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      -h|--help) usage_672; exit 0 ;;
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

restore_672() {
  [ "$RESTORED_672" = 0 ] || return 0
  RESTORED_672=1
  if [ "$ON_DECK" = 1 ] && [ "$ABORTED" = 0 ]; then key "$KEY_B" || true; fi
  section "Restore"
  if [ "$CHANGED" = 1 ]; then
    write_string_in "$SESSION_PREFS" "$DECK_TAB_KEY" "$ORIG_DECK_TAB" \
      && echo "  info  Deck tab restored to '${ORIG_DECK_TAB:-unset}'" \
      || echo "  WARN  could not restore $DECK_TAB_KEY, it was '${ORIG_DECK_TAB:-unset}'"
    sh_dev am start --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
  fi
  restore_focus_lock
}

frame_both() {
  shot "$STAGE_PHYSICAL" "$OUT_DIR/672-$1-stage.png" || true
  [ -n "$DECK_PHYSICAL" ] && { shot "$DECK_PHYSICAL" "$OUT_DIR/672-$1-deck.png" || true; }
  return 0
}

deck_focus() { ui_wait_role deck >/dev/null && ui_focused | awk -F' [|] ' '{ print $1 }'; }

start_now() {
  section "Stage on a game, Deck on Now"
  ORIG_DECK_TAB="$(deck_tab_pref)"
  echo "  info  before: Deck tab '${ORIG_DECK_TAB:-unset}'"
  CHANGED=1
  write_string_in "$SESSION_PREFS" "$DECK_TAB_KEY" Now || { fail "could not put the Deck on Now"; return 1; }
  sh_dev am start -W --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
  pause 7
  START_PID="$(sh_dev pidof "$PKG")"
  wait_top_display "$STAGE_DISPLAY" || activate_display "$STAGE_DISPLAY"
  tab_keys_for "$STAGE_DISPLAY"
  press_times "$TAB_PREV" $((ALL_TABS - 1)) && press_times "$TAB_NEXT" "$ALL_GAMES_TAB" || return 1
  pause 2
  frame_both resting
}

check_entry() {
  section "X lands on Play"
  key "$KEY_X" || return 1
  ON_DECK=1
  pause 1.5
  frame_both entry
  local focused
  focused="$(deck_focus)"
  if [ -z "$focused" ]; then skip "Deck focus can't be read, check the ring on Play in 672-entry-deck.png"; return 0; fi
  if [ "$focused" = Play ]; then pass "X landed on Play"; else fail "X landed on '$focused', wanted Play"; fi
}

check_return() {
  section "Coming back keeps the last focus"
  key "$KEY_RIGHT" || return 1
  pause 0.8
  frame_both moved
  local moved back
  moved="$(deck_focus)"
  key "$KEY_B" || return 1
  ON_DECK=0
  pause 1.2
  key "$KEY_X" || return 1
  ON_DECK=1
  pause 1.5
  frame_both return
  back="$(deck_focus)"
  if [ -z "$moved" ] || [ -z "$back" ]; then
    skip "Deck focus can't be read, check the ring on Favourite in 672-moved-deck.png and 672-return-deck.png"
  elif [ "$back" = "$moved" ]; then
    pass "X came back to '$moved'"
  else
    fail "X came back to '$back', wanted '$moved'"
  fi
  key "$KEY_B" || return 1
  ON_DECK=0
  pause 1
}

preflight_672() {
  section "Preflight"
  [ "$PKG" != "$RELEASE_PKG" ] || { echo "debug builds only, $PKG is the release package" >&2; return 1; }
  text_matches "$(sh_dev pm path "$PKG")" '^package:' || { echo "$PKG is not installed" >&2; return 1; }
  read_prefs "$SESSION_PREFS" >/dev/null || { echo "run-as is unavailable for $PKG, debug builds only" >&2; return 1; }
  read_roles
  read_focus_lock_gate
  [ "$HANDOFF_OK" = 1 ] || { echo "Not running: $HANDOFF_REASON" >&2; return 1; }
  [ -n "$DECK_PHYSICAL" ] || { echo "no second screen, there is no Deck to enter" >&2; return 1; }
  LOG_START="$(sh_dev date +%s).000"
  echo "  info  $PKG, Stage on display $STAGE_DISPLAY, output in $OUT_DIR"
}

run_672() {
  start_now || return 0
  check_entry || return 0
  check_return
}

main_672() {
  parse_672_args "$@"
  [ -n "$OUT_DIR" ] || OUT_DIR="$(mktemp -d -t jarnfe-verify-672)"
  mkdir -p "$OUT_DIR"
  UI_XML="$OUT_DIR/ui.xml"
  select_device
  install_if_asked
  ORIG_LOCK="$(focus_lock_value)"
  echo "  info  screen_focus_lock ${ORIG_LOCK:-unset}"
  trap restore_672 EXIT
  trap 'restore_672; exit 130' INT TERM
  preflight_672 || { echo "Preflight failed, nothing was changed." >&2; exit 2; }
  run_672
  check_no_crashes
  restore_672
  check_lock_unchanged
  summary
  echo "Screenshots: $OUT_DIR"
}

main_672 "$@"
