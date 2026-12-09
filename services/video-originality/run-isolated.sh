#!/usr/bin/env bash
# Manual pilot: no daemon, cron, network, DB, credentials or APK compilation.
# One job at a time on this host; use a dedicated unprivileged operator.
set -euo pipefail
umask 077
if [[ $# -ne 3 ]]; then
    echo "Usage: bash run-isolated.sh IMAGE INPUT.mp4 PRIVATE_WORK_ROOT" >&2
    exit 2
fi
if [[ "$(id -u)" = 0 ]]; then
    echo "Use a dedicated non-root account (rootless Docker recommended)." >&2
    exit 2
fi
image="$1"
input="$(realpath -e -- "$2")"
root="$(realpath -e -- "$3")"
[[ -f "$input" && ! -L "$2" && -d "$root" && -O "$root" ]]
[[ "$(stat -c %a "$root")" = 700 ]] || { echo "Work root must be mode 700" >&2; exit 2; }
[[ "$input" != *,* && "$root" != *,* && "$input" != *$'\n'* && "$root" != *$'\n'* ]]
size="$(stat -c %s "$input")"
(( size > 0 && size <= 41943040 )) || { echo "Outside pilot size limit" >&2; exit 2; }
# Require an existing local image. Never pull automatically at runtime.
docker image inspect "$image" >/dev/null
exec 9>"$root/.worker.lock"
flock -n 9 || { echo "Worker busy; retry later" >&2; exit 75; }
# Do not create a new process if disk or host memory is already under pressure.
free_kb="$(df -Pk "$root" | awk 'END {print $4}')"
avail_kb="$(awk '/^MemAvailable:/ {print $2}' /proc/meminfo)"
(( free_kb >= 1048576 && avail_kb >= 1048576 )) || { echo "Host resources low; deferred" >&2; exit 75; }
job="$(mktemp -d "$root/job.XXXXXXXX")"
name="afilishop-originality-$(basename "$job")"
cleanup() {
    docker rm -f "$name" >/dev/null 2>&1 || true
    rm -rf -- "$job"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
# Stage a bounded immutable copy owned by this operator. Avoid exposing source paths.
cp -- "$input" "$job/input.mp4"
chmod 400 "$job/input.mp4"
mkdir -m 700 "$job/out"
# tmpfs-backed scratch, no external network, no capabilities, bounded CPU/RAM/PIDs.
# Output directory must be on a dedicated quota-limited filesystem for production.
timeout --signal=TERM --kill-after=10s 240s docker run --rm --pull never \
    --name "$name" --network none --read-only --cap-drop ALL \
    --security-opt no-new-privileges --user "$(id -u):$(id -g)" \
    --cpus 1 --memory 512m --memory-swap 512m --pids-limit 64 \
    --ulimit nofile=128:128 --ulimit fsize=67108864:67108864 \
    --tmpfs /tmp:rw,noexec,nosuid,nodev,size=128m,mode=1777 \
    --mount "type=bind,source=$job/input.mp4,target=/input.mp4,readonly" \
    --mount "type=bind,source=$job/out,target=/out" \
    "$image" hash /input.mp4 /out/signature
# Move only the expected files from a successful run, not arbitrary scratch data.
test -f "$job/out/signature/signature.json"
test -f "$job/out/signature/video.tmk"
[[ ! -L "$job/out/signature" && ! -L "$job/out/signature/signature.json" && ! -L "$job/out/signature/video.tmk" ]]
(( $(stat -c %s "$job/out/signature/signature.json") <= 262144 ))
(( $(stat -c %s "$job/out/signature/video.tmk") <= 1048576 ))
result="$(mktemp -d "$root/result.XXXXXXXX")"
install -m 600 "$job/out/signature/signature.json" "$result/signature.json"
install -m 600 "$job/out/signature/video.tmk" "$result/video.tmk"
printf 'Private result: %s\n' "$result"
