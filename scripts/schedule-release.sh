#!/usr/bin/env bash
# schedule-release.sh: queue Build Release (build-release.yml) to run at a set
# time. The Scheduled Build Release workflow picks the request up from the
# `release-queue` branch (see .github/workflows/scheduled-build-release.yml).
#
# Usage:
#   scripts/schedule-release.sh <ref> <tag> "<YYYY-MM-DD HH:MM>" [--prerelease] [--no-hidden] [--dry-run]
#   scripts/schedule-release.sh --list
#   scripts/schedule-release.sh --cancel <tag>
#
# The time is America/New_York wall-clock time (EST or EDT, whichever applies
# on that date). Set SCHEDULE_TZ to use another zone.
set -euo pipefail

QUEUE_BRANCH="release-queue"
QUEUE_FILE="release-queue.json"
ZONE="${SCHEDULE_TZ:-America/New_York}"

usage() {
  cat <<EOF >&2
Usage:
  $0 <ref> <tag> "<YYYY-MM-DD HH:MM>" [--prerelease] [--no-hidden] [--dry-run]
  $0 --list
  $0 --cancel <tag>

  <ref>         Branch Build Release runs against (must exist on origin).
  <tag>         Release tag and name, e.g. v4.1.0 or v4.1.0-rc.
  <time>        Wall-clock time in $ZONE, e.g. "2026-11-30 11:00".
  --prerelease  Mark the release as a pre-release (rc this).
  --no-hidden   Skip the hidden flavor build.
  --dry-run     Print the request and times, do not touch GitHub.

Env:
  SCHEDULE_TZ   Time zone for <time>. Defaults to America/New_York.
EOF
  exit 2
}

die() { echo "error: $*" >&2; exit 1; }
log() { echo "==> $*"; }

# ---------- time helpers (BSD date first, GNU fallback) ----------

# "YYYY-MM-DD HH:MM" in $ZONE -> epoch seconds.
local_to_epoch() {
  local when="$1" epoch
  [[ "$when" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}\ [0-9]{2}:[0-9]{2}$ ]] \
    || die "time must look like \"YYYY-MM-DD HH:MM\", got \"$when\""
  if epoch=$(TZ="$ZONE" date -j -f "%Y-%m-%d %H:%M:%S" "$when:00" +%s 2>/dev/null); then
    # BSD date accepts out-of-range values like 25:00 by rolling over; reject them.
    [ "$(TZ="$ZONE" date -j -r "$epoch" "+%Y-%m-%d %H:%M")" = "$when" ] \
      || die "\"$when\" is not a valid time in $ZONE (bad date, or skipped by a DST change)"
    echo "$epoch"
  elif epoch=$(TZ="$ZONE" date -d "$when" +%s 2>/dev/null); then
    [ "$(TZ="$ZONE" date -d "@$epoch" "+%Y-%m-%d %H:%M")" = "$when" ] \
      || die "\"$when\" is not a valid time in $ZONE (bad date, or skipped by a DST change)"
    echo "$epoch"
  else
    die "could not parse \"$when\""
  fi
}

# epoch, zone, format -> formatted time.
fmt_epoch() {
  local epoch="$1" zone="$2" format="$3"
  if [ -z "$zone" ]; then date -j -r "$epoch" "$format" 2>/dev/null || date -d "@$epoch" "$format"; return; fi
  TZ="$zone" date -j -r "$epoch" "$format" 2>/dev/null \
    || TZ="$zone" date -d "@$epoch" "$format"
}

# ISO8601 UTC (2026-11-30T16:00:00Z) -> epoch.
iso_to_epoch() {
  TZ=UTC date -j -f "%Y-%m-%dT%H:%M:%SZ" "$1" +%s 2>/dev/null \
    || TZ=UTC date -d "$1" +%s
}

# ---------- gh helpers ----------

require_gh() {
  command -v gh >/dev/null 2>&1 || die "gh not found. Install the GitHub CLI."
  command -v jq >/dev/null 2>&1 || die "jq not found."
  gh auth status >/dev/null 2>&1 || die "gh not authenticated. Run: gh auth login"
  local scopes
  scopes=$(gh auth status 2>&1 | grep -E 'Token scopes:' | head -1 || true)
  case "$scopes" in
    *repo*) ;;
    *) die "gh token missing 'repo' scope. Run: gh auth refresh -s repo,workflow" ;;
  esac
  case "$scopes" in
    *workflow*) ;;
    *) die "gh token missing 'workflow' scope. Run: gh auth refresh -s repo,workflow" ;;
  esac
  REPO=$(gh repo view --json nameWithOwner -q .nameWithOwner) || die "could not resolve the repo. Run this inside the repo."
}

# Prints "<sha>\t<json>" of the queue file, or "\t[]" if it doesn't exist yet.
read_queue() {
  local resp
  if resp=$(gh api "repos/$REPO/contents/$QUEUE_FILE?ref=$QUEUE_BRANCH" 2>/dev/null); then
    printf '%s\t%s\n' "$(jq -r .sha <<<"$resp")" "$(jq -r .content <<<"$resp" | tr -d '\n' | base64 --decode | jq -c .)"
  else
    printf '\t[]\n'
  fi
}

queue_branch_exists() {
  gh api "repos/$REPO/branches/$QUEUE_BRANCH" >/dev/null 2>&1
}

# Creates the orphan queue branch holding an empty queue.
create_queue_branch() {
  log "creating orphan branch $QUEUE_BRANCH"
  local blob tree commit
  blob=$(gh api "repos/$REPO/git/blobs" -f content='[]' -f encoding=utf-8 -q .sha)
  tree=$(gh api "repos/$REPO/git/trees" --input - -q .sha <<EOF
{"tree":[{"path":"$QUEUE_FILE","mode":"100644","type":"blob","sha":"$blob"}]}
EOF
)
  commit=$(gh api "repos/$REPO/git/commits" --input - -q .sha <<EOF
{"message":"queue: start release queue","tree":"$tree","parents":[]}
EOF
)
  gh api "repos/$REPO/git/refs" -f ref="refs/heads/$QUEUE_BRANCH" -f sha="$commit" >/dev/null
}

# write_queue <sha or empty> <json> <message>
write_queue() {
  local sha="$1" json="$2" msg="$3" content
  content=$(printf '%s\n' "$(jq . <<<"$json")" | base64 | tr -d '\n')
  local args=(-X PUT "repos/$REPO/contents/$QUEUE_FILE"
    -f message="$msg" -f content="$content" -f branch="$QUEUE_BRANCH")
  [ -n "$sha" ] && args+=(-f sha="$sha")
  gh api "${args[@]}" >/dev/null || die "could not update the queue (someone else may have changed it, try again)"
}

print_entry() {
  local run_at epoch
  run_at=$(jq -r .run_at_utc <<<"$1")
  epoch=$(iso_to_epoch "$run_at")
  printf '  %-14s ref=%s prerelease=%s hidden=%s attempts=%s\n                 at %s (%s)\n' \
    "$(jq -r .tag <<<"$1")" "$(jq -r .ref <<<"$1")" "$(jq -r .prerelease <<<"$1")" \
    "$(jq -r .build_hidden <<<"$1")" "$(jq -r '.attempts // 0' <<<"$1")" \
    "$(fmt_epoch "$epoch" "$ZONE" "+%a %Y-%m-%d %H:%M %Z")" "$run_at"
}

# ---------- commands ----------

cmd_list() {
  require_gh
  local line queue
  line=$(read_queue)
  queue=${line#*$'\t'}
  if [ "$(jq length <<<"$queue")" -eq 0 ]; then
    echo "Release queue is empty."
    return
  fi
  echo "Queued Build Release runs:"
  jq -c 'sort_by(.run_at_utc)[]' <<<"$queue" | while read -r e; do print_entry "$e"; done
}

cmd_cancel() {
  local tag="$1" line sha queue new
  require_gh
  line=$(read_queue)
  sha=${line%%$'\t'*}
  queue=${line#*$'\t'}
  new=$(jq -c --arg t "$tag" 'map(select(.tag != $t))' <<<"$queue")
  [ "$(jq length <<<"$new")" -lt "$(jq length <<<"$queue")" ] || die "no queued request for $tag"
  write_queue "$sha" "$new" "queue: cancel $tag"
  log "cancelled the queued Build Release for $tag"
}

cmd_queue() {
  local ref="$1" tag="$2" when="$3" pre="$4" hidden="$5" dry="$6"
  local epoch now run_at entry
  epoch=$(local_to_epoch "$when")
  now=$(date +%s)
  [ "$epoch" -gt "$now" ] || die "\"$when\" $ZONE is in the past"
  run_at=$(fmt_epoch "$epoch" UTC "+%Y-%m-%dT%H:%M:%SZ")
  entry=$(jq -nc --arg ref "$ref" --arg tag "$tag" --argjson pre "$pre" --argjson hidden "$hidden" \
    --arg run_at "$run_at" --arg req "$(fmt_epoch "$now" UTC "+%Y-%m-%dT%H:%M:%SZ")" \
    '{ref: $ref, tag: $tag, name: $tag, prerelease: $pre, build_hidden: $hidden,
      run_at_utc: $run_at, requested_at: $req, attempts: 0}')

  if [ "$dry" -eq 1 ]; then
    echo "Dry run, nothing sent to GitHub. Request:"
    jq . <<<"$entry"
  else
    require_gh
    git ls-remote --exit-code --heads origin "$ref" >/dev/null 2>&1 \
      || die "branch '$ref' is not on origin. Push it first."
    if gh release view "$tag" --repo "$REPO" >/dev/null 2>&1; then
      die "release $tag already exists"
    fi
    queue_branch_exists || create_queue_branch
    local line sha queue
    line=$(read_queue)
    sha=${line%%$'\t'*}
    queue=${line#*$'\t'}
    if [ "$(jq --arg t "$tag" 'map(select(.tag == $t)) | length' <<<"$queue")" -gt 0 ]; then
      die "$tag is already queued. Cancel it first: $0 --cancel $tag"
    fi
    write_queue "$sha" "$(jq -c --argjson e "$entry" '. + [$e]' <<<"$queue")" "queue: $tag at $run_at"
    log "queued Build Release for $tag on $ref"
  fi

  echo "Runs at:  $(fmt_epoch "$epoch" "$ZONE" "+%a %Y-%m-%d %H:%M %Z") ($ZONE)"
  echo "          $(fmt_epoch "$epoch" UTC "+%a %Y-%m-%d %H:%M UTC")"
  echo "          $(fmt_epoch "$epoch" "" "+%a %Y-%m-%d %H:%M %Z") (this machine)"
  echo "GitHub checks the queue every 15 minutes and often starts late, so expect it up to about 30 minutes after."
  echo "Cancel:   $0 --cancel $tag"
}

# ---------- args ----------

[ $# -ge 1 ] || usage
case "$1" in
  --list) [ $# -eq 1 ] || usage; cmd_list; exit 0 ;;
  --cancel) [ $# -eq 2 ] || usage; cmd_cancel "$2"; exit 0 ;;
  -h|--help) usage ;;
esac

[ $# -ge 3 ] || usage
REF="$1"; TAG="$2"; WHEN="$3"; shift 3
PRE=false; HIDDEN=true; DRY=0
for arg in "$@"; do
  case "$arg" in
    --prerelease) PRE=true ;;
    --no-hidden) HIDDEN=false ;;
    --dry-run) DRY=1 ;;
    *) usage ;;
  esac
done
[[ "$TAG" == v* ]] || die "tag should start with v, e.g. v4.1.0"
cmd_queue "$REF" "$TAG" "$WHEN" "$PRE" "$HIDDEN" "$DRY"
