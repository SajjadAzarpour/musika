#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
KOTLINC="$(command -v kotlinc)"
KOTLIN_HOME="$(cd "$(dirname "$(readlink -f "$KOTLINC")")/.." && pwd)"
COROUTINES="$KOTLIN_HOME/lib/kotlinx-coroutines-core-jvm.jar"
SRC="$ROOT/android/engine/src/main/kotlin/ir/navaso/engine"
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
kotlinc "$SRC/Models.kt" "$SRC/PersianText.kt" "$SRC/SearchCoordinator.kt" "$SRC/QuotaPolicy.kt" "$SRC/ResumePolicy.kt" "$SRC/SourceHealth.kt" "$SRC/RobotsRules.kt" "$ROOT/tools/CoreSmoke.kt" -cp "$COROUTINES" -include-runtime -d "$TMP/core-tests.jar"
java -cp "$TMP/core-tests.jar:$COROUTINES" CoreSmokeKt
