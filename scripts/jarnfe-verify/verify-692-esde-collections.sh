#!/usr/bin/env bash
# #692: ES-DE custom collections come over to Jarn as collections, and a second run adds nothing.
#
#   scripts/jarnfe-verify/verify-692-esde-collections.sh [options]
#
#   --out DIR   Where the database copies and logs go (default: a new temp folder).
#
# Debug builds only (run-as and the debug receiver EsdeCollectionDebugReceiver). Needs ES-DE's
# folder on internal storage and all-files access already granted to the app (never granted here).
#
# Steps:
#   1. Picks two games from the library database and writes a test collection to
#      /sdcard/ES-DE/collections/custom-Jarn Verify 692.cfg with CRLF line ends: one game as
#      %ROMPATH%/<system>/<path>, one by its full path, a duplicate line and a game that isn't there.
#   2. Runs the collections import through the debug receiver: expects 1 collection created,
#      2 games matched and added, 1 not found, and the Jarn collection to hold exactly those 2 games.
#   3. Runs it again: expects nothing created or added (idempotent).
#   4. Cleans up: deletes the test .cfg (and the collections folder if this script made it) and the
#      "Jarn Verify 692" Jarn collection, through the same receiver.
#
# Safety: refuses to run when ES-DE already has its own custom-*.cfg files, since the import would
# bring those over too and the script can't take them back out. Also refuses when a test file or a
# Jarn collection by the test name already exists. Never touches any other ES-DE file, never
# changes settings, grants access or presses keys.
#
# Not covered (needs the PM's eyes): the Re-import row's "Last import" line and the first-run
# summary card lines after a real "Import from ES-DE".
#
# Exit codes: 0 no failures, 1 at least one failure, 2 could not run.
set -uo pipefail

VERIFY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LIB_DIR="$VERIFY_DIR/lib"
# shellcheck source=lib/common.sh
source "$LIB_DIR/common.sh"

PKG="${JARNFE_PKG:-jr.brian.home.debug}"
RECEIVER="$PKG/jr.brian.home.debug.EsdeCollectionDebugReceiver"
ACTION=jr.brian.home.debug.ESDE_COLLECTIONS
RESULT=files/esde-collection-verify/result.txt
DB_NAME=jarngreipr_library
COLLECTIONS_DIR=/sdcard/ES-DE/collections
NAME="Jarn Verify 692"
CFG="$COLLECTIONS_DIR/custom-$NAME.cfg"
MISSING_LINE="%ROMPATH%/snes/jarn-verify-692-missing.sfc"
OUT_DIR="" MADE_DIR=0 PUSHED=0 IMPORTED=0 CLEANED=0
GAME_A_SYS="" GAME_A_REL="" GAME_B_SYS="" GAME_B_REL=""

usage_692() { sed -n '2,29p' "$VERIFY_DIR/verify-692-esde-collections.sh" | sed 's/^# \{0,1\}//'; }

parse_692_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --out) OUT_DIR="${2:?--out needs a path}"; shift ;;
      -h|--help) usage_692; exit 0 ;;
      *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
  done
  [ -n "$OUT_DIR" ] || OUT_DIR="$(mktemp -d -t jarnfe-verify-692)"
  mkdir -p "$OUT_DIR"
}

preflight() {
  section "Preflight"
  [ "$(adb get-state 2>/dev/null)" = device ] || { echo "no adb device" >&2; exit 2; }
  case "$(sh_dev run-as "$PKG" ls)" in
    ""|*run-as:*) echo "run-as $PKG failed: debug builds only" >&2; exit 2 ;;
  esac
  text_has "$(sh_dev appops get "$PKG" MANAGE_EXTERNAL_STORAGE)" "allow" \
    || { echo "all-files access isn't granted to $PKG; grant it in the app first" >&2; exit 2; }
  text_has "$(sh_dev ls -d /sdcard/ES-DE)" "/sdcard/ES-DE" || { echo "no /sdcard/ES-DE folder" >&2; exit 2; }
  local existing
  existing="$(sh_dev ls "$COLLECTIONS_DIR" | grep '^custom-.*\.cfg$')"
  if [ -n "$existing" ]; then
    echo "ES-DE already has custom collections; the import would bring them over too:" >&2
    printf '  %s\n' "$existing" >&2
    exit 2
  fi
  pass "debug build, file access and ES-DE folder are there, no custom collections yet"
}

copy_db() {
  local dir="$OUT_DIR/db/$1" part
  mkdir -p "$dir"
  for part in "" -wal -shm; do
    adb exec-out run-as "$PKG" cat "databases/$DB_NAME$part" >"$dir/$DB_NAME$part" 2>/dev/null || rm -f "$dir/$DB_NAME$part"
  done
  printf '%s' "$dir/$DB_NAME"
}

# Prints "system<TAB>relative<TAB>absolute" for two different games with a storage path. The first
# sits in a folder named after its system, so its %ROMPATH% line maps without guessing aliases.
pick_games() {
  python3 -I -c '
import sqlite3, sys
db = sqlite3.connect(sys.argv[1])
rows = db.execute(
    "select systemId, relativePath, min(absolutePath) from games "
    "where absolutePath like \"/storage/%\" and isHidden = 0 group by systemId, relativePath order by min(id)"
).fetchall()
first = next((r for r in rows if r[2].endswith(f"/{r[0]}/{r[1]}")), None)
second = next((r for r in rows if first and r[:2] != first[:2]), None)
if first and second:
    for row in (first, second):
        print("\t".join(row))
' "$1"
}

# Prints the collection names, or the members of collection $2 as "system<TAB>relative".
db_query() {
  python3 -I -c '
import sqlite3, sys
db = sqlite3.connect(sys.argv[1])
if len(sys.argv) < 3:
    for (name,) in db.execute("select name from collections"):
        print(name)
else:
    rows = db.execute(
        "select cg.systemId, cg.relativePath from collection_games cg "
        "join collections c on c.id = cg.collectionId where c.name = ?", (sys.argv[2],)
    ).fetchall()
    for system, relative in sorted(rows):
        print(f"{system}\t{relative}")
' "$@"
}

write_cfg() {
  section "Writing the test collection"
  local db rows a b a_abs b_abs
  db="$(copy_db before)"
  if text_has_line "$(db_query "$db")" "$NAME"; then
    echo "a Jarn collection named $NAME already exists; delete it first" >&2
    exit 2
  fi
  rows="$(pick_games "$db")"
  [ "$(printf '%s\n' "$rows" | grep -c .)" = 2 ] \
    || { echo "the library needs two games with a storage path, one in a folder named after its system" >&2; exit 2; }
  a="$(printf '%s\n' "$rows" | sed -n 1p)"
  b="$(printf '%s\n' "$rows" | sed -n 2p)"
  IFS=$'\t' read -r GAME_A_SYS GAME_A_REL a_abs <<<"$a"
  IFS=$'\t' read -r GAME_B_SYS GAME_B_REL b_abs <<<"$b"
  local a_folder="$GAME_A_SYS"
  local file="$OUT_DIR/custom-$NAME.cfg"
  printf '%s\r\n' "%ROMPATH%/$a_folder/$GAME_A_REL" "$b_abs" "$b_abs" "" "$MISSING_LINE" >"$file"
  cp "$file" "$OUT_DIR/sent.cfg"
  if ! text_has "$(sh_dev ls -d "$COLLECTIONS_DIR")" "$COLLECTIONS_DIR"; then
    sh_dev mkdir -p "$COLLECTIONS_DIR" >/dev/null
    MADE_DIR=1
  fi
  if text_has "$(sh_dev ls "'$CFG'")" "$CFG"; then
    echo "$CFG already exists" >&2
    exit 2
  fi
  adb push "$file" "$CFG" >/dev/null || { echo "could not push $CFG" >&2; exit 2; }
  PUSHED=1
  pass "wrote $CFG ($GAME_A_SYS/$GAME_A_REL by %ROMPATH%, $GAME_B_SYS/$GAME_B_REL by full path)"
}

# Runs the receiver (extra args go to am broadcast) and prints its result once it is written.
run_receiver() {
  sh_dev run-as "$PKG" rm -f "$RESULT" >/dev/null
  sh_dev am broadcast -a "$ACTION" -n "$RECEIVER" "$@" >/dev/null
  local attempt out
  for attempt in $(seq 1 40); do
    out="$(sh_dev run-as "$PKG" cat "$RESULT")"
    if text_has "$out" "done=" || text_has "$out" "error="; then
      printf '%s\n' "$out"
      return 0
    fi
    sleep 0.5
  done
  return 1
}

result_field() { printf '%s\n' "$1" | grep "^$2=" | cut -d= -f2; }

expect_field() {
  local out="$1" field="$2" want="$3" got
  got="$(result_field "$out" "$field")"
  if [ "$got" = "$want" ]; then pass "$4: $field=$got"; else fail "$4: $field=$got, expected $want"; fi
}

first_import() {
  section "First import"
  local out
  out="$(run_receiver)" || { fail "the receiver never answered"; return; }
  IMPORTED=1
  printf '%s\n' "$out" >"$OUT_DIR/first.txt"
  expect_field "$out" collectionsFound 1 "first run"
  expect_field "$out" collectionsCreated 1 "first run"
  expect_field "$out" gamesMatched 2 "first run"
  expect_field "$out" gamesAdded 2 "first run"
  expect_field "$out" gamesNotFound 1 "first run"
  local db want got
  db="$(copy_db after-first)"
  want="$(printf '%s\t%s\n%s\t%s\n' "$GAME_A_SYS" "$GAME_A_REL" "$GAME_B_SYS" "$GAME_B_REL" | sort)"
  got="$(db_query "$db" "$NAME")"
  if [ "$got" = "$want" ]; then
    pass "the Jarn collection holds exactly the two games"
  else
    fail "the Jarn collection holds: ${got:-nothing}"
  fi
}

second_import() {
  section "Second import adds nothing"
  local out
  out="$(run_receiver)" || { fail "the receiver never answered"; return; }
  printf '%s\n' "$out" >"$OUT_DIR/second.txt"
  expect_field "$out" collectionsFound 1 "second run"
  expect_field "$out" collectionsCreated 0 "second run"
  expect_field "$out" gamesMatched 2 "second run"
  expect_field "$out" gamesAdded 0 "second run"
  local count
  count="$(db_query "$(copy_db after-second)" | grep -cxF "$NAME")"
  if [ "$count" = 1 ]; then pass "still one collection named $NAME"; else fail "$count collections named $NAME"; fi
}

clean_up() {
  [ "$CLEANED" = 0 ] || return 0
  CLEANED=1
  section "Cleaning up"
  if [ "$PUSHED" = 1 ]; then
    sh_dev rm -f "'$CFG'" >/dev/null
    if text_has "$(sh_dev ls "'$CFG'")" "custom-"; then fail "could not remove $CFG, delete it by hand"; else pass "removed $CFG"; fi
  fi
  if [ "$MADE_DIR" = 1 ]; then
    sh_dev rmdir "$COLLECTIONS_DIR" >/dev/null
  fi
  if [ "$IMPORTED" = 1 ]; then
    local out
    out="$(run_receiver --es delete "'$NAME'")"
    if [ "$(result_field "$out" deleted)" = true ]; then
      pass "deleted the $NAME Jarn collection"
    else
      fail "could not delete the $NAME Jarn collection ($out), delete it in Jarn by hand"
    fi
  fi
  printf '\n%d passed, %d failed, %d skipped. Logs in %s\n' "$PASS_COUNT" "$FAIL_COUNT" "$SKIP_COUNT" "$OUT_DIR"
}

main() {
  parse_692_args "$@"
  preflight
  trap clean_up EXIT
  trap 'exit 1' INT TERM
  write_cfg
  first_import
  second_import
  clean_up
  [ "$FAIL_COUNT" = 0 ] || exit 1
  exit 0
}

main "$@"
