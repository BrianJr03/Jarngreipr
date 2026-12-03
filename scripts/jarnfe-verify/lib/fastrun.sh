#!/usr/bin/env bash
# Speed-ups for long device runs, sourced by gfx.sh after common.sh.
#
# Focus reads: on an animated Stage every uiautomator dump waits out "could not get idle state",
# and the retries in ui_dump and ui_wait_role turn that into minutes. ui_probe tries one dump with
# a short timeout; once it fails, ui_dump and ui_wait_role return "unreadable" at once for the
# rest of the run. Sourcing this wraps the common.sh helpers, so callers need no change. Set
# JARNFE_UI_PROBE=0 to keep the old behaviour.
#
# Installs: install_if_changed APK skips `adb install -r` when the device already has this exact
# APK, going by a marker written after the last install this helper made.

UI_PROBE_TIMEOUT="${JARNFE_UI_PROBE_TIMEOUT:-8}"
INSTALL_MARKER=/data/local/tmp/jarnfe-installed.sha
# Empty until probed, then 1 (readable) or 0 (unreadable). Probe in the main shell, not in $(...),
# or the answer is lost with the subshell.
UI_READABLE=""
[ "${JARNFE_UI_PROBE:-1}" = 1 ] || UI_READABLE=1

ui_probe() {
  [ -z "$UI_READABLE" ] || return 0
  if adb exec-out "timeout $UI_PROBE_TIMEOUT uiautomator dump $REMOTE_UI >/dev/null 2>&1; cat $REMOTE_UI 2>/dev/null; rm -f $REMOTE_UI" 2>/dev/null \
    | grep -q '<hierarchy'; then
    UI_READABLE=1
  else
    UI_READABLE=0
    echo "  info  the UI cannot be read (no uiautomator dump in ${UI_PROBE_TIMEOUT}s), focus checks are skipped this run"
  fi
}

ui_readable() { ui_probe; [ "$UI_READABLE" = 1 ]; }

# Keeps the common.sh version as _common_<name> and puts a readability gate in front of it.
wrap_ui_helper() {
  declare -f "$1" >/dev/null || return 0
  declare -f "_common_$1" >/dev/null && return 0
  eval "$(declare -f "$1" | sed "1s/^$1 /_common_$1 /")"
  eval "$1() { [ \"\$UI_READABLE\" != 0 ] || return 1; _common_$1 \"\$@\"; }"
}

wrap_ui_helper ui_dump
# ui_wait_role runs in the main shell (ui_dump often runs in a subshell), so it probes first.
if declare -f ui_wait_role >/dev/null && ! declare -f _common_ui_wait_role >/dev/null; then
  eval "$(declare -f ui_wait_role | sed '1s/^ui_wait_role /_common_ui_wait_role /')"
  ui_wait_role() { ui_readable || return 1; _common_ui_wait_role "$@"; }
fi

apk_sha() { shasum -a 256 "$1" | cut -d' ' -f1; }

# Last update time of $PKG on the device, so an install by anything else invalidates the marker.
installed_stamp() { sh_dev dumpsys package "$PKG" | grep -m 1 -oE 'lastUpdateTime=[^ ]+ [^ ]+' | cut -d= -f2 | tr ' ' _; }

# Installs APK $1 with adb install -r unless the marker says this APK is already there.
# Never uninstalls: a signature mismatch stops with a diagnostic. 0 installed or current, 1 failed.
install_if_changed() {
  local apk="$1" sha marker out
  [ -f "$apk" ] || { echo "no such APK: $apk" >&2; return 1; }
  sha="$(apk_sha "$apk")"
  marker="$(sh_dev cat "$INSTALL_MARKER")"
  if [ -n "$marker" ] && [ "$marker" = "$sha $PKG $(installed_stamp)" ]; then
    echo "  info  $PKG already has $(basename "$apk") (sha256 ${sha:0:12}), not reinstalling"
    return 0
  fi
  echo "  info  installing $apk"
  out="$(adb install -r "$apk" 2>&1)"
  if ! text_has "$out" "Success"; then
    if text_has "$out" "INSTALL_FAILED_UPDATE_INCOMPATIBLE"; then
      echo "signature mismatch: $apk is signed with a different key than the installed $PKG." >&2
      echo "Not uninstalling. Install a build signed with the same key, or uninstall it yourself." >&2
    else
      printf 'adb install failed:\n%s\n' "$out" >&2
    fi
    return 1
  fi
  adb shell "echo '$sha $PKG $(installed_stamp)' > $INSTALL_MARKER" >/dev/null 2>&1
}
