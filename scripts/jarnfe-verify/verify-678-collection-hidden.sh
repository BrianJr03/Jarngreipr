#!/usr/bin/env bash
# #678: a collection's hidden members can be shown in that collection only.
#
#   scripts/jarnfe-verify/verify-678-collection-hidden.sh [options]
#
#   --install APK           Install this APK first (adb install -r, never uninstalls).
#   --collection-id ID      Use this collection. Default: the first, in Library order, that lists
#                           something today. One holding both an app and a game covers both kinds.
#   --out DIR               Where screenshots, dumps and backups go (default: a new temp folder).
#   --allow-app-focus-sync  Run even if the app's Focus Lock mode could rewrite screen_focus_lock
#                           when Jarn FE restarts. It is recorded first and put back on exit.
#
# Debug builds only (run-as). With the app stopped it backs up the library database and the
# app_visibility_prefs and esde_prefs files, then hides every member of the collection: its apps
# on Classic's pages (hidden_apps_0..9) and its games in Jarn (esde_prefs hidden_games).
#   1. Opening the collection shows "Everything here is hidden" and "Hidden items (N)".
#   2. A on that button opens the sheet, and A on each row marks it Show in this collection.
#   3. The database marks all N members, the collection lists them again, and Classic's hidden apps
#      and Jarn's hidden games are exactly as the script left them (still hidden everywhere else).
# Every step is framed (678-*.png) and dumped (678-*-ui.xml).
# On exit the database and both prefs files are put back byte for byte, with the app stopped.
#
# Safety: never uninstalls, clears data or launches a game or an app. A is pressed only on the
# Collections grid, the Hidden items button and the Hidden items rows.
#
# Exit codes: 0 no failures, 1 at least one failure, 2 could not run.
set -uo pipefail

VERIFY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=run.sh
source "$VERIFY_DIR/run.sh"

KEY_A=96
QUERY="$LIB_DIR/collectionquery.py"
VIS_PREFS=app_visibility_prefs
ESDE_PREFS=esde_prefs
LIBRARY_DB=jarngreipr_library
DB_FILES="$LIBRARY_DB $LIBRARY_DB-wal $LIBRARY_DB-shm"
MAX_PAGES=10
ALL_TABS=5
COLLECTIONS_TAB=4
HIDDEN_TITLE="Everything here is hidden"
INSTALL_APK="" COLLECTION_ID="" COLLECTION_INDEX="" COLLECTION_NAME="" PACKAGES="" GAME_KEYS=""
HIDDEN_TOTAL=0 BACKUP_DIR="" CHANGED=0 RESTORED_678=0 ORIG_LOCK=""

usage_678() { sed -n '2,27p' "$VERIFY_DIR/verify-678-collection-hidden.sh" | sed 's/^# \{0,1\}//'; }

parse_678_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --install) INSTALL_APK="${2:?--install needs a path}"; shift ;;
      --collection-id) COLLECTION_ID="${2:?--collection-id needs an id}"; shift ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      -h|--help) usage_678; exit 0 ;;
      *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
  done
}

install_if_asked() {
  [ -n "$INSTALL_APK" ] || return 0
  [ -f "$INSTALL_APK" ] || { echo "no such APK: $INSTALL_APK" >&2; exit 2; }
  adb install -r "$INSTALL_APK" || { echo "adb install failed (signature mismatch? not uninstalling)" >&2; exit 2; }
}

# Copies app file $1 (relative to its data folder) to $2. Fails when it isn't there.
pull_app_file() {
  adb exec-out run-as "$PKG" cat "$1" >"$2" 2>/dev/null && [ -s "$2" ]
}

push_app_file() {
  adb shell "run-as $PKG sh -c 'cat > $2'" <"$1"
}

# With the app stopped: the database and both prefs files, as they are.
back_up() {
  local name
  BACKUP_DIR="$OUT_DIR/backup"
  mkdir -p "$BACKUP_DIR"
  sh_dev am force-stop "$PKG" >/dev/null
  for name in $DB_FILES; do pull_app_file "databases/$name" "$BACKUP_DIR/$name" || rm -f "$BACKUP_DIR/$name"; done
  for name in "$VIS_PREFS" "$ESDE_PREFS"; do
    pull_app_file "shared_prefs/$name.xml" "$BACKUP_DIR/$name.xml" || rm -f "$BACKUP_DIR/$name.xml"
  done
  [ -f "$BACKUP_DIR/$LIBRARY_DB" ]
}

restore_backup() {
  local name
  sh_dev am force-stop "$PKG" >/dev/null
  for name in $DB_FILES; do
    if [ -f "$BACKUP_DIR/$name" ]; then push_app_file "$BACKUP_DIR/$name" "databases/$name" || return 1
    else sh_dev run-as "$PKG" rm -f "databases/$name" >/dev/null; fi
  done
  for name in "$VIS_PREFS" "$ESDE_PREFS"; do
    if [ -f "$BACKUP_DIR/$name.xml" ]; then push_app_file "$BACKUP_DIR/$name.xml" "shared_prefs/$name.xml" || return 1
    else sh_dev run-as "$PKG" rm -f "shared_prefs/$name.xml" >/dev/null; fi
  done
}

# A fresh copy of the live database, read locally. The app is stopped first so the WAL is settled.
current_db() {
  local dir="$OUT_DIR/db-$1" name
  mkdir -p "$dir"
  sh_dev am force-stop "$PKG" >/dev/null
  for name in $DB_FILES; do pull_app_file "databases/$name" "$dir/$name" || rm -f "$dir/$name"; done
  printf '%s\n' "$dir/$LIBRARY_DB"
}

installed_only() {
  local pkg out=""
  for pkg in ${1//,/ }; do
    text_matches "$(sh_dev pm path "$pkg")" '^package:' && out="${out:+$out,}$pkg"
  done
  printf '%s' "$out"
}

pick_collection() {
  local line
  line="$(python3 -I "$QUERY" pick "$BACKUP_DIR/$LIBRARY_DB" "$COLLECTION_ID")" || {
    echo "no collection lists anything today${COLLECTION_ID:+ (asked for id $COLLECTION_ID)}." >&2
    return 1
  }
  IFS='|' read -r COLLECTION_INDEX COLLECTION_ID COLLECTION_NAME PACKAGES GAME_KEYS <<<"$line"
  PACKAGES="$(installed_only "$PACKAGES")"
  local games=0 apps=0
  [ -n "$GAME_KEYS" ] && games=$(($(tr -cd '|' <<<"$GAME_KEYS" | wc -c) + 1))
  [ -n "$PACKAGES" ] && apps=$(($(tr -cd ',' <<<"$PACKAGES" | wc -c) + 1))
  HIDDEN_TOTAL=$((games + apps))
  [ "$HIDDEN_TOTAL" -gt 0 ] || { echo "collection $COLLECTION_ID lists nothing installed" >&2; return 1; }
  echo "  info  collection $COLLECTION_ID '$COLLECTION_NAME' (position $COLLECTION_INDEX): $apps apps, $games games"
  [ "$apps" -gt 0 ] && [ "$games" -gt 0 ] || echo "  WARN  only one kind of member, the other kind is not covered"
}

# Prefs file $1, rewritten by collectionquery command $2 with arguments after it. App stopped.
rewrite_prefs() {
  local file="$1" xml
  shift
  xml="$(read_prefs "$file" | python3 -I "$QUERY" "$@")" || return 1
  printf '%s\n' "$xml" | adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat > shared_prefs/$file.xml'"
}

hide_everything() {
  section "Hide every member of '$COLLECTION_NAME'"
  CHANGED=1
  sh_dev am force-stop "$PKG" >/dev/null
  if [ -n "$PACKAGES" ]; then
    rewrite_prefs "$VIS_PREFS" hide-apps "$PACKAGES" "$MAX_PAGES" || { fail "could not hide $PACKAGES"; return 1; }
    echo "  info  hid on Classic: $PACKAGES"
  fi
  if [ -n "$GAME_KEYS" ]; then
    rewrite_prefs "$ESDE_PREFS" hide-games "$GAME_KEYS" || { fail "could not hide the games"; return 1; }
    echo "  info  hid in Jarn: ${GAME_KEYS//|/, }"
  fi
}

open_collection() {
  sh_dev am start -W --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
  pause 7
  START_PID="$(sh_dev pidof "$PKG")"
  wait_top_display "$STAGE_DISPLAY" || activate_display "$STAGE_DISPLAY"
  step_to_tab "$COLLECTIONS_TAB" "$ALL_TABS" "$STAGE_DISPLAY" || return 1
  pause 1.5
  if ui_wait_role stage && [ "$(ui_selected Collections)" != Collections ]; then
    fail "the Collections tab is not selected (tabs reordered?)"
    return 1
  fi
  press_times "$KEY_LEFT" 20 && press_times "$KEY_UP" 20 || return 1
  press_a || return 1
  pause 1.5
  press_times "$KEY_R1" "$COLLECTION_INDEX" || return 1
  pause 1.5
}

press_a() {
  EXTRA_KEYS="$KEY_A"
  key "$KEY_A" || { EXTRA_KEYS=""; return 1; }
  EXTRA_KEYS=""
}

frame() {
  shot "$STAGE_PHYSICAL" "$OUT_DIR/678-$1.png" || true
  ui_wait_role stage >/dev/null && cp "$UI_XML" "$OUT_DIR/678-$1-ui.xml" 2>/dev/null
}

check_empty_state() {
  section "Everything hidden"
  open_collection || return 1
  frame all-hidden || { skip "the Stage UI can't be read, check 678-all-hidden.png by eye"; return 1; }
  if ui_has "$HIDDEN_TITLE"; then pass "the collection reads '$HIDDEN_TITLE'"
  else fail "'$HIDDEN_TITLE' is missing, see 678-all-hidden.png"; return 1; fi
  local button="Hidden items ($HIDDEN_TOTAL)" focused
  if ui_has "$button"; then pass "'$button' is offered"; else fail "'$button' is missing"; return 1; fi
  focused="$(ui_focused | awk -F' [|] ' '{ print $1 }')"
  if [ "$focused" = "$button" ]; then pass "focus is on '$button'"
  else fail "focus is on '${focused:-nothing}', wanted '$button'"; return 1; fi
}

check_show_here() {
  section "Show in this collection"
  press_a || return 1
  pause 1.2
  frame sheet || true
  ui_has "Hidden items" || { fail "the Hidden items sheet did not open, see 678-sheet.png"; return 1; }
  pass "the Hidden items sheet is open"
  local i
  for ((i = 0; i < HIDDEN_TOTAL; i++)); do
    press_a || return 1
    pause 1
  done
  pause 1
  frame shown
  if ui_has "$HIDDEN_TITLE"; then fail "the collection still reads '$HIDDEN_TITLE', see 678-shown.png"
  else pass "the collection lists its members again"; fi
}

check_saved() {
  section "Saved in the collection only"
  local db marked
  db="$(current_db after)"
  marked="$(python3 -I "$QUERY" marked "$db" "$COLLECTION_ID" | grep -c .)"
  if [ "$marked" = "$HIDDEN_TOTAL" ]; then pass "all $HIDDEN_TOTAL members are marked Show in this collection"
  else fail "$marked of $HIDDEN_TOTAL members are marked"; fi
  if [ -n "$PACKAGES" ]; then
    if read_prefs "$VIS_PREFS" | python3 -I "$QUERY" has-apps "$PACKAGES"; then pass "the apps are still hidden on Classic"
    else fail "an app is no longer hidden on Classic"; fi
  fi
  if [ -n "$GAME_KEYS" ]; then
    if read_prefs "$ESDE_PREFS" | python3 -I "$QUERY" has-games "$GAME_KEYS"; then pass "the games are still hidden in Jarn"
    else fail "a game is no longer hidden in Jarn"; fi
  fi
}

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

restore_678() {
  [ "$RESTORED_678" = 0 ] || return 0
  RESTORED_678=1
  section "Restore"
  if [ "$CHANGED" = 1 ]; then
    if restore_backup; then echo "  info  database, $VIS_PREFS and $ESDE_PREFS put back"
    else echo "  WARN  could not put everything back, the originals are in $BACKUP_DIR"; fi
    sh_dev am start --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
  fi
  restore_focus_lock
}

preflight_678() {
  section "Preflight"
  [ "$PKG" != "$RELEASE_PKG" ] || { echo "debug builds only, $PKG is the release package" >&2; return 1; }
  text_matches "$(sh_dev pm path "$PKG")" '^package:' || { echo "$PKG is not installed" >&2; return 1; }
  read_prefs "$VIS_PREFS" >/dev/null || { echo "run-as is unavailable for $PKG, debug builds only" >&2; return 1; }
  read_roles
  read_focus_lock_gate
  [ "$HANDOFF_OK" = 1 ] || { echo "Not running: $HANDOFF_REASON" >&2; return 1; }
  back_up || { echo "could not copy the library database" >&2; return 1; }
  pick_collection || return 1
  LOG_START="$(sh_dev date +%s).000"
  echo "  info  $PKG, Stage on display $STAGE_DISPLAY, output in $OUT_DIR"
}

main_678() {
  parse_678_args "$@"
  [ -n "$OUT_DIR" ] || OUT_DIR="$(mktemp -d -t jarnfe-verify-678)"
  mkdir -p "$OUT_DIR"
  UI_XML="$OUT_DIR/ui.xml"
  select_device
  install_if_asked
  ORIG_LOCK="$(focus_lock_value)"
  echo "  info  screen_focus_lock ${ORIG_LOCK:-unset}"
  trap restore_678 EXIT
  trap 'restore_678; exit 130' INT TERM
  preflight_678 || { echo "Preflight failed, nothing was changed." >&2; exit 2; }
  hide_everything && check_empty_state && check_show_here && check_saved
  check_no_crashes
  restore_678
  check_lock_unchanged
  summary
  echo "Screenshots: $OUT_DIR"
}

main_678 "$@"
