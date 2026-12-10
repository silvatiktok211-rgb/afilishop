"""S3 transcript-created event -> Bedrock Nova Micro -> private results bucket.
Fails closed: if Transcribe job not completed, no classification is saved.
"""
import json
import os
import re
import boto3
from botocore.exceptions import ClientError
from urllib.parse import unquote_plus
from classifier import classify

s3 = boto3.client("s3")
transcribe = boto3.client("transcribe")
ID = re.compile(r"^transcripts/([a-zA-Z0-9_-]{1,80})\.json$")

def handler(event, context):
    for record in event.get("Records", []):
        if record.get("eventSource") != "aws:s3": continue
        bucket = record["s3"]["bucket"]["name"]
        key = unquote_plus(record["s3"]["object"]["key"])
        if bucket != os.environ["TRANSCRIPT_BUCKET"]: continue
        found = ID.fullmatch(key)
        if not found: continue
        video_id = found.group(1)
        # Validate Transcribe completed, avoiding processing untrusted forged S3 objects.
        job = transcribe.get_transcription_job(TranscriptionJobName="afilishop-" + video_id)["TranscriptionJob"]
        if job.get("TranscriptionJobStatus") != "COMPLETED":
            raise ValueError("Transcribe job not completed")
        output_key = f"results/{video_id}.json"
        try:
            s3.head_object(Bucket=os.environ["RESULT_BUCKET"], Key=output_key)
            continue  # idempotent, do not invoke Bedrock again
        except ClientError as error:
            if error.response.get("Error", {}).get("Code") not in ("404", "NoSuchKey", "NotFound"):
                raise
        body = s3.get_object(Bucket=bucket, Key=key)["Body"].read(1_000_000)
        data = json.loads(body)
        speech = data.get("results", {}).get("transcripts", [])
        transcript = speech[0].get("transcript", "") if speech else ""
        result = {"video_id": video_id, "schema_version": 1, "source": "aws-transcribe-bedrock",
                  "classification": classify(transcript), "trusted_for_moderation": False}
        # Do NOT store full spoken transcript in results; only classification.
        s3.put_object(Bucket=os.environ["RESULT_BUCKET"], Key=output_key,
                      Body=json.dumps(result, ensure_ascii=False).encode("utf-8"),
                      ContentType="application/json", ServerSideEncryption="AES256")
