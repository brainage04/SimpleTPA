#!/usr/bin/env python3
"""Check a filmed clip's frame rate, repeated frames and PTS gaps per stage.

All checks read the encoded film. A frame whose decoded picture, chroma included, is
bit-identical to the one before is an exact repeat and fails its stage wherever it is: in motion,
in a still scene or in a hold. A pair of neighbouring frames whose 160x90 luma differs by no more
than REPEAT_MAD (or REPEAT_LEVEL_FRACTION of the scene's median pair difference, if more)
overall and by no more than REPEAT_BLOCK_MAD in every 10x10-pixel block is a candidate repeat, so
a frame that gains a chat line, a key highlight or a counter digit is not one. The scene is the
pairs within MOTION_WINDOW_PAIRS on either side. Where its median pair difference is at least
MOTION_LEVEL_MAD the scene moves and the candidate fails the stage, and below it the scene is still
and the pair is only counted in stillSceneNearIdenticalFrames.

When --events gives the recording's mmc-events-1 log, candidate repeats inside a declared hold
(hold_start to hold_end) are judged as still-scene frames instead of repeats in a moving scene,
while exact repeats still fail everywhere. Outside a hold a candidate repeat is a warning when
the events log shows no stall across the pair. Client tick and server_tick_timing events prove
progress; client tick completion gaps over CLIENT_TICK_STALL_MS, missing server ticks, late render or
video frames, and the absence of positive progress evidence make it a failure. Exact repeats stay failures everywhere. The --events
option expects the uncut stage timeline
that trim_stages.py wrote (with sourceStartMillis on every stage), not a film recut-repeats.py
has edited. A run of more than SHORT_REPEAT_RUN_FRAMES candidate pairs is a scripted hold, and no
length of hold fails the film. MMC's rule R3 runs after recording (scripts/flipbook.py:892-914)
to catch freezes outside declared holds, and excuses declared holds (scripts/flipbook.py:897,
904-905). Inside a declared hold, a freeze whose encoded frames are not hash-identical therefore
passes both checks. The 160x90 score only flags candidates: recut-repeats.py deletes a frame only
when a full-resolution comparison agrees.
"""

import argparse
import csv
import json
import math
import statistics
import subprocess
import sys
from pathlib import Path

from frame_progress import frame_progress

MIN_FPS = 29.7
TARGET_FPS = 30.0
MILLIS_PER_SECOND = 1000.0
MAX_PTS_GAP_FRAMES = 1.5
# ClientGameTestStages.endStage finishes the pacing hold right before stage_end and then waits
# holdAfterTicks (ClientGameTestStages.java:147-155), while trim_stages.py appends TRAIL (0.12 s,
# scripts/trim_stages.py:29,249-250) after stage_end. A hold ending within one game tick (50 ms at
# 20 TPS) of stage_end covers that trail.
STAGE_END_HOLD_TOLERANCE_MS = 50.0
# The captured screen lags the event log by one frame (scripts/flipbook.py:107), so the first
# post-hold pair can still show the held frame one frame past ceil(hold_end).
HOLD_END_SCREEN_LAG_FRAMES = 1
# trim_stages.py joins touching or overlapping stage windows with "+" (scripts/trim_stages.py:265).
MERGED_STAGE_SEPARATOR = "+"
REPEAT_PIXEL_WIDTH = 160
REPEAT_PIXEL_HEIGHT = 90
REPEAT_BLOCK_PIXELS = 10
# Most pairs between identical game frames in take 12 differ by 0.000-0.020 over the frame (codec
# noise; about one pair in five reaches 0.08-0.1), and its slowest moving scene steps by 0.02+.
REPEAT_MAD = 0.02
# Take 12's resetfalloff stage has one pair at 0.042 in a stage whose median pair is 2.0, and no
# pair between 0.042 and 0.22: a repeated slot that the encoder coded with extra noise.
REPEAT_LEVEL_FRACTION = 0.1
# The quietest repeated slots of take 12's moving stages move their busiest block by 0.01-0.19; a
# 3x3-pixel change of 16 levels moves it by 1.0.
REPEAT_BLOCK_MAD = 0.5
# Half a second of pairs on either side judges whether the scene around a repeat moves. Take 12's
# still stages have a median pair of 0.010 or less and its moving stages 0.04 or more.
MOTION_WINDOW_PAIRS = 15
MOTION_LEVEL_MAD = 0.03
SHORT_REPEAT_RUN_FRAMES = 12


def run(command):
    return subprocess.run(command, check=True, capture_output=True, text=True).stdout


def frame_times(video):
    output = run([
        "ffprobe",
        "-v",
        "error",
        "-select_streams",
        "v:0",
        "-show_frames",
        "-show_entries",
        "frame=best_effort_timestamp_time",
        "-of",
        "json",
        str(video),
    ])
    return [float(frame["best_effort_timestamp_time"]) for frame in json.loads(output)["frames"]]


def frame_hashes(video):
    output = run([
        "ffmpeg", "-v", "error", "-i", str(video), "-map", "0:v:0", "-f", "framemd5", "-",
    ])
    return [
        line.rsplit(",", 1)[-1].strip()
        for line in output.splitlines()
        if line and not line.startswith("#")
    ]


def read_exact(stream, size):
    chunk = b""
    while len(chunk) < size:
        part = stream.read(size - len(chunk))
        if not part:
            break
        chunk += part
    return chunk


def frame_runs(frames):
    """The [first, last] runs of consecutive frame indexes in an ascending list."""
    runs = []
    for frame in frames:
        if runs and frame == runs[-1][1] + 1:
            runs[-1][1] = frame
        else:
            runs.append([frame, frame])
    return runs


def select_expression(frames):
    """An ffmpeg select expression that keeps the frames with these indexes, in order."""
    return "+".join(f"between(n,{first},{last})" for first, last in frame_runs(frames))


def decoded_differences(video, count, frames=None):
    """Mean and largest block mean of each frame's absolute luma difference from the one before.

    With frames, the film is first cut to those frame indexes and count is how many that leaves.
    """
    size = REPEAT_PIXEL_WIDTH * REPEAT_PIXEL_HEIGHT
    cut = f"select='{select_expression(frames)}'," if frames is not None else ""
    proc = subprocess.Popen([
        "ffmpeg", "-v", "error", "-i", str(video), "-map", "0:v:0",
        "-vf", f"{cut}scale={REPEAT_PIXEL_WIDTH}:{REPEAT_PIXEL_HEIGHT},format=gray",
        "-fps_mode", "passthrough", "-an", "-f", "rawvideo", "-pix_fmt", "gray", "-",
    ], stdout=subprocess.PIPE)
    means = [float("inf")] * count
    blocks = [float("inf")] * count
    previous = None
    index = 0
    while index < count:
        frame = read_exact(proc.stdout, size)
        if len(frame) < size:
            break
        if previous is not None:
            difference = [abs(a - b) for a, b in zip(frame, previous)]
            means[index] = sum(difference) / size
            blocks[index] = largest_block_mean(difference)
        previous = frame
        index += 1
    proc.stdout.close()
    proc.wait()
    if index != count:
        raise ValueError(f"Decoded {index} pixel frames but {count} timestamps")
    return means, blocks


def largest_block_mean(difference):
    block_area = REPEAT_BLOCK_PIXELS * REPEAT_BLOCK_PIXELS
    largest = 0.0
    for top in range(0, REPEAT_PIXEL_HEIGHT, REPEAT_BLOCK_PIXELS):
        for left in range(0, REPEAT_PIXEL_WIDTH, REPEAT_BLOCK_PIXELS):
            total = 0
            for row in range(top, top + REPEAT_BLOCK_PIXELS):
                start = row * REPEAT_PIXEL_WIDTH + left
                total += sum(difference[start:start + REPEAT_BLOCK_PIXELS])
            largest = max(largest, total / block_area)
    return largest


def flag_runs(flags):
    runs = []
    index = 1
    while index < len(flags):
        if flags[index]:
            first = index
            while index + 1 < len(flags) and flags[index + 1]:
                index += 1
            runs.append((first, index))
        index += 1
    return runs


def repeat_flags(means, blocks, hold_frames=None):
    """Flags for repeats in moving scenes and for near-identical pairs in still scenes."""
    count = len(means)
    levels = [
        statistics.median(means[max(1, pair - MOTION_WINDOW_PAIRS):pair + MOTION_WINDOW_PAIRS + 1])
        if pair else 0.0
        for pair in range(count)
    ]
    same_slot = [
        mean <= max(REPEAT_MAD, REPEAT_LEVEL_FRACTION * level) and block <= REPEAT_BLOCK_MAD
        for mean, block, level in zip(means, blocks, levels)
    ]
    repeats = [False] * count
    still = [False] * count
    for first, last in flag_runs(same_slot):
        if last - first + 1 > SHORT_REPEAT_RUN_FRAMES:
            continue
        for frame in range(first, last + 1):
            if levels[frame] >= MOTION_LEVEL_MAD and not (hold_frames and hold_frames[frame]):
                repeats[frame] = True
            else:
                still[frame] = True
    return repeats, still


def event_time_millis(event, events_path, line_number, kind):
    value = event.get("time_millis")
    if isinstance(value, bool) or not isinstance(value, (int, float)) or not math.isfinite(value):
        raise ValueError(f"{events_path} line {line_number} is a {kind} with no valid time_millis")
    return float(value)


def read_stage_holds(events_path):
    """Per-stage start, end and (hold_start, hold_end) millisecond spans from an events log."""
    stages_by_id = {}
    current_stage = None
    open_hold_start = None
    for line_number, line in enumerate(events_path.read_text(errors="replace").splitlines(), start=1):
        if not line.strip():
            continue
        try:
            event = json.loads(line)
        except ValueError as error:
            raise ValueError(f"{events_path} line {line_number} is not valid JSON: {error}") from error
        if not isinstance(event, dict):
            raise ValueError(f"{events_path} line {line_number} is not a JSON object")
        kind = event.get("event")
        if kind == "stage_start":
            if open_hold_start is not None:
                raise ValueError(f"{events_path} line {line_number} opens a stage with an unclosed hold")
            stage_id = event.get("stage_id")
            if not isinstance(stage_id, str) or not stage_id:
                raise ValueError(f"{events_path} line {line_number} is a stage_start with no stage_id")
            if current_stage is not None:
                raise ValueError(
                    f"{events_path} line {line_number} opens stage {stage_id} "
                    f"while stage {current_stage['stage']} is still open"
                )
            time_ms = event_time_millis(event, events_path, line_number, kind)
            current_stage = {"stage": stage_id, "start": time_ms, "end": None, "holds": []}
            stages_by_id.setdefault(stage_id, []).append(current_stage)
        elif kind == "hold_start":
            if current_stage is not None:
                if open_hold_start is not None:
                    raise ValueError(f"{events_path} line {line_number} nests hold_start inside a hold")
                open_hold_start = event_time_millis(event, events_path, line_number, kind)
        elif kind == "hold_end":
            if current_stage is not None:
                if open_hold_start is None:
                    raise ValueError(f"{events_path} line {line_number} has hold_end without hold_start")
                time_ms = event_time_millis(event, events_path, line_number, kind)
                if time_ms < open_hold_start:
                    raise ValueError(f"{events_path} line {line_number} has hold_end before hold_start")
                current_stage["holds"].append((open_hold_start, time_ms))
                open_hold_start = None
        elif kind == "stage_end":
            if open_hold_start is not None:
                raise ValueError(f"{events_path} line {line_number} ends a stage with an unclosed hold")
            stage_id = event.get("stage_id")
            if not isinstance(stage_id, str) or not stage_id:
                raise ValueError(f"{events_path} line {line_number} is a stage_end with no stage_id")
            if current_stage is None:
                raise ValueError(f"{events_path} line {line_number} has stage_end for {stage_id} without stage_start")
            if current_stage["stage"] != stage_id:
                raise ValueError(
                    f"{events_path} line {line_number} ends stage {stage_id} "
                    f"while stage {current_stage['stage']} is open"
                )
            time_ms = event_time_millis(event, events_path, line_number, kind)
            if time_ms < current_stage["start"]:
                raise ValueError(f"{events_path} line {line_number} has stage_end before stage_start")
            current_stage["end"] = time_ms
            current_stage = None
    if open_hold_start is not None:
        raise ValueError(f"{events_path} ends with an unclosed hold")
    if current_stage is not None:
        raise ValueError(f"{events_path} ends with an unclosed stage {current_stage['stage']}")
    return stages_by_id


def stage_source_start_millis(stage):
    value = stage.get("sourceStartMillis")
    if isinstance(value, bool) or not isinstance(value, (int, float)) or not math.isfinite(value):
        raise ValueError(
            f"Stage {stage['stage']} has no valid sourceStartMillis: "
            "re-run trim_stages.py to record each clip's source start time"
        )
    return float(value)


def declared_hold_frames(stages, events_path, frame_count):
    """Boolean mask of film frames covered by a declared hold in the events log.

    trim_stages.py starts each clip on its opening caption frame (scripts/trim_stages.py:189-211)
    and records that first kept frame's source timestamp as sourceStartMillis
    (scripts/trim_stages.py:550,559-565). Frame k of the stage sits at
    sourceStartMillis + (k - startFrame) / TARGET_FPS * 1000. Using floor for hold_start and
    ceil plus HOLD_END_SCREEN_LAG_FRAMES for hold_end covers every pair (frame - 1, frame) that
    shows the held scene. A hold ending within STAGE_END_HOLD_TOLERANCE_MS of a component stage's
    stage_end extends through the clip's trail for the final component, or up to the next
    component's stage_start in a merged stage. Frame startFrame itself pairs across the cut from
    the previous stage and is not marked.
    """
    stages_by_id = read_stage_holds(events_path)
    consumed = {}
    held = [False] * frame_count
    for stage in stages:
        start_frame = stage["startFrame"]
        end_frame = stage["endFrameExclusive"]
        origin_ms = stage_source_start_millis(stage)
        part_records = []
        for part_id in stage["stage"].split(MERGED_STAGE_SEPARATOR):
            records = stages_by_id.get(part_id, [])
            index = consumed.get(part_id, 0)
            if index >= len(records):
                raise ValueError(f"Events log has no stage_start for stage {part_id}")
            consumed[part_id] = index + 1
            part_records.append(records[index])
        for record_index, record in enumerate(part_records):
            is_final_part = record_index == len(part_records) - 1
            for hold_start_ms, hold_end_ms in record["holds"]:
                first_rel = math.floor(
                    (hold_start_ms - origin_ms) / MILLIS_PER_SECOND * TARGET_FPS
                )
                near_stage_end = (
                    record["end"] is not None
                    and record["end"] - hold_end_ms <= STAGE_END_HOLD_TOLERANCE_MS
                )
                if near_stage_end and is_final_part:
                    last_rel = end_frame - start_frame - 1
                elif near_stage_end:
                    next_start_ms = part_records[record_index + 1]["start"]
                    trail_end_ms = max(hold_end_ms, next_start_ms)
                    last_rel = math.floor(
                        (trail_end_ms - origin_ms) / MILLIS_PER_SECOND * TARGET_FPS
                    )
                else:
                    last_rel = (
                        math.ceil((hold_end_ms - origin_ms) / MILLIS_PER_SECOND * TARGET_FPS)
                        + HOLD_END_SCREEN_LAG_FRAMES
                    )
                first = max(start_frame + 1, start_frame + first_rel)
                last = min(end_frame - 1, start_frame + last_rel)
                for frame in range(first, last + 1):
                    held[frame] = True
    return held


def read_event_records(events_path):
    """The JSON objects of an mmc-events-1 log."""
    events = []
    for line_number, line in enumerate(events_path.read_text(errors="replace").splitlines(), start=1):
        if not line.strip():
            continue
        try:
            event = json.loads(line)
        except ValueError as error:
            raise ValueError(f"{events_path} line {line_number} is not valid JSON: {error}") from error
        if not isinstance(event, dict):
            raise ValueError(f"{events_path} line {line_number} is not a JSON object")
        events.append(event)
    return events


def film_source_times_millis(stages, frame_count):
    """The uncut recording time of every film frame, from each clip's sourceStartMillis."""
    source_ms = [None] * frame_count
    for stage in stages:
        origin_ms = stage_source_start_millis(stage)
        for frame in range(stage["startFrame"], stage["endFrameExclusive"]):
            source_ms[frame] = origin_ms + (frame - stage["startFrame"]) / TARGET_FPS * MILLIS_PER_SECOND
    return source_ms


def classify_candidate_repeats(stages, events, candidate_repeats, late_frames):
    """Split moving-scene candidate repeats into failures with stall evidence and warnings without it."""
    source_ms = film_source_times_millis(stages, len(candidate_repeats))
    failures = [False] * len(candidate_repeats)
    warnings = [False] * len(candidate_repeats)
    details = []
    for frame, candidate in enumerate(candidate_repeats):
        if not candidate:
            continue
        start_ms = source_ms[frame - 1]
        end_ms = source_ms[frame]
        progress = frame_progress(events, start_ms, end_ms)
        evidence = progress.evidence
        stalled = progress.stalled
        if frame in late_frames:
            stalled = True
            evidence = (evidence + "; " if evidence else "") + "the video frame itself is late"
        if stalled or not progress.advanced:
            failures[frame] = True
            classification = "failure"
            if not stalled:
                evidence = (evidence + "; " if evidence else "") + "no positive tick or server timing evidence"
        else:
            warnings[frame] = True
            classification = "warning"
        details.append({
            "frame": frame,
            "stage": stage_for_frame(stages, frame),
            "sourceStartMillis": start_ms,
            "sourceEndMillis": end_ms,
            "gameAdvanced": progress.advanced,
            "classification": classification,
            "evidence": evidence,
        })
    return failures, warnings, details


def stage_for_frame(stages, frame):
    for stage in stages:
        if stage["startFrame"] <= frame < stage["endFrameExclusive"]:
            return stage["stage"]
    raise ValueError(f"Frame {frame} is outside the stage list")


def check(video, stages_path, csv_path=None, json_path=None, events_path=None):
    stages = json.loads(stages_path.read_text())
    times = frame_times(video)
    hashes = frame_hashes(video)
    if len(times) != len(hashes):
        raise ValueError(f"Decoded {len(times)} timestamps but {len(hashes)} frame hashes")
    if not times:
        raise ValueError("The video has no frames")
    if stages[0]["startFrame"] != 0 or stages[-1]["endFrameExclusive"] != len(times):
        raise ValueError("The stage list does not cover every video frame")
    for previous, current in zip(stages, stages[1:]):
        if previous["endFrameExclusive"] != current["startFrame"]:
            raise ValueError("The stage list has a gap or overlap")
    duration = times[-1] - times[0]
    hold_frames = (
        declared_hold_frames(stages, events_path, len(times))
        if events_path is not None
        else None
    )
    means, blocks = decoded_differences(video, len(times))
    candidate_repeats, still_scene = repeat_flags(means, blocks, hold_frames)
    exact_repeats = [False] + [current == previous for previous, current in zip(hashes, hashes[1:])]
    gaps = [current - previous for previous, current in zip(times, times[1:])]
    bad_gaps = [
        frame for frame, gap in enumerate(gaps, start=1)
        if gap > MAX_PTS_GAP_FRAMES / TARGET_FPS
    ]
    if events_path is None:
        candidate_failures = candidate_repeats
        progress_warnings = [False] * len(times)
        progress_details = []
    else:
        candidate_failures, progress_warnings, progress_details = classify_candidate_repeats(
            stages, read_event_records(events_path), candidate_repeats, set(bad_gaps),
        )
    progress_warnings = [warning and not exact for warning, exact in zip(progress_warnings, exact_repeats)]
    for detail in progress_details:
        if exact_repeats[detail["frame"]]:
            detail["classification"] = "failure"
            detail["evidence"] = "the encoded frame is bit-identical to the one before"
    repeated = [
        exact or (candidate and failure)
        for exact, candidate, failure in zip(exact_repeats, candidate_repeats, candidate_failures)
    ]
    stage_names = [stage_for_frame(stages, frame) for frame in range(len(times))]

    summaries = []
    for stage in stages:
        start = stage["startFrame"]
        end = stage["endFrameExclusive"]
        stage_times = times[start:end]
        span = stage_times[-1] - stage_times[0]
        fps = (end - start - 1) / span if span > 0 else 0.0
        repeated_frames = sum(repeated[start:end])
        still_scene_frames = sum(still_scene[start:end])
        passed = fps >= MIN_FPS and repeated_frames == 0
        summaries.append({
            "stage": stage["stage"],
            "startFrame": start,
            "endFrameExclusive": end,
            "frames": end - start,
            "durationSeconds": span,
            "fps": fps,
            "repeatedFrames": repeated_frames,
            "exactRepeatedFrames": sum(exact_repeats[start:end]),
            "stillSceneNearIdenticalFrames": still_scene_frames,
            "nearIdenticalWarnings": sum(progress_warnings[start:end]),
            "passed": passed,
        })

    report = {
        "video": str(video.resolve()),
        "frames": len(times),
        "durationSeconds": duration,
        "minimumFps": MIN_FPS,
        "maximumPtsGapSeconds": max(gaps, default=0.0),
        "ptsGapFailures": bad_gaps,
        "repeatedPixelRunFrames": sum(candidate_repeats),
        "exactRepeatedFrames": sum(exact_repeats),
        "stillSceneNearIdenticalFrames": sum(still_scene),
        "nearIdenticalWarnings": sum(progress_warnings),
        "nearIdenticalWarningDetails": [detail for detail in progress_details if detail["classification"] == "warning"],
        "nearIdenticalRepeatDetails": progress_details,
        "shortRepeatRunLimitFrames": SHORT_REPEAT_RUN_FRAMES,
        "stages": summaries,
        "passed": all(stage["passed"] for stage in summaries) and not bad_gaps,
    }
    if csv_path is not None:
        with csv_path.open("w", newline="") as output:
            writer = csv.writer(output)
            writer.writerow(["frame", "pts_seconds", "stage", "repeated", "near_identical_warning", "pts_gap_seconds"])
            for frame, time in enumerate(times):
                writer.writerow([
                    frame,
                    f"{time:.6f}",
                    stage_names[frame],
                    str(repeated[frame]).lower(),
                    str(progress_warnings[frame]).lower(),
                    f"{gaps[frame - 1]:.6f}" if frame else "0.000000",
                ])
    if json_path is not None:
        json_path.write_text(json.dumps(report, indent=2) + "\n")
    return report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("video", type=Path)
    parser.add_argument("stages", type=Path)
    parser.add_argument("--frames-csv", type=Path)
    parser.add_argument("--report-json", type=Path)
    parser.add_argument("--events", type=Path)
    args = parser.parse_args()
    try:
        report = check(args.video, args.stages, args.frames_csv, args.report_json, args.events)
    except (ValueError, OSError, subprocess.CalledProcessError) as error:
        parser.exit(1, f"check-film: {error}\n")
    print(json.dumps(report, indent=2))
    return 0 if report["passed"] else 1


if __name__ == "__main__":
    sys.exit(main())
