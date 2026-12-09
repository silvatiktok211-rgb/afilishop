"""Offline, private originality pilot. No network, enforcement, or public API."""
import argparse
import hashlib
import json
import math
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile

MAX_BYTES = 40 * 1024 * 1024
MAX_SECONDS = 600
MAX_FRAMES = 601
UPSTREAM_TMK = "6f969578753cb3b772f2cf0005584d7c90beac16"
VPDQ_VERSION = "0.2.5"
SCHEMA = 1
HEX = re.compile(r"^[0-9a-f]{64}$")

def run(args, timeout=120):
    return subprocess.run([str(x) for x in args], check=True, capture_output=True,
                          text=True, timeout=timeout).stdout

def sha256_file(path):
    with path.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()

def inspect_video(path, ffprobe):
    if not path.is_file() or not 0 < path.stat().st_size <= MAX_BYTES:
        raise ValueError("Video must be a local regular file of at most 40 MiB")
    result = json.loads(run([ffprobe, "-v", "error", "-protocol_whitelist", "file",
        "-show_entries", "format=duration:stream=codec_type,width,height",
        "-of", "json", path], 30))
    duration = float(result["format"]["duration"])
    if not math.isfinite(duration) or not 0 < duration <= MAX_SECONDS:
        raise ValueError("Pilot supports videos of up to 600 seconds")
    streams = [s for s in result.get("streams", []) if s.get("codec_type") == "video"]
    if not streams or any(not 0 < int(s.get("width", 0)) <= 4096 or
        not 0 < int(s.get("height", 0)) <= 4096 for s in streams):
        raise ValueError("Unsupported video dimensions")
    return duration

def features(rows):
    if not isinstance(rows, list) or len(rows) > MAX_FRAMES:
        raise ValueError("Invalid frame count")
    result = []
    for row in rows:
        h = row["hash"]
        q = row["quality"]
        t = row["timestamp"]
        if not isinstance(h, str) or not HEX.fullmatch(h) or type(q) is not int or not 0 <= q <= 100:
            raise ValueError("Invalid PDQ feature")
        if type(t) not in (int, float) or not math.isfinite(t) or not 0 <= t <= MAX_SECONDS + 1:
            raise ValueError("Invalid timestamp")
        result.append((int(h, 16), q, t))
    return result

def digest_video(path, out, tmk_bin, ffmpeg, ffprobe):
    import importlib.metadata
    import vpdq
    if importlib.metadata.version("vpdq") != VPDQ_VERSION:
        raise RuntimeError("Unexpected vPDQ version")
    path = path.resolve(strict=True)
    out = out.absolute()
    if out.exists():
        raise FileExistsError("Choose a new output directory")
    duration = inspect_video(path, ffprobe)
    digest = sha256_file(path)
    # Only use a trusted worker-owned file, never a URL or arbitrary client path.
    with tempfile.TemporaryDirectory(prefix="afilishop-originality-", dir=out.parent) as tmp:
        staging = Path(tmp)
        video = staging / "input.mp4"
        shutil.copyfile(path, video)
        if sha256_file(video) != digest:
            raise RuntimeError("Input changed during copy")
        rows = [{"hash": f.hex.lower(), "quality": int(f.quality),
                 "timestamp": float(f.timestamp)} for f in
                vpdq.computeHash(str(video), seconds_per_hash=1.0, thread_count=1)]
        if not features(rows):
            raise RuntimeError("vPDQ produced no features")
        run([tmk_bin / "tmk-hash-video", "-f", ffmpeg, "-i", video, "-d", staging])
        signatures = list(staging.glob("*.tmk"))
        if len(signatures) != 1 or not 0 < signatures[0].stat().st_size <= 1024 * 1024:
            raise RuntimeError("TMK produced no valid signature")
        package = staging / "result"
        package.mkdir(mode=0o700)
        shutil.move(signatures[0], package / "video.tmk")
        manifest = {"schema": SCHEMA, "mode": "observation", "sha256": digest,
            "duration_seconds": duration, "tmk_revision": UPSTREAM_TMK,
            "vpdq_version": VPDQ_VERSION, "seconds_per_hash": 1.0, "frames": rows}
        (package / "signature.json").write_text(json.dumps(manifest, allow_nan=False), encoding="utf-8")
        package.rename(out)
    return {"status": "indexed", "frames": len(rows), "mode": "observation"}

def load_signature(directory):
    path = directory / "signature.json"
    if path.stat().st_size > 256 * 1024:
        raise ValueError("Manifest too large")
    meta = json.loads(path.read_text(encoding="utf-8"))
    if (meta["schema"], meta["tmk_revision"], meta["vpdq_version"], meta["seconds_per_hash"]) != (
        SCHEMA, UPSTREAM_TMK, VPDQ_VERSION, 1.0):
        raise ValueError("Incompatible signature versions")
    if not HEX.fullmatch(meta["sha256"]):
        raise ValueError("Invalid exact hash")
    duration = meta["duration_seconds"]
    if type(duration) not in (int, float) or not math.isfinite(duration) or not 0 < duration <= MAX_SECONDS:
        raise ValueError("Invalid duration")
    return meta, features(meta["frames"])

def coverage(a, b):
    # Our conservative pilot comparator uses actual Meta PDQ frame features.
    # Distinct, useful frames only. Coverage is not a probability of copyright violation.
    x = set(h for h, q, _ in a if q >= 50)
    y = set(h for h, q, _ in b if q >= 50)
    nx = sum(any((h ^ k).bit_count() <= 31 for k in y) for h in x)
    ny = sum(any((h ^ k).bit_count() <= 31 for h in x) for k in y)
    return {"query_distinct": len(x), "reference_distinct": len(y),
            "query_matched": nx, "reference_matched": ny,
            "query_coverage": nx / len(x) if x else None,
            "reference_coverage": ny / len(y) if y else None}

def compare(a, b, tmk_bin):
    ma, fa = load_signature(a)
    mb, fb = load_signature(b)
    with tempfile.TemporaryDirectory(prefix="afilishop-tmk-") as tmp:
        root = Path(tmp)
        for source, name in [(a, "a.tmk"), (b, "b.tmk")]:
            p = source / "video.tmk"
            if not 0 < p.stat().st_size <= 1024 * 1024:
                raise ValueError("Invalid TMK signature size")
            shutil.copyfile(p, root / name)
        result = run([tmk_bin / "tmk-two-level-score", "--c1", "-1.0", "--c2", "0.0",
                      root / "a.tmk", root / "b.tmk"], 30)
        lines = [line.split() for line in result.splitlines() if len(line.split()) == 4]
        if len(lines) != 1:
            raise RuntimeError("Unexpected TMK output; no match decision made")
        l1, l2 = map(float, lines[0][:2])
        if not (math.isfinite(l1) and math.isfinite(l2) and -1.0001 <= l1 <= 1.0001 and -0.0001 <= l2 <= 1.0001):
            raise RuntimeError("Invalid TMK score")
    return {"mode": "observation", "exact_file_match": ma["sha256"] == mb["sha256"],
            "tmk_level_1": l1, "tmk_level_2": l2, "vpdq": coverage(fa, fb),
            "decision": "not_evaluated"}

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--tmk-bin", required=True, type=Path)
    parser.add_argument("--ffmpeg", default="/usr/bin/ffmpeg")
    parser.add_argument("--ffprobe", default="/usr/bin/ffprobe")
    sub = parser.add_subparsers(dest="command", required=True)
    p = sub.add_parser("hash")
    p.add_argument("video", type=Path)
    p.add_argument("output", type=Path)
    p = sub.add_parser("compare")
    p.add_argument("query", type=Path)
    p.add_argument("reference", type=Path)
    args = parser.parse_args()
    tmk = args.tmk_bin.resolve(strict=True)
    if args.command == "hash":
        result = digest_video(args.video, args.output, tmk, args.ffmpeg, args.ffprobe)
    else:
        result = compare(args.query, args.reference, tmk)
    print(json.dumps(result, allow_nan=False))

if __name__ == "__main__":
    main()
