#!/usr/bin/env bash
# Compiles the rules engine with plain javac (no Gradle, no downloads) and checks
# every rules file against the fixtures. Needs JDK 17 or newer.
#   tools/test.sh                 run everything
#   tools/test.sh --shop tesco    one shop only
#   tools/test.sh --update        rewrite expected.json files from current output
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/build/test-classes"
rm -rf "$OUT" && mkdir -p "$OUT"
javac --release 17 -d "$OUT" $(find "$ROOT/rules-engine/src" -name '*.java')
java -cp "$OUT" com.trolleytrends.rules.RuleTestRunner "$ROOT" "$@"
