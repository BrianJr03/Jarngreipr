#!/usr/bin/env bash
# #673: the Lanes Lane map companion on the Deck's Now tab.
#
#   scripts/jarnfe-verify/verify-673-lane-map.sh [options]
#
#   --install APK           Install this APK first with adb install -r, unless the device already
#                           has it (Varl's install_if_changed). Never uninstalls.
#   --out DIR               Where screenshots and logs go (default: a new temp folder).
#   --allow-app-focus-sync  Run even if the app's Focus Lock mode could rewrite screen_focus_lock.
#                           screen_focus_lock and the Focus Lock mode are recorded first and put
#                           back on exit.
#
# Debug builds only (run-as), dual screen only. Uses Varl's helpers (gfx.sh with fastrun.sh,
# browse.sh, focuslock.sh) from JARNFE_GFX_LIB when set. Only active_theme_id and
# layout_companion change; the player's real setup stays on.
#   1. template.lanes is saved with Layout companion on, Jarn FE restarts on Library > Systems.
#   2. X hands control to the Deck: its frame should show the Lane map (lane list, game, Play and
#      Favourite, the A to Z grid). When the Deck can be read, focus is on Play.
#   3. Only when the Deck's focus can be read and is off its tab strip (#672: a plain X may land on
#      the tabs, where Left and Right switch Deck tabs; otherwise steps 3 and 4 skip):
#      Left (the open lane's row), then Down: the Stage opens the next lane at once. Frames of both
#      screens after each press.
#   4. Right (Play), Down (the current letter), Right (the next letter with games), A: the Stage
#      jumps the lane to that letter. Frames of both screens.
#   5. B hands control back to the Stage. A frame of the Stage, which should show the new spot.
# The Deck's tab is set to Now with the app stopped first and put back at exit, since the app
# remembers it. A is pressed only on a letter, never on Play, so nothing launches. Reads the Deck's focus when
# uiautomator can; otherwise the frames are for a human (fastrun skips unreadable reads at once).
#
# Exit codes: 0 no failures, 1 at least one failure, 2 could not run.
set -uo pipefail

VERIFY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=run.sh
source "$VERIFY_DIR/run.sh"
LIB_DIR="${JARNFE_GFX_LIB:-$LIB_DIR}"
# shellcheck source=lib/prefs.sh
source "$LIB_DIR/prefs.sh"
# shellcheck source=lib/gfx.sh
source "$LIB_DIR/gfx.sh"
# shellcheck source=lib/browse.sh
source "$LIB_DIR/browse.sh"
# shellcheck source=lib/focuslock.sh
source "$LIB_DIR/focuslock.sh"

LAYOUT_ID=template.lanes
COMPANION_KEY=layout_companion
LIBRARY_TABS=(Systems "All games" Favorites Recent Collections)
INSTALL_APK="" SHOT_N=0 CLEANED=0 SAVED_COMPANION="" COMPANION_SAVED=0 ON_DECK=0
SESSION_PREFS=jarnfe_session_prefs
DECK_TAB_KEY=deck_tab
SAVED_DECK_TAB="" DECK_TAB_SAVED=0

usage_673() { sed -n '2,31p' "$VERIFY_DIR/verify-673-lane-map.sh" | sed 's/^# \{0,1\}//'; }

parse_673_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --install) INSTALL_APK="${2:?--install needs a path}"; shift ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      -h|--help) usage_673; exit 0 ;;
      *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
  done
}

# A frame of both screens, named by step.
frames() {
  SHOT_N=$((SHOT_N + 1))
  pause 2
  shot "$STAGE_PHYSICAL" "$OUT_DIR/$(printf '%02d' "$SHOT_N")-$1-stage.png" || fail "could not capture the Stage for $1"
  shot "$DECK_PHYSICAL" "$OUT_DIR/$(printf '%02d' "$SHOT_N")-$1-deck.png" || fail "could not capture the Deck for $1"
}

# The app remembers the Deck's tab across restarts, so the run starts it on Now and puts the
# player's tab back at exit. Written with the app stopped, which is when the app reads it.
deck_on_now() {
  SAVED_DECK_TAB="$(LOOK_PREFS=$SESSION_PREFS look_pref "$DECK_TAB_KEY")"
  DECK_TAB_SAVED=1
  LOOK_PREFS=$SESSION_PREFS write_string "$DECK_TAB_KEY" Now || { fail "could not put the Deck on Now"; return 1; }
  echo "  info  Deck tab set to Now (was '${SAVED_DECK_TAB:-unset}')"
}

restore_deck_tab() {
  [ "$DECK_TAB_SAVED" = 1 ] || return 0
  DECK_TAB_SAVED=0
  if LOOK_PREFS=$SESSION_PREFS write_string "$DECK_TAB_KEY" "$SAVED_DECK_TAB"; then
    echo "  info  Deck tab restored to '${SAVED_DECK_TAB:-unset}'"
  else
    echo "  WARN  could not restore the Deck tab to '${SAVED_DECK_TAB:-unset}'"
  fi
}

# #672: a plain X can land on the Deck's tab strip instead of Play, where Left and Right switch
# Deck tabs. The D-pad steps only run when the Deck's focus can be read and is off the strip.
deck_tabs_focused() {
  local focused tab
  focused="$(ui_focused)"
  for tab in "${DECK_TABS[@]}"; do [ "$focused" = "$tab" ] && return 0; done
  return 1
}

deck_focus_known() { ui_readable && ui_wait_role deck && [ -n "$(ui_focused)" ] && ! deck_tabs_focused; }

# The Deck's focused label, or a skip for $1 when it can't be read.
deck_focus_or_skip() {
  if ui_wait_role deck; then FOCUSED_NOW="$(ui_focused)"; [ -n "$FOCUSED_NOW" ] && return 0; fi
  skip "$1: the Deck's focus cannot be read, see the frames"
  return 1
}

check_setup() {
  section "Lanes with Layout companion on"
  save_views && write_string active_theme_id "$LAYOUT_ID" || { fail "could not save $LAYOUT_ID"; return 1; }
  SAVED_COMPANION="$(look_pref "$COMPANION_KEY")" COMPANION_SAVED=1
  write_bool "$COMPANION_KEY" true || { fail "could not turn Layout companion on"; return 1; }
  deck_on_now || return 1
  open_systems || return 1
  START_PID="$(sh_dev pidof "$PKG")"
  if [ "$(look_pref active_theme_id)" = "$LAYOUT_ID" ]; then pass "$LAYOUT_ID is active"; else fail "$LAYOUT_ID is not active"; return 1; fi
  frames stage-start
}

check_deck_entry() {
  section "X to the Deck"
  key "$KEY_X" || return 1
  ON_DECK=1
  frames deck-entry
  deck_focus_or_skip "focus lands on Play" || return 0
  if deck_tabs_focused; then
    skip "focus lands on Play: #672, X landed on the Deck tab '$FOCUSED_NOW'"
  elif text_has "$FOCUSED_NOW" "Play"; then
    pass "focus is on Play"
  else
    fail "focus is on '$FOCUSED_NOW', not Play"
  fi
}

check_lane_list() {
  section "Lane list opens lanes on the Stage"
  key "$KEY_LEFT" || return 1
  frames lane-row
  key "$KEY_DOWN" || return 1
  frames next-lane
  pass "frames saved: the open lane's row, then the next lane (the Stage should show it open)"
}

check_letters() {
  section "Letters jump the lane"
  key "$KEY_RIGHT" || return 1
  key "$KEY_DOWN" || return 1
  key "$KEY_RIGHT" || return 1
  frames letter
  if deck_focus_or_skip "focus is on a letter"; then
    case "$FOCUSED_NOW" in [A-Z]|"[A-Z] |"*) pass "focus is on letter '$FOCUSED_NOW'" ;; *) fail "focus is on '$FOCUSED_NOW', not a letter" ;; esac
  fi
  # A on a letter only: never press A unless the Deck shows a letter focused, or when it can't be read.
  if [ "$UI_READABLE" = 1 ] && ! printf '%s' "$FOCUSED_NOW" | grep -qE '^[A-Z]( |$)'; then
    skip "A on a letter: focus is not on a letter, A is not pressed"
    return 0
  fi
  if [ "$UI_READABLE" != 1 ]; then
    skip "A on a letter: the Deck can't be read, so A is not pressed (it could land on Play)"
    return 0
  fi
  EXTRA_KEYS="$KEY_A"
  key "$KEY_A" || { EXTRA_KEYS=""; return 1; }
  EXTRA_KEYS=""
  frames jump
  pass "A on '$FOCUSED_NOW': frames saved (the Stage should show the letter bubble and that letter's game)"
}

check_back_to_stage() {
  section "B back to the Stage"
  key "$KEY_B" || return 1
  ON_DECK=0
  frames back
  pass "frame saved: the Stage has control at the spot the Deck chose"
}

cleanup_673() {
  [ "$CLEANED" = 0 ] || return 0
  CLEANED=1
  section "Restore"
  if [ "$ON_DECK" = 1 ] && [ "$ABORTED" = 0 ]; then key "$KEY_B" || true; fi
  restore_deck_tab
  if [ "$COMPANION_SAVED" = 1 ]; then
    write_bool "$COMPANION_KEY" "$SAVED_COMPANION" && echo "  info  Layout companion put back to ${SAVED_COMPANION:-unset}" \
      || echo "  WARN  could not put Layout companion back to ${SAVED_COMPANION:-unset}"
  fi
  restore_views
  restore_focus_state
}

preflight_673() {
  section "Preflight"
  [ "$PKG" != "$RELEASE_PKG" ] || { echo "debug builds only, $PKG is the release package" >&2; return 1; }
  text_matches "$(sh_dev pm path "$PKG")" '^package:' || { echo "$PKG is not installed" >&2; return 1; }
  read_prefs "$LOOK_PREFS" >/dev/null || { echo "run-as is unavailable for $PKG, debug builds only" >&2; return 1; }
  text_has "$(sh_dev dumpsys display)" "local:$BOTTOM_PHYSICAL" || { echo "the Lane map needs the bottom screen" >&2; return 1; }
  read_roles
  read_focus_lock_gate
  [ "$HANDOFF_OK" = 1 ] || { echo "Not running: $HANDOFF_REASON" >&2; return 1; }
  LOG_START="$(sh_dev date +%s).000"
  echo "  info  $LAYOUT_ID with the Lane map on $PKG, output in $OUT_DIR"
}

main_673() {
  parse_673_args "$@"
  [ -n "$OUT_DIR" ] || OUT_DIR="$(mktemp -d -t jarnfe-verify-673)"
  mkdir -p "$OUT_DIR"
  UI_XML="$OUT_DIR/ui.xml"
  select_device
  [ -z "$INSTALL_APK" ] || install_if_changed "$INSTALL_APK" || exit 2
  trap cleanup_673 EXIT
  trap 'cleanup_673; exit 130' INT TERM
  preflight_673 || { echo "Preflight failed, nothing was changed." >&2; exit 2; }
  save_focus_state
  if check_setup; then
    if check_deck_entry; then
      if deck_focus_known; then
        check_lane_list && check_letters
      else
        skip "lane list and letter steps: #672, focus after X is on the Deck's tab strip or can't be read, so Left and Right could switch Deck tabs"
      fi
    fi
    check_back_to_stage
  fi
  START_PID="${START_PID:-$(sh_dev pidof "$PKG")}"
  check_no_crashes
  cleanup_673
  section "For a human"
  echo "  look  $OUT_DIR/*-deck.png: lane list with the open lane's accent bar, the game, Play and Favourite, the A to Z grid"
  echo "  look  empty letters in line colour, the current letter in the accent pill, every letter disabled on Recent"
  echo "  look  *-stage.png: the Stage's open lane follows the lane list, and the letter bubble after A on a letter"
  summary
}

main_673 "$@"
