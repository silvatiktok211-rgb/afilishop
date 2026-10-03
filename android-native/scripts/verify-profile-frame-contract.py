#!/usr/bin/env python3
"""Verify the shared native/server frame identifiers without Android dependencies."""
from pathlib import Path
import re
import argparse

root = Path(__file__).resolve().parents[2]
model = (root / 'android-native/source/app/src/main/java/com/afilishop/app/model/ProfileFrames.kt').read_text()
sql = (root / 'supabase/migrations/20261003181000_profile_frame_xp_and_activity.sql').read_text()
parser = argparse.ArgumentParser()
parser.add_argument('--catalog-only', action='store_true', help='Verify identifiers without decoding packaged assets')
args = parser.parse_args()
native_rows = re.findall(r'ProfileFrame\("([a-z_]+)", "[^"]+", ([1-4]),', model)
server_rows = re.findall(r"\('([a-z_]+)',\s*([1-4])\)", sql)
assert len(native_rows) == 20 and len(set(native_rows)) == 20
assert len({row[0] for row in native_rows}) == 20
assert sorted(native_rows) == sorted(server_rows), 'Native and server unlock catalogs differ'
assert all(sum(level == str(n) for _, level in native_rows) == 5 for n in range(1, 5))
style_rows = re.findall(r'ProfileFrame\("[a-z_]+", "[^"]+", ([1-4]), 0x[0-9A-F]+, FrameStyle\.([A-Z]+)\)', model)
for level in range(1, 5):
    for style in ('MASCULINE', 'FEMININE'):
        assert style_rows.count((str(level), style)) >= 2, (level, style)
mapping = (root / 'android-native/source/app/src/main/java/com/afilishop/app/ui/components/ProfileFrameAssets.kt').read_text()
resources = re.findall(r'"([a-z_]+)" to ProfileFrameAsset\(R.drawable.([a-z_]+),', mapping)
assert sorted(i for i, _ in resources) == sorted(i for i, _ in native_rows)
for _, resource in resources:
    if args.catalog_only:
        continue
    path = root / f'android-native/source/app/src/main/res/drawable-nodpi/{resource}.webp'
    data = path.read_bytes()
    assert len(data) > 12 and data[:4] == b'RIFF' and data[8:12] == b'WEBP', f'Invalid WebP: {path.name}'
    assert int.from_bytes(data[4:8], 'little') + 8 == len(data), f'Truncated WebP: {path.name}'
print('PASS: 20 matching native/server frames, both styles at every level, packaged image mappings.' if args.catalog_only else 'PASS: catalog and all 20 packaged images.')
