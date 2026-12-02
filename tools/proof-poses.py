#!/usr/bin/env python3
"""Check poses.csv of a SimpleTPA proof take, write the NOTES table and cut one clip per teleport scenario.

usage: proof-poses.py POSES.csv META.json VIDEO.mp4 OUT_DIR [--no-clips]

poses.csv has one row per server tick of an open stage (PoseProof). A teleport is the first row of a
stage where either player is more than TELEPORT_JUMP_BLOCKS from where it was one row before: the
fastest fall in the film is under 3 blocks a tick. The hold is the run of rows from the teleport on in
which both players are within POSITION_TOLERANCE blocks and ROTATION_TOLERANCE degrees (the readout's
own "same" column). A scenario passes when the run reaches the stage's last row and is at least
MIN_HOLD_TICKS long. The clip runs from CLIP_LEAD_SECONDS before the teleport row to the last row plus
CLIP_TRAIL_SECONDS (the cut keeps 0.12 s after an end marker, trim_stages.py TRAIL).
"""
import csv
import json
import math
import subprocess
import sys
from pathlib import Path

TELEPORT_JUMP_BLOCKS = 3.0
MIN_HOLD_TICKS = 10
TICKS_PER_SECOND = 20
CLIP_LEAD_SECONDS = 1.0
CLIP_TRAIL_SECONDS = 0.12
# The readout shows the server tick the picture was drawn after, so the still after the jump is 3 frames on.
AFTER_TELEPORT_SECONDS = 0.1
FPS = 30
LABEL_FONT_SIZE = 34
LABEL_BAR_HEIGHT = 60
FRAME_WIDTH = 1920
FRAME_HEIGHT = 1080


def read_rows(path):
    with open(path, newline="") as handle:
        return list(csv.DictReader(handle))


def stages(rows):
    order = []
    by_stage = {}
    for row in rows:
        if row["stage"] not in by_stage:
            by_stage[row["stage"]] = []
            order.append(row["stage"])
        by_stage[row["stage"]].append(row)
    return [(stage, by_stage[stage]) for stage in order]


def moved(a, b, prefix):
    return math.dist(
        [float(a[f"{prefix}_{axis}"]) for axis in "xyz"],
        [float(b[f"{prefix}_{axis}"]) for axis in "xyz"],
    )


def analyse(stage, rows):
    teleport = None
    for index in range(1, len(rows)):
        if (moved(rows[index - 1], rows[index], "player") > TELEPORT_JUMP_BLOCKS
                or moved(rows[index - 1], rows[index], "friend") > TELEPORT_JUMP_BLOCKS):
            teleport = index
            break
    result = {"stage": stage, "rows": len(rows)}
    if teleport is None:
        result["teleport"] = None
        return result
    end = len(rows)
    hold = 0
    while teleport + hold < end and rows[teleport + hold]["same"] == "yes":
        hold += 1
    held = rows[teleport:teleport + hold]
    after = rows[teleport:end]
    result.update(
        teleport=teleport,
        teleport_tick=int(rows[teleport]["server_tick"]),
        teleport_ms=int(rows[teleport]["epoch_ms"]),
        end_ms=int(rows[-1]["epoch_ms"]),
        rows_after=len(after),
        hold_ticks=hold,
        holds_to_end=hold == len(after),
        max_pos=max((float(r["pos_diff"]) for r in held), default=float("nan")),
        max_rot=max((float(r["rot_diff"]) for r in held), default=float("nan")),
        first_break=None if hold == len(after) else {
            "tick": int(after[hold]["server_tick"]),
            "pos_diff": float(after[hold]["pos_diff"]),
            "rot_diff": float(after[hold]["rot_diff"]),
        },
        max_pos_after=max(float(r["pos_diff"]) for r in after),
        max_rot_after=max(float(r["rot_diff"]) for r in after),
    )
    result["passes"] = result["holds_to_end"] and hold >= MIN_HOLD_TICKS
    return result


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    clips = "--no-clips" not in sys.argv
    poses, meta_path, video, out = args[0], args[1], args[2], Path(args[3])
    start = json.load(open(meta_path))["boundaries"]["selectedStartEpochSeconds"]
    results = [analyse(stage, rows) for stage, rows in stages(read_rows(poses))]
    out.mkdir(parents=True, exist_ok=True)
    teleports = [r for r in results if r["teleport"] is not None]
    for index, r in enumerate(teleports, 1):
        r["clip_start"] = max(0.0, r["teleport_ms"] / 1000 - CLIP_LEAD_SECONDS - start)
        r["clip_end"] = r["end_ms"] / 1000 + CLIP_TRAIL_SECONDS + 1 / TICKS_PER_SECOND - start
        r["teleport_video_s"] = r["teleport_ms"] / 1000 - start
        r["clip"] = f"clip{index:02d}.mp4"
    (out / "analysis.json").write_text(json.dumps(results, indent=1))
    for r in results:
        if r["teleport"] is None:
            print(f"{r['stage']}: no teleport ({r['rows']} rows)")
            continue
        print(
            f"{r['stage']}: teleport tick {r['teleport_tick']} at video {r['teleport_video_s']:.2f} s, "
            f"hold {r['hold_ticks']}/{r['rows_after']} ticks, max pos {r['max_pos']:.4f} rot {r['max_rot']:.3f}, "
            f"to end {r['holds_to_end']}, passes {r['passes']}, max after {r['max_pos_after']:.3f} blocks / {r['max_rot_after']:.2f} deg"
        )
    if clips:
        font = subprocess.run(["fc-match", "-f", "%{file}", "DejaVu Sans"], capture_output=True, text=True).stdout.strip()
        list_file = out / "clips.txt"
        lines = []
        for index, r in enumerate(teleports, 1):
            label = out / f"label{index:02d}.txt"
            label.write_text(
                f"{index}/{len(teleports)}  {r['stage']}  teleport at {r['teleport_video_s']:.2f} s in the take, "
                f"clip starts 1 s before it"
            )
            subprocess.run([
                "ffmpeg", "-y", "-v", "error", "-ss", f"{r['clip_start']:.3f}", "-to", f"{r['clip_end']:.3f}",
                "-i", video,
                "-vf", f"pad={FRAME_WIDTH}:{FRAME_HEIGHT + LABEL_BAR_HEIGHT}:0:0:black,"
                       f"drawtext=fontfile={font}:textfile={label}:fontsize={LABEL_FONT_SIZE}:fontcolor=white:x=20:y={FRAME_HEIGHT + 12},"
                       f"fps={FPS}",
                "-c:v", "libx264", "-crf", "18", "-preset", "veryfast", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-b:a", "160k", "-ar", "48000", str(out / r["clip"]),
            ], check=True)
            lines.append(f"file '{r['clip']}'")
        list_file.write_text("\n".join(lines) + "\n")
        stills = out / "stills"
        stills.mkdir(exist_ok=True)
        for index, r in enumerate(teleports, 1):
            moments = {
                "teleport": r["teleport_video_s"] + AFTER_TELEPORT_SECONDS,
                "mid": (r["teleport_video_s"] + r["end_ms"] / 1000 - start) / 2,
                "end": r["clip_end"] - CLIP_TRAIL_SECONDS - 1 / FPS,
            }
            for name, at in moments.items():
                subprocess.run([
                    "ffmpeg", "-y", "-v", "error", "-ss", f"{at:.3f}", "-i", video, "-frames:v", "1",
                    str(stills / f"{index:02d}-{r['stage']}-{name}.png"),
                ], check=True)
        subprocess.run([
            "ffmpeg", "-y", "-v", "error", "-f", "concat", "-safe", "0", "-i", str(list_file),
            "-c", "copy", str(out / "SimpleTPA teleport holds.mp4"),
        ], check=True)


if __name__ == "__main__":
    main()
