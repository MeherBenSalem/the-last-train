#!/bin/sh
# First-person idle pose of each named item in one picture.
cd "$(dirname "$0")"; O=../../../build/preview; mkdir -p $O; L=""
for g in "$@"; do python view.py fp $g fp_idle --times 0 --cols 1 --out $O/_p_$g.png >/dev/null & L="$L $O/_p_$g.png"; done; wait
python sheet.py $O/poses.png 4 $L
