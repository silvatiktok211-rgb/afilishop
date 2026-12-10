# AfiliShop — AWS-native transcription and topics (DRAFT)

**Status: implementation prototype, NOT deployed and NOT enabled.** Uses only AWS services for inference: **Amazon Transcribe** for Brazilian Portuguese speech and **Amazon Bedrock Nova Micro** for topic comprehension. This replaces experimental Vosk paths rather than adding them to Android.

## Operational flow
1. Trusted backend copies a video or extracts audio from Cloudflare R2 into private S3 `incoming/` and sends a queue job `{"video_id":"UUID","key":"incoming/filename.mp4"}`.
2. Lambda `starter.py` starts a **batch Amazon Transcribe job** (pt-BR); writes transcript JSON to `transcripts/VIDEO_ID.json` in a private S3 bucket.
3. Completion S3 event triggers Lambda `finisher.py`, which confirms that the Transcribe job is complete, calls **Amazon Bedrock Nova Micro** to understand the context and writes category/topics/summary to `results/VIDEO_ID.json`.
4. Backend connector (NOT IMPLEMENTED) validates source and writes topics to the AfiliShop PostgreSQL search index.

## Intentional exclusions
- No visual-frame analysis; speech/context only.
- No automated video blocking, age determination, NSFW classification or other safety decisions.
- No Android on-device model, API keys in APK, or production modifications.
- No auto-deploy. SAM template contains **no event sources by default**.
- Existing R2 -> S3 transfer and authenticated results -> database integration are **pending**.
- No transcript stored in final result; original Amazon Transcribe transcript is temporarily stored in private S3 and should have short lifecycle retention.

## AWS stack preparation
- Existing or new **private** S3 buckets for audio input and intermediate/final results.
- Private SQS queue and DLQ, restricted producer, low concurrency. Route only trusted jobs from backend.
- Two AWS Lambda functions (Python 3.12).
- IAM minimum permissions, logs with short retention, S3 lifecycle deletion.
- Budget alert, quotas, monthly video limit and explicit enablement; budget alarms alone don't stop usage.
- AWS Bedrock model access for `amazon.nova-micro-v1:0` in chosen region.
- Amazon Transcribe batch job billing differs from the new synchronous `TranscribeAudio` API; do not assume the US$0.007/min sync price applies to batch jobs.

## Deploy notes
This sample is purposely not fully wired. Before production:
- Validate SAM template and adapt IAM to least privilege/account IDs.
- S3 event trigger must filter `transcripts/`, not `results/` (avoid recursion).
- Set SQS batch size 1 and report-batch-item-failures; configure DLQ.
- Confirm idempotency, event timing, error handling, retries and transcript content restrictions.
- Calibrate classification with real Portuguese videos; scores are not certainties.
- Protect downstream endpoint against fraudulent client-supplied categories.
- Confirm AWS promotional credit eligibility and exact regional prices and availability.

**Do not click deploy until you have verified credits and budget guardrails.**
