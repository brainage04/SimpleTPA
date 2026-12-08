"""Classify what the recording event log proves between two video frame times."""

import bisect
import math
from typing import NamedTuple

# Event times are whole milliseconds while source frame times are thirds or other fractions of one.
FRAME_TIME_ALIGNMENT_MS = 1.0
# Client ticks are frame-paced. Two whole 50 ms tick periods without a completion prove a client tick stall.
CLIENT_TICK_STALL_MS = 100.0
# Server timing uses the same 2 ms measurement tolerance as R7.
SERVER_TICK_GAP_TOLERANCE_MS = 2.0
# A render frame gap may cover one missing frame before it is a stall.
LATE_FRAME_TOLERANCE_FRAMES = 1.5


class FrameProgress(NamedTuple):
    advanced: bool
    stalled: bool
    evidence: str


def _time(event):
    value = event.get("time_millis")
    return float(value) if type(value) in (int, float) and math.isfinite(value) else None


def _ordered(events, kinds):
    found = [(time, event) for event in events if event.get("event") in kinds
             for time in [_time(event)] if time is not None]
    return sorted(found, key=lambda pair: pair[0])


def _inside(times, start_ms, end_ms):
    first = bisect.bisect_left(times, start_ms - FRAME_TIME_ALIGNMENT_MS)
    last = bisect.bisect_right(times, end_ms + FRAME_TIME_ALIGNMENT_MS)
    return first < last


def _overlaps(left, right, start_ms, end_ms):
    return left <= end_ms + FRAME_TIME_ALIGNMENT_MS and right >= start_ms - FRAME_TIME_ALIGNMENT_MS


def frame_progress(events, start_ms, end_ms) -> FrameProgress:
    """What the log proves across the closed frame pair interval [start_ms, end_ms].

    A client tick or server tick starting inside the pair is positive progress evidence. A render
    frame is timing evidence only: rendering by itself does not prove that the game advanced.
    """
    ticks = _ordered(events, {"tick"})
    timings = _ordered(events, {"server_tick_timing"})
    frames = _ordered(events, {"frame", "render_frame"})
    tick_times = [time for time, _ in ticks]
    timing_times = [time for time, _ in timings]
    advanced = _inside(tick_times, start_ms, end_ms) or _inside(timing_times, start_ms, end_ms)
    stalls = []

    for (left_time, left), (right_time, right) in zip(ticks, ticks[1:]):
        if not _overlaps(left_time, right_time, start_ms, end_ms):
            continue
        if right.get("client_tick") is not None and left.get("client_tick") is not None \
                and right["client_tick"] != left["client_tick"] + 1:
            stalls.append(f"client tick {right.get('client_tick')} follows {left.get('client_tick')}")
        if right_time - left_time > CLIENT_TICK_STALL_MS:
            stalls.append(f"client tick completion gap {right_time - left_time:.3f} ms exceeds "
                          f"{CLIENT_TICK_STALL_MS:g} ms")

    for (left_time, left), (right_time, right) in zip(timings, timings[1:]):
        if not _overlaps(left_time, right_time, start_ms, end_ms):
            continue
        rate = right.get("tick_rate")
        if type(rate) in (int, float) and math.isfinite(rate) and rate > 0:
            limit = 1000.0 / rate + SERVER_TICK_GAP_TOLERANCE_MS
            left_nanos = left.get("start_nanos")
            right_nanos = right.get("start_nanos")
            if type(left_nanos) is int and type(right_nanos) is int:
                gap = (right_nanos - left_nanos) / 1_000_000.0
                if gap > limit:
                    stalls.append(f"server tick gap {gap:.3f} ms exceeds {limit:g} ms")
        if type(left.get("server_tick")) is int and type(right.get("server_tick")) is int \
                and right["server_tick"] != left["server_tick"] + 1:
            stalls.append(f"server tick {right['server_tick']} follows {left['server_tick']}")

    frame_times = [time for time, _ in frames]
    if frame_times:
        expected = end_ms - start_ms
        for left_time, right_time in zip(frame_times, frame_times[1:]):
            if _overlaps(left_time, right_time, start_ms, end_ms) \
                    and right_time - left_time > LATE_FRAME_TOLERANCE_FRAMES * expected:
                stalls.append(f"render frame gap {right_time - left_time:.3f} ms exceeds "
                              f"{LATE_FRAME_TOLERANCE_FRAMES:g} frame intervals")

    if stalls:
        return FrameProgress(advanced, True, "; ".join(stalls))
    if advanced:
        return FrameProgress(True, False, "the log shows a client or server tick inside the pair")
    return FrameProgress(False, False, "the log shows no tick inside the pair and no overlapping stall")
