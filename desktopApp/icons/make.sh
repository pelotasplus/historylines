#!/bin/sh
# All icons from historyline.svg. Needs rsvg-convert, ImageMagick and, for the .icns, macOS.
set -e
cd "$(dirname "$0")"
set=$(mktemp -d)/historyline.iconset
mkdir "$set"
png() { rsvg-convert -w "$1" -h "$1" historyline.svg -o "$2"; }
for size in 16 32 128 256 512; do
    png $size "$set/icon_${size}x$size.png"
    png $((2 * size)) "$set/icon_${size}x$size@2x.png"
done
iconutil -c icns "$set" -o historyline.icns
magick "$set/icon_16x16.png" "$set/icon_32x32.png" "$set/icon_32x32@2x.png" "$set/icon_128x128.png" "$set/icon_256x256.png" historyline.ico
png 512 ../src/main/resources/icon.png
web=../../webApp/src/wasmJsMain/resources
png 32 "$web/favicon.png"
png 150 "$set/touch.png"
magick -size 180x180 xc:'#e8e0c8' "$set/touch.png" -gravity center -composite -strip "$web/apple-touch-icon.png"
