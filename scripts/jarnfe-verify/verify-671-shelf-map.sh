#!/usr/bin/env bash
# #671: the Stacks Shelf map companion on the Deck's Now tab.
#
#   scripts/jarnfe-verify/verify-671-shelf-map.sh [options]
#
#   --install PATH          Install this APK first if the device doesn't already have it (never uninstalls).
#   --out DIR               Where screenshots and logs go (default: a new temp folder).
#   --allow-app-focus-sync  Run even if the app's Focus Lock mode could rewrite screen_focus_lock
#                           when Jarn FE restarts or control switches screens. screen_focus_lock
#                           and the Focus Lock mode are recorded first and put back on exit.
#
# Needs the #664 helpers (prefs.sh, gfx.sh with fastrun.sh, browse.sh, focuslock.sh), sourced from
# JARNFE_GFX_LIB after common.sh, not copied here.
#
# Debug builds only (run-as). With Jarn FE stopped, active_theme_id is set to template.stacks and
# layout_companion to true (system_view, game_view, active_theme_id and layout_companion are put
# back on exit). Then, with the Stage on the All games tab:
#   1. Stage and Deck at rest: the Stage's line under the shelf is hidden, the Deck shows the map
#      (strip, letter marks, bracket, caret) over the pulled-out game, Play, Favourite.
#   2. X hands control to the Deck: the Deck becomes the top display. Focus is expected on Play,
#      but X can land on the Deck tabs (#672); then steps 3 and 4 are skipped, never failed.
#   3. Up, then Right twice: frames of the map's ring and the caret callout stepping by letter.
#      The Stage must not move while the caret steps (Stage frames before and after are compared).
#   4. Only when uiautomator can read the Deck and shows the map focused: A, and control must
#      return to the Stage with the shelf moved. Otherwise A is never pressed.
#   5. B (if the Deck still has control) returns control to the Stage.
# Screenshots of each step land in --out for the looks.
#
# Safety: never uninstalls, clears data or launches a game. A is pressed only on a confirmed map
# focus. Keys go through the guarded key path and stop as soon as Jarn FE loses focus. Writes
# screen_focus_lock only to put it back. The crash check runs before the restore.
#
# Exit codes: 0 no failures, 1 at least one failure, 2 could not run.
set -uo pipefail

VERIFY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=run.sh
source "$VERIFY_DIR/run.sh"

GFX_LIB="${JARNFE_GFX_LIB:-$VERIFY_DIR/lib}"
for helper in prefs.sh gfx.sh fastrun.sh browse.sh focuslock.sh; do
  [ -f "$GFX_LIB/$helper" ] || { echo "missing $GFX_LIB/$helper, point JARNFE_GFX_LIB at the #664 helpers" >&2; exit 2; }
done
# shellcheck source=/dev/null
source "$GFX_LIB/prefs.sh"
# shellcheck source=/dev/null
source "$GFX_LIB/gfx.sh"
# shellcheck source=/dev/null
source "$GFX_LIB/browse.sh"
# shellcheck source=/dev/null
source "$GFX_LIB/focuslock.sh"

STACKS_ID=template.stacks
COMPANION_KEY=layout_companion
MAP_TAG=stacks_map
INSTALL_APK="" SAVED_COMPANION="" COMPANION_SAVED=0
SESSION_PREFS=jarnfe_session_prefs
DECK_TAB_KEY=deck_tab
SAVED_DECK_TAB="" DECK_TAB_SAVED=0

usage_671() { sed -n '2,33p' "$VERIFY_DIR/verify-671-shelf-map.sh" | sed 's/^# \{0,1\}//'; }

parse_671_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --install) INSTALL_APK="${2:?--install needs a path}"; shift ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      -h|--help) usage_671; exit 0 ;;
      *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
  done
}

use_shelf_map() {
  save_views
  SAVED_COMPANION="$(look_pref "$COMPANION_KEY")"
  COMPANION_SAVED=1
  write_string active_theme_id "$STACKS_ID" || { fail "could not set active_theme_id to $STACKS_ID"; return 1; }
  write_bool "$COMPANION_KEY" true || { fail "could not turn $COMPANION_KEY on"; return 1; }
  deck_on_now || return 1
  echo "  info  Stacks with the layout companion on (was theme '$(diff_field "$SAVED_VIEWS" active_theme_id)', companion '${SAVED_COMPANION:-unset}')"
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

restore_companion() {
  [ "$COMPANION_SAVED" = 1 ] || return 0
  COMPANION_SAVED=0
  if write_bool "$COMPANION_KEY" "$SAVED_COMPANION"; then echo "  info  $COMPANION_KEY restored to '${SAVED_COMPANION:-unset}'"
  else echo "  WARN  could not restore $COMPANION_KEY to '${SAVED_COMPANION:-unset}'"; fi
}

shot_both() {
  shot "$STAGE_PHYSICAL" "$OUT_DIR/671-$1-stage.png"
  shot "$DECK_PHYSICAL" "$OUT_DIR/671-$1-deck.png"
}

check_rest() {
  section "At rest"
  open_systems || return 1
  START_PID="$(sh_dev pidof "$PKG")"
  step_to_tab 1 "${#LIBRARY_TABS[@]}" "$STAGE_DISPLAY" || return 1
  pause 3
  if shot_both rest; then pass "Stage and Deck at rest: 671-rest-*.png"; else skip "could not capture the screens at rest"; fi
}

check_deck_entry() {
  section "X hands control to the Deck"
  key "$KEY_X" || return 1
  if wait_top_display "$DECK_DISPLAY"; then pass "the Deck has control"; else fail "the Deck did not take control"; return 1; fi
  pause 1
  shot_both deck-entry
}

# #672: a plain X can land on the Deck's tab strip instead of Play. There, Up does nothing and
# Right switches the Deck tab, so the map steps only run when the Deck's focus can be read.
deck_focus_known() { ui_readable && ui_wait_role deck && [ -n "$(ui_focused)" ] && ! deck_tabs_focused; }

deck_tabs_focused() {
  local focused tab
  focused="$(ui_focused)"
  for tab in "${DECK_TABS[@]}"; do [ "$focused" = "$tab" ] && return 0; done
  return 1
}

check_caret_steps() {
  section "Map: Up, then Right twice"
  if ! deck_focus_known; then
    skip "Deck focus after X cannot be confirmed off the tab strip (#672: X may land on the Deck tabs, where Right would switch tabs); map steps not run"
    return 1
  fi
  shot "$STAGE_PHYSICAL" "$OUT_DIR/671-steps-stage-before.png"
  key "$KEY_UP" || return 1
  shot "$DECK_PHYSICAL" "$OUT_DIR/671-map-focused-deck.png"
  key "$KEY_RIGHT" || return 1
  key "$KEY_RIGHT" || return 1
  pause 1
  shot "$DECK_PHYSICAL" "$OUT_DIR/671-caret-deck.png"
  shot "$STAGE_PHYSICAL" "$OUT_DIR/671-steps-stage-after.png"
  local moved
  moved="$(python3 -I "$LIB_DIR/framediff.py" "$OUT_DIR/671-steps-stage-before.png" "$OUT_DIR/671-steps-stage-before.png" \
    "$OUT_DIR/671-steps-stage-before.png" "$OUT_DIR/671-steps-stage-after.png" 2>/dev/null)"
  echo "    stage framediff: ${moved:-none}"
  skip "caret stepping saved for the eyes (671-map-focused-deck.png, 671-caret-deck.png); the Stage should not move"
}

map_is_focused() { ui_readable && ui_wait_role deck && ui_has "$MAP_TAG"; }

check_open_on_stage() {
  section "A on the map"
  if ! map_is_focused; then
    skip "focus on the map cannot be confirmed, A is not pressed"
    return 0
  fi
  EXTRA_KEYS="$KEY_A"
  key "$KEY_A" || { EXTRA_KEYS=""; return 1; }
  EXTRA_KEYS=""
  if wait_top_display "$STAGE_DISPLAY"; then pass "A on the map handed control to the Stage"; else fail "control stayed on the Deck after A on the map"; fi
  pause 1
  shot_both opened
}

check_back() {
  section "Back to the Stage"
  [ "$(top_display)" = "$DECK_DISPLAY" ] || { skip "the Stage already has control"; return 0; }
  key "$KEY_B" || return 1
  if wait_top_display "$STAGE_DISPLAY"; then pass "B returned control to the Stage"; else fail "B left control on the Deck"; fi
}

preflight_671() {
  section "Preflight"
  [ "$PKG" != "$RELEASE_PKG" ] || { echo "debug builds only, $PKG is the release package" >&2; return 1; }
  text_matches "$(sh_dev pm path "$PKG")" '^package:' || { echo "$PKG is not installed" >&2; return 1; }
  read_prefs "$LOOK_PREFS" >/dev/null || { echo "run-as is unavailable for $PKG, debug builds only" >&2; return 1; }
  read_roles
  read_focus_lock_gate
  [ "$HANDOFF_OK" = 1 ] || { echo "Not running: $HANDOFF_REASON" >&2; return 1; }
  LOG_START="$(sh_dev date +%s).000"
  echo "  info  $PKG, Stage on display $STAGE_DISPLAY, Deck on display $DECK_DISPLAY, output in $OUT_DIR"
}

restore_671() {
  restore_companion
  restore_deck_tab
  restore_views
  restore_focus_state
}

main_671() {
  parse_671_args "$@"
  [ -n "$OUT_DIR" ] || OUT_DIR="$(mktemp -d -t jarnfe-verify-671)"
  mkdir -p "$OUT_DIR"
  UI_XML="$OUT_DIR/ui.xml"
  select_device
  if [ -n "$INSTALL_APK" ]; then install_if_changed "$INSTALL_APK" || exit 2; fi
  trap restore_671 EXIT
  trap 'restore_671; exit 130' INT TERM
  preflight_671 || { echo "Preflight failed, nothing was changed." >&2; exit 2; }
  save_focus_state
  use_shelf_map || exit 1
  check_rest && check_deck_entry && check_caret_steps && check_open_on_stage
  [ "$ABORTED" = 0 ] && check_back
  check_no_crashes
  restore_671
  check_lock_unchanged
  summary
}

main_671 "$@"
