#!/usr/bin/env bash
# With --allow-app-focus-sync the app's own Follow sync may rewrite screen_focus_lock while Jarn FE
# restarts. These record screen_focus_lock and the app's Focus Lock mode first and put both back.
# Callers source prefs.sh and run restore_focus_state from their exit trap, after the app's last
# restart, so the sync that restart triggers cannot undo it.

FOCUS_PREFS=focus_lock_prefs
FOCUS_MODE_KEY=focus_lock_mode
FOCUS_SAVED=0 SAVED_LOCK="" SAVED_MODE=""

focus_mode() { read_prefs "$FOCUS_PREFS" | parse_pref "$FOCUS_MODE_KEY"; }

save_focus_state() {
  [ "$ALLOW_SYNC" = 1 ] && [ "$FOCUS_SAVED" = 0 ] || return 0
  SAVED_LOCK="$(focus_lock_value)" SAVED_MODE="$(focus_mode)"
  FOCUS_SAVED=1
  echo "  info  recorded screen_focus_lock=${SAVED_LOCK:-unset}, Focus Lock mode ${SAVED_MODE:-unset (Follow)}"
}

restore_focus_state() {
  local now
  [ "$FOCUS_SAVED" = 1 ] || return 0
  FOCUS_SAVED=0
  pause 4
  if [ "$(focus_mode)" != "$SAVED_MODE" ]; then
    LOOK_PREFS="$FOCUS_PREFS" write_string "$FOCUS_MODE_KEY" "$SAVED_MODE" \
      && echo "  info  Focus Lock mode put back to ${SAVED_MODE:-unset}" \
      || echo "  WARN  could not put Focus Lock mode back to ${SAVED_MODE:-unset}"
    sh_dev am start --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
    pause 4
  fi
  now="$(focus_lock_value)"
  case "$SAVED_LOCK" in ""|null) return 0 ;; esac
  [ "$now" != "$SAVED_LOCK" ] || return 0
  sh_dev settings put system screen_focus_lock "$SAVED_LOCK" >/dev/null
  if [ "$(focus_lock_value)" = "$SAVED_LOCK" ]; then
    echo "  info  screen_focus_lock put back from $now to $SAVED_LOCK"
  else
    echo "  WARN  could not put screen_focus_lock back to $SAVED_LOCK (now $(focus_lock_value))"
  fi
}
