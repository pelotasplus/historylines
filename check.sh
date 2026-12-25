#!/bin/sh
# All tests, none of them skipped, against hashes that the Python tools still give; and nothing of the game in the web build.
set -e
cd "$(dirname "$0")"

python3 ../tools/app_files.py check &
files=$!
python3 ../tools/plays.py check || { wait $files; exit 1; }
wait $files
./gradlew :sharedLogic:jvmTest :sharedLogic:wasmJsBrowserTest :sharedUI:jvmTest :sharedUI:wasmJsBrowserTest \
    :desktopApp:test :webApp:wasmJsBrowserTest :webApp:wasmJsBrowserDistribution

build=webApp/build/dist/wasmJs/productionExecutable
[ -f "$build/index.html" ] || { echo "No web build found."; exit 1; }
foreign=$(find "$build" -type f ! -path "$build/composeResources/*" \
    ! -name '*.html' ! -name '*.js' ! -name '*.map' ! -name '*.wasm' ! -name '*.txt')
[ -z "$foreign" ] || { echo "The web build holds files that are not its own:"; echo "$foreign"; exit 1; }

shipped=sharedLogic/src/commonMain/kotlin/dev/pelotasplus/historyline/data/ShippedFiles.kt
find "$build" -type f -exec shasum {} + | while read -r sha1 file; do
    ! grep -q "$sha1" "$shipped" || { echo "The web build holds a file of the game: $file"; exit 1; }
done

results=$(find sharedLogic sharedUI desktopApp webApp -path '*/build/test-results/*/TEST-*.xml')
[ -n "$results" ] || { echo "No test results found."; exit 1; }
skipped=$(echo "$results" | tr '\n' '\0' | xargs -0 grep -l '<testsuite [^>]*skipped="[^0]' || true)
[ -z "$skipped" ] || { echo "Skipped tests in:"; echo "$skipped"; exit 1; }
echo "All $(echo "$results" | tr '\n' '\0' | xargs -0 cat | grep -c '<testcase') tests passed, none skipped."
