#!/usr/bin/env bash
# CI verification only: retry a known plugin resolution failure before any task.
# Never retry or suppress a compilation, lint, unit or instrumentation failure.
set -euo pipefail
log="$(mktemp)"
trap 'rm -f -- "$log"' EXIT
for attempt in 1 2 3; do
    # A failed repository lookup can remain cached. Revalidate it only after
    # the narrowly classified configuration failure below, not on normal runs.
    retry_flags=()
    if (( attempt > 1 )); then retry_flags+=(--refresh-dependencies); fi
    if (( attempt == 3 )); then retry_flags+=(--info); fi
    set +e
    ./gradlew --no-daemon --console=plain "${retry_flags[@]}" "$@" 2>&1 | tee "$log"
    statuses=("${PIPESTATUS[@]}")
    set -e
    rc="${statuses[0]}"
    if (( statuses[1] != 0 )); then
        echo "::error::Could not capture Gradle output"
        exit 1
    fi
    if (( rc == 0 )); then exit 0; fi
    if (( attempt == 3 )) ||
       ! grep -F "Plugin [id: 'org.jetbrains.kotlin.plugin.compose'" "$log" | grep -Fq "was not found" ||
       ! grep -Eq "could not resolve plugin artifact '(org[.]jetbrains[.]kotlin[.]plugin[.]compose:org[.]jetbrains[.]kotlin[.]plugin[.]compose[.]gradle[.]plugin|org[.]jetbrains[.]kotlin:compose-compiler-gradle-plugin):" "$log" ||
       grep -Eq '^[[:space:]]*> Task |^[[:space:]]*Execution failed for task|^[[:space:]]*[0-9]+ actionable tasks:|There were failing tests|Tests failed' "$log"; then
        exit "$rc"
    fi
    echo "::warning::Compose plugin resolution failed before tasks; retry $attempt/2"
    sleep "$((attempt * 15))"
done
exit 1
