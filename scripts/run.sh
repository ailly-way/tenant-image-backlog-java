#!/usr/bin/env sh
set -eu

if [ "$#" -lt 3 ]; then
  echo "usage: $0 <tenant-id> <request-id> <image> [image ...]" >&2
  exit 2
fi

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
OUT="$ROOT/build/classes"
mkdir -p "$OUT"
find "$ROOT/src/main/java" -name '*.java' -print > "$ROOT/build/main-sources.txt"
javac -d "$OUT" @"$ROOT/build/main-sources.txt"
java -cp "$OUT" dev.infrai.backlog.BacklogWorker "$@"
