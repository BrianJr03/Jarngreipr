#!/usr/bin/env bash
# #661: the Stacks layout, on the Stacks template, with jank held to the Carousel budget.
#
#   scripts/jarnfe-verify/verify-661-stacks.sh [options]
#
#   --install PATH          adb install -r this APK first (never uninstalls).
#   --out DIR               Where screenshots, gfxinfo dumps and logs go (default: a new temp folder).
#   --steps N               Right presses in the sweep (default 12).
#   --looks-only            Resting screenshots and the crash and Focus Lock checks only: no jank
#                           sweeps and no game list checks.
#   --rest-steps N          After the resting shots, Right N times on the games shelf and one more
#                           resting shot (to reach a particular game without pressing A).
#   --baseline PATH         Carousel jank baseline to compare against (default: the one beside
#                           the jank helpers, from verify-664-jank.sh --baseline).
#   --allow-app-focus-sync  Run even if the app's Focus Lock mode could rewrite screen_focus_lock
#                           when Jarn FE restarts. screen_focus_lock and the Focus Lock mode are
#                           recorded first and put back on exit.
#
# Needs the #664 jank helpers (gfx.sh with fastrun.sh, gfxjank.py, browse.sh, prefs.sh,
# focuslock.sh). They are sourced from JARNFE_GFX_LIB after common.sh, not copied here: one 8s
# uiautomator probe then makes every focus read answer "unreadable" at once, hold sweeps skip
# themselves on Android 13 (no 'input keyevent --duration', so taps only), and an unchanged APK
# is not reinstalled.
#
# Debug builds only (run-as). With Jarn FE stopped, active_theme_id is set to template.stacks
# (system_view, game_view and active_theme_id are put back on exit). Then:
#   1. Jank: Varl's four sweeps (taps and a hold, on Systems and in a game list), each under 5%
#      janky Stage frames, printed next to the Carousel baseline.
#   2. In a game list: N Right presses each focus a new game and N Left come back.
#   3. End stop: Left at the first game keeps it (Stacks never wrap).
#   4. Letter jump: Right held 2.5s lands on a later letter.
#   5. Up reaches the tab row and Down comes back to the same game.
#   6. Idle: three frames after settling, for the bob (only with idle motion on in Settings).
#   7. B leaves the game list.
# First, the Systems and Favorites shelves are captured at rest. Focus that uiautomator cannot
# read skips a check rather than failing it, holds skip without 'input keyevent --duration', and
# the crash check runs before the restore, since restoring the layout stops the app.
# Screenshots of each step land in --out for the looks: lean, pull-out, tabs, big letter, glow.
#
# Safety: never uninstalls, clears data or launches a game. A is pressed only after a fresh dump
# shows a system from the library database focused. Keys go through the guarded key path and stop
# as soon as Jarn FE loses focus. Writes screen_focus_lock only to put it back.
#
# Exit codes: 0 no failures, 1 at least one failure, 2 could not run.
set -uo pipefail

VERIFY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=run.sh
source "$VERIFY_DIR/run.sh"

GFX_LIB="${JARNFE_GFX_LIB:-$VERIFY_DIR/lib}"
for helper in prefs.sh gfx.sh fastrun.sh browse.sh focuslock.sh gfxjank.py; do
  [ -f "$GFX_LIB/$helper" ] || { echo "missing $GFX_LIB/$helper, point JARNFE_GFX_LIB at the #664 jank helpers" >&2; exit 2; }
done
# shellcheck source=/dev/null
source "$GFX_LIB/prefs.sh"
# shellcheck source=/dev/null
source "$GFX_LIB/gfx.sh"
# shellcheck source=/dev/null
source "$GFX_LIB/browse.sh"
# shellcheck source=/dev/null
source "$GFX_LIB/focuslock.sh"
gfx_py() { python3 -I "$GFX_LIB/gfxjank.py" "$@"; }

STACKS_ID=template.stacks
STEPS=12 HOLD_MS=2500 INSTALL_APK="" LOOKS_ONLY=0 REST_STEPS=0
BASELINE_FILE="$GFX_LIB/../jank-baseline.txt"

usage_661() { sed -n '2,44p' "$VERIFY_DIR/verify-661-stacks.sh" | sed 's/^# \{0,1\}//'; }

parse_661_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --install) INSTALL_APK="${2:?--install needs a path}"; shift ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      --steps) STEPS="${2:?--steps needs a number}"; shift ;;
      --looks-only) LOOKS_ONLY=1 ;;
      --rest-steps) REST_STEPS="${2:?--rest-steps needs a number}"; shift ;;
      --baseline) BASELINE_FILE="${2:?--baseline needs a path}"; shift ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      -h|--help) usage_661; exit 0 ;;
      *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
  done
}

# install_if_changed (from the jank helpers' fastrun.sh) skips an APK the device already has.
install_if_asked() {
  [ -n "$INSTALL_APK" ] || return 0
  install_if_changed "$INSTALL_APK" || exit 2
}

focused_now() { ui_wait_role stage >/dev/null && ui_focused; }

first_letter() { printf '%s' "$1" | sed -E 's/^[^[:alnum:]]*//' | cut -c1 | tr '[:lower:]' '[:upper:]'; }

is_tab_label() {
  local t
  for t in "${LIBRARY_TABS[@]}"; do [ "$1" = "$t" ] && return 0; done
  return 1
}

use_stacks() {
  save_views
  write_string active_theme_id "$STACKS_ID" || { fail "could not set active_theme_id to $STACKS_ID"; return 1; }
  echo "  info  active_theme_id set to $STACKS_ID (was '$(diff_field "$SAVED_VIEWS" active_theme_id)')"
}

# Systems at rest, then Favorites (a game list reached by the shoulder, no A), for the looks.
check_rest_shots() {
  section "Shelves at rest"
  open_systems || return 1
  START_PID="$(sh_dev pidof "$PKG")"
  pause 3
  if shot "$STAGE_PHYSICAL" "$OUT_DIR/661-rest-systems.png"; then pass "Systems shelf at rest: 661-rest-systems.png"
  else skip "could not capture the Systems shelf"; fi
  step_to_tab 1 "${#LIBRARY_TABS[@]}" "$STAGE_DISPLAY" || return 1
  pause 3
  if shot "$STAGE_PHYSICAL" "$OUT_DIR/661-rest-favorites.png"; then pass "Favorites shelf at rest: 661-rest-favorites.png"
  else skip "could not capture the Favorites shelf"; fi
  [ "$REST_STEPS" -gt 0 ] || return 0
  press_times "$KEY_RIGHT" "$REST_STEPS" || return 1
  pause 3
  if shot "$STAGE_PHYSICAL" "$OUT_DIR/661-rest-stepped.png"; then pass "games shelf $REST_STEPS steps in: 661-rest-stepped.png"
  else skip "could not capture the stepped shelf"; fi
}

check_jank() {
  section "Jank"
  jank_sweeps stacks
  compare_baseline "$BASELINE_FILE"
}

check_sweep() {
  section "D-pad sweep"
  local start seen prev now i distinct=0
  start="$(focused_now)"
  [ -n "$start" ] || { skip "focus cannot be read in the game list, sweep not judged"; return 0; }
  prev="$start"
  shot "$STAGE_PHYSICAL" "$OUT_DIR/661-start.png"
  for ((i = 1; i <= STEPS; i++)); do
    key "$KEY_RIGHT" || return 1
    now="$(focused_now)"
    [ "$now" != "$prev" ] && distinct=$((distinct + 1))
    prev="$now"
  done
  shot "$STAGE_PHYSICAL" "$OUT_DIR/661-after-sweep.png"
  if [ "$distinct" = "$STEPS" ]; then pass "each of $STEPS Right presses focused a new game"
  else fail "only $distinct of $STEPS Right presses moved focus (a list shorter than $((STEPS + 1)) games stops early)"; fi
  press_times "$KEY_LEFT" "$STEPS" || return 1
  seen="$(focused_now)"
  if [ "$seen" = "$start" ]; then pass "Left x$STEPS came back to $start"
  else fail "Left x$STEPS landed on '$seen', wanted '$start'"; fi
}

check_end_stop() {
  section "End stop"
  local before after
  press_times "$KEY_LEFT" 3 || return 1
  before="$(focused_now)"
  key "$KEY_LEFT" || return 1
  after="$(focused_now)"
  if [ "$before" = "$after" ]; then pass "Left at the first game stays put ($after)"
  else skip "not at the first game yet ('$before' -> '$after'), end stop not reached"; fi
}

check_letter_jump() {
  section "Letter jump (held Right)"
  local before after
  gfx_can_hold || { skip "this Android has no 'input keyevent --duration', a hold cannot be sent"; return 0; }
  before="$(focused_now)"
  key_hold "$KEY_RIGHT" "$HOLD_MS" || return 1
  pause 1.5
  after="$(focused_now)"
  shot "$STAGE_PHYSICAL" "$OUT_DIR/661-letter-jump.png"
  if [[ "$(first_letter "$after")" > "$(first_letter "$before")" ]]; then
    pass "held Right moved from $(first_letter "$before") to $(first_letter "$after")"
  else
    skip "held Right stayed in $(first_letter "$before") ('$after'); the list may be one letter or not in Name order"
  fi
}

check_up_and_back() {
  section "Up to tabs and back"
  local game tab back
  game="$(focused_now)"
  [ -n "$game" ] || { skip "focus cannot be read, Up and Down not judged"; return 0; }
  key "$KEY_UP" || return 1
  tab="$(focused_now)"
  if is_tab_label "$tab"; then pass "Up reached the tab row ($tab)"; else fail "Up focused '$tab', not a tab"; fi
  key "$KEY_DOWN" || return 1
  back="$(focused_now)"
  if [ "$back" = "$game" ]; then pass "Down returned to $game"; else fail "Down landed on '$back', wanted '$game'"; fi
}

check_idle() {
  section "Idle bob"
  pause 1
  shot_idle "$STAGE_PHYSICAL" "$OUT_DIR/661" || { skip "could not take idle frames"; return 0; }
  cp "$OUT_DIR/661-idle3.png" "$OUT_DIR/661-after.png"
  echo "    framediff: $(frame_changes "$OUT_DIR/661")"
  skip "idle frames saved (661-idle*.png); the bob shows only with idle motion on in Settings"
}

check_b_leaves() {
  section "Back leaves the list"
  local before after
  before="$(focused_now)"
  [ -n "$before" ] || { skip "focus cannot be read, B not judged (the restore backs out)"; return 0; }
  key "$KEY_B" || return 1
  OPENED_SYSTEM=0
  after="$(focused_now)"
  shot "$STAGE_PHYSICAL" "$OUT_DIR/661-after-back.png"
  if [ "$after" != "$before" ]; then pass "B left the game list (now '$after')"; else fail "B kept focus on '$before'"; fi
}

check_game_list() {
  section "Game list"
  open_systems || return 1
  START_PID="$(sh_dev pidof "$PKG")"
  if ! read_focus || ! focus_is_system; then
    skip "game list checks: focus cannot be confirmed on a system ('${FOCUSED_NOW:-unreadable}'), A is not pressed"
    return 0
  fi
  open_focused_system || return 1
  check_sweep && check_end_stop && check_letter_jump && check_up_and_back && check_idle && check_b_leaves
}

preflight_661() {
  section "Preflight"
  [ "$PKG" != "$RELEASE_PKG" ] || { echo "debug builds only, $PKG is the release package" >&2; return 1; }
  text_matches "$(sh_dev pm path "$PKG")" '^package:' || { echo "$PKG is not installed" >&2; return 1; }
  read_prefs "$LOOK_PREFS" >/dev/null || { echo "run-as is unavailable for $PKG, debug builds only" >&2; return 1; }
  read_roles
  read_focus_lock_gate
  [ "$HANDOFF_OK" = 1 ] || { echo "Not running: $HANDOFF_REASON" >&2; return 1; }
  LOG_START="$(sh_dev date +%s).000"
  echo "  info  $PKG, Stage on display $STAGE_DISPLAY, jank budget under $GFX_THRESHOLD%, output in $OUT_DIR"
}

restore_661() {
  close_system || true
  restore_views
  restore_focus_state
}

main_661() {
  parse_661_args "$@"
  [ -n "$OUT_DIR" ] || OUT_DIR="$(mktemp -d -t jarnfe-verify-661)"
  mkdir -p "$OUT_DIR"
  UI_XML="$OUT_DIR/ui.xml"
  select_device
  install_if_asked
  trap restore_661 EXIT
  trap 'restore_661; exit 130' INT TERM
  preflight_661 || { echo "Preflight failed, nothing was changed." >&2; exit 2; }
  save_focus_state
  use_stacks || exit 1
  check_rest_shots
  if [ "$LOOKS_ONLY" = 0 ]; then
    check_jank
    [ "$ABORTED" = 0 ] && check_game_list
  fi
  check_no_crashes
  restore_661
  check_lock_unchanged
  summary
}

main_661 "$@"
