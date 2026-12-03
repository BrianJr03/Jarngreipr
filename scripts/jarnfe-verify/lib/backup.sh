#!/usr/bin/env bash
# Backup round trips through the debug-only BackupVerifyReceiver (src/debug, never in release
# builds), with the app's data copied to the Mac first and put back after. Callers set PKG and
# DATA_DIR (outside the repo, it holds personal data). Same steps as verify-374-375-backup.sh.

BACKUP_RECEIVER="jr.brian.home.debug.BackupVerifyReceiver"
BACKUP_ACTION_PREFIX="jr.brian.home.debug.backup."
BACKUP_WORK="files/backup-verify"
BACKUP_INCLUDE_STOPPED=0x00000020
DATA_SAVED=0 DATA_RESTORED=0

stop_app() { sh_dev am force-stop "$PKG" >/dev/null; pause 1; }

save_app_data() {
  mkdir -p "$DATA_DIR" || return 1
  stop_app
  adb exec-out run-as "$PKG" tar -cf - shared_prefs databases files 2>/dev/null >"$DATA_DIR/original-data.tar"
  tar -tf "$DATA_DIR/original-data.tar" 2>/dev/null | grep -q '^shared_prefs/' || return 1
  DATA_SAVED=1
}

put_app_data_back() {
  [ "$DATA_SAVED" = 1 ] && [ "$DATA_RESTORED" = 0 ] || return 0
  DATA_RESTORED=1
  stop_app
  sh_dev run-as "$PKG" rm -rf shared_prefs databases files >/dev/null
  adb exec-in run-as "$PKG" tar -xf - <"$DATA_DIR/original-data.tar" 2>/dev/null
  stop_app
  if text_has "$(sh_dev run-as "$PKG" ls shared_prefs)" ".xml"; then
    echo "  info  original data is back"
  else
    echo "  WARN  original data may not be back, restore it by hand from $DATA_DIR/original-data.tar"
  fi
}

# Sends action $1 to the debug receiver and waits for its done file. Extra args go to am broadcast.
backup_hook() {
  local action="$1" attempt result
  shift
  sh_dev run-as "$PKG" rm -f "$BACKUP_WORK/$action.done" >/dev/null
  sh_dev am broadcast -f "$BACKUP_INCLUDE_STOPPED" -a "$BACKUP_ACTION_PREFIX$action" \
    -n "$PKG/$BACKUP_RECEIVER" "$@" >/dev/null
  for attempt in $(seq 1 40); do
    result="$(sh_dev run-as "$PKG" cat "$BACKUP_WORK/$action.done")"
    case "$result" in
      ok) return 0 ;;
      "") pause 0.5 ;;
      *) fail "backup $action: $result"; return 1 ;;
    esac
  done
  fail "backup $action: no answer from the debug receiver"
  return 1
}

pull_backup_file() { sh_dev run-as "$PKG" cat "$BACKUP_WORK/$1" >"$DATA_DIR/$1"; [ -s "$DATA_DIR/$1" ]; }

# JSON file $1, python expression $2 over `c` (the config) -> prints the result, or nothing.
backup_eval() {
  python3 -I -c '
import json, sys
c = json.load(open(sys.argv[1]))
try:
    print(eval(sys.argv[2]))
except (KeyError, TypeError, IndexError):
    pass
' "$1" "$2"
}
