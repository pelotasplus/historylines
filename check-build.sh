#!/bin/sh
# check-build.sh WEB-BUILD JAR...: they hold only what is their own, nothing of the game and no path of this computer.
set -e
here=$(cd "$(dirname "$0")" && pwd)
shipped=$here/sharedLogic/src/commonMain/kotlin/dev/pelotasplus/historyline/data/ShippedFiles.kt
build=$1
shift
[ -f "$build/index.html" ] || { echo "No web build found."; exit 1; }
[ -f "$shipped" ] || { echo "No list of the game's files found."; exit 1; }
[ $# -gt 0 ] || { echo "No jars given."; exit 1; }

foreign=$(find "$build" -type f ! -path "$build/composeResources/*" \
    ! -name '*.html' ! -name '*.js' ! -name '*.map' ! -name '*.wasm' ! -name '*.txt' \
    ! -path "$build/favicon.png" ! -path "$build/apple-touch-icon.png")
[ -z "$foreign" ] || { echo "The web build holds files that are not its own:"; echo "$foreign"; exit 1; }

! grep -q 'import\.meta' "$build/historyline.js" || { echo "The web build does not load: import.meta in a plain script."; exit 1; }

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
for jar in "$@"; do
    [ -f "$jar" ] || { echo "No $jar found."; exit 1; }
    mkdir "$work/$(basename "$jar")"
    unzip -q "$jar" -d "$work/$(basename "$jar")"
done

find "$build" "$work" -type f -exec shasum {} + | while read -r sha1 file; do
    ! grep -q "$sha1" "$shipped" || { echo "A file of the game: $file"; exit 1; }
done
private=$(find "$build" "$work" -type f -exec grep -laF "$HOME" {} + || true)
[ -z "$private" ] || { echo "The path of this computer's home folder is in:"; echo "$private"; exit 1; }
