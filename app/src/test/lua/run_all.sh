#!/bin/sh
# Runs every Lua spec under the write guard and stops at the first failure. Works from any directory.
set -e
cd "$(dirname "$0")/../../../.."
missing=$(grep -L '^[^-]*dofile("app/src/test/lua/guard.lua")' app/src/test/lua/*_spec.lua || true)
[ -z "$missing" ] || { echo "spec without guard.lua: $missing" >&2; exit 1; }
for f in app/src/test/lua/*_spec.lua; do
	lua "$f" || { echo "FAILED: $f" >&2; exit 1; }
done
echo "all specs ok"
