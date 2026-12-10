"""Amazon Transcribe job starter. Trigger via trusted SQS producer only."""
import json
import os
import re
import boto3

transcribe = boto3.client("transcribe")
s3 = boto3.client("s3")
VIDEO_ID = re.compile(r"^[a-zA-Z0-9_-]{1,80}$")

def handler(event, context):
    failed = []
    for record in event.get("Records", []):
        try:
            job = json.loads(record["body"])
            video_id = job["video_id"]
            key = job["key"]
            bucket = os.environ["INPUT_BUCKET"]
            prefix = os.getenv("INPUT_PREFIX", "incoming/")
            if not isinstance(video_id, str) or not VIDEO_ID.fullmatch(video_id):
                raise ValueError("Invalid video ID")
            if not isinstance(key, str) or not key.startswith(prefix) or not key.lower().endswith((".mp4", ".wav", ".m4a", ".mp3", ".webm")):
                raise ValueError("Invalid input key")
            obj = s3.head_object(Bucket=bucket, Key=key)
            if obj["ContentLength"] > int(os.getenv("MAX_MEDIA_BYTES", "52428800")):
                raise ValueError("Media too large")
            # AWS Transcribe job names are globally unique within account/region and serve as idempotency keys.
            name = "afilishop-" + video_id
            try:
                transcribe.start_transcription_job(
                    TranscriptionJobName=name,
                    LanguageCode="pt-BR",
                    Media={"MediaFileUri": f"s3://{bucket}/{key}"},
                    OutputBucketName=os.environ["OUTPUT_BUCKET"],
                    OutputKey=f"transcripts/{video_id}.json",
                    Settings={"ShowSpeakerLabels": False},
                )
            except transcribe.exceptions.ConflictException:
                # Treat duplicate SQS delivery as already submitted, not a new paid analysis.
                pass
        except Exception as error:
            print(json.dumps({"stage": "start", "error_type": type(error).__name__}))
            failed.append({"itemIdentifier": record["messageId"]})
    return {"batchItemFailures": failed}
