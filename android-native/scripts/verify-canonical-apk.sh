#!/usr/bin/env bash
set -euo pipefail

apk="${1:-android-native/base.apk}"
expected_size="284999512"
expected_sha="d1107e95b4753ceae913a35e85d473b328bf59688d084401cb1761303b90310b"

if [ ! -f "$apk" ]; then
  echo "APK canônico não encontrado: $apk" >&2
  exit 1
fi

actual_size="$(stat -c '%s' "$apk")"
if [ "$actual_size" != "$expected_size" ]; then
  echo "Tamanho incorreto: $actual_size (esperado: $expected_size)" >&2
  exit 1
fi

actual_sha="$(sha256sum "$apk" | awk '{print $1}')"
if [ "$actual_sha" != "$expected_sha" ]; then
  echo "SHA-256 incorreto: $actual_sha" >&2
  exit 1
fi

unzip -tq "$apk" >/dev/null
echo "AfiliShop canônica validada: $actual_size bytes, SHA-256 $actual_sha"
