#!/usr/bin/env bash
# #664: janky frames while browsing, with Carousel as the baseline the new layouts are held to.
#
#   scripts/jarnfe-verify/verify-664-jank.sh --baseline|--self-test [options]
#
#   --baseline              Measure Carousel on this device and write the baseline file.
#   --self-test             Check the gfxinfo parsing on the committed fixtures. No device needed.
#   --file PATH             Baseline file (default: scripts/jarnfe-verify/jank-baseline.txt).
#   --presses N             Taps each way per sweep (default 30, or JARNFE_GFX_PRESSES).
#   --threshold PCT         Janky percent that fails a sweep (default 5, or JARNFE_GFX_THRESHOLD).
#   --hold                  Run the hold sweeps even without 'input keyevent --duration' (fast taps).
#   --install APK           adb install -r this APK first, skipped when the device already has it.
#   --out DIR               Where gfxinfo dumps and logs go (default: a new temp folder).
#   --allow-app-focus-sync  Run even if the app's Focus Lock mode could rewrite screen_focus_lock
#                           when Jarn FE restarts. screen_focus_lock and the Focus Lock mode are
#                           recorded first and put back on exit.
#
# Debug builds only (run-as). With Jarn FE stopped, systems and games are set to Carousel and the
# active Jarn theme is cleared (all three put back on exit). Stage opens on Systems and four sweeps
# run, each from a gfxinfo reset: 30 taps right and 30 back, then a hold right and back, on
# Systems and again inside the focused system's games. A is pressed only after a fresh dump shows
# a system from the library database focused. B goes back.
#
# A sweep's verdict uses the Stage window's own frames from `framestats`, since Stage and Deck share
# a process. Process totals (both screens) are printed next to it. Run it on the Thor with the
# device idle and charging, and commit the baseline file it writes.
#
# Safety: never uninstalls, clears data or launches a game. Writes screen_focus_lock only to put
# it back after --allow-app-focus-sync.
#
# Exit codes: 0 no failures, 1 at least one failure (Carousel itself over budget), 2 could not run.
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

INSTALL_APK="" MODE="" BASELINE_FILE="$VERIFY_DIR/jank-baseline.txt"

usage_664() { sed -n '2,31p' "$VERIFY_DIR/verify-664-jank.sh" | sed 's/^# \{0,1\}//'; }

parse_664_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --baseline) MODE=baseline ;;
      --self-test) MODE=self-test ;;
      --file) BASELINE_FILE="${2:?--file needs a path}"; shift ;;
      --presses) GFX_PRESSES="${2:?--presses needs a number}"; shift ;;
      --threshold) GFX_THRESHOLD="${2:?--threshold needs a percent}"; shift ;;
      --hold) GFX_FORCE_HOLD=1 ;;
      --install) INSTALL_APK="${2:?--install needs a path}"; shift ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      -h|--help) usage_664; exit 0 ;;
      *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
  done
  [ -n "$MODE" ] || { echo "pass --baseline or --self-test" >&2; exit 2; }
}

preflight_664() {
  section "Preflight"
  [ "$PKG" != "$RELEASE_PKG" ] || { echo "debug builds only, $PKG is the release package" >&2; return 1; }
  text_matches "$(sh_dev pm path "$PKG")" '^package:' || { echo "$PKG is not installed" >&2; return 1; }
  read_prefs "$LOOK_PREFS" >/dev/null || { echo "run-as is unavailable for $PKG, debug builds only" >&2; return 1; }
  read_roles
  read_focus_lock_gate
  [ "$HANDOFF_OK" = 1 ] || { echo "Not running: $HANDOFF_REASON" >&2; return 1; }
  LOG_START="$(sh_dev date +%s).000"
  echo "  info  $PKG, Stage on display $STAGE_DISPLAY, $GFX_PRESSES taps each way, budget under $GFX_THRESHOLD%"
  echo "  info  output in $OUT_DIR"
}

restore_664() {
  close_system || true
  restore_views
  restore_focus_state
}

run_baseline() {
  set_views carousel carousel "" || { fail "could not set Carousel for systems and games"; return 1; }
  jank_sweeps carousel || return 1
  write_baseline "$BASELINE_FILE"
}

main_664() {
  parse_664_args "$@"
  [ -n "$OUT_DIR" ] || OUT_DIR="$(mktemp -d -t jarnfe-verify-664)"
  mkdir -p "$OUT_DIR"
  if [ "$MODE" = self-test ]; then
    gfx_self_test "$VERIFY_DIR/test/gfxinfo"
    exit $?
  fi
  UI_XML="$OUT_DIR/ui.xml"
  select_device
  [ -z "$INSTALL_APK" ] || install_if_changed "$INSTALL_APK" || exit 2
  trap restore_664 EXIT
  trap 'restore_664; exit 130' INT TERM
  preflight_664 || { echo "Preflight failed, nothing was changed." >&2; exit 2; }
  save_focus_state
  run_baseline
  check_no_crashes
  restore_664
  check_lock_unchanged
  summary
}

main_664 "$@"
