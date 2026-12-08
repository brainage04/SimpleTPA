#!/usr/bin/env python3
"""Mutation and fixture tests for check-film.py.

Repeats in a moving scene, bit-identical frames anywhere (including inside declared holds) and PTS
gaps must fail the film. A repeated slot that carries a new caption, a slowly creeping still scene,
a still scene with no repeated frame and near-identical frames inside a declared hold (when
--events is given) must not.
"""

import json
import subprocess
import tempfile
from pathlib import Path

CHECK = Path(__file__).with_name("check-film.py")
LOOP_START = 30
SHORT_LOOPS = (1, 10, 12)
HOLD_LOOPS = (30, 40)
SLOW_CONTRAST = 0.15
GAP_AT_FRAME = 40
GAP_SECONDS = 0.0667
# One pixel that steps right every frame in a still scene: every pair differs, so nothing repeats,
# and the scene stays near-still for the whole 2 s clip.
CREEPING_PIXEL = "geq=lum='if(eq(Y\\,0)*eq(X\\,mod(N\\,160))\\,255\\,lum(X\\,Y))':cb='cb(X,Y)':cr='cr(X,Y)'"
MOVING_SOURCE = "testsrc2=size=160x90:rate=30"
STILL_SOURCE = "color=c=gray:size=160x90:rate=30"
# A box that jumps 8 pixels every 10 frames: nine identical pairs between jumps in a still scene.
STILL_JUMPING_BOX = ",".join(
    f"drawbox=x={10 + 8 * jump}:y=40:w=8:h=8:color=white:t=fill"
    f":enable='between(n,{10 * jump},{10 * jump + 9})'"
    for jump in range(6)
)
# Six groups of ten frames with the box in one place: nine identical pairs in each, 54 in all.
STILL_IDENTICAL_PAIRS = 54
# Three by three pixels 16 levels off the slow scene: 0.01 over the frame, 1.0 in one block.
FAINT_CAPTION = f"drawbox=x=40:y=40:w=3:h=3:color=0x909090:t=fill:enable='gte(n,{LOOP_START})'"
# Lossless, so a repeated slot is bit-identical. At crf 12 to 18 the encoder re-codes a repeated
# slot with a different error, up to 0.05 over the frame and 1.2 in a block of a busy scene; the
# bars' allowance for that comes from take 12, not from these clips.
TEST_ENCODE = ("-c:v", "libx264", "-crf", "0", "-pix_fmt", "yuv420p")
TESTDATA = Path(__file__).with_name("testdata")
# Extracted from take 4's simpletpa.accept stage (frames 121-240 of t4-new/film.mp4):
#   ffmpeg -v error -y -i t4-new/film.mp4 \
#     -vf "select='between(n,121,240)',settb=1/30,setpts=N,scale=480:270" \
#     -fps_mode passthrough -an -c:v libx264 -preset medium -crf 18 -pix_fmt yuv420p \
#     tools/testdata/accept-take4.mp4
# Events are the stage_start, hold_start, hold_end and stage_end lines for simpletpa.accept.
ACCEPT_VIDEO = TESTDATA / "accept-take4.mp4"
ACCEPT_STAGES = TESTDATA / "accept-take4.stages.json"
ACCEPT_EVENTS = TESTDATA / "accept-take4.events.jsonl"
ACCEPT_STAGE = "simpletpa.accept"
ACCEPT_FPS = 30
# Frame 60 sits inside the 58-tick post-teleport hold (about frames 30-119 of accept-take4.mp4).
HOLD_EXACT_DUPLICATE_FRAME = 60
MILLIS_PER_SECOND = 1000.0
SYNTH_DURATION_SECONDS = 4
SYNTH_CLIP_FRAMES = 60
MERGED_CLIP_FRAMES = 70
SYNTH_BASE_MS = 10_000.0
SECOND_STAGE_OFFSET_MS = 10_000.0
LUMA_MIDPOINT = 128
OUTSIDE_HOLD_START_FRAME = 10
OUTSIDE_HOLD_END_FRAME = 20
OUTSIDE_HOLD_INSIDE_FRAME = 15
OUTSIDE_HOLD_OUTSIDE_FRAME = 45
DELAYED_ORIGIN_SHIFT_FRAMES = 6
DELAYED_HOLD_START_FRAME = 15
DELAYED_HOLD_END_FRAME = 27
DELAYED_INSIDE_TRUE_HOLD_FRAME = 11
DELAYED_OUTSIDE_TRUE_HOLD_FRAME = 25
MERGED_A_HOLD_START_FRAME = 15
MERGED_A_END_FRAME = 30
MERGED_B_START_FRAME = 33
MERGED_B_END_FRAME = 66
MERGED_TRAIL_REPEAT_FRAME = 32
MERGED_B_MOVING_REPEAT_FRAME = 34
TWO_STAGE_SPLIT_FRAME = 30
SECOND_STAGE_HOLD_END_REL_FRAME = 15
SECOND_STAGE_HOLD_REPEAT_FRAME = 35


def frame_millis(base_ms, frame):
    return base_ms + frame / ACCEPT_FPS * MILLIS_PER_SECOND


def write_events(path, records):
    path.write_text("".join(json.dumps(record) + "\n" for record in records))


def synthetic_candidate_clip(video, total_frames, repeat_frames):
    """Synthesize a 30 fps moving clip with non-exact candidate repeats at `repeat_frames`."""
    filters = ["format=yuv420p"]
    for frame in sorted(repeat_frames):
        filters.append(f"loop=loop=1:size=1:start={frame}")
    filters.append(f"trim=end_frame={total_frames}")
    filters.append(f"settb=1/{ACCEPT_FPS}")
    filters.append("setpts=N")
    if repeat_frames:
        condition = "+".join(f"eq(N\\,{frame})" for frame in sorted(repeat_frames))
        filters.append(
            f"geq=lum='if(({condition})*eq(X\\,0)*eq(Y\\,0)\\,"
            f"if(gt(lum(X\\,Y)\\,{LUMA_MIDPOINT})\\,lum(X\\,Y)-1\\,lum(X\\,Y)+1)\\,"
            f"lum(X\\,Y))':cb='cb(X,Y)':cr='cr(X,Y)'"
        )
    run([
        "ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-t", str(SYNTH_DURATION_SECONDS),
        "-i", MOVING_SOURCE, "-vf", ",".join(filters), *TEST_ENCODE, str(video),
    ])


def assert_clean_failure(code, report, stderr, label, *expected_tokens):
    print(f"{label}: exit {code}, stderr {stderr.strip()}")
    assert code != 0, f"{label} succeeded unexpectedly"
    assert report is None, f"{label} wrote a report despite failing"
    assert "Traceback" not in stderr, f"{label} printed a traceback: {stderr}"
    assert "check-film:" in stderr, f"{label} did not print a check-film error: {stderr}"
    for token in expected_tokens:
        assert token in stderr, f"{label} error did not mention {token!r}: {stderr}"


def run_check(video, stages, report_path, events=None):
    command = ["python3", str(CHECK), str(video), str(stages), "--report-json", str(report_path)]
    if events is not None:
        command += ["--events", str(events)]
    result = subprocess.run(command, capture_output=True, text=True)
    report = json.loads(report_path.read_text()) if report_path.exists() else None
    return result.returncode, report, result.stderr


def run(command):
    subprocess.run(command, check=True, capture_output=True)


def frame_count(video):
    return int(subprocess.run([
        "ffprobe", "-v", "error", "-count_frames", "-select_streams", "v:0",
        "-show_entries", "stream=nb_read_frames", "-of", "csv=p=0", str(video),
    ], check=True, capture_output=True, text=True).stdout.strip())


def mutant(video, work, name, loop_frames, gap=False, contrast=None, source=MOVING_SOURCE,
           after=()):
    filters = [f"loop=loop={loop_frames}:size=1:start={LOOP_START}"] if loop_frames else []
    if contrast is not None:
        filters.append(f"eq=contrast={contrast}")
    filters.extend(after)
    if gap:
        filters.append(f"setpts=PTS+({GAP_SECONDS}/TB)*gte(N\\,{GAP_AT_FRAME})")
    run([
        "ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-t", "2",
        "-i", source, "-vf", ",".join(filters) or "null",
        *TEST_ENCODE, str(video),
    ])
    stages = work / f"{name}.stages.json"
    stages.write_text(json.dumps([
        {"stage": name, "startFrame": 0, "endFrameExclusive": frame_count(video)}
    ]))
    report = work / f"{name}.report.json"
    result = subprocess.run(
        ["python3", str(CHECK), str(video), str(stages), "--report-json", str(report)],
        capture_output=True, text=True,
    )
    return result.returncode, json.loads(report.read_text())


with tempfile.TemporaryDirectory() as folder:
    work = Path(folder)
    for loop_frames in SHORT_LOOPS:
        code, report = mutant(work / f"repeat{loop_frames}.mp4", work,
                              f"repeat{loop_frames}", loop_frames)
        stage = report["stages"][0]
        print(f"loop {loop_frames:2d}: exit {code}, repeats {stage['repeatedFrames']}")
        assert code != 0, f"the {loop_frames}-frame repeat passed"
        assert stage["repeatedFrames"] > 0, f"the {loop_frames}-frame repeat was not detected"

    for loop_frames in SHORT_LOOPS:
        name = f"slow-repeat{loop_frames}"
        code, report = mutant(work / f"{name}.mp4", work, name, loop_frames, contrast=SLOW_CONTRAST)
        stage = report["stages"][0]
        print(f"slow scene loop {loop_frames:2d}: exit {code}, repeats {stage['repeatedFrames']}")
        assert code != 0, f"the {loop_frames}-frame repeat in a slow scene passed"
        assert stage["repeatedFrames"] > 0, (
            f"the {loop_frames}-frame repeat in a slow scene was not detected"
        )

    for loop_frames in HOLD_LOOPS:
        code, report = mutant(work / f"hold{loop_frames}.mp4", work,
                              f"hold{loop_frames}", loop_frames)
        stage = report["stages"][0]
        print(f"hold {loop_frames:2d}: exit {code}, decoded repeats "
              f"{report['repeatedPixelRunFrames']}, exact repeats {stage['exactRepeatedFrames']}")
        assert report["repeatedPixelRunFrames"] == 0, (
            "a hold longer than the short-repeat limit was counted as a short decoded repeat"
        )
        assert code != 0, f"a {loop_frames}-frame hold of bit-identical frames passed"
        assert stage["exactRepeatedFrames"] >= loop_frames - 1, "the exact repeats were not found"

    code, report = mutant(work / "still.mp4", work, "still", 0, source=STILL_SOURCE,
                          after=(STILL_JUMPING_BOX,))
    stage = report["stages"][0]
    print(f"still scene with a jumping box: exit {code}, exact repeats "
          f"{stage['exactRepeatedFrames']}, still-scene near-identical "
          f"{stage['stillSceneNearIdenticalFrames']}")
    assert code != 0, "bit-identical frames between the jumps of a still scene passed"
    assert stage["exactRepeatedFrames"] == STILL_IDENTICAL_PAIRS

    code, report = mutant(work / "creep.mp4", work, "creep", 0, source=STILL_SOURCE,
                          after=(CREEPING_PIXEL,))
    stage = report["stages"][0]
    print(f"2 s still scene with a creeping pixel: exit {code}, repeats {stage['repeatedFrames']}, "
          f"exact repeats {stage['exactRepeatedFrames']}")
    assert stage["exactRepeatedFrames"] == 0, "the creeping pixel left a bit-identical pair"
    assert code == 0, "a still scene with no repeated frame failed"

    code, report = mutant(work / "plain.mp4", work, "plain", 1, contrast=SLOW_CONTRAST)
    plain = report["stages"][0]["repeatedFrames"]
    code, report = mutant(work / "caption.mp4", work, "caption", 1, contrast=SLOW_CONTRAST,
                          after=(FAINT_CAPTION,))
    caption = report["stages"][0]["repeatedFrames"]
    print(f"repeated slot in a slow scene: {plain} repeats; carrying a new caption: {caption}")
    assert plain == 1, "the repeated slot without a caption was not found"
    assert caption == 0, "a repeated slot that carries a new caption was dropped as a repeat"

    code, report = mutant(work / "gap.mp4", work, "gap", 0, gap=True)
    print(f"gap: exit {code}, failures {report['ptsGapFailures']}")
    assert code != 0, "the PTS gap passed"
    assert GAP_AT_FRAME in report["ptsGapFailures"], "the PTS gap was not detected"

    code, report, stderr = run_check(ACCEPT_VIDEO, ACCEPT_STAGES, work / "accept-plain.report.json")
    assert report is not None, f"check-film wrote no report without --events: {stderr}"
    stage = report["stages"][0]
    plain_repeats = stage["repeatedFrames"]
    plain_still = stage["stillSceneNearIdenticalFrames"]
    print(f"accept window without --events: exit {code}, repeats {plain_repeats}, "
          f"exact repeats {stage['exactRepeatedFrames']}")
    assert code != 0, "the accept window passed without --events"
    assert plain_repeats > 0, "the accept window had no candidate repeats without --events"
    assert stage["exactRepeatedFrames"] == 0, "the accept fixture contains an exact repeat"

    code, report, stderr = run_check(
        ACCEPT_VIDEO, ACCEPT_STAGES, work / "accept-events.report.json", events=ACCEPT_EVENTS,
    )
    assert code == 0 and report is not None, (
        f"the accept window failed with --events (exit {code}): {stderr}"
    )
    stage = report["stages"][0]
    print(f"accept window with --events: exit {code}, repeats {stage['repeatedFrames']}, "
          f"still-scene near-identical {stage['stillSceneNearIdenticalFrames']}")
    assert stage["repeatedFrames"] == 0, "candidate repeats inside declared holds still failed"
    assert report["repeatedPixelRunFrames"] == 0, (
        "candidate repeats inside declared holds were still counted in repeatedPixelRunFrames"
    )
    assert stage["stillSceneNearIdenticalFrames"] == plain_repeats + plain_still, (
        "candidate repeats inside declared holds were not counted as still-scene frames"
    )

    hold_dup = work / "accept-hold-dup.mp4"
    run([
        "ffmpeg", "-v", "error", "-y", "-i", str(ACCEPT_VIDEO),
        "-vf", f"loop=loop=1:size=1:start={HOLD_EXACT_DUPLICATE_FRAME},settb=1/{ACCEPT_FPS},setpts=N",
        "-fps_mode", "passthrough", "-an", *TEST_ENCODE, str(hold_dup),
    ])
    accept_source_start_ms = json.loads(ACCEPT_STAGES.read_text())[0]["sourceStartMillis"]
    hold_dup_stages = work / "accept-hold-dup.stages.json"
    hold_dup_stages.write_text(json.dumps([
        {
            "stage": ACCEPT_STAGE,
            "startFrame": 0,
            "endFrameExclusive": frame_count(hold_dup),
            "sourceStartMillis": accept_source_start_ms,
        }
    ]))
    code, report, stderr = run_check(
        hold_dup, hold_dup_stages, work / "accept-hold-dup.report.json", events=ACCEPT_EVENTS,
    )
    assert report is not None, f"check-film wrote no report on hold exact duplicate: {stderr}"
    stage = report["stages"][0]
    print(f"accept window with an exact duplicate inside the hold: exit {code}, "
          f"repeats {stage['repeatedFrames']}, exact repeats {stage['exactRepeatedFrames']}")
    assert code != 0, "an exact duplicate inside a declared hold passed with --events"
    assert stage["exactRepeatedFrames"] == 1, "the exact duplicate inside the hold was not found"
    assert stage["repeatedFrames"] == 1, "the exact duplicate inside the hold did not fail the stage"

    outside_video = work / "outside-hold.mp4"
    synthetic_candidate_clip(
        outside_video, SYNTH_CLIP_FRAMES, [OUTSIDE_HOLD_INSIDE_FRAME, OUTSIDE_HOLD_OUTSIDE_FRAME],
    )
    outside_stages = work / "outside-hold.stages.json"
    outside_stages.write_text(json.dumps([
        {
            "stage": "outside",
            "startFrame": 0,
            "endFrameExclusive": SYNTH_CLIP_FRAMES,
            "sourceStartMillis": SYNTH_BASE_MS,
        }
    ]))
    outside_events = work / "outside-hold.events.jsonl"
    write_events(outside_events, [
        {"event": "stage_start", "stage_id": "outside", "time_millis": SYNTH_BASE_MS},
        {"event": "hold_start", "time_millis": frame_millis(SYNTH_BASE_MS, OUTSIDE_HOLD_START_FRAME)},
        {"event": "hold_end", "time_millis": frame_millis(SYNTH_BASE_MS, OUTSIDE_HOLD_END_FRAME)},
        {"event": "tick", "client_tick": 1, "time_millis": frame_millis(SYNTH_BASE_MS, OUTSIDE_HOLD_OUTSIDE_FRAME)},
        {"event": "stage_end", "stage_id": "outside", "time_millis": frame_millis(SYNTH_BASE_MS, SYNTH_CLIP_FRAMES)},
    ])
    code, report, stderr = run_check(
        outside_video, outside_stages, work / "outside-hold.report.json", events=outside_events,
    )
    assert report is not None, f"outside-hold wrote no report: {stderr}"
    stage = report["stages"][0]
    print(f"non-exact repeat outside hold with --events: exit {code}, "
          f"repeats {stage['repeatedFrames']}, exact {stage['exactRepeatedFrames']}, "
          f"still {stage['stillSceneNearIdenticalFrames']}")
    assert code == 0, "a non-exact repeat outside a declared hold but with no stall evidence failed"
    assert stage["exactRepeatedFrames"] == 0, "synthetic repeat was exact"
    assert stage["repeatedFrames"] == 0, "the outside-hold repeat should be a warning without stall evidence"
    assert stage["nearIdenticalWarnings"] == 1, "the outside-hold repeat should count as a warning"
    assert stage["stillSceneNearIdenticalFrames"] == 1, "the inside-hold repeat should count as still"

    delayed_origin_ms = frame_millis(SYNTH_BASE_MS, DELAYED_ORIGIN_SHIFT_FRAMES)
    delayed_stages = work / "delayed-origin.stages.json"
    delayed_stages.write_text(json.dumps([
        {
            "stage": "delayed",
            "startFrame": 0,
            "endFrameExclusive": SYNTH_CLIP_FRAMES,
            "sourceStartMillis": delayed_origin_ms,
        }
    ]))
    delayed_events = work / "delayed-origin.events.jsonl"
    write_events(delayed_events, [
        {"event": "stage_start", "stage_id": "delayed", "time_millis": SYNTH_BASE_MS},
        {"event": "hold_start", "time_millis": frame_millis(SYNTH_BASE_MS, DELAYED_HOLD_START_FRAME)},
        {"event": "hold_end", "time_millis": frame_millis(SYNTH_BASE_MS, DELAYED_HOLD_END_FRAME)},
        {"event": "tick", "client_tick": 1, "time_millis": frame_millis(delayed_origin_ms, DELAYED_OUTSIDE_TRUE_HOLD_FRAME)},
        {"event": "stage_end", "stage_id": "delayed", "time_millis": frame_millis(delayed_origin_ms, SYNTH_CLIP_FRAMES)},
    ])
    delayed_inside_video = work / "delayed-inside.mp4"
    synthetic_candidate_clip(delayed_inside_video, SYNTH_CLIP_FRAMES, [DELAYED_INSIDE_TRUE_HOLD_FRAME])
    code, report, stderr = run_check(
        delayed_inside_video, delayed_stages, work / "delayed-inside.report.json", events=delayed_events,
    )
    assert report is not None, f"delayed-origin inside-hold wrote no report: {stderr}"
    stage = report["stages"][0]
    print(f"delayed origin inside true hold: exit {code}, repeats {stage['repeatedFrames']}, "
          f"still {stage['stillSceneNearIdenticalFrames']}")
    assert code == 0, f"delayed-origin repeat inside true hold failed: {stage}"
    assert stage["repeatedFrames"] == 0, "delayed-origin hold mapped from stage_start instead of sourceStartMillis"
    assert stage["stillSceneNearIdenticalFrames"] == 1, "delayed-origin hold repeat was not counted as still"

    delayed_outside_video = work / "delayed-outside.mp4"
    synthetic_candidate_clip(delayed_outside_video, SYNTH_CLIP_FRAMES, [DELAYED_OUTSIDE_TRUE_HOLD_FRAME])
    code, report, stderr = run_check(
        delayed_outside_video, delayed_stages, work / "delayed-outside.report.json", events=delayed_events,
    )
    assert report is not None, f"delayed-origin outside-hold wrote no report: {stderr}"
    stage = report["stages"][0]
    print(f"delayed origin outside true hold: exit {code}, repeats {stage['repeatedFrames']}, "
          f"exact {stage['exactRepeatedFrames']}")
    assert code == 0, "delayed-origin repeat outside true hold with no stall evidence failed"
    assert stage["exactRepeatedFrames"] == 0, "synthetic repeat was exact"
    assert stage["repeatedFrames"] == 0, "delayed-origin repeat outside true hold should be a warning without stall evidence"
    assert stage["nearIdenticalWarnings"] == 1, "delayed-origin repeat outside true hold should count as a warning"

    merged_stages = work / "merged.stages.json"
    merged_stages.write_text(json.dumps([
        {
            "stage": "a+b",
            "startFrame": 0,
            "endFrameExclusive": MERGED_CLIP_FRAMES,
            "sourceStartMillis": SYNTH_BASE_MS,
        }
    ]))
    merged_events = work / "merged.events.jsonl"
    write_events(merged_events, [
        {"event": "stage_start", "stage_id": "a", "time_millis": SYNTH_BASE_MS},
        {"event": "hold_start", "time_millis": frame_millis(SYNTH_BASE_MS, MERGED_A_HOLD_START_FRAME)},
        {"event": "hold_end", "time_millis": frame_millis(SYNTH_BASE_MS, MERGED_A_END_FRAME)},
        {"event": "stage_end", "stage_id": "a", "time_millis": frame_millis(SYNTH_BASE_MS, MERGED_A_END_FRAME)},
        {"event": "stage_start", "stage_id": "b", "time_millis": frame_millis(SYNTH_BASE_MS, MERGED_B_START_FRAME)},
        {"event": "tick", "client_tick": 1, "time_millis": frame_millis(SYNTH_BASE_MS, MERGED_B_MOVING_REPEAT_FRAME)},
        {"event": "stage_end", "stage_id": "b", "time_millis": frame_millis(SYNTH_BASE_MS, MERGED_B_END_FRAME)},
    ])
    merged_trail_video = work / "merged-trail.mp4"
    synthetic_candidate_clip(merged_trail_video, MERGED_CLIP_FRAMES, [MERGED_TRAIL_REPEAT_FRAME])
    code, report, stderr = run_check(
        merged_trail_video, merged_stages, work / "merged-trail.report.json", events=merged_events,
    )
    assert report is not None, f"merged-stage trail wrote no report: {stderr}"
    stage = report["stages"][0]
    print(f"merged stage a+b trail repeat: exit {code}, repeats {stage['repeatedFrames']}, "
          f"still {stage['stillSceneNearIdenticalFrames']}")
    assert code == 0, f"merged stage a+b trail repeat failed: {stage}"
    assert stage["repeatedFrames"] == 0, "a's pacing hold did not cover the trail before b's start"
    assert stage["stillSceneNearIdenticalFrames"] == 1, "merged trail repeat was not counted as still"

    merged_spill_video = work / "merged-spill.mp4"
    synthetic_candidate_clip(
        merged_spill_video, MERGED_CLIP_FRAMES, [MERGED_TRAIL_REPEAT_FRAME, MERGED_B_MOVING_REPEAT_FRAME],
    )
    code, report, stderr = run_check(
        merged_spill_video, merged_stages, work / "merged-spill.report.json", events=merged_events,
    )
    assert report is not None, f"merged-stage spill wrote no report: {stderr}"
    stage = report["stages"][0]
    print(f"merged stage a+b trail plus b moving repeat: exit {code}, "
          f"repeats {stage['repeatedFrames']}, exact {stage['exactRepeatedFrames']}, "
          f"still {stage['stillSceneNearIdenticalFrames']}")
    assert code == 0, "b's moving repeat without stall evidence failed"
    assert stage["exactRepeatedFrames"] == 0, "synthetic repeat was exact"
    assert stage["repeatedFrames"] == 0, "b's moving repeat should be a warning without stall evidence"
    assert stage["nearIdenticalWarnings"] == 1, "b's moving repeat should count as a warning"
    assert stage["stillSceneNearIdenticalFrames"] == 1, "a's trail repeat should remain still"

    second_origin_ms = SYNTH_BASE_MS + SECOND_STAGE_OFFSET_MS
    boundary_video = work / "start-frame-boundary.mp4"
    synthetic_candidate_clip(
        boundary_video, SYNTH_CLIP_FRAMES, [TWO_STAGE_SPLIT_FRAME, SECOND_STAGE_HOLD_REPEAT_FRAME],
    )
    boundary_stages = work / "start-frame-boundary.stages.json"
    boundary_stages.write_text(json.dumps([
        {
            "stage": "first",
            "startFrame": 0,
            "endFrameExclusive": TWO_STAGE_SPLIT_FRAME,
            "sourceStartMillis": SYNTH_BASE_MS,
        },
        {
            "stage": "second",
            "startFrame": TWO_STAGE_SPLIT_FRAME,
            "endFrameExclusive": SYNTH_CLIP_FRAMES,
            "sourceStartMillis": second_origin_ms,
        },
    ]))
    boundary_events = work / "start-frame-boundary.events.jsonl"
    write_events(boundary_events, [
        {"event": "stage_start", "stage_id": "first", "time_millis": SYNTH_BASE_MS},
        {"event": "stage_end", "stage_id": "first", "time_millis": frame_millis(SYNTH_BASE_MS, TWO_STAGE_SPLIT_FRAME)},
        {"event": "stage_start", "stage_id": "second", "time_millis": second_origin_ms},
        {"event": "tick", "client_tick": 1, "time_millis": second_origin_ms},
        {"event": "hold_start", "time_millis": second_origin_ms},
        {"event": "hold_end", "time_millis": frame_millis(second_origin_ms, SECOND_STAGE_HOLD_END_REL_FRAME)},
        {"event": "stage_end", "stage_id": "second", "time_millis": frame_millis(second_origin_ms, TWO_STAGE_SPLIT_FRAME)},
    ])
    code, report, stderr = run_check(
        boundary_video, boundary_stages, work / "start-frame-boundary.report.json", events=boundary_events,
    )
    assert report is not None, f"startFrame boundary wrote no report: {stderr}"
    second_stage = report["stages"][1]
    print(f"stage startFrame with hold from stage_start: exit {code}, "
          f"repeats {second_stage['repeatedFrames']}, exact {second_stage['exactRepeatedFrames']}, "
          f"still {second_stage['stillSceneNearIdenticalFrames']}")
    assert code == 0, "a candidate repeat on startFrame with no stall evidence failed"
    assert report["stages"][0]["repeatedFrames"] == 0, "first stage had unexpected repeat"
    assert second_stage["exactRepeatedFrames"] == 0, "synthetic repeat was exact"
    assert second_stage["repeatedFrames"] == 0, "startFrame repeat should be a warning without stall evidence"
    assert second_stage["nearIdenticalWarnings"] == 1, "startFrame repeat should count as a warning"
    assert second_stage["stillSceneNearIdenticalFrames"] == 1, "interior hold repeat should count as still"

    progress_video = work / "progress-candidate.mp4"
    PROGRESS_REPEAT_FRAME = 30
    synthetic_candidate_clip(progress_video, SYNTH_CLIP_FRAMES, [PROGRESS_REPEAT_FRAME])
    progress_stages = work / "progress-candidate.stages.json"
    progress_stages.write_text(json.dumps([
        {
            "stage": "progress",
            "startFrame": 0,
            "endFrameExclusive": SYNTH_CLIP_FRAMES,
            "sourceStartMillis": SYNTH_BASE_MS,
        }
    ]))
    progress_events = work / "progress-candidate.events.jsonl"
    write_events(progress_events, [
        {"event": "stage_start", "stage_id": "progress", "time_millis": SYNTH_BASE_MS},
        {"event": "tick", "client_tick": 1, "time_millis": frame_millis(SYNTH_BASE_MS, PROGRESS_REPEAT_FRAME)},
        {"event": "stage_end", "stage_id": "progress", "time_millis": frame_millis(SYNTH_BASE_MS, SYNTH_CLIP_FRAMES)},
    ])
    code, report, stderr = run_check(
        progress_video, progress_stages, work / "progress-candidate.report.json", events=progress_events,
    )
    assert report is not None, f"progress candidate wrote no report: {stderr}"
    stage = report["stages"][0]
    print(f"candidate repeat with tick progress: exit {code}, repeats {stage['repeatedFrames']}, "
          f"warnings {stage.get('nearIdenticalWarnings')}")
    assert code == 0, "a near-identical pair whose events log shows tick progress failed"
    assert stage["exactRepeatedFrames"] == 0, "synthetic repeat was exact"
    assert stage["repeatedFrames"] == 0, "a progressed near-identical pair counted as a failure"
    assert stage["nearIdenticalWarnings"] == 1, "the progressed pair was not reported as a warning"
    assert report["repeatedPixelRunFrames"] == 1, "the candidate pair itself disappeared"

    no_progress_events = work / "no-progress-candidate.events.jsonl"
    write_events(no_progress_events, [
        {"event": "stage_start", "stage_id": "progress", "time_millis": SYNTH_BASE_MS},
        {"event": "stage_end", "stage_id": "progress", "time_millis": frame_millis(SYNTH_BASE_MS, SYNTH_CLIP_FRAMES)},
    ])
    code, report, stderr = run_check(
        progress_video, progress_stages, work / "no-progress-candidate.report.json", events=no_progress_events,
    )
    assert report is not None, f"no-progress candidate wrote no report: {stderr}"
    stage = report["stages"][0]
    print(f"candidate repeat with no progress evidence: exit {code}, repeats {stage['repeatedFrames']}, "
          f"warnings {stage.get('nearIdenticalWarnings')}")
    assert code != 0, "a near-identical pair with no positive progress evidence passed"
    assert stage["repeatedFrames"] == 1, "the unproven pair did not fail"
    assert stage["nearIdenticalWarnings"] == 0, "the unproven pair was called a warning"

    stalled_events = work / "stalled-candidate.events.jsonl"
    write_events(stalled_events, [
        {"event": "stage_start", "stage_id": "progress", "time_millis": SYNTH_BASE_MS},
        {"event": "tick", "client_tick": 1, "time_millis": frame_millis(SYNTH_BASE_MS, PROGRESS_REPEAT_FRAME - 2)},
        {"event": "tick", "client_tick": 2, "time_millis": frame_millis(SYNTH_BASE_MS, PROGRESS_REPEAT_FRAME + 2)},
        {"event": "stage_end", "stage_id": "progress", "time_millis": frame_millis(SYNTH_BASE_MS, SYNTH_CLIP_FRAMES)},
    ])
    code, report, stderr = run_check(
        progress_video, progress_stages, work / "stalled-candidate.report.json", events=stalled_events,
    )
    assert report is not None, f"stalled candidate wrote no report: {stderr}"
    stage = report["stages"][0]
    print(f"candidate repeat across a tick stall: exit {code}, repeats {stage['repeatedFrames']}, "
          f"warnings {stage.get('nearIdenticalWarnings')}")
    assert code != 0, "a near-identical pair across a client tick stall passed"
    assert stage["repeatedFrames"] == 1, "the stalled pair did not fail"
    assert stage["nearIdenticalWarnings"] == 0, "the stalled pair was only a warning"

    exact_video = work / "progress-exact.mp4"
    mutant(exact_video, work, "progress-exact", 1)
    exact_stages = work / "progress-exact.stages.json"
    exact_stages.write_text(json.dumps([
        {
            "stage": "progress",
            "startFrame": 0,
            "endFrameExclusive": frame_count(exact_video),
            "sourceStartMillis": SYNTH_BASE_MS,
        }
    ]))
    code, report, stderr = run_check(
        exact_video, exact_stages, work / "progress-exact.report.json", events=progress_events,
    )
    assert report is not None, f"exact repeat with progress wrote no report: {stderr}"
    stage = report["stages"][0]
    print(f"exact repeat with tick progress: exit {code}, repeats {stage['repeatedFrames']}, "
          f"exact {stage['exactRepeatedFrames']}")
    assert code != 0, "an exact repeat passed because the game advanced"
    assert stage["exactRepeatedFrames"] > 0, "the exact repeat was not found"
    assert stage["repeatedFrames"] > 0, "the exact repeat did not fail"

    unclosed_hold_events = work / "unclosed-hold.events.jsonl"
    write_events(unclosed_hold_events, [
        {"event": "stage_start", "stage_id": "outside", "time_millis": SYNTH_BASE_MS},
        {"event": "hold_start", "time_millis": frame_millis(SYNTH_BASE_MS, OUTSIDE_HOLD_START_FRAME)},
    ])
    code, report, stderr = run_check(
        outside_video, outside_stages, work / "unclosed-hold.report.json", events=unclosed_hold_events,
    )
    assert_clean_failure(code, report, stderr, "unclosed hold", "unclosed hold")

    mismatched_end_events = work / "mismatched-stage-end.events.jsonl"
    write_events(mismatched_end_events, [
        {"event": "stage_start", "stage_id": "outside", "time_millis": SYNTH_BASE_MS},
        {"event": "stage_end", "stage_id": "other", "time_millis": frame_millis(SYNTH_BASE_MS, SYNTH_CLIP_FRAMES)},
    ])
    code, report, stderr = run_check(
        outside_video, outside_stages, work / "mismatched-stage-end.report.json", events=mismatched_end_events,
    )
    assert_clean_failure(code, report, stderr, "mismatched stage_end", "other", "outside")

    nested_start_events = work / "nested-stage-start.events.jsonl"
    write_events(nested_start_events, [
        {"event": "stage_start", "stage_id": "outside", "time_millis": SYNTH_BASE_MS},
        {"event": "stage_start", "stage_id": "second", "time_millis": frame_millis(SYNTH_BASE_MS, OUTSIDE_HOLD_START_FRAME)},
        {"event": "stage_end", "stage_id": "second", "time_millis": frame_millis(SYNTH_BASE_MS, SYNTH_CLIP_FRAMES)},
    ])
    code, report, stderr = run_check(
        outside_video, outside_stages, work / "nested-stage-start.report.json", events=nested_start_events,
    )
    assert_clean_failure(code, report, stderr, "nested stage_start", "still open")

    open_stage_events = work / "open-stage.events.jsonl"
    write_events(open_stage_events, [
        {"event": "stage_start", "stage_id": "outside", "time_millis": SYNTH_BASE_MS},
        {"event": "hold_start", "ticks": 1, "time_millis": frame_millis(SYNTH_BASE_MS, OUTSIDE_HOLD_START_FRAME)},
        {"event": "hold_end", "ticks": 1, "time_millis": frame_millis(SYNTH_BASE_MS, SYNTH_CLIP_FRAMES)},
    ])
    code, report, stderr = run_check(
        outside_video, outside_stages, work / "open-stage.report.json", events=open_stage_events,
    )
    assert_clean_failure(code, report, stderr, "stage open at the end of the log", "unclosed stage", "outside")

    missing_origin_stages = work / "missing-origin.stages.json"
    missing_origin_stages.write_text(json.dumps([
        {"stage": "outside", "startFrame": 0, "endFrameExclusive": SYNTH_CLIP_FRAMES}
    ]))
    code, report, stderr = run_check(
        outside_video, missing_origin_stages, work / "missing-origin.report.json", events=outside_events,
    )
    assert_clean_failure(
        code, report, stderr, "missing sourceStartMillis", "sourceStartMillis", "trim_stages.py",
    )
