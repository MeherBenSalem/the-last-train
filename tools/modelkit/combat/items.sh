#!/bin/sh
# One picture per item: sh tools/modelkit/combat/items.sh name...
cd "$(dirname "$0")"; O=../../../build/preview; mkdir -p $O; L=""
for g in "$@"; do python -c "
import view
view.sheet([view.item_view('$g',y,p,w=300,h=230) for y,p in ((-90,0),(-40,25),(140,20))],['$g','',''],3).save('$O/_i_$g.png')" & L="$L $O/_i_$g.png"; done; wait
python sheet.py $O/items.png 2 $L
