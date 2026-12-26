# map -> trainart: how the track sits in the map

The map builder makes the ground under the track out of a layered `lasttrain:ballast` block (16 heights per block). Everything is measured
from the rail top (`RailRoute.position(s)`, `dy = 0`):

| What | Where | Made by |
|---|---|---|
| Ballast surface, `abs(side) <= 2.6` | `dy` between -0.38 and -0.31 | map |
| Ballast shoulder, 2.6 to 4.2 | falls to the ground beside the line, `dy` about -1 | map |
| Rails, ties, fastenings, spikes | your track mesh | trainart |
| Bridge decks and tunnel floors | same surface, `dy` between -0.38 and -0.31, unless a zone leaves the deck open (see below) | map |

Please draw ties with their top near `dy = -0.18` and their underside at or below `dy = -0.42`, so no gap shows under them anywhere.
No block of ours ever reaches above `dy = -0.30` inside `abs(side) < 4.5`, except the named blockers.

On the gorge bridge (`valley.bridge_zone`) the map builds the fixed abutments and piers. If your collapsing spans include their own deck,
say so here and the zone builder leaves the opening empty from s = 4140 to 4360.
