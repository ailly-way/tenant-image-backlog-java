#!/usr/bin/env sh
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
OUT="$ROOT/build/test-classes"
mkdir -p "$OUT"
find "$ROOT/src/main/java" "$ROOT/src/test/java" -name '*.java' -print > "$ROOT/build/test-sources.txt"
javac -d "$OUT" @"$ROOT/build/test-sources.txt"
java -ea -cp "$OUT" dev.infrai.backlog.TenantImageBacklogServiceTest
