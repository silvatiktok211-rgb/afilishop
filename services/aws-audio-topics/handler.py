"""AWS Lambda SQS worker: S3 audio -> Vosk -> semantic topics -> S3 result.

Input event records SQS with JSON body:
{"video_id":"UUID", "bucket":"private-input-bucket", "key":"audio/video.mp4"}
Never accept public URLs; allow-list bucket and prefixes via IAM + env.
"""
from __future__ import annotations
import json
import os
import subprocess
import tempfile
from pathlib import Path
import boto3
from vosk import KaldiRecognizer, Model, SetLogLevel
from topics import classify

SetLogLevel(-1)
s3 = boto3.client("s3")
_model = None

def model():
    global _model
    if _model is None:
        _model = Model(os.getenv("VOSK_MODEL_PATH", "/opt/models/vosk"))
    return _model

def process(job: dict):
    video_id = job["video_id"]
    if not isinstance(video_id, str) or not video_id or len(video_id) > 128 or not all(c.isalnum() or c in "-_" for c in video_id):
        raise ValueError("invalid video_id")
    bucket = job["bucket"]
    key = job["key"]
    if bucket != os.environ["INPUT_BUCKET"] or not key.startswith(os.getenv("INPUT_PREFIX", "incoming/")):
        raise ValueError("disallowed S3 source")
    if not key.lower().endswith((".mp4", ".m4a", ".wav", ".mp3", ".webm")):
        raise ValueError("unsupported file extension")
    max_bytes = int(os.getenv("MAX_INPUT_BYTES", "52428800"))
    obj = s3.head_object(Bucket=bucket, Key=key)
    if obj["ContentLength"] > max_bytes:
        raise ValueError("input exceeds allowed size")
    with tempfile.TemporaryDirectory(dir="/tmp") as temp:
        path = Path(temp) / "input"
        s3.download_file(bucket, key, str(path))
        cmd = ["ffmpeg", "-nostdin", "-hide_banner", "-loglevel", "error",
               "-i", str(path), "-vn", "-ac", "1", "-ar", "16000",
               "-f", "s16le", "-t", str(int(os.getenv("MAX_AUDIO_SECONDS", "90"))), "pipe:1"]
        proc = subprocess.Popen(cmd, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
        recognizer = KaldiRecognizer(model(), 16000)
        chunks = []
        try:
            while True:
                block = proc.stdout.read(4000)
                if not block: break
                if recognizer.AcceptWaveform(block):
                    words = json.loads(recognizer.Result()).get("text", "")
                    if words: chunks.append(words)
            final = json.loads(recognizer.FinalResult()).get("text", "")
            if final: chunks.append(final)
        finally:
            proc.stdout.close()
            try: proc.wait(timeout=5)
            except subprocess.TimeoutExpired:
                proc.kill()
                proc.wait()
        if proc.returncode != 0:
            raise RuntimeError("could not decode audio")
    transcript = " ".join(chunks).strip()
    result = {
        "video_id": video_id,
        "source": "aws-vosk-e5",
        "schema_version": 1,
        "transcript": transcript[:5000],
        "classification": classify(transcript),
        "trusted_for_moderation": False,
    }
    output_bucket = os.environ["OUTPUT_BUCKET"]
    s3.put_object(Bucket=output_bucket, Key=f"results/{video_id}.json",
                  Body=json.dumps(result, ensure_ascii=False).encode("utf-8"),
                  ContentType="application/json", ServerSideEncryption="AES256")
    return result

def lambda_handler(event, context):
    failures = []
    for record in event.get("Records", []):
        try:
            process(json.loads(record["body"]))
        except Exception as exc:
            print(json.dumps({"event": "audio_analysis_failed", "type": type(exc).__name__}))
            failures.append({"itemIdentifier": record["messageId"]})
    return {"batchItemFailures": failures}
