#!/usr/bin/env bash
# #666: the Lanes layout browses every system's games from the Systems tab.
#
#   scripts/jarnfe-verify/verify-666-lanes.sh [options]
#
#   --install APK           Install this APK first with adb install -r, unless the device already
#                           has it (Varl's install_if_changed). Never uninstalls.
#   --skip-jank             Leave out the jank sweeps.
#   --hold                  Run the hold sweep even without 'input keyevent --duration' (fast taps,
#                           as the Carousel baseline's hold line was taken). Skipped otherwise.
#   --baseline-file PATH    Carousel numbers (default: jank-baseline.txt next to the helpers).
#   --out DIR               Where screenshots and logs go (default: a new temp folder).
#   --allow-app-focus-sync  Run even if the app's Focus Lock mode could rewrite screen_focus_lock
#                           when Jarn FE restarts. screen_focus_lock and the Focus Lock mode are
#                           recorded first and put back on exit.
#
# Debug builds only (run-as). Uses Varl's #664 helpers (gfx.sh with fastrun.sh, browse.sh,
# focuslock.sh) from JARNFE_GFX_LIB when set, else this folder's lib, sourced after common.sh so
# fastrun can wrap its UI helpers: once one dump fails, every later focus read skips at once. Only active_theme_id changes: the player's real
# setup (wallpaper, video previews, motion) stays on, as the Carousel baseline was taken with it.
#   1. template.lanes is saved, Jarn FE restarts on Library > Systems, the layout is still active.
#   2. Resting frames: the first lane open, then Down and Down again (lanes open and closed,
#      left off strips, the rail), then Up twice back.
#   3. When Stage focus can be read: Right moves along the lane, Down opens another system, Up
#      comes back to the same game, R1 changes the letter. Unreadable focus skips these.
#   4. Jank: taps and a hold Right/Left on Systems, and taps Down/Up between lanes, against the
#      Carousel baseline's Systems lines.
# A is never pressed (A plays here). The crash check runs before anything is put back.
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
# The Thor's Library tabs; Lanes lives on the first.
LIBRARY_TABS=(Systems "All games" Favorites Recent Collections)
LANE_STEPS=2
INSTALL_APK="" FOCUS_UNREADABLE=0 SKIP_JANK=0 BASELINE_FILE="$LIB_DIR/../jank-baseline.txt" SHOT_N=0 CLEANED=0

usage_666() { sed -n '2,32p' "$VERIFY_DIR/verify-666-lanes.sh" | sed 's/^# \{0,1\}//'; }

parse_666_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --install) INSTALL_APK="${2:?--install needs a path}"; shift ;;
      --skip-jank) SKIP_JANK=1 ;;
      --hold) GFX_FORCE_HOLD=1 ;;
      --baseline-file) BASELINE_FILE="${2:?--baseline-file needs a path}"; shift ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      -h|--help) usage_666; exit 0 ;;
      *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
  done
}

frame() {
  SHOT_N=$((SHOT_N + 1))
  pause 2
  shot "$STAGE_PHYSICAL" "$OUT_DIR/$(printf '%02d' "$SHOT_N")-$1.png" || fail "could not capture $1"
}

# Reads focus, or records a skip for $1 and returns 1 when uiautomator can't see Stage. After the
# first unreadable dump every later read skips at once, since retrying each one only costs time.
focus_or_skip() {
  if [ "$FOCUS_UNREADABLE" = 0 ] && read_focus && [ -n "$FOCUSED_NOW" ]; then return 0; fi
  FOCUS_UNREADABLE=1
  skip "$1: Stage focus cannot be read (it animates nonstop with the real setup)"
  return 1
}

check_selected() {
  section "Select $LAYOUT_ID"
  save_views && write_string active_theme_id "$LAYOUT_ID" || { fail "could not save $LAYOUT_ID"; return 1; }
  open_systems || return 1
  START_PID="$(sh_dev pidof "$PKG")"
  if [ "$(look_pref active_theme_id)" = "$LAYOUT_ID" ]; then pass "$LAYOUT_ID is active"; else fail "$LAYOUT_ID is not active ('$(look_pref active_theme_id)')"; return 1; fi
}

check_resting_frames() {
  local i
  section "Resting frames"
  frame first-lane
  for ((i = 1; i <= LANE_STEPS; i++)); do key "$KEY_DOWN" || return 1; frame "down-$i"; done
  for ((i = 1; i <= LANE_STEPS; i++)); do key "$KEY_UP" || return 1; done
  frame back-up
  pass "frames saved: first lane, $LANE_STEPS lanes down, and back"
}

check_browse() {
  local start moved left_on
  section "Browse"
  focus_or_skip "Right along the lane" || return 0
  start="$FOCUSED_NOW"
  key "$KEY_RIGHT" || return 1
  focus_or_skip "Right along the lane" || return 0
  if [ "$FOCUSED_NOW" != "$start" ]; then pass "Right moved from '$start' to '$FOCUSED_NOW'"; else fail "Right stayed on '$start'"; fi
  left_on="$FOCUSED_NOW"
  key "$KEY_DOWN" || return 1
  focus_or_skip "Down to the next lane" || return 0
  moved="$FOCUSED_NOW"
  if [ "$moved" != "$left_on" ]; then pass "Down opened another lane on '$moved'"; else fail "Down stayed on '$left_on'"; fi
  key "$KEY_UP" || return 1
  focus_or_skip "Up back to the lane" || return 0
  if [ "$FOCUSED_NOW" = "$left_on" ]; then pass "Up came back to '$left_on'"; else fail "Up landed on '$FOCUSED_NOW', not '$left_on'"; fi
  key "$KEY_R1" || return 1
  focus_or_skip "R1 letter jump" || return 0
  if [ "${FOCUSED_NOW:0:1}" != "${left_on:0:1}" ]; then pass "R1 jumped to '$FOCUSED_NOW'"
  else skip "R1 kept letter ${left_on:0:1} (one letter in this lane, or not Name order)"; fi
  key "$KEY_L1" || return 1
}

run_jank() {
  [ "$SKIP_JANK" = 0 ] || { skip "jank sweeps (--skip-jank)"; return 0; }
  section "Jank on Systems (Lanes)"
  gfx_jank lanes-systems taps "$KEY_RIGHT" "$KEY_LEFT"; JANK_systems="$GFX_LINE"
  [ "$ABORTED" = 0 ] || return 1
  gfx_jank lanes-systems-hold hold "$KEY_RIGHT" "$KEY_LEFT"; JANK_systems_hold="$GFX_LINE"
  [ "$ABORTED" = 0 ] || return 1
  section "Jank between lanes"
  gfx_jank lanes-lanes taps "$KEY_DOWN" "$KEY_UP"
  echo "  info  between lanes has no Carousel line to compare; it is for reference"
}

cleanup_666() {
  [ "$CLEANED" = 0 ] || return 0
  CLEANED=1
  section "Restore"
  restore_views
  restore_focus_state
}

preflight_666() {
  section "Preflight"
  [ "$PKG" != "$RELEASE_PKG" ] || { echo "debug builds only, $PKG is the release package" >&2; return 1; }
  text_matches "$(sh_dev pm path "$PKG")" '^package:' || { echo "$PKG is not installed" >&2; return 1; }
  read_prefs "$LOOK_PREFS" >/dev/null || { echo "run-as is unavailable for $PKG, debug builds only" >&2; return 1; }
  read_roles
  read_focus_lock_gate
  [ "$HANDOFF_OK" = 1 ] || { echo "Not running: $HANDOFF_REASON" >&2; return 1; }
  LOG_START="$(sh_dev date +%s).000"
  echo "  info  $LAYOUT_ID on $PKG, Stage on display $STAGE_DISPLAY, helpers from $LIB_DIR"
  echo "  info  output in $OUT_DIR"
}

main_666() {
  parse_666_args "$@"
  [ -n "$OUT_DIR" ] || OUT_DIR="$(mktemp -d -t jarnfe-verify-666)"
  mkdir -p "$OUT_DIR"
  UI_XML="$OUT_DIR/ui.xml"
  select_device
  [ -z "$INSTALL_APK" ] || install_if_changed "$INSTALL_APK" || exit 2
  trap cleanup_666 EXIT
  trap 'cleanup_666; exit 130' INT TERM
  preflight_666 || { echo "Preflight failed, nothing was changed." >&2; exit 2; }
  save_focus_state
  if check_selected; then
    check_resting_frames
    check_browse
    run_jank
  fi
  START_PID="${START_PID:-$(sh_dev pidof "$PKG")}"
  check_no_crashes
  cleanup_666
  compare_baseline "$BASELINE_FILE"
  section "For a human"
  echo "  look  $OUT_DIR/*.png: the open lane's tiles, closed lanes' strips with the left off mark, the rail"
  echo "  look  with the Deck active, the selected tile stays undimmed without its ring"
  summary
}

main_666 "$@"
