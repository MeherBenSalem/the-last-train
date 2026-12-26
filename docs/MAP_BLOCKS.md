# Map blocks

Every decorative block of the map, for zone builders and `tools/mapkit`. All ids are in the namespace `lasttrain:`. The data is in
`src/main/resources/lasttrain/blocks.json`; this page is generated with it by `python tools/modelkit/map/blocks.py`. 159 blocks.

## Use from Python

`tools/modelkit/map/mapblocks.py` needs nothing but `blocks.json`:

```python
import mapblocks as mb
mb.properties("sandbags_barricade")   # allowed block states: {"facing": [...], "turn": [...], "variant": [...]}
mb.default("steel_grating")           # {"half": "top"}
mb.prop("wrecked_car", yaw=-66)       # every block of a large prop: [((dx, dy, dz), state), ...]
mb.boxes("ballast", {"layers": "11"}) # collision boxes in 1/16 block
mb.light("tube_light", {"mode": "on"})
mb.occludes("cracked_concrete")       # full and opaque
```

## Rules

- **Looks vary by themselves.** Surfaces have up to five pictures that the game mixes by position. There is nothing to set.
- **Props** (consoles, furniture, wrecks) may fill many blocks. Always place them with `mb.prop`, which returns one state per block. Their front
  looks along `yaw` (0 south, 90 west, 180 north, -90 east), in steps of 22.5 degrees: `facing` plus `turn`. Props without `turn` stand against a
  wall and take quarter turns only. A prop's position is the middle of its footprint, on the ground. "Size" is width x height x length.
- **`mode`** is `off`, `on` or `fault` on everything electrical, and the light changes with it. A block whose table row names two modes looks `off` in `fault`.
  In play, `set_prop` (action) or `worldgen.WorldProps.set` changes every such block beside an anchor, so place consoles within 2 blocks of theirs.
- **Decals** (`north`, `up` and so on) sit in the empty block next to the surface: `down=true` lies on the block below, `north=true` on the block to
  the north. They have no collision. One block can carry several sides.
- **`railing`** goes in the block above the floor, on the edges you name. It cannot be jumped. **`steel_grating`** `half=top` is level with a full block.
- **`steel_ladder`** and vanilla ladders: `facing` looks away from the wall.
- **Pipes** draw an arm for each side that is true. Set both neighbours, or the joint has a gap.
- **`ballast`** has 16 heights per block. The surface under the track lies 0.31 to 0.38 below the rail top (docs/reference/map-track-bed.md).
- Full blocks stop light. Everything else lets it pass, also `truss`, beams, gratings and grated stairs.

## Gates and blockers

Put one `gate_core` in the middle of the opening at each of these anchors: the block that contains the anchor's `pos` plus one block up
(`floor(x), floor(y + 1), floor(z)`). It is invisible and has no collision. The game draws the gate along the track's true direction and fills the
opening with invisible solid blocks while it is closed. It only fills air, so leave the opening (5 blocks to each side, 8 high) empty above the track
bed. Without the core the gate appears only once a mission uses it. Frames stand from 4.6 blocks sideways; let them cut into walls or stand free.

| Anchor | Needs around it |
|---|---|
| `depot.rail_gate` | Posts at 4.6 to 5.8 on both sides, roller housing from 8.4 to 10.4 up |
| `city.switch_blocker` | Flat, empty ground from side -6 to -10, 3 blocks before to 6 blocks after the anchor, 3 high: the flatcar comes to rest there |
| `military.blast_gate` | Pockets of 10.6 blocks to each side, 9.8 high, 3.3 deep |
| `evac.departure_gate` | Tower from 4.6 to 6.8 on both sides, 14.2 high; the lower half sinks 4.7 into the ground |
| `tunnel.blast_door` | Solid ceiling above 8.6 that hides the raised door (it reaches 16.4). World starts with it open |
| `haven.sea_gate` | Pockets of 10.6 blocks to each side inside the sea wall, 9.8 high, 3.3 deep, like `military.blast_gate` |

`valley.rockslide_blocker` has no gate. Fill the anchor's box with real rubble (`broken_concrete`, `cobblestone`, `rubble_layer`, `i_beam_rusted`);
`clear_blocker` removes what is inside the box, `set_blocker` puts it back.

## Ground

| Id | Block states | Light | Use |
|---|---|---|---|
| `ballast` | `layers` 1..16 | - | Stones of the track bed in 16 heights (layers=1..16) |
| `ash_layer` | `layers` 1..8 | - | Ash drifts, 8 heights |
| `rubble_layer` | `layers` 1..8 | - | Crushed masonry, 8 heights |
| `cracked_asphalt` | none | - | Road surface, five looks |
| `cracked_asphalt_stairs` | stairs: `facing` `half` `shape` `waterlogged` | - | Stairs of cracked_asphalt |
| `cracked_asphalt_slab` | slab: `type` `waterlogged` | - | Slab of cracked_asphalt |
| `asphalt_line` | `axis` x z | - | Worn centre line. axis = direction of the road (x or z) |
| `asphalt_edge` | `axis` x z | - | Worn edge line of a road. axis = x or z |
| `scorched_earth` | none | - | Burnt ground |
| `dead_soil` | none | - | Dry, dead earth |
| `oily_gravel` | none | - | Yard gravel dark with oil |
| `toxic_soil` | none | 2 | Ground soaked with chemicals, faint glow |
| `slag` | none | 7 | Cooling slag with glowing cracks |

## Masonry

| Id | Block states | Light | Use |
|---|---|---|---|
| `cracked_concrete` | none | - | Weathered concrete, five looks |
| `cracked_concrete_stairs` | stairs: `facing` `half` `shape` `waterlogged` | - | Stairs of cracked_concrete |
| `cracked_concrete_slab` | slab: `type` `waterlogged` | - | Slab of cracked_concrete |
| `dirty_concrete` | none | - | Plain stained concrete with panel joints |
| `dirty_concrete_stairs` | stairs: `facing` `half` `shape` `waterlogged` | - | Stairs of dirty_concrete |
| `dirty_concrete_slab` | slab: `type` `waterlogged` | - | Slab of dirty_concrete |
| `dark_concrete` | none | - | Wet, dark structural concrete |
| `dark_concrete_stairs` | stairs: `facing` `half` `shape` `waterlogged` | - | Stairs of dark_concrete |
| `dark_concrete_slab` | slab: `type` `waterlogged` | - | Slab of dark_concrete |
| `broken_concrete` | none | - | Spalled concrete with bare reinforcement |
| `sooty_brick` | none | - | Old city brick |
| `sooty_brick_stairs` | stairs: `facing` `half` `shape` `waterlogged` | - | Stairs of sooty_brick |
| `sooty_brick_slab` | slab: `type` `waterlogged` | - | Slab of sooty_brick |
| `peeling_plaster` | none | - | Interior wall, plaster falling off the brick |
| `lab_tile` | none | - | Pale wall and floor tiles |
| `lab_tile_stairs` | stairs: `facing` `half` `shape` `waterlogged` | - | Stairs of lab_tile |
| `lab_tile_slab` | slab: `type` `waterlogged` | - | Slab of lab_tile |
| `lab_tile_broken` | none | - | Cracked and missing tiles |
| `station_floor` | none | - | Worn checkered floor |

## Metal

| Id | Size | Block states | Light | Use |
|---|---|---|---|---|
| `rusted_panel` | 1x1x1 | none | - | Riveted plate, badly rusted |
| `rusted_panel_stairs` | 1x1x1 | stairs: `facing` `half` `shape` `waterlogged` | - | Stairs of rusted_panel |
| `rusted_panel_slab` | 1x1x1 | slab: `type` `waterlogged` | - | Slab of rusted_panel |
| `steel_panel` | 1x1x1 | none | - | Painted industrial plate, some wear |
| `steel_panel_stairs` | 1x1x1 | stairs: `facing` `half` `shape` `waterlogged` | - | Stairs of steel_panel |
| `steel_panel_slab` | 1x1x1 | slab: `type` `waterlogged` | - | Slab of steel_panel |
| `dark_steel` | 1x1x1 | none | - | Blackened structural steel |
| `dark_steel_stairs` | 1x1x1 | stairs: `facing` `half` `shape` `waterlogged` | - | Stairs of dark_steel |
| `dark_steel_slab` | 1x1x1 | slab: `type` `waterlogged` | - | Slab of dark_steel |
| `hazard_panel` | 1x1x1 | none | - | Yellow and black stripes, worn |
| `hazard_panel_stairs` | 1x1x1 | stairs: `facing` `half` `shape` `waterlogged` | - | Stairs of hazard_panel |
| `hazard_panel_slab` | 1x1x1 | slab: `type` `waterlogged` | - | Slab of hazard_panel |
| `corrugated_steel` | 1x1x1 | none | - | Vertical ribs, light rust |
| `corrugated_steel_stairs` | 1x1x1 | stairs: `facing` `half` `shape` `waterlogged` | - | Stairs of corrugated_steel |
| `corrugated_steel_slab` | 1x1x1 | slab: `type` `waterlogged` | - | Slab of corrugated_steel |
| `corrugated_rust` | 1x1x1 | none | - | Vertical ribs, heavy rust |
| `corrugated_rust_stairs` | 1x1x1 | stairs: `facing` `half` `shape` `waterlogged` | - | Stairs of corrugated_rust |
| `corrugated_rust_slab` | 1x1x1 | slab: `type` `waterlogged` | - | Slab of corrugated_rust |
| `tread_plate` | 1x1x1 | none | - | Floor plate with raised pattern |
| `tread_plate_stairs` | 1x1x1 | stairs: `facing` `half` `shape` `waterlogged` | - | Stairs of tread_plate |
| `tread_plate_slab` | 1x1x1 | slab: `type` `waterlogged` | - | Slab of tread_plate |
| `container_red` | 1x1x1 | none | - | Wall of a shipping container |
| `container_blue` | 1x1x1 | none | - | Wall of a shipping container |
| `container_green` | 1x1x1 | none | - | Wall of a shipping container |
| `container_grey` | 1x1x1 | none | - | Wall of a shipping container |
| `corrugated_sheet` | 1x1x1 | `facing`, `variant` 0..3 | - | Loose cladding on the south side of the block. variant 0 and 1 whole, 2 and 3 torn |

## Structure

| Id | Block states | Light | Use |
|---|---|---|---|
| `i_beam` | `axis` x y z | - | H-section column or beam along its axis |
| `i_beam_rusted` | `axis` x y z | - | H-section column or beam along its axis |
| `i_beam_yellow` | `axis` x y z | - | H-section column or beam along its axis |
| `truss` | `axis` x y z | - | Lattice girder or tower along its axis |
| `creosote_timber` | `axis` x y z | - | Tarred timber of trestles and buffer stops |
| `old_planks` | none | - | Grey boards |
| `old_planks_stairs` | stairs: `facing` `half` `shape` `waterlogged` | - | Stairs of old_planks |
| `old_planks_slab` | slab: `type` `waterlogged` | - | Slab of old_planks |
| `scrap_planks` | none | - | Mixed boards nailed over a gap |
| `steel_grating` | `half` top bottom | - | See-through floor. half=top (level with a full block) or bottom |
| `grating_stairs` | stairs: `facing` `half` `shape` `waterlogged` | - | Open steel stairs |
| `railing` | `north` `east` `south` `west` | - | Handrail on the edges of a block (north, east, south, west). Put it in the block above the floor |
| `steel_ladder` | `facing` `waterlogged` | - | Ladder on the south side of the block when facing north |
| `bunker_door` | `facing` `half` upper lower, `hinge`, `open`, `powered` | - | Heavy door that opens by hand |

## Pipes and cables

| Id | Block states | Light | Use |
|---|---|---|---|
| `pipe_steel` | `north` `east` `south` `west` `up` `down` | - | Connects to other pipes. 8/16 thick |
| `pipe_rusted` | `north` `east` `south` `west` `up` `down` | - | 8/16 thick |
| `pipe_yellow` | `north` `east` `south` `west` `up` `down` | - | Yellow gas line, 8/16 thick |
| `pipe_thin` | `north` `east` `south` `west` `up` `down` | - | Conduit or water pipe, 4/16 thick |
| `duct` | `north` `east` `south` `west` `up` `down` | - | Ventilation duct, 12/16 thick |
| `cable_bundle` | `north` `east` `south` `west` `up` `down` | - | Black cables, 3/16 thick |

## Windows

| Id | Block states | Light | Use |
|---|---|---|---|
| `industrial_window` | `north` `east` `south` `west` `waterlogged` | - | Dirty panes in a steel grid, a few broken |
| `broken_glass` | `north` `east` `south` `west` `waterlogged` | - | A smashed pane, shards left in the frame |

## Fences

| Id | Block states | Light | Use |
|---|---|---|---|
| `chainlink_fence` | `north` `east` `south` `west` `waterlogged` | - | Wire fence |
| `chainlink_torn` | `north` `east` `south` `west` `waterlogged` | - | Wire fence with holes |

## Consoles and machines

| Id | Size | Block states | Light | Use |
|---|---|---|---|---|
| `switch_console` | 1x1x1 | `facing`, `turn` 0..3, `mode` off on fault | 2/3/0 | Floor lever stand with indicator bulbs. on = thrown |
| `gate_lever` | 1x1x1 | `facing`, `mode` off on fault | 1/2/0 | Pull-lever box; its back is against the south face |
| `breaker_console` | 1x2x1 | `facing`, `turn` 0..3, `mode` off on fault, `part` 0..1 | 0/4/2 | Electrical cabinet with rows of breakers |
| `control_console` | 2x2x1 | `facing`, `turn` 0..3, `mode` off on fault, `part` 0..5 | 0/7/3 | Operator desk with three screens |
| `radio_desk` | 2x2x1 | `facing`, `turn` 0..3, `mode` off on fault, `part` 0..6 | 0/6/3 | Desk with a field transceiver and microphone |
| `diesel_generator` | 3x2x2 | `facing`, `turn` 0..3, `mode` off on fault, `part` 0..16 | 0/5/2 | Yellow skid generator |
| `fuel_pump_vintage` | 1x2x1 | `facing`, `turn` 0..3, `mode` off on, `part` 0..1 | 0/9/0 | Rusted roadside pump with hose. on = globe lit |
| `bio_containment_pod` | 2x3x2 | `facing`, `turn` 0..3, `mode` off on fault, `part` 0..22 | 0/9/4 | Specimen tube. fault = shattered and empty |
| `server_rack` | 1x2x1 | `facing`, `turn` 0..3, `mode` off on fault, `part` 0..1 | 0/4/2 | Rack of blinking equipment |
| `transformer` | 2x2x2 | `facing`, `turn` 0..3, `mode` off on, `part` 0..9 | 0/2/0 | Substation transformer |
| `alarm_siren` | 1x1x1 | `facing`, `turn` 0..3, `mode` off on | 0/5/0 | Twin horn siren on a short post. on = red lamp lit |
| `hand_winch` | 2x2x1 | `facing`, `turn` 0..3, `mode` off on fault, `part` 0..3 | 0/3/2 | Cable winch with cranks. on = green lamp, fault = red lamp |
| `water_pump` | 2x2x1 | `facing`, `turn` 0..3, `mode` off on, `part` 0..2 | 1/3/1 | Motor pump with gauge. on = green lamp |
| `derailer_shoe` | 1x1x1 | `facing`, `turn` 0..3, `mode` off on | 3/3/3 | Derailer, the rail lies on its south side. on = folded away |

## Lamps

| Id | Size | Block states | Light | Use |
|---|---|---|---|---|
| `tube_light` | 1x1x1 | `facing`, `mode` off on fault | 0/13/8 | Ceiling strip light along its width. fault = flickers |
| `work_light` | 1x2x1 | `facing`, `turn` 0..3, `mode` off on, `part` 0..1 | 0/15/0 | Twin floodlight on a tripod |
| `flood_light` | 1x1x1 | `facing`, `turn` 0..3, `mode` off on | 0/15/0 | Floodlight head that points down and forward |
| `signal_head` | 1x1x1 | `facing`, `turn` 0..3, `mode` off on fault | 0/6/6 | Railway signal. on = green, fault = red |
| `exit_sign` | 1x1x1 | `facing`, `mode` off on | 0/5/0 | Green EXIT sign; its back is against the south face |
| `window_lamp` | 1x1x1 | `facing`, `mode` off on | 0/12/0 | House window in the middle of its block, lit from inside when on |
| `lighthouse_lamp` | 1x2x1 | `facing`, `mode` off on, `part` 0..1 | 0/15/0 | Lens of the harbour light |
| `emergency_lamp_flicker` | 1x1x1 | `facing` (6 sides, away from its surface), `mode` off on fault | 0/12/9 | Caged emergency lamp for floor, wall or ceiling. fault = flickers |
| `emergency_lamp_red` | 1x1x1 | `facing` (6 sides, away from its surface), `mode` off on fault | 0/9/7 | The same lamp in red |
| `warning_beacon_spin` | 1x1x1 | `facing` (6 sides, away from its surface), `mode` off on | 0/10/0 | Rotating amber beacon |
| `warning_beacon_red` | 1x1x1 | `facing` (6 sides, away from its surface), `mode` off on | 0/9/0 | Rotating red beacon |

## Storage and yard goods

| Id | Size | Block states | Light | Use |
|---|---|---|---|---|
| `supply_locker_world` | 1x2x1 | `facing`, `turn` 0..3, `mode` off on, `part` 0..1 | 0/0/0 | Metal locker. on = open, contents visible |
| `supply_crate` | 1x1x1 | `facing`, `turn` 0..3, `mode` off on | 0/0/0 | Military crate. on = open |
| `steel_drum` | 1x1x1 | `facing`, `turn` 0..3, `variant` 0..3 | - | 0 rusty, 1 blue, 2 yellow hazard, 3 tipped over |
| `pallet` | 1x1x1 | `facing`, `turn` 0..3, `variant` 0..1 | - | 0 whole, 1 broken |
| `workbench` | 2x2x1 | `facing`, `turn` 0..3, `part` 0..6 | - | Bench with vice, tool box and tool wall |
| `metal_shelf` | 2x2x1 | `facing`, `turn` 0..3, `part` 0..11 | - | Rack with boxes and parts |
| `jerrycans` | 1x1x1 | `facing`, `turn` 0..3, `variant` 0..1 | - | 0 three cans, 1 one can |
| `cable_reel` | 1x1x1 | `facing`, `turn` 0..3 | - | Wooden cable drum |

## Furniture and clutter

| Id | Size | Block states | Light | Use |
|---|---|---|---|---|
| `field_cot` | 2x1x1 | `facing`, `turn` 0..3, `part` 0..1 | - | Army cot with a stained blanket |
| `waiting_bench` | 2x1x1 | `facing`, `turn` 0..3, `part` 0..2 | - | Station bench |
| `desk_wreck` | 2x2x1 | `facing`, `turn` 0..3, `part` 0..3 | - | Office desk with a smashed monitor |
| `pipe_valve` | 1x1x1 | `facing` | - | Pipe with a hand wheel, runs east to west |
| `rubble_chunks` | 1x1x1 | `facing`, `turn` 0..3, `variant` 0..2 | - | Loose concrete and brick |

## Barricades

| Id | Size | Block states | Light | Use |
|---|---|---|---|---|
| `sandbags_barricade` | 1x1x1 | `facing`, `turn` 0..3, `variant` 0..2 | - | 0 full, 1 low, 2 collapsed. Runs east to west |
| `jersey_barrier` | 1x1x1 | `facing`, `turn` 0..3, `variant` 0..2 | - | Concrete barrier. 0 plain, 1 striped, 2 broken. Runs east to west |
| `razor_wire` | 1x1x1 | `facing`, `turn` 0..3 | - | Coil of razor wire. Slows and hurts. Runs east to west. No collision |
| `traffic_cone` | 1x1x1 | `facing`, `turn` 0..3, `variant` 0..1 | - | 0 standing, 1 lying |
| `buffer_stop` | 3x2x2 | `facing`, `turn` 0..3, `part` 0..14 | - | End of track. The buffers face north |
| `wheel_chock` | 1x1x1 | `facing`, `turn` 0..3, `mode` off on | 0/0/0 | Wedge for a wheel, its high side faces south. on = knocked out, lying aside |

## Wrecks and vehicle parts

| Id | Size | Block states | Light | Use |
|---|---|---|---|---|
| `tire_stack` | 1x1x1 | `facing`, `turn` 0..3, `variant` 0..2 | - | 0 one, 1 three, 2 four tyres |
| `wrecked_car` | 2x2x5 | `facing`, `turn` 0..3, `part` 0..21 | - | Burnt-out saloon, bonnet up, door open |
| `wrecked_hatchback` | 2x2x4 | `facing`, `turn` 0..3, `part` 0..18 | - | Abandoned hatchback |
| `wrecked_van` | 2x3x6 | `facing`, `turn` 0..3, `part` 0..43 | - | Delivery van with its back open |
| `wrecked_truck` | 3x3x7 | `facing`, `turn` 0..3, `part` 0..46 | - | Army truck, torn canvas |
| `wrecked_tank` | 4x3x7 | `facing`, `turn` 0..3, `part` 0..60 | - | Knocked-out tank, turret turned |
| `wrecked_helicopter` | 3x4x11 | `facing`, `turn` 0..3, `part` 0..66 | - | Crashed evacuation helicopter; the side is open |
| `car_wheel` | 1x1x1 | `facing`, `turn` 0..3, `variant` 0..1 | - | 0 flat, 1 standing |
| `car_door` | 1x2x1 | `facing`, `turn` 0..3, `variant` 0..1, `part` 0..1 | - | Torn-off door |
| `engine_block` | 1x1x1 | `facing`, `turn` 0..3 | - | Engine lying on the ground |
| `rotor_blade` | 1x1x4 | `facing`, `turn` 0..3, `part` 0..3 | - | Helicopter blade, 4 long |
| `vehicle_debris` | 1x1x1 | `facing`, `turn` 0..3, `variant` 0..2 | - | Panels and bumper parts |

## Signs

| Id | Size | Block states | Light | Use |
|---|---|---|---|---|
| `poster` | 1x1x1 | `facing`, `variant` 0..5 | - | Torn paper: 0 evacuation, 1 quarantine, 2 curfew, 3 missing, 4 assembly point, 5 wash hands. No collision |
| `graffiti` | 1x1x1 | `facing`, `variant` 0..5 | - | Spray paint: 0 NO WAY OUT, 1 HELP, 2 THEY HEAR, 3 cross, 4 infection mark, 5 crossed circle. No collision |
| `metal_sign` | 1x1x1 | `facing`, `variant` 0..6 | - | 0 DANGER, 1 biohazard, 2 high voltage, 3 arrow, 4 KEEP CLEAR, 5 CHECKPOINT 07, 6 EXIT. No collision |

## Decals and plants

| Id | Block states | Light | Use |
|---|---|---|---|
| `grime_stain` | `north` `east` `south` `west` `up` `down` | - | Dark, blood-like stains for any side of a block |
| `oil_stain` | `north` `east` `south` `west` `up` `down` | - | Oil and fuel |
| `scorch_mark` | `north` `east` `south` `west` `up` `down` | - | Soot from fire and explosions |
| `rust_stain` | `north` `east` `south` `west` `up` `down` | - | Rust that has run down a wall |
| `glass_shards` | `north` `east` `south` `west` `up` `down` | - | Glass on the ground |
| `paper_litter` | `north` `east` `south` `west` `up` `down` | - | Papers and rubbish |
| `dead_ivy` | `north` `east` `south` `west` `up` `down` | - | Withered climbing plants |
| `moss` | `north` `east` `south` `west` `up` `down` | - | Damp moss |
| `dry_weeds` | none | - | Dead grass and thistles. No collision |
| `rebar_stubs` | none | - | Bent reinforcement that sticks out of broken concrete. No collision |

## Infection

| Id | Block states | Light | Use |
|---|---|---|---|
| `infected_flesh` | none | 3 | Solid infection with glowing veins |
| `infection_veins_decal` | `north` `east` `south` `west` `up` `down` | 2 | Glowing green veins that creep over any surface |
| `infection_growth` | none | 3 | Fungal fronds with glowing tips. No collision |
| `infection_tendrils` | none | 2 | Hang from a ceiling. No collision |

## Gates

| Id | Size | Block states | Light | Use |
|---|---|---|---|---|
| `blast_gate_heavy` | 1x1x1 | `facing`, `variant` 0..3 | - | Reinforced door plate, 2 x 2 pattern: variant 0 bottom left, 1 bottom right, 2 top left, 3 top right |
| `rail_gate_panel` | 1x1x1 | `facing`, `variant` 0..1 | - | Slatted steel gate, thin. variant 1 is the bottom edge |
| `gate_core` | 1x1x1 | none | - | Invisible. Draws and moves the gate of the blocker anchor it stands at. Placed by the builder |
| `gate_solid` | 1x1x1 | none | - | Invisible wall that a closed gate puts up and takes down |
