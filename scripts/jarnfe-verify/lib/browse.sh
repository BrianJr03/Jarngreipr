#!/usr/bin/env bash
# Browse helpers for the layout checks (#664): open Stage on Systems, open a system safely, run the
# jank sweeps, and keep or compare a baseline. Callers source run.sh, prefs.sh and gfx.sh first.

KEY_A=96
LOOK_PREFS=jarnfe_look_prefs
DB_NAME=jarngreipr_library
VIEW_KEYS="system_view game_view active_theme_id"
JANK_PARTS="systems systems-hold games games-hold"
# The keys that step to the next and previous item. A vertical layout sets KEY_DOWN and KEY_UP.
NEXT_KEY=$KEY_RIGHT PREV_KEY=$KEY_LEFT
FOCUSED_NOW="" OPENED_SYSTEM=0 VIEWS_SAVED=0 SAVED_VIEWS=""

read_focus() { ui_wait_role stage && FOCUSED_NOW="$(ui_focused)"; }

start_stage() {
  sh_dev am start -W --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
  pause 7
  wait_top_display "$STAGE_DISPLAY" || activate_display "$STAGE_DISPLAY"
}

# Stage on the Systems tab with control on it.
open_systems() {
  start_stage || { fail "could not bring Stage to the front"; return 1; }
  if ! ui_wait_role stage; then
    jarn_is_focused || { fail "Stage did not show"; return 1; }
    echo "  info  the UI cannot be read (uiautomator never sees the screen idle), going by window focus"
  fi
  step_to_tab 0 "${#LIBRARY_TABS[@]}" "$STAGE_DISPLAY" || return 1
  activate_display "$STAGE_DISPLAY"
}

system_titles() {
  local dir="$OUT_DIR/db" part
  mkdir -p "$dir"
  for part in "" -wal -shm; do
    adb exec-out run-as "$PKG" cat "databases/$DB_NAME$part" >"$dir/$DB_NAME$part" 2>/dev/null || rm -f "$dir/$DB_NAME$part"
  done
  python3 -I -c '
import sqlite3, sys
for (name,) in sqlite3.connect(sys.argv[1]).execute("select displayName from systems"):
    print(name)
' "$dir/$DB_NAME" 2>/dev/null
}

# True when the focused label starts with a system title, so A opens a list and never launches.
focus_is_system() {
  local title
  while IFS= read -r title; do
    [ -n "$title" ] || continue
    case "$FOCUSED_NOW" in "$title"|"$title |"*) return 0 ;; esac
  done <<<"$(system_titles)"
  return 1
}

# A on the focused system, only after a fresh dump shows a system from the library database.
open_focused_system() {
  local i
  read_focus || { fail "could not read Stage focus"; return 1; }
  # Shelves such as Continue Playing sit beside the systems; step past them to a system.
  for ((i = 0; i < 12; i++)); do
    focus_is_system && break
    key "$NEXT_KEY" || return 1
    read_focus || { fail "could not read Stage focus"; return 1; }
  done
  focus_is_system || { fail "focus is not on a system ('$FOCUSED_NOW'), A is not pressed"; return 1; }
  EXTRA_KEYS="$KEY_A"
  key "$KEY_A" || { EXTRA_KEYS=""; return 1; }
  EXTRA_KEYS=""
  OPENED_SYSTEM=1
  pause 2
}

close_system() {
  [ "$OPENED_SYSTEM" = 1 ] && [ "$ABORTED" = 0 ] || return 0
  OPENED_SYSTEM=0
  key "$KEY_B"
}

# Remembers the browse prefs once so restore_views can put them back on exit.
save_views() {
  local name
  [ "$VIEWS_SAVED" = 1 ] && return 0
  SAVED_VIEWS=""
  for name in $VIEW_KEYS; do SAVED_VIEWS="$SAVED_VIEWS $name=$(look_pref "$name")"; done
  VIEWS_SAVED=1
}

# Writes system_view, game_view and active_theme_id (empty removes it). Stops the app.
set_views() {
  save_views
  write_string system_view "$1" && write_string game_view "$2" && write_string active_theme_id "$3"
}

restore_views() {
  local entry ok=0
  [ "$VIEWS_SAVED" = 1 ] || return 0
  VIEWS_SAVED=0
  for entry in $SAVED_VIEWS; do write_string "${entry%%=*}" "${entry#*=}" || ok=1; done
  if [ "$ok" = 0 ]; then echo "  info  browse prefs restored:$SAVED_VIEWS"; else echo "  WARN  could not restore browse prefs:$SAVED_VIEWS"; fi
  sh_dev am start --display "$TOP_DISPLAY" -n "$PKG/$STAGE_ACTIVITY" >/dev/null
}

# The four jank sweeps for layout $1: taps and a hold on Systems, then the same in a system's
# games. Results land in JANK_<part> as gfxjank.py report lines.
jank_sweeps() {
  local prefix="$1"
  section "$prefix: jank on Systems"
  open_systems || return 1
  START_PID="$(sh_dev pidof "$PKG")"
  gfx_jank "$prefix-systems" taps "$NEXT_KEY" "$PREV_KEY"; JANK_systems="$GFX_LINE"
  [ "$ABORTED" = 0 ] || return 1
  gfx_jank "$prefix-systems-hold" hold "$NEXT_KEY" "$PREV_KEY"; JANK_systems_hold="$GFX_LINE"
  [ "$ABORTED" = 0 ] || return 1
  section "$prefix: jank in a game list"
  if ! read_focus; then
    skip "game list sweeps: focus cannot be read, so A is not pressed (is something animating nonstop?)"
    return 0
  fi
  open_focused_system || return 1
  gfx_jank "$prefix-games" taps "$NEXT_KEY" "$PREV_KEY"; JANK_games="$GFX_LINE"
  [ "$ABORTED" = 0 ] || return 1
  gfx_jank "$prefix-games-hold" hold "$NEXT_KEY" "$PREV_KEY"; JANK_games_hold="$GFX_LINE"
  close_system
}

jank_line() { local var="JANK_${1//-/_}"; printf '%s' "${!var:-}"; }

device_line() {
  echo "device=$(sh_dev getprop ro.product.model | tr ' ' _)"
  echo "build=$(sh_dev dumpsys package "$PKG" | grep -m 1 -oE 'versionName=[^ ]+' | cut -d= -f2)"
  echo "date=$(date +%Y-%m-%d)"
  echo "presses=$GFX_PRESSES hold_ms=$GFX_HOLD_MS window=$GFX_WINDOW"
}

write_baseline() {
  local file="$1" part
  {
    echo "# Carousel jank baseline for #664. Written by verify-664-jank.sh --baseline, do not edit."
    if [ -z "$(jank_line games)" ]; then
      echo "# Empty games lines: the game-list sweeps need the focused item, which uiautomator cannot read"
      echo "# while Stage animates nonstop, so A is never pressed."
    fi
    if [ "$GFX_FORCE_HOLD" = 1 ] && ! gfx_can_hold; then
      echo "# Hold lines are fast taps (--hold on Android 13, no 'input keyevent --duration')."
    elif [ -z "$(jank_line systems-hold)" ]; then
      echo "# Empty hold lines: no 'input keyevent --duration' here, pass --hold to run them as fast taps."
    fi
    device_line
    for part in $JANK_PARTS; do echo "$part: $(jank_line "$part")"; done
  } >"$file"
  echo "  info  baseline written to $file"
}

baseline_pct() { grep "^$2: " "$1" 2>/dev/null | head -n 1 | sed 's/^[^:]*: //' | tr ' ' '\n' | grep '^jank_pct=' | cut -d= -f2; }

# Prints each part next to the Carousel baseline in $1.
compare_baseline() {
  local file="$1" part now base
  section "Against the Carousel baseline"
  [ -f "$file" ] || { skip "no baseline at $file, run verify-664-jank.sh --baseline first"; return 0; }
  for part in $JANK_PARTS; do
    now="$(diff_field "$(jank_line "$part")" jank_pct)" base="$(baseline_pct "$file" "$part")"
    if [ -z "$now" ] || [ -z "$base" ]; then
      echo "  info  $part: no number to compare (now '${now:-none}', Carousel '${base:-none}')"
    else
      echo "  info  $part: $now% janky, Carousel $base% ($(python3 -I -c 'import sys; print(f"{float(sys.argv[1]) - float(sys.argv[2]):+.2f}")' "$now" "$base") points)"
    fi
  done
}
