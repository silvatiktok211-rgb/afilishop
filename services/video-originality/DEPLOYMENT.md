# Isolated deployment pilot (not enabled)

## Host and safety
Use an auxiliary Linux host (initial planning: 2 vCPU, 2–4 GiB RAM), separate from the database and request-serving processes. These are proposed sizing values, not benchmark results. No automatic provisioning, network download of user videos, or database changes. Docker preferably rootless, a dedicated operator, patched runtime, private quota-limited disk. Build the image manually off production after reviewing dependency licenses and locking the base image digest/package checksums. Dockerfile is a candidate recipe, not a tested/released image.

```sh
cd services/video-originality
docker build -t afilishop-originality:pilot .
install -d -m 700 "$HOME/originality-pilot"
bash run-isolated.sh afilishop-originality:pilot /path/to/authorized-test.mp4 "$HOME/originality-pilot"
```

The runner serializes jobs with flock for the same private work root, rejects oversized files, defers when host memory or free disk are below 1 GiB, isolates decoding from the network, uses 1 CPU and 512 MiB RAM, 64 PIDs, 240s outer time limit, and deletes staging files. An image build is not an APK build. Do not use on untrusted production uploads until the image and security boundaries have been tested, including disk quotas, process death, malicious inputs and clean-up. Timeout/OOM/unsupported media => unknown, not a negative originality decision. The current limit of 600s is a pilot analysis limit only, not a new upload limit.

## Next: actual queue contract (not deployed)
The API publishing path must not wait for hash computation. Enqueue only after publication moderation approval and authorized immutable storage object registration. Use a private durable job table keyed by (video_id, object_sha256, signature_version); only an authorized worker may claim with a lease. Expired leases retry with exponential backoff (max 3 attempts, then unknown/error). Recheck video status and object hash before persisting. Do not store arbitrary client URLs. A trusted downloader uses read-only storage permissions and streams to a bounded local file; decoder container never sees the credentials. For Supabase-backed moderation bundles use the approved storage path, not a guessed R2 path.

Prioritize exact SHA lookup, then candidate retrieval from vPDQ/PDQ frame index; run expensive TMK comparison only against a bounded shortlist, e.g. 20 candidates. Avoid all-pairs catalog scans and duplicate signatures for the same file/version. Store private signatures in a dedicated private object prefix, with only compact status/index fields in the DB; delete on source deletion according to retention policy.

Start at one concurrent job, observe processing seconds/video, CPU/RAM, failure rate, queue age and existing feed/API latency. Measure real videos at several durations. Increase capacity only after measured saturation; pause claims when resource limits are reached. No ranking/eligibility changes or automated penalties in observation mode. Provide a manual pause switch and deletion/rollback path before deployment.

This commit does not create the queue, connect the worker to Lovable/R2, install software on a live server, or change Android. No APK should be compiled.
