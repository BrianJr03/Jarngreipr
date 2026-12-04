#!/usr/bin/env bash
# Janky frame checks through `dumpsys gfxinfo`. Callers source parse.sh and common.sh first and set
# PKG, LIB_DIR and OUT_DIR. The math lives in gfxjank.py so the self-test can run it on fixtures.
#
# Stage and Deck share one process, so the process totals mix both screens. The verdict uses the
# frames of one window (GFX_WINDOW, Stage by default), collected from `framestats` after every press
# because that buffer only holds a window's last 120 frames. Process totals are printed alongside.

GFX_WINDOW="${JARNFE_GFX_WINDOW:-JarnStageActivity}"
GFX_PRESSES="${JARNFE_GFX_PRESSES:-30}"
GFX_THRESHOLD="${JARNFE_GFX_THRESHOLD:-5}"
# Short enough that a window rendering every frame at 120 Hz stays under the 120 frame buffer.
GFX_SETTLE="${JARNFE_GFX_SETTLE:-0.6}"
GFX_HOLD_MS="${JARNFE_GFX_HOLD_MS:-3000}"
# Hold sweeps run only where `input keyevent --duration` exists, since elsewhere they are just
# fast taps. 1 (or --hold in the scripts) forces them anyway.
GFX_FORCE_HOLD="${JARNFE_GFX_FORCE_HOLD:-0}"
GFX_CAN_HOLD=""
GFX_LINE=""

gfx_py() { python3 -I "$LIB_DIR/gfxjank.py" "$@"; }

gfx_dump() { sh_dev dumpsys gfxinfo "$PKG" "$@" >"$OUT_DIR/gfx-$GFX_LABEL-last.txt"; }

gfx_collect() { gfx_dump framestats && gfx_py collect "$GFX_STATE" "$OUT_DIR/gfx-$GFX_LABEL-last.txt"; }

# Holds go through `input keyevent --duration` (key repeats included), added in newer Android.
gfx_can_hold() {
  if [ -z "$GFX_CAN_HOLD" ]; then
    GFX_CAN_HOLD=0
    text_has "$(sh_dev input 2>&1)" "--duration" && GFX_CAN_HOLD=1
  fi
  [ "$GFX_CAN_HOLD" = 1 ]
}

# Jarn FE must hold top focus before any burst. The focus check is left out between presses so
# dumpsys window does not compete with the frames being measured; it runs again after the burst.
gfx_guard() {
  local code="$1" display app
  key_allowed "$code" || { fail "refused key $code (not on the allow list)"; ABORTED=1; return 1; }
  [ "$ABORTED" = 0 ] || return 1
  display="$(top_display)"
  app="$(focused_app "${display:-0}")"
  case "$app" in
    "$PKG"/*) return 0 ;;
    *) fail "Jarn FE lost focus (display ${display:-?}: ${app:-none}), stopping all input"; ABORTED=1; return 1 ;;
  esac
}

# $1 key, $2 count. Taps, collecting framestats after each one settles.
gfx_taps() {
  local code="$1" count="$2" i
  gfx_guard "$code" || return 1
  for ((i = 0; i < count; i++)); do
    sh_dev input -d 0 keyevent "$code" >/dev/null
    KEYS_SENT=1
    sleep "$GFX_SETTLE"
    gfx_collect
  done
  gfx_guard "$code"
}

# $1 key held for GFX_HOLD_MS, in slices short enough for the frame buffer, or fast taps when
# this Android has no --duration.
gfx_hold() {
  local code="$1" left="$GFX_HOLD_MS" slice=800 i
  gfx_guard "$code" || return 1
  if gfx_can_hold; then
    while [ "$left" -gt 0 ]; do
      [ "$left" -lt "$slice" ] && slice="$left"
      sh_dev input -d 0 keyevent --duration "$slice" "$code" >/dev/null
      KEYS_SENT=1
      gfx_collect
      left=$((left - slice))
    done
  else
    echo "  info  no 'input keyevent --duration' here, fast taps stand in for the hold"
    for ((i = 0; i < GFX_HOLD_MS / 150; i++)); do
      sh_dev input -d 0 keyevent "$code" >/dev/null
      KEYS_SENT=1
      ((i % 4 == 3)) && gfx_collect
    done
  fi
  sleep "$GFX_SETTLE"
  gfx_collect
  gfx_guard "$code"
}

gfx_start() {
  GFX_LABEL="$1" GFX_STATE="$OUT_DIR/gfx-$1.json"
  sh_dev dumpsys gfxinfo "$PKG" reset >/dev/null
  gfx_dump framestats && gfx_py mark "$GFX_STATE" "$OUT_DIR/gfx-$GFX_LABEL-last.txt"
}

# Prints the one-line summary and sets GFX_LINE. Exit as gfxjank.py report: 0 under, 1 over, 2 none.
gfx_finish() {
  local code
  gfx_dump
  cp "$OUT_DIR/gfx-$GFX_LABEL-last.txt" "$OUT_DIR/gfx-$GFX_LABEL-summary.txt"
  GFX_LINE="$(gfx_py report "$GFX_STATE" "$OUT_DIR/gfx-$GFX_LABEL-summary.txt" "$GFX_WINDOW" "$GFX_THRESHOLD")"
  code=$?
  echo "  gfx   $GFX_LABEL: $GFX_LINE"
  [ "$(diff_field "$GFX_LINE" gaps)" = 0 ] \
    || echo "  WARN  frames were lost between collects, lower JARNFE_GFX_SETTLE"
  return "$code"
}

# gfx_jank LABEL [taps|hold] [KEY_A KEY_B]: GFX_PRESSES taps (or one hold) toward KEY_A, then the
# same back with KEY_B so focus ends where it started. Records a pass or fail against GFX_THRESHOLD.
gfx_jank() {
  local label="$1" mode="${2:-taps}" there="${3:-$KEY_RIGHT}" back="${4:-$KEY_LEFT}" code
  GFX_LINE=""
  if [ "$mode" = hold ] && [ "$GFX_FORCE_HOLD" != 1 ] && ! gfx_can_hold; then
    echo "  info  $label: skipped, no 'input keyevent --duration' here (--hold runs it as fast taps)"
    return 0
  fi
  gfx_start "$label" || { fail "$label: could not read gfxinfo"; return 1; }
  if [ "$mode" = hold ]; then
    gfx_hold "$there" && gfx_hold "$back"
  else
    gfx_taps "$there" "$GFX_PRESSES" && gfx_taps "$back" "$GFX_PRESSES"
  fi || return 1
  gfx_finish
  code=$?
  case "$code" in
    0) pass "$label: $(diff_field "$GFX_LINE" jank_pct)% janky, under $GFX_THRESHOLD%" ;;
    1) fail "$label: $(diff_field "$GFX_LINE" jank_pct)% janky, budget is under $GFX_THRESHOLD%" ;;
    *) skip "$label: no $GFX_WINDOW frames were recorded" ;;
  esac
  return "$code"
}

# Runs gfxjank.py over the committed fixtures. Prints ok/FAIL lines, returns non-zero on a failure.
gfx_self_test() {
  local fixtures="$1" work out code failed=0
  work="$(mktemp -d -t jarnfe-gfx-self-test)"
  check() {
    if [ "$2" = "$3" ]; then echo "ok    $1"; else echo "FAIL  $1 (wanted '$2', got '$3')"; failed=1; fi
  }
  gfx_py collect "$work/all.json" "$fixtures/modern-1.txt"
  gfx_py collect "$work/all.json" "$fixtures/modern-2.txt"
  out="$(gfx_py report "$work/all.json" "$fixtures/modern-2.txt" JarnStageActivity 5)"
  code=$?
  check "modern: overlapping dumps count each frame once" 20 "$(diff_field "$out" frames)"
  check "modern: frames past FrameDeadline are janky" 2 "$(diff_field "$out" janky)"
  check "modern: jank percent" 10.00 "$(diff_field "$out" jank_pct)"
  check "modern: p50" 5.0 "$(diff_field "$out" p50)"
  check "modern: p90" 7.0 "$(diff_field "$out" p90)"
  check "modern: p99" 20.0 "$(diff_field "$out" p99)"
  check "modern: no gaps" 0 "$(diff_field "$out" gaps)"
  check "modern: over budget exits 1" 1 "$code"
  check "modern: process totals" "23 8.70 13.04 5 7 20" "$(for f in process_frames process_jank_pct process_legacy_pct process_p50 process_p90 process_p99; do diff_field "$out" "$f"; done | xargs)"
  out="$(gfx_py report "$work/all.json" "$fixtures/modern-2.txt" JarnDeckActivity 5)"
  code=$?
  check "modern: the Deck window is kept apart" "3 0 0.00" "$(diff_field "$out" frames) $(diff_field "$out" janky) $(diff_field "$out" jank_pct)"
  check "modern: under budget exits 0" 0 "$code"
  gfx_py mark "$work/marked.json" "$fixtures/modern-1.txt"
  gfx_py collect "$work/marked.json" "$fixtures/modern-2.txt"
  out="$(gfx_py report "$work/marked.json" "$fixtures/modern-2.txt" JarnStageActivity 15)"
  code=$?
  check "mark: frames from before the run are left out" "10 1 10.00" "$(diff_field "$out" frames) $(diff_field "$out" janky) $(diff_field "$out" jank_pct)"
  check "mark: threshold is read" 0 "$code"
  gfx_py collect "$work/all.json" "$fixtures/modern-gap.txt"
  out="$(gfx_py report "$work/all.json" "$fixtures/modern-gap.txt" JarnStageActivity 5)"
  check "gap: frames lost between collects are flagged" 1 "$(diff_field "$out" gaps)"
  gfx_py collect "$work/legacy.json" "$fixtures/legacy.txt"
  out="$(gfx_py report "$work/legacy.json" "$fixtures/legacy.txt" JarnStageActivity 5)"
  check "legacy: no deadline, judged by one 60 Hz vsync" "10 2 20.00" "$(diff_field "$out" frames) $(diff_field "$out" janky) $(diff_field "$out" jank_pct)"
  check "legacy: no legacy line" n/a "$(diff_field "$out" process_legacy_pct)"
  check "legacy: p90" 20.0 "$(diff_field "$out" p90)"
  out="$(JARNFE_VSYNC_MS=8.33 gfx_py report "$work/legacy.json" "$fixtures/legacy.txt" JarnStageActivity 5)"
  check "legacy: frames already kept keep their verdict" 2 "$(diff_field "$out" janky)"
  rm -f "$work/legacy.json"
  JARNFE_VSYNC_MS=8.33 gfx_py collect "$work/legacy.json" "$fixtures/legacy.txt"
  out="$(gfx_py report "$work/legacy.json" "$fixtures/legacy.txt" JarnStageActivity 5)"
  check "legacy: JARNFE_VSYNC_MS sets the vsync" 9 "$(diff_field "$out" janky)"
  out="$(gfx_py report "$work/none.json" "$fixtures/legacy.txt" JarnStageActivity 5)"
  code=$?
  check "no frames exits 2" 2 "$code"
  UI_READABLE=0
  ui_dump
  check "an unreadable UI makes ui_dump return at once" 1 "$?"
  ui_wait_role stage
  check "an unreadable UI makes ui_wait_role return at once" 1 "$?"
  UI_READABLE=""
  rm -rf "$work"
  return "$failed"
}

# shellcheck source=fastrun.sh
source "$(dirname "${BASH_SOURCE[0]}")/fastrun.sh"
