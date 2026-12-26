#!/bin/sh
# sheet.sh geo-name [size] [extra preview args]: four views of one model
A=../../../src/main/resources/assets/lasttrain; n=$1; z=${2:-620}; shift 2 2>/dev/null
python ../preview.py $A/geo/entity/$n.geo.json $A/textures/entity/$n.png out/$n.png --views front,right,back,iso --size $z "$@" >/dev/null
