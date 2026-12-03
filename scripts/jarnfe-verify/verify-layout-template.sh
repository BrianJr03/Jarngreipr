#!/usr/bin/env bash
# #664 template: device checks for one browse layout. Copy it to verify-<ticket>-<layout>.sh and
# fill in the LAYOUT block below (id, how it is selected, where backups keep it).
#
#   scripts/jarnfe-verify/verify-layout-template.sh [options]
#
#   --skip-backup           Leave out the backup round trip (and the data copy it needs).
#   --skip-jank             Leave out the jank sweeps.
#   --baseline-file PATH    Carousel numbers (default: scripts/jarnfe-verify/jank-baseline.txt).
#   --presses N             Taps each way per jank sweep (default 30, or JARNFE_GFX_PRESSES).
#   --threshold PCT         Janky percent that fails a sweep (default 5, or JARNFE_GFX_THRESHOLD).
#   --hold                  Run the hold sweeps even without 'input keyevent --duration' (fast taps).
#   --install APK           adb install -r this APK first, skipped when the device already has it.
#   --out DIR               Where screenshots and logs go (default: a new temp folder).
#   --allow-app-focus-sync  Run even if the app's Focus Lock mode could rewrite screen_focus_lock
#                           when Jarn FE restarts. screen_focus_lock and the Focus Lock mode are
#                           recorded first and put back on exit.
#
# Debug builds only (run-as). In order, with the layout selected for systems and games:
#   1. D-pad sweep on Systems: every press right moves focus to a new item, the same count left
#      comes back to the start.
#   2. A on the focused system (only after a fresh dump shows a system from the library database
#      focused), a hold in its games jumps to another letter, B comes back to that system.
#   3. Restart: Jarn FE is stopped and reopened, the layout is still the active one.
#   4. Backup round trip: the app's data is copied to the Mac, an export carries the layout, a
#      restore over Grid brings it back, then the original data is put back.
#   5. Idle frames of Stage for a human to look at, and how much moves on its own.
#   6. Jank sweeps (taps and a hold, on Systems and in a game list) against the Carousel baseline.
# The browse prefs are put back on exit.
#
# Known limits on the Thor (Android 13, real setup with live wallpaper and video previews):
#   - uiautomator cannot dump Stage while it animates nonstop ("could not get idle state"), so
#     checks that read the focused item (1, 2, 3 and the game-list jank sweeps) fail or skip.
#     Opening Systems falls back to window focus; A is never pressed without a readable focus.
#   - There is no 'input keyevent --duration', so the hold sweeps are skipped (--hold runs them
#     as fast taps) and the letter jump check skips. Hold in a game list by hand.
#   - One uiautomator probe per run (8s, JARNFE_UI_PROBE_TIMEOUT) decides if focus can be read;
#     after a failed probe every focus read returns at once instead of retrying.
#
# Safety: never uninstalls or launches a game. Writes screen_focus_lock only to put it back after
# --allow-app-focus-sync. A is pressed on a system only. Keys stop as soon as Jarn FE loses focus.
#
# When the layout lands, the unit tests need (not this script):
#   BrowseParityTest: a "systems <layout>" and "games <layout>" case with its own golden
#     (browse-systems-<layout>, browse-games-<layout>) through app.useViews or the theme id, and
#     the Grid and Carousel goldens unchanged.
#   LibraryBuiltInThemesTest: the layout in builtInViews() and the round trip through
#     JarnThemeFormat, its primary filling the browse area on every screen size, forView (or the
#     theme id lookup) mapping its saved value to it, and its geometry pinned like Carousel's.
#
# Exit codes: 0 no failures, 1 at least one failure, 2 could not run.
set -uo pipefail

VERIFY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=run.sh
source "$VERIFY_DIR/run.sh"
# shellcheck source=lib/prefs.sh
source "$LIB_DIR/prefs.sh"
# shellcheck source=lib/gfx.sh
source "$LIB_DIR/gfx.sh"
# shellcheck source=lib/browse.sh
source "$LIB_DIR/browse.sh"
# shellcheck source=lib/focuslock.sh
source "$LIB_DIR/focuslock.sh"
# shellcheck source=lib/backup.sh
source "$LIB_DIR/backup.sh"

# ---- LAYOUT: fill these in for the copied script --------------------------------------------
# The layout's theme id (template.stacks, template.lanes or template.card-file).
LAYOUT_ID="${JARNFE_LAYOUT_ID:-template.stacks}"
# Python over `c`, the exported JarngreiprConfig, giving the saved layout.
LAYOUT_BACKUP_EXPR="c['feature']['jarnTheme']['id']"

# Layouts are chosen by active_theme_id. system_view and game_view stay as they are (only the
# Carousel baseline sets those). Stops the app.
select_layout() { save_views && write_string active_theme_id "$LAYOUT_ID"; }

# The built-in theme, for the backup restore to overwrite.
select_other_layout() { save_views && write_string active_theme_id ""; }

# Prints the saved layout as the app reads it.
active_layout() { look_pref active_theme_id; }

# The keys that step to the next and previous item (use KEY_DOWN and KEY_UP for a vertical list).
NEXT_KEY=$KEY_RIGHT PREV_KEY=$KEY_LEFT
# ----------------------------------------------------------------------------------------------

SWEEP_STEPS=6
INSTALL_APK="" SKIP_BACKUP=0 SKIP_JANK=0 BASELINE_FILE="$VERIFY_DIR/jank-baseline.txt" DATA_DIR=""
SCRIPT_NAME="$(basename "${BASH_SOURCE[0]}" .sh)"

usage_layout() { sed -n '2,51p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'; }

parse_layout_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --skip-backup) SKIP_BACKUP=1 ;;
      --skip-jank) SKIP_JANK=1 ;;
      --baseline-file) BASELINE_FILE="${2:?--baseline-file needs a path}"; shift ;;
      --presses) GFX_PRESSES="${2:?--presses needs a number}"; shift ;;
      --threshold) GFX_THRESHOLD="${2:?--threshold needs a percent}"; shift ;;
      --hold) GFX_FORCE_HOLD=1 ;;
      --install) INSTALL_APK="${2:?--install needs a path}"; shift ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      -h|--help) usage_layout; exit 0 ;;
      *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
  done
}

preflight_layout() {
  section "Preflight"
  [ "$PKG" != "$RELEASE_PKG" ] || { echo "debug builds only, $PKG is the release package" >&2; return 1; }
  text_matches "$(sh_dev pm path "$PKG")" '^package:' || { echo "$PKG is not installed" >&2; return 1; }
  read_prefs "$LOOK_PREFS" >/dev/null || { echo "run-as is unavailable for $PKG, debug builds only" >&2; return 1; }
  read_roles
  read_focus_lock_gate
  [ "$HANDOFF_OK" = 1 ] || { echo "Not running: $HANDOFF_REASON" >&2; return 1; }
  LOG_START="$(sh_dev date +%s).000"
  echo "  info  layout $LAYOUT_ID on $PKG, Stage on display $STAGE_DISPLAY"
  echo "  info  output in $OUT_DIR"
}

restore_layout() {
  close_system || true
  put_app_data_back
  restore_views
  restore_focus_state
}

check_selected() {
  section "Select $LAYOUT_ID"
  select_layout || { fail "could not select $LAYOUT_ID"; return 1; }
  open_systems || return 1
  START_PID="$(sh_dev pidof "$PKG")"
  if [ "$(active_layout)" = "$LAYOUT_ID" ]; then pass "$LAYOUT_ID is active"; else fail "$LAYOUT_ID is not active ('$(active_layout)')"; return 1; fi
}

# Steps $1 SWEEP_STEPS times, failing if focus is empty or stays put. Sets SWEPT to the labels.
step_and_track() {
  local code="$1" name="$2" i before
  for ((i = 1; i <= SWEEP_STEPS; i++)); do
    before="$FOCUSED_NOW"
    key "$code" || return 1
    read_focus || { fail "$name $i: could not read focus"; return 1; }
    [ -n "$FOCUSED_NOW" ] || { fail "$name $i: nothing focused"; return 1; }
    [ "$FOCUSED_NOW" != "$before" ] || { fail "$name $i: focus stayed on '$before'"; return 1; }
  done
}

check_dpad_sweep() {
  local start
  section "D-pad sweep"
  read_focus && [ -n "$FOCUSED_NOW" ] || { fail "nothing focused on Systems"; return 1; }
  start="$FOCUSED_NOW"
  step_and_track "$NEXT_KEY" next && pass "$SWEEP_STEPS presses to the next item each moved focus" || return 1
  step_and_track "$PREV_KEY" previous || return 1
  if [ "$FOCUSED_NOW" = "$start" ]; then pass "$SWEEP_STEPS presses back came back to '$start'"
  else fail "did not come back: started '$start', now '$FOCUSED_NOW'"; fi
}

first_letter() { printf '%s' "$1" | sed 's/^[^[:alnum:]]*//' | cut -c 1 | tr '[:lower:]' '[:upper:]'; }

check_letter_jump() {
  local before
  if ! gfx_can_hold; then
    skip "letter jump: this Android has no 'input keyevent --duration', hold in a game list by hand"
    return 0
  fi
  read_focus || { fail "letter jump: could not read focus"; return 1; }
  before="$FOCUSED_NOW"
  gfx_guard "$NEXT_KEY" || return 1
  sh_dev input -d 0 keyevent --duration 2500 "$NEXT_KEY" >/dev/null
  KEYS_SENT=1
  pause 1.5
  read_focus || { fail "letter jump: could not read focus"; return 1; }
  if [ "$(first_letter "$FOCUSED_NOW")" != "$(first_letter "$before")" ]; then
    pass "a hold jumped from '$before' to '$FOCUSED_NOW'"
  else
    fail "a hold stayed on letter $(first_letter "$before") ('$before' to '$FOCUSED_NOW', is the list sorted by name?)"
  fi
}

check_games_and_back() {
  local system
  section "Game list, letter jump and back"
  read_focus || { fail "could not read Systems focus"; return 1; }
  system="$FOCUSED_NOW"
  open_focused_system || return 1
  read_focus || { fail "game list did not show"; return 1; }
  [ "$FOCUSED_NOW" != "$system" ] && pass "A opened '$system' ('$FOCUSED_NOW' focused)" || fail "A did not open '$system'"
  check_letter_jump
  close_system || return 1
  pause 1
  read_focus || { fail "B: could not read focus"; return 1; }
  if [ "$FOCUSED_NOW" = "$system" ]; then pass "B came back to '$system'"; else fail "B landed on '$FOCUSED_NOW', not '$system'"; fi
}

check_restart() {
  section "Restart keeps the layout"
  stop_app
  open_systems || return 1
  START_PID="$(sh_dev pidof "$PKG")"
  if [ "$(active_layout)" = "$LAYOUT_ID" ]; then pass "$LAYOUT_ID still active after a restart"; else fail "after a restart the layout is '$(active_layout)'"; fi
  read_focus && [ -n "$FOCUSED_NOW" ] && pass "Systems has focus after a restart ('$FOCUSED_NOW')" || fail "nothing focused after a restart"
}

check_backup() {
  local saved
  section "Backup round trip"
  [ "$SKIP_BACKUP" = 0 ] || { skip "backup round trip (--skip-backup)"; return 0; }
  save_app_data || { fail "could not copy the app's data, backup round trip not run"; return 1; }
  pass "app data copied to $DATA_DIR/original-data.tar"
  backup_hook export --es file layout.json || return 1
  pull_backup_file layout.json || { fail "could not read the export"; return 1; }
  saved="$(backup_eval "$DATA_DIR/layout.json" "$LAYOUT_BACKUP_EXPR")"
  if [ "$saved" = "$LAYOUT_ID" ]; then pass "export carries $LAYOUT_ID"; else fail "export has '$saved' at $LAYOUT_BACKUP_EXPR, wanted $LAYOUT_ID"; fi
  select_other_layout || { fail "could not switch layouts before the restore"; return 1; }
  backup_hook restore --es file layout.json || return 1
  stop_app
  if [ "$(active_layout)" = "$LAYOUT_ID" ]; then pass "restore brought $LAYOUT_ID back"; else fail "after the restore the layout is '$(active_layout)'"; fi
  put_app_data_back
  select_layout || { fail "could not select $LAYOUT_ID again after the round trip"; return 1; }
  open_systems || return 1
  START_PID="$(sh_dev pidof "$PKG")"
}

check_idle() {
  local prefix="$OUT_DIR/$LAYOUT_ID-stage" result
  section "Idle frames"
  pause 2
  shot_idle "$STAGE_PHYSICAL" "$prefix" && shot "$STAGE_PHYSICAL" "$prefix-after.png" \
    || { fail "could not capture Stage"; return 1; }
  if python3 -I -c 'import PIL' 2>/dev/null; then
    result="$(frame_changes "$prefix")"
    echo "  info  idle Stage: $result"
  fi
  pass "idle frames saved as $prefix-idle*.png"
}

check_jank() {
  [ "$SKIP_JANK" = 0 ] || { skip "jank sweeps (--skip-jank)"; return 0; }
  jank_sweeps "$LAYOUT_ID"
  compare_baseline "$BASELINE_FILE"
}

run_layout() {
  check_selected || return 0
  check_dpad_sweep
  [ "$ABORTED" = 0 ] || return 0
  check_games_and_back
  [ "$ABORTED" = 0 ] || return 0
  check_restart
  check_backup
  [ "$ABORTED" = 0 ] || return 0
  check_idle
  check_jank
}

main_layout() {
  parse_layout_args "$@"
  [ -n "$OUT_DIR" ] || OUT_DIR="$(mktemp -d -t "jarnfe-$SCRIPT_NAME")"
  mkdir -p "$OUT_DIR"
  DATA_DIR="$HOME/jarnfe-verify-backups/$SCRIPT_NAME-$(date +%Y%m%d-%H%M%S)"
  UI_XML="$OUT_DIR/ui.xml"
  select_device
  [ -z "$INSTALL_APK" ] || install_if_changed "$INSTALL_APK" || exit 2
  trap restore_layout EXIT
  trap 'restore_layout; exit 130' INT TERM
  preflight_layout || { echo "Preflight failed, nothing was changed." >&2; exit 2; }
  save_focus_state
  run_layout
  check_no_crashes
  restore_layout
  check_lock_unchanged
  section "For a human"
  echo "  look  $OUT_DIR/$LAYOUT_ID-stage-idle1.png: the layout at rest, focus ring and spacing as designed"
  echo "  feel  scroll and hold in $LAYOUT_ID on both screens, nothing should hitch"
  summary
}

main_layout "$@"
