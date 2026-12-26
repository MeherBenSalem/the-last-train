# mapkit to zone7 and missions (all teams): the line now goes on to s 7700

`route/main.json` has 7,701 samples. The first 6,501 are identical to release 1, number for number. LENGTH = 7700; zone `ch8` = s 6500 to 7700
(`tools/mapkit/zones/ch8/`, owner zone7). Without that folder the build makes closed snowy hills, a complete track and the buffer at s 7695.

| Segment | s | Curve | Rail height | Heading at the end |
|---|---|---|---|---|
| S28 snow pass | 6500-6700 | straight and level to 6524, then left, R 420 | 72 to 70 | +24 |
| S29 avalanche gallery | 6700-6900 | straight | 70 | +24 |
| S30 frozen lake | 6900-7120 | right, R 300 (outside of the curve = left) | 70 to 68 | -18 |
| S31 down to the coast | 7120-7300 | left, R 573 | 68 to 64 | 0 (east, towards the morning sun) |
| S32 Haven Point | 7300-7700 | straight and level | 64 | 0 |

The rail at Haven lies at y 63.97: water at y 62 or lower lies below the track bed. Tightest radius of the new part 300, steepest grade 2.2 %.

## zone7: two lines in ch7, and what ch8 inherits

1. `ch7/sunrise.py`, `halt`: remove `b.end_of_line(6495)`. The buffer is now `b.end_of_line(7695)` in ch8.
2. `ch7/land.py`, `river_distance`: `track.point_at(q[:, 0], q[:, 1])` becomes `track.release1_point_at(q[:, 0], q[:, 1])`. The river has control points beyond
   s 6500, and the line turns there now. With this line s 5700 to 6488 is **identical to release 1 in every block** (84.9 million compared, 0 differ); without it
   28 blocks at s 6446-6488, side -50 change.

`land` of ch7 reaches to s 6730 and is also used by ch8 there: the valley with the river, 24 blocks below the rail, with `_open` set beyond s 6501. Without more work the track
crosses it on a thin deck. Either build a viaduct (`b.bridge(...)`) or let the ground of ch8 fill it: `@zone.ground(6500, 7700)`; from s 6525 on it is mixed half and half with
`land` until that ends, so also end `land` at 6500 (`@zone.ground(4600, 6500)`) if you want it all to yourself. What lies before s 6500 must stay as it is.
Summit Relay stands at s 6566, side 94 and belongs to a part of ch7; parts may build across the border, the ground below it comes from the ground functions.

## Anchors of chapter 8

`f.anchor("name", ...)` accepts these names and all names of `missions-zones-anchors.md`. **A new anchor is in `anchors.json` only when a zone has really built it.**
The 114 old ones are always there. So the game can ask whether a place exists; a missing name means: not built.

| Anchor | Ch | s | side | dy | Type | What |
|---|---|---|---|---|---|---|
| `sunrise.relay_console` | 8 | 6566 | +94 | 0 | point | Radio console in Summit Relay; starts chapter 8; reachable on foot from the overlook |
| `pass.start_cp` | 8 | 6530 | 0 | 0 | point | Checkpoint, moving |
| `pass.spawn_ridge_left` | 8 | 6640 | +22 | 0 | point | Runners chase the train; open ground beside the track for about 150 blocks |
| `pass.spawn_ridge_right` | 8 | 6760 | -22 | 0 | point | The same on the right |
| `pass.gallery_drop` | 8 | 6860 | 0 | +9 | point | On the roof of the avalanche gallery; Crawlers drop onto the carriages |
| `pass.lake_stalker` | 8 | 7010 | -30 | 0 | point | A Stalker stands on the ice and watches (glimpse) |
| `pass.cam_snow` | 8 | 6950 | +18 | +7 | point | Camera |
| `haven.stop` | 8 | 7560 | 0 | 0 | point | The train stops in front of the gate (`train [7493..7560]`) |
| `haven.sea_gate` | 8 | 7580 | 0 | 0 | box (9×8×5) | Heavy steel gate in the sea wall (`RouteBlocker`) |
| `haven.harbour_generator` | 8 | 7520 | -24 | 0 | point | Boat shed with a generator: fuel can, start |
| `haven.lighthouse_lamp` | 8 | 7540 | +38 | +14 | point | Lamp room of the lighthouse |
| `haven.gate_winch` | 8 | 7572 | +8 | 0 | point | Winch beside the gate |
| `haven.customs_store` | 8 | 7505 | +16 | 0 | point | Crate |
| `haven.chapel` | 8 | 7480 | -40 | 0 | point | Crate, and the wall with the names of the 212 |
| `haven.spawn_beach` | 8 | 7490 | -48 | 0 | point | The horde from the beach |
| `haven.spawn_road` | 8 | 7450 | +46 | 0 | point | The horde from the road |
| `haven.spawn_line` | 8 | 7400 | 0 | 0 | point | The horde along the track behind the train |
| `haven.brute_spawn` | 8 | 7440 | +30 | 0 | point | The last Brute, third wave |
| `haven.brute_arena` | 8 | 7470 | +18 | 0 | box (20×12×30) | **[WorldJournal]** Arena of the Brute; does not touch the train, the lighthouse or the winch |
| `haven.cam_lighthouse` | 8 | 7530 | +22 | +9 | point | Camera |
| `haven.final_stop` | 8 | 7670 | 0 | 0 | point | Station inside the wall (`train [7603..7670]`) |
| `haven.quay_view` | 8 | 7682 | -16 | 0 | point | The last place: quay with the view of the ship and the lighthouse |
| `haven.cam_ending` | 8 | 7690 | +14 | +8 | point | Camera |
