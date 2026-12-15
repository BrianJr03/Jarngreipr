#!/usr/bin/env bash
# #690: a collection with no image of its own and fewer than 4 games or apps shows the first cover
# (or app icon) it has, not the plain collection icon.
#
#   scripts/jarnfe-verify/verify-690-collection-art.sh [options]
#
#   --install APK           adb install -r this APK first (never uninstalls).
#   --launch                Open Jarn FE (JarnStageActivity) first if it is not already on screen.
#   --out DIR               Where screenshots and logs go (default: a new temp folder).
#   --allow-app-focus-sync  Move the controller to Stage even if the app's Focus Lock mode would
#                           rewrite screen_focus_lock. The script still never writes it.
#
# Needs a collection with 1 to 3 games, at least one with a cover, and no image of its own.
# Steps Stage to the Collections tab, screenshots it and counts the art each tile drew, read from
# the test tags (collection_cover, collection_mosaic, collection_icon, collection_image) that
# uiautomator exposes as resource ids. A cover tile passes; an icon tile is only reported, since a
# collection whose games all lack covers still shows the icon. If the tags are merged into the
# tile and not in the dump, the check skips and the screenshot is for a human to look at.
#
# Safety: never uninstalls, clears data, writes settings or presses A. Keys are L1/R1 and X, and
# input stops as soon as Jarn FE loses focus. The Library tab and the active screen are restored.
#
# Exit codes: 0 no failures, 1 at least one failure, 2 could not run.
set -uo pipefail

VERIFY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=run.sh
source "$VERIFY_DIR/run.sh"

COLLECTIONS_TAB="Collections"
ART_TAGS=(collection_cover collection_mosaic collection_icon collection_image)
INSTALL_APK=""

usage_690() { sed -n '2,22p' "$VERIFY_DIR/verify-690-collection-art.sh" | sed 's/^# \{0,1\}//'; }

parse_690_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --install) INSTALL_APK="${2:?--install needs a path}"; shift ;;
      --launch) LAUNCH=1 ;;
      --allow-app-focus-sync) ALLOW_SYNC=1 ;;
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      -h|--help) usage_690; exit 0 ;;
      *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
  done
}

install_if_asked() {
  [ -n "$INSTALL_APK" ] || return 0
  [ -f "$INSTALL_APK" ] || { echo "no such APK: $INSTALL_APK" >&2; exit 2; }
  echo "Installing $INSTALL_APK"
  adb install -r "$INSTALL_APK" || { echo "adb install failed (signature mismatch? not uninstalling)" >&2; exit 2; }
}

ui_stage_dump() { ui_wait_role stage && ui_dump; }

# How many nodes carry test tag $1 in the last dump.
tag_count() { grep -oE "resource-id=\"([^\"]*/)?$1\"" "$UI_XML" | wc -l | tr -d ' '; }

go_to_collections_tab() {
  [ "$(ui_selected "${LIBRARY_TABS[@]}")" = "$COLLECTIONS_TAB" ] && return 0
  step_to_tab "$(index_of "$COLLECTIONS_TAB" "${LIBRARY_TABS[@]}")" "${#LIBRARY_TABS[@]}" "$STAGE_DISPLAY"
}

check_tile_art() {
  local tag total=0 cover icon
  for tag in "${ART_TAGS[@]}"; do
    echo "  info  $tag: $(tag_count "$tag")"
    total=$((total + $(tag_count "$tag")))
  done
  [ "$total" -gt 0 ] || { skip "art tags not in the uiautomator dump, check the screenshot by eye"; return 0; }
  cover="$(tag_count collection_cover)"
  icon="$(tag_count collection_icon)"
  if [ "$cover" -gt 0 ]; then
    pass "$cover collection tile(s) with fewer than 4 items show a cover"
  else
    skip "no small collection with a cover on screen (make one with 1 to 3 games that have covers)"
  fi
  [ "$icon" = 0 ] || echo "  info  $icon tile(s) still show the icon: only right when none of their games has a cover"
}

run_690() {
  section "Collection art with fewer than 4 items"
  if [ "$(top_display)" != "$STAGE_DISPLAY" ]; then
    need_handoff "moving the controller to Stage" || return 0
    activate_display "$STAGE_DISPLAY" || { fail "could not move the controller to Stage"; return 0; }
  fi
  ui_stage_dump || { skip "Stage UI could not be read"; return 0; }
  remember_library_tab || true
  go_to_collections_tab || return 0
  pause 1
  ui_stage_dump || { skip "Stage UI could not be read"; return 0; }
  [ "$(ui_selected "${LIBRARY_TABS[@]}")" = "$COLLECTIONS_TAB" ] || { fail "could not reach the Collections tab"; return 0; }
  pass "Collections tab is showing"
  local shot_file="$OUT_DIR/690-stage-collections.png"
  if shot "$STAGE_PHYSICAL" "$shot_file"; then
    echo "  info  screenshot: $shot_file (small collections should show a cover, not the icon)"
  else
    skip "could not capture the Stage display"
  fi
  cp "$UI_XML" "$OUT_DIR/690-collections-ui.xml" 2>/dev/null || true
  check_tile_art
}

main_690() {
  parse_690_args "$@"
  [ -n "$OUT_DIR" ] || OUT_DIR="$(mktemp -d -t jarnfe-verify-690)"
  mkdir -p "$OUT_DIR"
  UI_XML="$OUT_DIR/ui.xml"
  select_device
  install_if_asked
  trap restore_start EXIT
  trap 'restore_start; exit 130' INT TERM
  preflight || { RESTORED=1; echo "Preflight failed, nothing was pressed." >&2; exit 2; }
  run_690
  restore_start
  check_no_crashes
  check_lock_unchanged
  summary
}

main_690 "$@"
