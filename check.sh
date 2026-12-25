#!/bin/sh
# All tests, none of them skipped, against hashes that the Python tools still give.
set -e
cd "$(dirname "$0")"

python3 ../tools/app_files.py check
./gradlew :sharedLogic:jvmTest :sharedLogic:wasmJsBrowserTest :sharedUI:jvmTest :sharedUI:wasmJsBrowserTest \
    :desktopApp:test :webApp:wasmJsBrowserTest

results=$(find sharedLogic sharedUI desktopApp webApp -path '*/build/test-results/*/TEST-*.xml')
[ -n "$results" ] || { echo "No test results found."; exit 1; }
skipped=$(echo "$results" | tr '\n' '\0' | xargs -0 grep -l '<testsuite [^>]*skipped="[^0]' || true)
[ -z "$skipped" ] || { echo "Skipped tests in:"; echo "$skipped"; exit 1; }
echo "All $(echo "$results" | tr '\n' '\0' | xargs -0 cat | grep -c '<testcase') tests passed, none skipped."
