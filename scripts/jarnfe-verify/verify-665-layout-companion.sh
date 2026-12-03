#!/usr/bin/env bash
# #665: the Layout companion setting, its saved pref and its backup round trip, on a debug build.
#
#   scripts/jarnfe-verify/verify-665-layout-companion.sh [options]
#
#   --ui                    Also open Settings > Look on a running Jarn FE and check the
#                           Layout companion switch shows the saved value, on and off.
#   --allow-app-focus-sync  With --ui, run even if the app's Focus Lock mode could rewrite
#                           screen_focus_lock when Settings opens on the Deck. Never written here.
#   --out DIR               Where the data copy and exports go (default: a new timestamped folder
#                           under ~/jarnfe-verify-backups, outside the repo since it holds personal data).
#   --keep-data             Leave the device as the test left it instead of putting the original data back.
#
# Debug builds only (run-as, and the debug-only BackupVerifyReceiver). In order:
#   1. Stops the app and copies its prefs, databases and files to the Mac.
#   2. With layout_companion removed, exports and checks the backup carries layoutCompanion false
#      (default off).
#   3. Writes layout_companion=true, exports, and checks the backup carries layoutCompanion true at v89+.
#   4. Writes layout_companion=false, restores that export, and checks the pref is true again.
#   5. Restores a v88 copy of the export with layoutCompanion removed and checks the pref is unchanged.
# Not covered until a layout offers a companion: Now showing it in place of its own content.
#   6. With --ui, reads the switch in Settings > Look > Layout for both values (D-pad, L2/R2, Start,
#      B only). Down passes over the layout cards, which preview a look but never save one.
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
PREF_KEY=layout_companion
ROW_LABEL="Layout companion"
MIN_VERSION=89
RECEIVER="$PKG/jr.brian.home.debug.BackupVerifyReceiver"
ACTION_PREFIX="jr.brian.home.debug.backup."
WORK="files/backup-verify"
INCLUDE_STOPPED=0x00000020
UI=0 KEEP_DATA=0 SAVED=0 DATA_BACK=0 LOCK_BACK=0 ORIG_LOCK="" ORIG_LOCK_MODE=""

usage_665() { sed -n '2,31p' "$VERIFY_DIR/verify-665-layout-companion.sh" | sed 's/^# \{0,1\}//'; }

parse_665_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --ui) UI=1 ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      --keep-data) KEEP_DATA=1 ;;
      -h|--help) usage_665; exit 0 ;;
      *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
  done
  [ -n "$OUT_DIR" ] || OUT_DIR="$HOME/jarnfe-verify-backups/layout-companion-665-$(date +%Y%m%d-%H%M%S)"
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

exported_value() { json_eval "$OUT_DIR/$1" "(c['feature'].get('jarnDisplay') or {}).get('layoutCompanion')"; }

expect() {
  local label="$1" want="$2" got="$3"
  if [ "$got" = "$want" ]; then pass "$label is $want"; else fail "$label is ${got:-unset}, wanted $want"; fi
}

# Writes layout_companion as $1 (true, false, or empty to remove it) with the app stopped.
set_pref() {
  write_bool "$PREF_KEY" "$1" || { fail "could not write $PREF_KEY=${1:-removed}"; return 1; }
}

check_default_export() {
  section "Default is off"
  set_pref "" || return
  hook export --es file default.json && pull_work_file default.json || { fail "could not export"; return; }
  expect "exported layoutCompanion with no saved pref" False "$(exported_value default.json)"
}

check_round_trip() {
  section "Export and restore"
  set_pref true || return
  hook export --es file on.json && pull_work_file on.json || { fail "could not export"; return; }
  local version
  version="$(json_eval "$OUT_DIR/on.json" "c['version']")"
  if [ "${version:-0}" -ge "$MIN_VERSION" ] 2>/dev/null; then
    pass "export version $version is $MIN_VERSION or later"
  else
    fail "export version is ${version:-unset}, wanted $MIN_VERSION or later"
  fi
  expect "exported layoutCompanion" True "$(exported_value on.json)"
  set_pref false || return
  hook restore --es file on.json || return
  stop_app
  expect "$PREF_KEY after restoring the on backup" true "$(look_pref "$PREF_KEY")"
}

check_old_backup() {
  section "A v88 backup leaves Layout companion alone"
  [ -s "$OUT_DIR/on.json" ] || { skip "no export to build the v88 fixture from"; return; }
  python3 -I -c '
import json, sys
c = json.load(open(sys.argv[1]))
c["version"] = 88
(c["feature"].get("jarnDisplay") or {}).pop("layoutCompanion", None)
json.dump(c, open(sys.argv[2], "w"), indent=2)
' "$OUT_DIR/on.json" "$OUT_DIR/v88.json" || { fail "could not build the v88 fixture"; return; }
  push_work_file v88.json
  set_pref false || return
  hook restore --es file v88.json || return
  stop_app
  expect "$PREF_KEY after restoring a v88 backup" false "$(look_pref "$PREF_KEY")"
}

find_row() {
  local i
  for ((i = 0; i < MAX_ROWS; i++)); do
    key "$KEY_DOWN" || return 1
    ui_wait_role deck || continue
    [ "$(focused_label)" = "$ROW_LABEL" ] && return 0
  done
  return 1
}

record_focus_lock() {
  ORIG_LOCK="$(focus_lock_value)"
  ORIG_LOCK_MODE="$(read_prefs focus_lock_prefs | parse_pref focus_lock_mode)"
  echo "  info  screen_focus_lock ${ORIG_LOCK:-unset}, Focus Lock mode ${ORIG_LOCK_MODE:-Follow (default)}"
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

cleanup() {
  leave_settings_quiet >/dev/null 2>&1 || true
  put_data_back
  restore_focus_lock
}

# Starts Jarn FE with layout_companion=$1 saved and checks the switch reads the same.
check_switch_shows() {
  local want="$1"
  set_pref "$want" || return
  sh_dev am start -W --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
  pause 6
  jarn_is_focused || { skip "Jarn FE did not come to the front"; return; }
  if open_look_settings && find_row && ui_wait_role deck; then
    expect "Layout companion switch with $PREF_KEY=$want" "$want" "$(ui_checked)"
    shot "$DECK_PHYSICAL" "$OUT_DIR/layout-companion-$want.png" || true
  else
    fail "could not reach the Layout companion row in Settings > Look"
  fi
  leave_settings_quiet || true
}

check_ui() {
  [ "$UI" = 1 ] || return 0
  section "Settings > Look shows the saved value"
  read_roles
  read_focus_lock_gate
  need_handoff "Layout companion switch" || return
  check_switch_shows true
  check_switch_shows false
  local now
  now="$(focus_lock_value)"
  if [ "$now" = "$ORIG_LOCK" ]; then
    pass "screen_focus_lock unchanged during the UI checks (${now:-unset})"
  else
    skip "screen_focus_lock moved from ${ORIG_LOCK:-unset} to ${now:-unset} during the UI checks, it is put back on exit"
  fi
}

main_665() {
  parse_665_args "$@"
  select_device
  require_debug_build
  record_focus_lock
  trap cleanup EXIT
  trap 'cleanup; exit 130' INT TERM
  save_data
  check_default_export
  check_round_trip
  check_old_backup
  check_ui
  cleanup
  printf '\n%d passed, %d failed, %d skipped. Files: %s\n' "$PASS_COUNT" "$FAIL_COUNT" "$SKIP_COUNT" "$OUT_DIR"
  [ "$FAIL_COUNT" = 0 ]
}

main_665 "$@"
