#!/usr/bin/env bash
# #660: the Idle motion setting, its saved pref and its backup round trip, on a debug build.
#
#   scripts/jarnfe-verify/verify-660-idle-motion.sh [options]
#
#   --ui                    Also open Settings > Display on a running Jarn FE and check the
#                           Idle motion switch shows the saved value, on and off.
#   --allow-app-focus-sync  With --ui, run even if the app's Focus Lock mode could rewrite
#                           screen_focus_lock when Settings opens on the Deck. Never written here.
#   --out DIR               Where the data copy and exports go (default: a new timestamped folder
#                           under ~/jarnfe-verify-backups, outside the repo since it holds personal data).
#   --keep-data             Leave the device as the test left it instead of putting the original data back.
#
# Debug builds only (run-as, and the debug-only BackupVerifyReceiver). In order:
#   1. Stops the app and copies its prefs, databases and files to the Mac.
#   2. With idle_motion removed, exports and checks the backup carries idleMotion true (default on).
#   3. Writes idle_motion=false, exports, and checks the backup carries idleMotion false at v88+.
#   4. Writes idle_motion=true, restores that export, and checks the pref is false again.
#   5. Restores a v87 copy of the export with idleMotion removed and checks the pref is unchanged.
#   6. With --ui, reads the switch in Settings > Display for both values (D-pad, L2/R2, Start, B only),
#      then turns Reduce motion on and checks the row greys out, with a screenshot of each.
#   7. Stops the app and puts the original data back.
#
# Safety: never uninstalls or presses A, and only touches the debug package. Stopping the app
# restarts the launcher if it is the home app. screen_focus_lock and the app's Focus Lock mode are
# recorded first. The mode comes back with the data, and screen_focus_lock is written back on exit
# only if the run changed it.
#
# Exit codes: 0 no failures, 1 at least one failure, 2 could not run.
set -uo pipefail

VERIFY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=run.sh
source "$VERIFY_DIR/run.sh"
# shellcheck source=lib/jarnui.sh
source "$LIB_DIR/jarnui.sh"
# shellcheck source=lib/prefs.sh
source "$LIB_DIR/prefs.sh"

LOOK_PREFS=jarnfe_look_prefs
IDLE_KEY=idle_motion
IDLE_LABEL="Idle motion"
MIN_VERSION=88
RECEIVER="$PKG/jr.brian.home.debug.BackupVerifyReceiver"
ACTION_PREFIX="jr.brian.home.debug.backup."
WORK="files/backup-verify"
INCLUDE_STOPPED=0x00000020
REDUCED_KEY=reduced_motion
UI=0 KEEP_DATA=0 SAVED=0 DATA_BACK=0 LOCK_BACK=0 ORIG_LOCK="" ORIG_LOCK_MODE="" ORIG_REDUCED=""
ui_enabled() { python3 -I "$LIB_DIR/uiquery.py" "$UI_XML" enabled; }

usage_660() { sed -n '2,29p' "$VERIFY_DIR/verify-660-idle-motion.sh" | sed 's/^# \{0,1\}//'; }

parse_660_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --ui) UI=1 ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      --keep-data) KEEP_DATA=1 ;;
      -h|--help) usage_660; exit 0 ;;
      *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
  done
  [ -n "$OUT_DIR" ] || OUT_DIR="$HOME/jarnfe-verify-backups/idle-motion-660-$(date +%Y%m%d-%H%M%S)"
  mkdir -p "$OUT_DIR" || { echo "cannot create $OUT_DIR" >&2; exit 2; }
  UI_XML="$OUT_DIR/ui.xml"
}

require_debug_build() {
  text_matches "$(sh_dev pm path "$PKG")" '^package:' || { echo "$PKG is not installed" >&2; exit 2; }
  case "$(sh_dev run-as "$PKG" id)" in
    *uid=*) ;;
    *) echo "run-as $PKG is not allowed, so this is not a debuggable build" >&2; exit 2 ;;
  esac
  text_has "$(sh_dev dumpsys package "$PKG")" "BackupVerifyReceiver" || {
    echo "this build has no BackupVerifyReceiver, install a debug build with it" >&2
    exit 2
  }
}

stop_app() { sh_dev am force-stop "$PKG" >/dev/null; pause 1; }

save_data() {
  section "Saving the app's data"
  stop_app
  adb exec-out run-as "$PKG" tar -cf - shared_prefs databases files 2>/dev/null >"$OUT_DIR/original-data.tar"
  if tar -tf "$OUT_DIR/original-data.tar" 2>/dev/null | grep -q '^shared_prefs/'; then
    SAVED=1
    pass "copied prefs, databases and files to $OUT_DIR/original-data.tar"
  else
    fail "could not copy the app's data, stopping before anything changes"
    exit 1
  fi
}

put_data_back() {
  [ "$SAVED" = 1 ] && [ "$DATA_BACK" = 0 ] || return 0
  DATA_BACK=1
  if [ "$KEEP_DATA" = 1 ]; then
    skip "left the test data in place (--keep-data), original copy is $OUT_DIR/original-data.tar"
    return 0
  fi
  section "Putting the original data back"
  stop_app
  sh_dev run-as "$PKG" rm -rf shared_prefs databases files >/dev/null
  adb exec-in run-as "$PKG" tar -xf - <"$OUT_DIR/original-data.tar" 2>/dev/null
  stop_app
  if text_has "$(sh_dev run-as "$PKG" ls shared_prefs)" ".xml"; then
    pass "original data is back"
  else
    fail "original data may not be back, restore it by hand from $OUT_DIR/original-data.tar"
  fi
}

# Sends $1 to the debug receiver and waits for its done file. Extra args go to am broadcast.
hook() {
  local action="$1" attempt result
  shift
  sh_dev run-as "$PKG" rm -f "$WORK/$action.done" >/dev/null
  sh_dev am broadcast -f "$INCLUDE_STOPPED" -a "$ACTION_PREFIX$action" -n "$RECEIVER" "$@" >/dev/null
  for attempt in $(seq 1 40); do
    result="$(sh_dev run-as "$PKG" cat "$WORK/$action.done")"
    case "$result" in
      ok) return 0 ;;
      "") pause 0.5 ;;
      *) fail "$action: $result"; return 1 ;;
    esac
  done
  fail "$action: no answer from the debug receiver"
  return 1
}

pull_work_file() { sh_dev run-as "$PKG" cat "$WORK/$1" >"$OUT_DIR/$1"; [ -s "$OUT_DIR/$1" ]; }

push_work_file() { adb exec-in run-as "$PKG" sh -c "cat > $WORK/$1" <"$OUT_DIR/$1" 2>/dev/null; }

# JSON file $1, python expression $2 over `c` (the config) -> prints the result.
json_eval() { python3 -I -c 'import json,sys; c=json.load(open(sys.argv[1])); print(eval(sys.argv[2]))' "$1" "$2"; }

exported_idle() { json_eval "$OUT_DIR/$1" "(c['feature'].get('jarnDisplay') or {}).get('idleMotion')"; }

expect() {
  local label="$1" want="$2" got="$3"
  if [ "$got" = "$want" ]; then pass "$label is $want"; else fail "$label is ${got:-unset}, wanted $want"; fi
}

# Writes idle_motion as $1 (true, false, or empty to remove it) with the app stopped.
set_idle_pref() {
  write_bool "$IDLE_KEY" "$1" || { fail "could not write $IDLE_KEY=${1:-removed}"; return 1; }
}

check_default_export() {
  section "Default is on"
  set_idle_pref "" || return
  hook export --es file default.json && pull_work_file default.json || { fail "could not export"; return; }
  expect "exported idleMotion with no saved pref" True "$(exported_idle default.json)"
}

check_round_trip() {
  section "Export and restore"
  set_idle_pref false || return
  hook export --es file off.json && pull_work_file off.json || { fail "could not export"; return; }
  local version
  version="$(json_eval "$OUT_DIR/off.json" "c['version']")"
  if [ "${version:-0}" -ge "$MIN_VERSION" ] 2>/dev/null; then
    pass "export version $version is $MIN_VERSION or later"
  else
    fail "export version is ${version:-unset}, wanted $MIN_VERSION or later"
  fi
  expect "exported idleMotion" False "$(exported_idle off.json)"
  set_idle_pref true || return
  hook restore --es file off.json || return
  stop_app
  expect "$IDLE_KEY after restoring the off backup" false "$(look_pref "$IDLE_KEY")"
}

check_old_backup() {
  section "A v87 backup leaves Idle motion alone"
  [ -s "$OUT_DIR/off.json" ] || { skip "no export to build the v87 fixture from"; return; }
  python3 -I -c '
import json, sys
c = json.load(open(sys.argv[1]))
c["version"] = 87
(c["feature"].get("jarnDisplay") or {}).pop("idleMotion", None)
json.dump(c, open(sys.argv[2], "w"), indent=2)
' "$OUT_DIR/off.json" "$OUT_DIR/v87.json" || { fail "could not build the v87 fixture"; return; }
  push_work_file v87.json
  set_idle_pref true || return
  hook restore --es file v87.json || return
  stop_app
  expect "$IDLE_KEY after restoring a v87 backup" true "$(look_pref "$IDLE_KEY")"
}

# Settings > Display on the Deck. Reuses the Look route from jarnui.sh, one tab further.
open_display_settings() {
  ui_wait_role stage || return 1
  step_to_tab 0 "${#LIBRARY_TABS[@]}" "$STAGE_DISPLAY" || return 1
  settings_start_is_safe || { fail "Stage is not on Library, so Start is not pressed"; return 1; }
  key "$KEY_START" || return 1
  IN_SETTINGS=1
  ui_wait_role deck || { fail "Settings did not show on the Deck"; return 1; }
  tab_keys_for "$DECK_DISPLAY"
  press_times "$TAB_PREV" "$((${#SETTINGS_TABS[@]} - 1))" &&
    press_times "$TAB_NEXT" "$(index_of Display "${SETTINGS_TABS[@]}")" || return 1
  ui_dump
  [ "$(ui_selected "${SETTINGS_TABS[@]}")" = Display ] || { fail "could not step the Deck to Display"; return 1; }
}

find_idle_row() {
  local i
  for ((i = 0; i < MAX_ROWS; i++)); do
    key "$KEY_DOWN" || return 1
    ui_wait_role deck || continue
    [ "$(focused_label)" = "$IDLE_LABEL" ] && return 0
  done
  return 1
}

record_focus_lock() {
  ORIG_LOCK="$(focus_lock_value)"
  ORIG_LOCK_MODE="$(read_prefs focus_lock_prefs | parse_pref focus_lock_mode)"
  ORIG_REDUCED="$(look_pref "$REDUCED_KEY")"
  echo "  info  screen_focus_lock ${ORIG_LOCK:-unset}, Focus Lock mode ${ORIG_LOCK_MODE:-Follow (default)}, reduced_motion ${ORIG_REDUCED:-unset}"
}

# Puts screen_focus_lock back only if the run changed it. "null" means it was never set.
restore_focus_lock() {
  [ "$LOCK_BACK" = 0 ] || return 0
  LOCK_BACK=1
  local now
  now="$(focus_lock_value)"
  [ "$now" = "$ORIG_LOCK" ] && return 0
  case "$ORIG_LOCK" in
    ""|null) sh_dev settings delete system screen_focus_lock >/dev/null ;;
    *) sh_dev settings put system screen_focus_lock "$ORIG_LOCK" >/dev/null ;;
  esac
  expect "screen_focus_lock after putting it back" "${ORIG_LOCK:-unset}" "$(focus_lock_value)"
}

# Fatal exceptions and ANRs for the package since the run started. Runs before the data goes back.
check_crashes() {
  section "No crashes"
  local crash system escaped
  crash="$(sh_dev logcat -d -b crash -T "$LOG_START")"
  if text_has "$crash" "Process: $PKG,"; then
    fail "crash logged for $PKG"
    printf '%s\n' "$crash" >"$OUT_DIR/crash.log"
  else
    pass "no fatal exception"
  fi
  system="$(sh_dev logcat -d -b system -T "$LOG_START")"
  escaped="$(sed 's/\./\\./g' <<<"$PKG")"
  if text_matches "$system" "ANR in $escaped( |$)"; then fail "ANR logged for $PKG"; else pass "no ANR"; fi
}

cleanup() {
  leave_settings_quiet >/dev/null 2>&1 || true
  put_data_back
  restore_focus_lock
}

# Starts Jarn FE with idle_motion=$1 and reduced_motion=$2 saved, opens the Idle motion row and
# saves a screenshot named $3. Returns 1 when the row can't be reached.
open_idle_row_with() {
  set_idle_pref "$1" || return 1
  write_bool "$REDUCED_KEY" "$2" || { fail "could not write $REDUCED_KEY=${2:-removed}"; return 1; }
  sh_dev am start -W --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
  pause 6
  jarn_is_focused || { skip "Jarn FE did not come to the front"; return 1; }
  if open_display_settings && find_idle_row && ui_wait_role deck; then
    shot "$DECK_PHYSICAL" "$OUT_DIR/$3.png" || true
    return 0
  fi
  shot "$DECK_PHYSICAL" "$OUT_DIR/$3-missed.png" || true
  if [ -z "$(ui_focused)" ]; then
    skip "uiautomator could not read Settings focus, so the Idle motion row was not checked ($3)"
  else
    fail "could not reach the Idle motion row in Settings > Display (focus on: $(focused_label))"
  fi
  return 1
}

# Checks the switch shows idle_motion=$1 and is enabled while Reduce motion is off.
check_switch_shows() {
  local want="$1"
  if open_idle_row_with "$want" false "idle-motion-$want"; then
    expect "Idle motion switch with $IDLE_KEY=$want" "$want" "$(ui_checked)"
    expect "Idle motion row enabled with Reduce motion off" true "$(ui_enabled)"
  fi
  leave_settings_quiet || true
}

check_greyed_with_reduce_motion() {
  if open_idle_row_with true true "idle-motion-greyed"; then
    expect "Idle motion row enabled with Reduce motion on" false "$(ui_enabled)"
  fi
  leave_settings_quiet || true
  write_bool "$REDUCED_KEY" "$ORIG_REDUCED" || fail "could not put $REDUCED_KEY back to ${ORIG_REDUCED:-unset}"
  expect "$REDUCED_KEY put back" "${ORIG_REDUCED:-}" "$(look_pref "$REDUCED_KEY")"
}

check_ui() {
  [ "$UI" = 1 ] || return 0
  section "Settings > Display shows the saved value"
  read_roles
  read_focus_lock_gate
  need_handoff "Idle motion switch" || return
  check_switch_shows false
  check_switch_shows true
  check_greyed_with_reduce_motion
  local now
  now="$(focus_lock_value)"
  if [ "$now" = "$ORIG_LOCK" ]; then
    pass "screen_focus_lock unchanged during the UI checks (${now:-unset})"
  else
    skip "screen_focus_lock moved from ${ORIG_LOCK:-unset} to ${now:-unset} during the UI checks, it is put back on exit"
  fi
}

main_660() {
  parse_660_args "$@"
  select_device
  require_debug_build
  record_focus_lock
  LOG_START="$(sh_dev date +%s).000"
  trap cleanup EXIT
  trap 'cleanup; exit 130' INT TERM
  save_data
  check_default_export
  check_round_trip
  check_old_backup
  check_ui
  check_crashes
  cleanup
  printf '\n%d passed, %d failed, %d skipped. Files: %s\n' "$PASS_COUNT" "$FAIL_COUNT" "$SKIP_COUNT" "$OUT_DIR"
  [ "$FAIL_COUNT" = 0 ]
}

main_660 "$@"
