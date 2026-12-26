#!/bin/sh
# Sheets of several clips under each other: sh tools/modelkit/combat/clips.sh item:clip ...   (F frames per clip, default 8)
cd "$(dirname "$0")"; O=../../../build/preview; mkdir -p $O; L=""; n=0
for g in "$@"; do n=$((n+1)); python view.py fp ${g%%:*} ${g##*:} --frames ${F:-8} --cols ${F:-8} --size 240x135 --out $O/_c_$n.png >/dev/null & L="$L $O/_c_$n.png"; done; wait
python sheet.py $O/clips.png 1 $L
