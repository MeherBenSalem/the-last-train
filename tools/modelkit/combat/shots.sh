#!/bin/sh
# Hip and aimed view of every gun, next to each other. sh tools/modelkit/combat/shots.sh
cd "$(dirname "$0")"; O=../../../build/preview; mkdir -p $O
for g in pistol shotgun assault_rifle; do
  python view.py fp $g fp_idle --times 0 --size 640x360 --cols 1 --out $O/_h_$g.png &
  python view.py fp $g fp_idle --aim --times 0 --size 640x360 --cols 1 --out $O/_a_$g.png &
done; wait
python sheet.py $O/fp.png 3 $O/_h_pistol.png $O/_h_shotgun.png $O/_h_assault_rifle.png $O/_a_pistol.png $O/_a_shotgun.png $O/_a_assault_rifle.png
