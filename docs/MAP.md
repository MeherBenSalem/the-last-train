# Building the world

The world is made by Python code in `tools/mapkit`. You write one folder per zone; the kit turns it into a Minecraft save, pictures and a list of
faults. Every code block marked *ground* or *part* below runs as it stands (`python tools/mapkit/test_docs.py` runs them all).
`tools/mapkit/zones/showcase/__init__.py` is one stretch of 115 blocks that uses nearly everything: copy from it.

## 1. Start

| Zone | s | File you write |
|---|---|---|
| `ch1_ch2` | 0 to 1170 | `tools/mapkit/zones/ch1_ch2/__init__.py` |
| `ch3_ch4` | 1170 to 2800 | `tools/mapkit/zones/ch3_ch4/__init__.py` |
| `ch5_ch6` | 2800 to 4600 | `tools/mapkit/zones/ch5_ch6/__init__.py` |
| `ch7` | 4600 to 6500 | `tools/mapkit/zones/ch7/__init__.py` |
| `ch8` | 6500 to 7700 | `tools/mapkit/zones/ch8/__init__.py` |

```text
from mapkit import *

zone = Zone("ch1_ch2", 0, 1170)

@zone.ground(0, 320)                 # shapes the ground from s 0 to 320; without numbers: the whole zone
def yard(t):
    t.level(0, 0, 200, -45, 45)
    t.paint("yard", t.a < 45)

@zone.part(20, 120)                  # builds something between s 20 and 120
def depot(b):
    f = b.frame(70, 0, 0)
    f.lamp(0, 7, 0, "work_light")
```

Your folder may hold more files (`from . import depot`). The loop:

```text
python tools/mapkit/preview.py ch1_ch2 -s 20:120 --top --cam depot.cam_intro_pan     pictures in run/map/preview, a few seconds
python tools/mapkit/check.py ch1_ch2 -s 20:120                                        list of faults, a few seconds
python tools/mapkit/build_world.py ch1_ch2                                            a save in run/map/world, loaded once by a real server
```

**Parts.** A preview runs only the parts that overlap the stretch, so split your zone into parts of 40 to 200 blocks and let no part depend on
another. Parts run in the order they are written; put forests and plants last, they grow around what stands. Parts longer than 400 blocks are
allowed for things that work place by place (`forest`, `cover`, `poles`, `rocks`, `road`).

**Ground functions** may overlap: at a seam two of them blend over `blend` blocks to each side (`@zone.ground(0, 320, blend=40)`), also across the
border to the next zone. Up to 48 blocks beyond your zone you may also build; on its own ground the neighbour wins.

**Same result every time.** Never use `random` or `np.random` directly. `b.rng("name")` and `f.rng("name")` give a generator that depends only on
the place. `noise2(x, z, scale, seed)`, `noise3`, `fbm` and `rnd` depend only on the block.

## 2. Coordinates

- `s` runs along the line in blocks, `side` is **positive to the left** of travel, `dy` is measured from the rail top (docs/ROUTE_PLAN.md).
- A **frame** is a local grid: `u` forward, `w` to the left, `v` up. `v = 0` is the first free block above the floor. Ranges are half open:
  `box(0, 5, 0, 3, 0, 2)` is 5 long, 3 wide, 2 high. A function that takes single blocks (`prop`, `line`, `stairs`, `sign`) names the block that
  contains the point.
- Directions are written `"+u"`, `"-u"`, `"+w"`, `"-w"`, `"up"`, `"down"` or as degrees to the right of `+u`.
- The rail height is fractional on slopes. A frame's floor is rounded so that `dy=0` lies between 0.55 below and 0.45 above the rail top: level with
  the doors of the train.

```python part
f = b.frame(990, 40, 0, turn="grid")     # floor at the rail; +u along the compass direction nearest to the track. Best for buildings:
f.box(0, 5, 0, 3, 0, 2, "stone")         # straight walls, real stairs
g = b.frame(990, 30, "ground", turn=30)  # floor on the ground; turned 30 degrees to the right of the track. Any angle works
h = b.frame(1010, 30, level=80)          # floor at world height 80, +u along the track
k = f.sub(10, 0, 0, turn=90)             # a frame inside a frame
t = b.track(0)                           # follows the curve: u is s, w is side
t.box(985, 1005, 12, 13, 0, 1, "dirty_concrete")
e = t.sub(1000, 14, 0)                   # a straight frame at a place of the curve
y = b.ground(995, 25)                    # world height of the first free block there
x, y, z = f.world(2, 1, 0)               # world position of a local one
v = f.floor_at(2, 1)                     # local height of what lies there
```

For your own calculations: `c, u, w = f.cols(0, 5, 0, 3)` gives the block columns of a rectangle, `f.base(c)` the world height of `v = 0` in them, and
`b.w.put_col(c, y, mat)` writes there; `b.is_kind(c, y, "built")` tells what stands there. `b.reground(c, y)` moves the natural ground.
`f.heading("+u")` is a world angle.

`f = b.at("depot.tool_bench")` is a frame at the planned place of an anchor.

## 3. Materials

Wherever a material (`mat`) is asked for you may give: a block name (`"cracked_concrete"`, `"minecraft:"` and `"lasttrain:"` can be left out), a
state (`"oak_log[axis=x]"` or `B("oak_log", axis="x")`), several with shares (`"stone 4, andesite 2, gravel"`), a `mix(...)`, a ready-made name, a
list, or a function `(x, y, z) -> state numbers`. A wrong name stops the build and suggests the right one.

```python part
f = b.frame(990, 40, "ground", turn="grid")
f.box(0, 8, 0, 1, 0, 4, mix("cracked_concrete 5, dark_concrete 2, broken_concrete", scale=5, grain=0.4))   # patches of 5, few stray blocks
f.box(0, 8, 2, 3, 0, 4, "worn_brick")
print(find_blocks("concrete"), find_blocks(kind="prop"))    # what the map team made; all of it: docs/MAP_BLOCKS.md
```

Ready-made: `rubble`, `brick_rubble`, `worn_concrete`, `worn_brick`, `worn_steel`, `worn_sheet`, `yard`, `burnt`, `dead_ground`, `toxic`, `scrap`, `salt`.

## 4. Ground: `t`

`t.h` is the height of the surface above the rail for every column (numpy array), next to `t.s`, `t.side`, `t.a` (distance from the line), `t.x`,
`t.z`. Start value -1. Use the functions or any formula on `t.h`. Around the track the kit always lays the ballast bed itself and cuts the
clearance, 9 wide and 8 high.

```python ground
t.hills(start=40, height=25, scale=70, reach=90)         # rises from 40 beside the track. only="left", ridge=True for sharp crests
t.cliff(-60, 18, width=5, s1=1040)                       # rock face 18 high at side -60 (negative height: a drop)
t.gorge(1050, 1078, depth=24, soft=10)                   # canyon across the line; the ground under the track goes too: build a b.bridge there
t.level(0, 980, 1040, 5, 40, soft=6, wobble=2)           # flat yard, plot, lane or road bed at dy 0
t.disc(1010, 90, 12, -6)                                 # pit (or mound) of radius 12
t.ditch(-12, depth=1.5, width=3)
t.craters(spacing=30, r=5, depth=2.5, share=0.6)
t.terraces(4, where=t.side < -65)                        # steps, as in quarries and canyons
t.h += 3 * t.noise(25) * (t.a > 50)                      # your own formula; t.noise(scale, octaves, seed) is -1..1
near_yard = t.within(980, 1040, 5, 40, soft=8)           # 1 inside, 0 outside, soft edge
d, who = t.cells(20)                                     # distance to the nearest of many scattered points, and its random number

t.paint(mix("dead_soil 3, coarse_dirt 2, grass_block", scale=9), under="dirt")      # surface and what lies below it
t.paint("yard", near_yard > 0.5, under="gravel")
t.rock("dark", steep=1.3)                                # grey, dark, brown, slag, pale or soil; shows where it is steeper than 1.3
t.layer("ash_layer", 0.3 + 0.3 * t.noise(9), where=t.a > 10)   # loose layer with fine heights: ash_layer, rubble_layer, snow
t.water(45, t.within(1040, 1090) > 0)                    # still water up to world height 45, wherever the ground is lower
t.set_biome("swamp", t.side > 60)                        # colour of grass, leaves and water
t.shoulder(0, near_yard > 0.5)                           # 0: the yard starts right at the ballast. Default: blends over 6 blocks
```

`t.tunnel(s0, s1)`: the line runs through the ground there instead of cutting it open; then use `b.tunnel`.

## 5. Shapes

```python part
f = b.frame(990, 40, "ground", turn="grid")
f.floor(0, 30, 0, 20, 0, "worn_concrete")                 # people stand at v = 0: the floor block lies below
f.box(1, 4, 1, 4, 0, 3, "container_blue")
f.clear(1, 3, 1, 3, 1, 3)
f.shell(6, 14, 1, 8, 0, 4, "dirty_concrete", ceil="dark_concrete")   # hollow: walls, and ceiling or floor if named
f.wall((16, 1), (28, 5), 0, 4, "worn_brick", holes=[(3, 5, 0, 3)], ragged=1.5)      # any angle; a doorway; broken top edge
f.walls([(16, 7), (22, 7), (22, 12)], 0, 2, "broken_concrete", closed=False)
f.window(6, 7, 3, 6, 1, 3)                                # panes instead of the solid blocks there; mat=0 makes a hole
f.windows((16, 1), (28, 5), 1, 3, width=2, gap=2, broken=0.4)         # a row of windows in a wall
f.slab(0, 5, 18, 20, 0, "cracked_concrete")
f.ramp(16, 24, 14, 17, 0, 4, "cracked_concrete")          # 1 in 2 can be walked without jumping
f.cylinder(3, 10, 2.5, 0, 6, "steel_panel", hollow=1)
f.cylinder(1, 15, 1.5, 0, 0, "container_grey", axis="u", v=1, length=8)             # lying
f.ball(26, 15, 0, 3.5, "cracked_concrete", hollow=1)      # dome; squash=0.5 flat, rough=0.3 a boulder
f.cone(26, 9, 3, 0.5, 0, 5, "rubble")
f.fill(0, 30, 0, 20, 0, 6, "dirt", where=lambda u, w, v: (u - 15) ** 2 + (w - 10) ** 2 < 9 - v, only="air")      # any formula
f.set(5, 5, 0, "stone")                                   # one block; arrays allowed
f.line((0, 0, 5), (10, 6, 9), "iron_block")
f.beam((0, 0, 0), (8, 0, 6), "i_beam_rusted")             # a member at any angle, thick=2 for more
f.path([(0, 19, 1), (6, 19, 4), (12, 19, 1)], "cable_bundle", sag=1)
f.beam_round((20, 18, 1), (28, 18, 5), 1.5, "rusted_panel")
f.post(29, 1, 6)                                          # from the floor below up to v = 6
f.truss((0, 10, 6), (30, 10, 6), height=2)                # lattice girder
f.post(0, 10, 6), f.post(30, 10, 6)
f.roof(6, 14, 1, 8, 4, 3, "corrugated_rust", kind="gable", overhang=1)   # gable, shed, arch, saw; ridge="w" turns it
```

`only=` limits what is replaced: `"air"`, `"solid"`, `"built"` (not the natural ground), `"ground"` or a pattern for block names (`"concrete|brick"`).

## 6. Fittings

```python part
f = b.frame(990, 40, 0, turn="grid")
f.floor(-2, 32, -2, 22, 0, "worn_concrete")
end = f.stairs(2, 2, 0, 5, width=2, look="+u", mat="cracked_concrete")   # climbs 5 blocks along +u; (2, 2) is the foot. Returns the first block on top
f.catwalk(7, 20, 2, 4, 5, rail="+w-w+u", posts="ground")                 # grating to walk on at v = 5; hang=10: hangs from a ceiling at 10
f.floor(20, 26, 2, 8, 5, "steel_grating")
f.railing(20, 26, 2, 8, 5, "+u+w-w", gaps=[(22, 24, 7, 8)])
f.ladder(23, 8, 0, 5, "+w", back="i_beam_rusted")                        # climbed from the +w side
f.fence([(0, 12), (12, 12), (12, 20)], 3, torn=0.3, wire=True)           # chain link; mat, posts, ground=True follows the terrain
f.pipe([(1, 10, 0), (1, 10, 4), (14, 10, 4)], "pipe_rusted", valves=5)   # pipe_steel, pipe_yellow, pipe_thin, duct; joins itself
f.pipe([(14, 18, 2), (30, 18, 2)], "rusted_panel", radius=1.5)           # a big one with flanges
f.cable((2, 8, 8), (24, 8, 8), sag=2)
f.prop("workbench", 5, 14, 0, "-w")                                      # props turn in steps of 22.5 degrees: look="+u" or degrees
f.prop("wrecked_car", 18, 14, 0, 25, spread=20)                          # variant=None picks one by place
f.prop("diesel_generator", 26, 14, 0, "-u", mode="off")                  # everything electrical: off, on, fault
f.lamp(8, 16, 4, "tube_light", "ceiling")                                # on "floor", "ceiling" or "wall" (look: away from the wall)
f.lamp(0, 16, 2, "emergency_lamp_red", "wall", "+u")
f.sign(5, 21, 1, ["BAY 2", "KEEP CLEAR"], "-w", kind="post")             # wall, post or hanging; glow=True; back=["..."] writes on the other side too
f.container(7, 20, 0, "barrel", [("minecraft:bread", 2)], "up")
f.head(9, 20, 0, "skeleton_skull", "+w")
f.door(12, 20, 0, "+w", kind="bunker_door", open=True)
f.decal(10, 10, 0, "oil_stain", on="down")                               # also poster, graffiti, metal_sign with on="+w" and so on
f.barricade((0, 21), (10, 21), "sandbags_barricade", rows=2)             # or jersey_barrier, razor_wire
f.scenery("machine", 28, 4, 3, look="+u", type="fan", speed=1.0)         # living scenery, drawn by the effects, no block
```

`scenery` kinds and their keys are in `docs/reference/fx-contracts.md`: lamp, searchlight, beacon, fire, smokestack, machine, arc, steam, explosion.
They go to `route/scenery.json`.

## 7. Buildings and vehicles

```python part
f = b.frame(985, 40, "ground", turn="grid")
f.building(0, 14, 0, 11, floors=4, style="brick", roof="flat", door="-w")     # office, glass, brick, plaster, bunker, factory, or your own five materials
f.hall(20, 46, 0, 17, 9, bay=6, rise=4, open_u0=7, open_u1=7)                 # works hall with frames, cladding, roof and gates of 7 at both ends
c = b.frame(1000, 62, "ground", turn=20)
c.cabin(0, 10, 0, 7, porch="-w")
c.shed(14, 22, 0, 6, open_side="-w")
c.tent(0, 14)
c.watchtower(12, 14, 9)
c.billboard(22, 16, 0, 9, 4, 4, "-w", ["EVACUATE", "ZONE 7"])
g = b.frame(1030, 25, "ground")
g.tank(0, 0, 4, 8)                                                            # burst=True: torn open
g.chimney(12, 0, 30, broken=4)
g.freight_container(-6, 12, 0, 8, "red")                                      # red, blue, green, grey
g.gantry(4, 8, 8, 24, 7, hook=3)                                              # portal crane across the frame
g.streetlight(16, 10, 0, 7, "+u")
s = b.track(0)
s.siding([(1000, 20), (1045, 20)])                                            # a dead side track
b.frame(1004, 18, 0).wagon(0, 0, 0, "tank")                                   # box, flat, tank, hopper: 4 wide, u = its rear
p, q = b.frame(990, -40, "ground"), b.frame(1035, -40, "ground")
b.cables(p.pylon(0, 0, 20), q.pylon(0, 0, 20), sag=4)                         # power line
f.rooms(21, 45, 1, 16, 0, 3, size=8)                                          # partition walls and furniture in any space
f.roof_clutter(1, 13, 1, 10, 16)
```

## 8. Decay

Use these after the thing they damage, within the same part. Ranges are boxes in the frame.

```python part
f = b.frame(990, 40, "ground", turn="grid")
f.building(0, 14, 0, 11, floors=5, style="office")
f.ruin(0, 14, 0, 11, 6, 20, 0.5, lean="+u")            # bites pieces out, more towards the top (or the side in lean); rubble falls down
f.hole(7, 0, 3, r=2.5)                                 # blast hole with soot
f.wear(0, 14, 0, 11, 0, 20, 0.35)                      # cracked, broken and rusty versions in patches
f.stain(0, 14, 0, 11, 0, 8, "grime_stain", 0.15, on="walls")
f.overgrow(0, 14, 0, 11, 0, 12, "green", 0.3)          # dead, green or infected
f.pile(18, 4, r=4, h=2.5)                              # rubble; mat="slag 3, gravel" for others
f.scorch(20, 12, r=5)
f.litter(1, 13, 1, 10, density=0.03)
```

## 9. Nature and roads

These belong to `b` and use `s` and `side`. They keep off the track, buildings and water by themselves.

```python part
b.forest(980, 1040, -120, -20, {"pine": 5, "tall_pine": 2, "dead_pine": 2, "log": 1, "stump": 1}, spacing=6,
         density=lambda s, side, x, z: 0.6 + 0.4 * noise2(x, z, 30))
b.cover(980, 1040, -120, -10, {"short_grass": 4, "fern": 2, "dry_weeds": 1}, density=0.3)
b.tree(1010, 30, "oak")
b.rocks(980, 1040, 20, 90, spacing=14, size=(1, 3))
b.road([(970, 14), (1000, 16), (1030, 34), (1045, 60)], width=7)      # curved, evens out the ground; line="dash", "solid", None; kerb="dirty_concrete"
b.poles(980, 1040, -9, every=20, h=8)                                 # telegraph poles with cables
c, r = b.spots(980, 1040, 30, 80, spacing=15)                         # scattered places for your own things: column numbers and random 0..1
for i, q in zip(c, r):
    e = b.frame(b.w.s[i], b.w.side[i], "ground", turn=q * 360)
    e.prop("steel_drum", 0, 0, 0)
b.biome("plains", 980, 1040, -120, 0)
```

Trees: `pine tall_pine young_pine dead_pine snag oak dead_oak bare birch infected_tree bush dead_bush_big log stump`.

## 10. Along the line

```python part
b.platform(984, 1010, 4.6, 9)                          # level with the doors, follows the curve, steps down to the ballast every 16 blocks
b.bridge(1050, 1078, kind="steel", pier_every=14)      # over a t.gorge: deck, walkways, piers, abutments. concrete, timber, deck
b.pier(1070, kind="concrete")
```

`b.tunnel(s0, s1, width=7, height=9, lamps=16, portals=(True, True))` lines a stretch marked with `t.tunnel`: ribs, walkways, cables, lamps.
`b.end_of_line(7695)` is the buffer stop.

### Rules at the line

- **Clearance:** nothing within 4.5 blocks of the centre line and 8 blocks above the rail. Blocks reach further than their centre: start at `side` 5.2.
- **Boarding:** along the 67 blocks before every stop nothing within 2.6 blocks of the centre may be lower than 0.55 below the rail. The ballast
  bed does that; do not dig there. A platform needs one way down to the ballast on each side.
- **Gates** (`depot.rail_gate`, `city.switch_blocker`, `military.blast_gate`, `evac.departure_gate`, `tunnel.blast_door`): the kit sets their
  `gate_core`. Leave the opening free and build around it what `docs/MAP_BLOCKS.md` lists under "Gates and blockers".
- **`valley.rockslide_blocker`:** real rubble inside the anchor's box above the rail top, for example
  `b.track(0).fill(3676, 3684, -4.5, 4.5, 0, 6, "rubble", where=...)`. The clearance check knows this box.
- **Gorge bridge, s 4140 to 4360:** `b.bridge(4140, 4360, kind="deck", pier_every=55)`. The steel trusses are drawn by the train's team, so add no girders.
  Its four spans are s 4140 to 4195, 4195 to 4250, 4250 to 4305 and 4305 to 4360. A span is **every block with `abs(side)` < 6.6 and `dy` from
  -4.4 to +1.6** in its stretch: `ballast`, `dark_concrete` deck, `steel_grating` walkway and `railing`. Below that stand the piers (at the ends of the
  spans) and the abutments, which stay. Put nothing else into these boxes that must survive the collapse.
- **Lanes of the Colossus** (`canyon.colossus_lane_right`, `_left`): a strip at least 12 wide with 16 blocks of air above, its floor between `dy` -4.5
  and 8, no step above 2. Things to smash may stand beside that strip inside the lane.

## 11. Anchors

An anchor is where docs/ANCHORS.md plans it until you say where it really is:

```python part
f = b.frame(990, 40, 0, turn="grid")
f.floor(0, 10, 0, 10, 0, "worn_concrete")
f.prop("workbench", 5, 8, 0, "-w")
f.anchor("depot.tool_bench", 5, 6, 0, look="+w")                         # the free place in front of it, facing it
f.anchor("depot.spawn_room", 5, 3, 0, look="+w", box=(8, 4, 10))         # box: width, height, length along the track
```

Put the anchor on a free place where a player stands, within 2 blocks of the thing it is about. `build_world.py` writes the result to
`run/map/anchors.json`. The shared `lasttrain/anchors.json` is written with `--export` by the full build only.

## 12. Pictures

```text
python tools/mapkit/preview.py ch1_ch2 -s 0:200 --top                       map from above, one pixel or more per block, with s marks and anchors
python tools/mapkit/preview.py ch1_ch2 -s 0:200 --top --cut 4               the same without everything higher than 4 above the rail: floor plans
python tools/mapkit/preview.py ch1_ch2 --cam depot.cam_intro_pan            from an anchor, with the fog, sky and light of its chapter
python tools/mapkit/preview.py ch1_ch2 --cam 140,12,4 --look 110,0,3        from s,side,dy towards s,side,dy or an anchor
python tools/mapkit/preview.py ch1_ch2 --cam 140,12,4@30,10                 turned 30 degrees to the right and 10 down
python tools/mapkit/preview.py ch1_ch2 -s 0:200 --along 40                  from the cab, every 40 blocks
```

Several `--cam` share one build. `--train 90 --headlights` draws the train with its front at s 90. `--clear` is daylight without fog, to inspect.
`--bright 3` lifts dark places. `--mood toxic` borrows another chapter's atmosphere. `--vanilla 8` looks like the plain game at view distance 8. `--ground` leaves
the parts out.

The picture uses the real block models, textures and Minecraft's light rules. It does not show: text on signs, moving things, living scenery, gates in
motion, particles, shader packs, colour grading of the effects.

## 13. Checks

`python tools/mapkit/check.py <zone> [-s a:b] [--only walk ...]`, or `all`. ERROR lines have to go; each names a place for `--cam`.

| Check | Finds |
|---|---|
| `clearance` | blocks in the way of the train |
| `bed` | missing or wrong ballast, doors that cannot be reached at a stop |
| `anchors` | buried cameras, anchors where nobody can stand, boxes without room |
| `walk` | anchors that cannot be reached on foot from the standing train or have no way back; traps; deadly edges |
| `dark` | floors on player paths without any light |
| `floating` | pieces of more than 5 blocks that hang in the air (smaller crumbs are removed by the kit) |
| `lanes` | lanes of the Colossus and the horde that are blocked, narrow or stepped |
| `journal` | destruction zones without enough blocks to destroy |

Walking means: steps and jumps up to 1.25 blocks, 1.8 blocks of headroom, ladders, swimming, falls up to 3.6 blocks. Doors count as open.

## 14. The save

`python tools/mapkit/build_world.py` builds all zones (four processes), joins them, runs the checks, writes `run/map/world`, `run/map/anchors.json` and
`run/map/scenery.json`, then loads the save in a dedicated server that calculates the light once. Zones without a folder get plain hills. Useful:
`build_world.py ch3_ch4` for one zone, `--no-light` to skip the server, `--spawn s,side,dy`.

qa's own scan with the game's collision and the real train: `python tools/play_test.py reach --world run/map/world`.

Look at it in the real game: `python tools/mapkit/photo.py showcase --cam 982,2,6@0,5` starts the game through `tools/play_test.py`, takes a screenshot
from that place and puts it next to the preview (`run/map/photo/`).

## 15. Limits

- World height 0 to 255; the corridor reaches 200 blocks to each side; beyond it is void. Hide the edge with hills, buildings or fog.
- In a tight curve the inner side is narrower than 200, and frames far from the track overlap other stretches of the line. Look at `--top`.
- In turned frames walls are stair-stepped, and `stairs` are slabs, two blocks per step. Use `turn="grid"` where people walk indoors.
- Water stands still. Sand and gravel do not fall while nobody touches them; do not build ceilings from them.
- The kit has no entities (item frames, armour stands, paintings). Ask mapkit if you need one.
- About 1.5 GB of memory per zone while it is built. Everything that starts the game (`build_world.py` without `--no-light`, `photo.py`, `play_test.py`)
  waits for the one game slot of this machine, which can take long when other teams test. Preview and checks never wait.
