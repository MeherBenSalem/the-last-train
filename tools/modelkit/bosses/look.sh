#!/bin/sh
# look.sh out.png "shots" [render options]: draws the living Colossus (husks hidden)
out=$1; shots=$2; shift 2
python render.py colossus "$out" --shots "$shots" --hide husk_chest,husk_shoulder_l,husk_shoulder_r,husk_forearm "$@"
