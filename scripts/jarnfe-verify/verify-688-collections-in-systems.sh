#!/usr/bin/env bash
# #688: "Show collections in Systems", its saved pref, its backup round trip, and the Systems tab, on a debug build.
#
#   scripts/jarnfe-verify/verify-688-collections-in-systems.sh [options]
#
#   --ui                    Also drive the Systems tab: collections after the systems with the
#                           setting on, none with it off, A opens one, B comes back to it, Select
#                           opens its Manage sheet. Needs at least one collection on the device.
#   --allow-app-focus-sync  With --ui, run even if the app's Focus Lock mode could rewrite
#                           screen_focus_lock. Never written here.
#   --out DIR               Where the data copy, exports, dumps and screenshots go (default: a new
#                           timestamped folder under ~/jarnfe-verify-backups, outside the repo).
#   --keep-data             Leave the device as the test left it instead of putting the original data back.
#
# Debug builds only (run-as, and the debug-only BackupVerifyReceiver). In order:
#   1. Stops the app and copies its prefs, databases and files to the Mac.
#   2. With collections_in_systems removed, exports and checks the backup carries
#      collectionsInSystems false (default off).
#   3. Writes collections_in_systems=true, exports, checks collectionsInSystems true at v93+, writes
#      false, restores that export and checks the pref is true again.
#   4. Restores a v92 copy with collectionsInSystems removed and checks the pref is unchanged.
#   5. With --ui and the setting on: Down and Right to the end of the Systems tab lands on the last
#      collection (by the player's order); A opens it (the list title shows its name); B returns
#      focus to its tile; Select opens its Manage sheet ("Rename" shows) and B closes it.
#   6. With --ui and the setting off: the end of the Systems tab is a system, never a collection.
#   7. Stops the app and puts the original data back.
# Not covered (needs eyes): the badge and art on each layout, Now on the top screen, Lanes and
# ES-DE layouts showing the settings note.
#
# Safety: never uninstalls. A is pressed only on a tile whose label is a collection name read
# from the library database, so it opens a list and never launches. Select only opens the sheet.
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
PREF_KEY=collections_in_systems
DB_NAME=jarngreipr_library
MIN_VERSION=93
KEY_SELECT=109
END_PRESSES=40
LIBRARY_TAB=Favorites
MAX_BACKS=3
RECEIVER="$PKG/jr.brian.home.debug.BackupVerifyReceiver"
ACTION_PREFIX="jr.brian.home.debug.backup."
WORK="files/backup-verify"
INCLUDE_STOPPED=0x00000020
UI=0 KEEP_DATA=0 SAVED=0 DATA_BACK=0 LOCK_BACK=0 ORIG_LOCK=""

usage_688() { sed -n '2,33p' "$VERIFY_DIR/verify-688-collections-in-systems.sh" | sed 's/^# \{0,1\}//'; }

parse_688_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --ui) UI=1 ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      --keep-data) KEEP_DATA=1 ;;
      -h|--help) usage_688; exit 0 ;;
      *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
  done
  [ -n "$OUT_DIR" ] || OUT_DIR="$HOME/jarnfe-verify-backups/collections-in-systems-688-$(date +%Y%m%d-%H%M%S)"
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

json_eval() { python3 -I -c 'import json,sys; c=json.load(open(sys.argv[1])); print(eval(sys.argv[2]))' "$1" "$2"; }

exported_value() { json_eval "$OUT_DIR/$1" "(c['feature'].get('jarnDisplay') or {}).get('collectionsInSystems')"; }

expect() {
  local label="$1" want="$2" got="$3"
  if [ "$got" = "$want" ]; then pass "$label is $want"; else fail "$label is ${got:-unset}, wanted $want"; fi
}

set_pref() {
  write_bool "$PREF_KEY" "$1" || { fail "could not write $PREF_KEY=${1:-removed}"; return 1; }
}

check_default_export() {
  section "Default is off"
  set_pref "" || return
  hook export --es file default.json && pull_work_file default.json || { fail "could not export"; return; }
  expect "exported collectionsInSystems with no saved pref" False "$(exported_value default.json)"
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
  expect "exported collectionsInSystems" True "$(exported_value on.json)"
  set_pref false || return
  hook restore --es file on.json || return
  stop_app
  expect "$PREF_KEY after restoring the on backup" true "$(look_pref "$PREF_KEY")"
}

check_old_backup() {
  section "A v92 backup leaves the setting alone"
  [ -s "$OUT_DIR/on.json" ] || { skip "no export to build the v92 fixture from"; return; }
  python3 -I -c '
import json, sys
c = json.load(open(sys.argv[1]))
c["version"] = 92
(c["feature"].get("jarnDisplay") or {}).pop("collectionsInSystems", None)
json.dump(c, open(sys.argv[2], "w"), indent=2)
' "$OUT_DIR/on.json" "$OUT_DIR/v92.json" || { fail "could not build the v92 fixture"; return; }
  push_work_file v92.json
  set_pref false || return
  hook restore --es file v92.json || return
  stop_app
  expect "$PREF_KEY after restoring a v92 backup" false "$(look_pref "$PREF_KEY")"
}

# The player's collection names in their order, from a copy of the library database.
collection_names() {
  local dir="$OUT_DIR/db" part
  mkdir -p "$dir"
  for part in "" -wal -shm; do
    adb exec-out run-as "$PKG" cat "databases/$DB_NAME$part" >"$dir/$DB_NAME$part" 2>/dev/null || rm -f "$dir/$DB_NAME$part"
  done
  python3 -I -c '
import sqlite3, sys
for (name,) in sqlite3.connect(sys.argv[1]).execute("select name from collections order by position, id"):
    print(name)
' "$dir/$DB_NAME" 2>/dev/null
}

record_focus_lock() {
  ORIG_LOCK="$(focus_lock_value)"
  echo "  info  screen_focus_lock ${ORIG_LOCK:-unset}"
}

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
  put_data_back
  restore_focus_lock
}

deck_shows_settings() { ui_wait_role deck && [ -n "$(ui_selected "${SETTINGS_TABS[@]}")" ]; }

# Settings can reopen on the Deck, with only its Live preview on top, and only B on the Deck closes
# it. The Deck is made active first, since key presses go to whichever screen is active.
leave_deck_settings() {
  local i
  activate_display "$DECK_DISPLAY" || return 1
  for ((i = 0; i < MAX_BACKS; i++)); do
    deck_shows_settings || return 0
    key "$KEY_B" || return 1
    pause 1.5
  done
  ! deck_shows_settings
}

# The app reopens on the screen it was left on, so B backs out of Settings or an open list, on the
# Deck first and then on Stage.
leave_to_library() {
  local i
  leave_deck_settings || { fail "Settings on the Deck did not close after $MAX_BACKS presses of B"; return 1; }
  activate_display "$STAGE_DISPLAY" || return 1
  for ((i = 0; i < MAX_BACKS; i++)); do
    ui_wait_role stage || return 1
    ui_has "$LIBRARY_TAB" && return 0
    key "$KEY_B" || return 1
    pause 1.5
  done
  ui_wait_role stage && ui_has "$LIBRARY_TAB"
}

start_on_systems() {
  stop_app
  sh_dev am start -W --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
  pause 7
  wait_top_display "$STAGE_DISPLAY" || activate_display "$STAGE_DISPLAY"
  ui_wait_role stage || { fail "Stage did not show"; return 1; }
  leave_to_library || { fail "Stage is not on the Library after $MAX_BACKS presses of B"; return 1; }
  step_to_tab 0 "${#LIBRARY_TABS[@]}" "$STAGE_DISPLAY" || return 1
  activate_display "$STAGE_DISPLAY"
}

# Down then Right until the last tile of the Systems tab has focus. Prints its label.
go_to_last_tile() {
  press_times "$KEY_DOWN" "$END_PRESSES" && press_times "$KEY_RIGHT" "$END_PRESSES" || return 1
  ui_wait_role stage || return 1
  focused_label
}

is_collection_name() {
  local name
  while IFS= read -r name; do
    [ -n "$name" ] && [ "$1" = "$name" ] && return 0
  done <<<"$NAMES"
  return 1
}

check_setting_on() {
  section "Setting on: collections follow the systems"
  set_pref true || return
  start_on_systems || return
  local last want
  want="$(tail -n 1 <<<"$NAMES")"
  last="$(go_to_last_tile)" || { fail "could not reach the end of the Systems tab"; return; }
  shot "$STAGE_PHYSICAL" "$OUT_DIR/systems-end-on.png" || true
  if [ "$last" != "$want" ]; then
    fail "the last Systems tile is '${last:-none}', wanted the last collection '$want' (a Lanes or ES-DE layout leaves collections out)"
    return
  fi
  pass "the last Systems tile is the last collection, '$want'"
  is_collection_name "$(focused_label)" || { fail "focus is not on a collection, A is not pressed"; return; }
  EXTRA_KEYS="$KEY_A $KEY_SELECT"
  key "$KEY_A" || { EXTRA_KEYS=""; return; }
  pause 2
  ui_wait_role stage
  if text_has "$(cat "$UI_XML")" "$want"; then
    pass "A opened '$want' (its title shows)"
  else
    fail "A on '$want' did not show its list"
  fi
  shot "$STAGE_PHYSICAL" "$OUT_DIR/collection-open.png" || true
  key "$KEY_B" || { EXTRA_KEYS=""; return; }
  pause 2
  ui_wait_role stage
  expect "focus after B" "$want" "$(focused_label)"
  key "$KEY_SELECT" || { EXTRA_KEYS=""; return; }
  pause 1.5
  ui_dump
  if text_has "$(cat "$UI_XML")" "Rename"; then
    pass "Select opened the Manage sheet"
    shot "$STAGE_PHYSICAL" "$OUT_DIR/manage-sheet.png" || true
    key "$KEY_B"
    pause 1.5
    ui_wait_role stage
    expect "focus after closing the sheet" "$want" "$(focused_label)"
  else
    fail "Select on '$want' did not open the Manage sheet"
  fi
  EXTRA_KEYS=""
}

check_setting_off() {
  section "Setting off: only systems"
  set_pref false || return
  start_on_systems || return
  local last
  last="$(go_to_last_tile)" || { fail "could not reach the end of the Systems tab"; return; }
  shot "$STAGE_PHYSICAL" "$OUT_DIR/systems-end-off.png" || true
  if is_collection_name "$last"; then
    fail "the last Systems tile is the collection '$last' with the setting off"
  else
    pass "the last Systems tile is '${last:-unknown}', not a collection"
  fi
}

check_ui() {
  [ "$UI" = 1 ] || return 0
  section "Systems tab"
  NAMES="$(collection_names)"
  [ -n "$NAMES" ] || { skip "no collections on this device, make one and run again"; return; }
  read_roles
  read_focus_lock_gate
  need_handoff "Systems tab collections" || return
  check_setting_on
  check_setting_off
}

main_688() {
  parse_688_args "$@"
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

main_688 "$@"
