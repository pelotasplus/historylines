#!/bin/sh
# All tests, none of them skipped, against hashes that the Python tools still give; and nothing of the game or of this
# computer in what could be given away.
set -e
cd "$(dirname "$0")"

python3 ../tools/app_files.py check &
files=$!
python3 ../tools/plays.py check || { wait $files; exit 1; }
wait $files
./gradlew :sharedLogic:jvmTest :sharedLogic:wasmJsBrowserTest :sharedUI:jvmTest :sharedUI:wasmJsBrowserTest \
    :desktopApp:test :webApp:wasmJsBrowserTest :webApp:wasmJsBrowserDistribution \
    :desktopApp:jar :sharedUI:jvmJar :sharedLogic:jvmJar

./check-build.sh webApp/build/dist/wasmJs/productionExecutable \
    desktopApp/build/libs/desktopApp.jar sharedUI/build/libs/sharedUI-jvm.jar sharedLogic/build/libs/sharedLogic-jvm.jar

results=$(find sharedLogic sharedUI desktopApp webApp -path '*/build/test-results/*/TEST-*.xml')
[ -n "$results" ] || { echo "No test results found."; exit 1; }
skipped=$(echo "$results" | tr '\n' '\0' | xargs -0 grep -l '<testsuite [^>]*skipped="[^0]' || true)
[ -z "$skipped" ] || { echo "Skipped tests in:"; echo "$skipped"; exit 1; }
echo "All $(echo "$results" | tr '\n' '\0' | xargs -0 cat | grep -c '<testcase') tests passed, none skipped."
