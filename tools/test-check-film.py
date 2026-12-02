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
    hold_dup_stages = work / "accept-hold-dup.stages.json"
    hold_dup_stages.write_text(json.dumps([
        {"stage": ACCEPT_STAGE, "startFrame": 0, "endFrameExclusive": frame_count(hold_dup)}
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
