#!/usr/bin/env python3
"""Janky frames from `dumpsys gfxinfo`. Never touches the device.

  gfxjank.py mark STATE DUMP        Start a run: frames already in DUMP are not counted.
  gfxjank.py collect STATE DUMP     Add the new frames from a `framestats` DUMP to STATE.
  gfxjank.py report STATE DUMP WINDOW THRESHOLD
                                    One key=value line for the frames of every window whose
                                    name contains WINDOW, plus the process totals from DUMP.
                                    Exit 0 under THRESHOLD percent, 1 at or over it, 2 no frames.

framestats keeps only the last 120 frames of each window, so callers collect after every press
and frames are kept by window and IntendedVsync. A dump whose oldest new frame is not right after
the last one kept counts as a gap (frames were lost between two collects).

Both formats work: Android 12 and later judge a frame by its FrameDeadline; older builds have no
deadline, so a frame is janky past one vsync (FrameInterval when present, else JARNFE_VSYNC_MS,
default 16.67). Rows with non-zero Flags (first draw, layout change) are skipped, as the platform
docs advise.
"""
import json
import math
import os
import re
import sys

PROFILE_MARK = "---PROFILEDATA---"
WINDOW_LINE = re.compile(r"^\s*(\S+/\S+)\s+\(visibility=\d+\)\s*$")
SUMMARY = {
    "total": re.compile(r"^Total frames rendered:\s*(\d+)"),
    "janky": re.compile(r"^Janky frames:\s*(\d+)\s*\(([\d.]+)%\)"),
    "legacy": re.compile(r"^Janky frames \(legacy\):\s*(\d+)\s*\(([\d.]+)%\)"),
    "p50": re.compile(r"^50th percentile:\s*(\d+)ms"),
    "p90": re.compile(r"^90th percentile:\s*(\d+)ms"),
    "p99": re.compile(r"^99th percentile:\s*(\d+)ms"),
}
NS_PER_MS = 1_000_000


def vsync_ns():
    try:
        return int(float(os.environ.get("JARNFE_VSYNC_MS", "16.67")) * NS_PER_MS)
    except ValueError:
        return int(16.67 * NS_PER_MS)


def frame(row, header, fallback_vsync):
    """One CSV row -> (intended vsync, duration ns, janky) or None for a row to skip."""
    cells = dict(zip(header, row))
    try:
        if int(cells.get("Flags", "1")) != 0:
            return None
        intended = int(cells["IntendedVsync"])
        completed = int(cells["FrameCompleted"])
    except (KeyError, ValueError):
        return None
    if intended <= 0 or completed <= intended:
        return None
    gpu = int(cells.get("GpuCompleted") or 0)
    done = max(completed, gpu)
    deadline = int(cells.get("FrameDeadline") or 0)
    if deadline > intended:
        janky = done > deadline
    else:
        interval = int(cells.get("FrameInterval") or 0) or fallback_vsync
        janky = done - intended > interval
    return intended, done - intended, janky


def windows(text):
    """framestats dump -> {window name: [(intended, duration, janky), ...]} oldest first."""
    found, name, header, inside = {}, None, None, False
    fallback = vsync_ns()
    for line in text.splitlines():
        match = WINDOW_LINE.match(line)
        if match and not inside:
            name = match.group(1)
            found.setdefault(name, [])
            continue
        if line.strip() == PROFILE_MARK:
            inside, header = not inside, None
            continue
        if not inside or name is None:
            continue
        cells = [cell.strip() for cell in line.strip().rstrip(",").split(",")]
        if header is None:
            header = cells
            continue
        parsed = frame(cells, header, fallback)
        if parsed:
            found[name].append(parsed)
    for rows in found.values():
        rows.sort()
    return found


def summary(text):
    """Process totals from the top of a gfxinfo dump. Missing lines are left out."""
    totals = {}
    for line in text.splitlines():
        line = line.strip()
        for key, pattern in SUMMARY.items():
            match = pattern.match(line)
            if match and key not in totals:
                totals[key] = match.groups()
    return totals


def load(path):
    try:
        with open(path) as handle:
            return json.load(handle)
    except (OSError, ValueError):
        return {"marks": {}, "frames": {}, "gaps": 0}


def save(path, state):
    with open(path, "w") as handle:
        json.dump(state, handle)


def read(path):
    with open(path, errors="replace") as handle:
        return handle.read()


def mark(state_path, dump_path):
    state = {"marks": {}, "frames": {}, "gaps": 0}
    for name, rows in windows(read(dump_path)).items():
        if rows:
            state["marks"][name] = rows[-1][0]
    save(state_path, state)


def collect(state_path, dump_path):
    state = load(state_path)
    for name, rows in windows(read(dump_path)).items():
        kept = state["frames"].setdefault(name, {})
        floor = state["marks"].get(name, 0)
        fresh = [row for row in rows if row[0] > floor and str(row[0]) not in kept]
        last = max((int(key) for key in kept), default=floor)
        older = [row for row in rows if row[0] <= last]
        # Every row is new and the newest kept frame is gone from the buffer: frames fell out.
        if fresh and last and not older:
            state["gaps"] += 1
        for intended, duration, janky in fresh:
            kept[str(intended)] = [duration, janky]
    save(state_path, state)


def percentile(sorted_values, pct):
    if not sorted_values:
        return 0.0
    rank = max(1, math.ceil(pct / 100 * len(sorted_values)))
    return sorted_values[rank - 1]


def report(state_path, dump_path, window, threshold):
    state = load(state_path)
    rows = [
        value
        for name, kept in state["frames"].items()
        if window in name
        for value in kept.values()
    ]
    durations = sorted(duration / NS_PER_MS for duration, _ in rows)
    janky = sum(1 for _, flag in rows if flag)
    pct = 100.0 * janky / len(rows) if rows else 0.0
    totals = summary(read(dump_path))
    fields = [
        f"window={window}",
        f"frames={len(rows)}",
        f"janky={janky}",
        f"jank_pct={pct:.2f}",
        f"p50={percentile(durations, 50):.1f}",
        f"p90={percentile(durations, 90):.1f}",
        f"p99={percentile(durations, 99):.1f}",
        f"gaps={state.get('gaps', 0)}",
        f"process_frames={totals.get('total', ('0',))[0]}",
        f"process_jank_pct={totals.get('janky', ('0', '0'))[1]}",
        f"process_legacy_pct={totals.get('legacy', ('', 'n/a'))[1]}",
        f"process_p50={totals.get('p50', ('0',))[0]}",
        f"process_p90={totals.get('p90', ('0',))[0]}",
        f"process_p99={totals.get('p99', ('0',))[0]}",
    ]
    print(" ".join(fields))
    if not rows:
        return 2
    return 1 if pct >= threshold else 0


def main(argv):
    if len(argv) >= 3 and argv[0] == "mark":
        mark(argv[1], argv[2])
        return 0
    if len(argv) >= 3 and argv[0] == "collect":
        collect(argv[1], argv[2])
        return 0
    if len(argv) >= 5 and argv[0] == "report":
        try:
            threshold = float(argv[4])
        except ValueError:
            print(f"bad threshold: {argv[4]}", file=sys.stderr)
            return 2
        return report(argv[1], argv[2], argv[3], threshold)
    print(__doc__, file=sys.stderr)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
