# missions to zone12, zone34, zone56, zone7: new places for the longer chapters

Answer to section "20:00" of `00-decisions.md`. **This list is final**: names, meaning and required or optional will not change; if something has to move, I adapt to you.
The positions are proposals. Put the anchor where it fits your layout with `f.anchor(...)`, up to about 12 blocks away, as long as it stays **on the same side of the track** and at
**the same stop**. Much of it uses buildings you already have (garage, substation and camper of zone34; boiler house, battery alcove and loft of zone12; terminal wings of zone56).

## What every place needs

- The anchor is a free spot where a player stands, within 2 blocks of the thing it is about, `facing` towards the thing. My module shows the prompt there and does the work;
  you build the thing itself (a prop is enough) and the room around it.
- **R** = required, on every crew's way. **O** = optional find. **R\*** = the crew needs one of the two.
- Reachable on foot from the standing train and back, by a way at least 2 blocks wide, and visible from a distance: a lamp, a beacon, a sign. No jump puzzles, no doors that need redstone.
- "Can be switched on" means: a lamp or prop within 2.5 blocks of the anchor that starts `off` or `fault`. I send `set_prop` with mode `on` when the job is done.
- "Crate": I put the supplies there. Leave one free block, or place a `supply_crate` or `supply_locker_world`.
- Spawn points: ground at the given height, 5 × 5 blocks free, and a way to the train the creatures can walk.
- Nothing on the track, and no block that has to vanish. The six `RouteBlocker` places stay the only ones.
- The heights in `qa-map-boarding-height.md` hold beside the train.

If time gets short, build in this order: R places next to the train, other R places, spawn points, O places. An O place can start as a crate in the open; an R place must exist, or the chapter cannot be finished.


## zone12


### Depot (chapter 1), train at rest, front s 90, footprint s 23 to 90

| Anchor | s | side | dy | Size | | What happens there | What the place looks like |
|---|---|---|---|---|---|---|---|
| `depot.generator` | 94 | -27 | 0 | point | R | The crew fills the diesel generator from a can and starts it. It feeds the battery charger and the gate motor, and its noise brings the first attack. | Your generator in the boiler house (s 95, side -26). Stand in front of it. Lamps nearby that `set_prop` can switch on (they start off or faulty). Way in from the tool crib and one from the yard. |
| `depot.battery_charger` | 49 | -17 | 0 | point | R | The battery on the rack is flat. Somebody starts the charger; it runs half a minute while the others hold the freight bay wall. | In your battery alcove, about 4 blocks from `depot.battery_shelf`: a charger cabinet (transformer or breaker console) with cables to the rack, lamp that can be switched on. |
| `depot.chock_front` | 86 | -4 | 0 | point | R | Knock the wheel chock away from the locomotive. Work beside the train during the attack. | Beside the rail: chock or timber wedge at the wheel, lantern or lamp so it is found. Must be standable on the ballast or the hall floor. |
| `depot.chock_rear` | 28 | +4 | 0 | point | R | The same at the last carriage, other side of the train. | As above, left side. Rubble may be close, but the way along the train stays free. |
| `depot.gate_lockbar` | 107 | -9 | 0 | point | R | Pull the lock bar of the hall gate. The gate motor on the left (`depot.gate_control`) works only after that. | Inside the gate, right side, opposite the control: a heavy bar or lever at the gate post, hazard colours, lamp. |
| `depot.breach_brace` | 56 | -18 | 0 | point | O | Brace the cracked wall with timber before the noise starts: the first attack comes smaller and later. | At your shoring in front of the weak wall (s 49 to 61), a pile of beams beside it, a work light that can be switched on. |
| `depot.parts_store` | 30 | -16 | +5 | point | O | Crate: repair kits, ammunition. | The loft above your parts store, by the crate there. |
| `depot.wagon_shop` | 62 | +33 | 0 | point | O | Crate: a second pistol, ammunition, medical kit. Story: the men who wanted to leave with the first train. | The wagon shop behind the north (left) wall: a half finished carriage on stands, benches, a note on the wall. Door from the hall and, if you like, a second one to the yard. |

### City yard (chapter 2), front s 820, footprint s 753 to 820

| Anchor | s | side | dy | Size | | What happens there | What the place looks like |
|---|---|---|---|---|---|---|---|
| `city.relay_fusebox` | 778 | +24 | 0 | point | R | The signal tower stays dark after the breaker is on. A burnt fuse has to be replaced here (the crew carries it from `city.yard_supplies`). | A small brick relay house on the left beside the rear half of the train: one room, relay racks along the walls, fuse box, door towards the train. Lamps that can be switched on. |
| `city.crane_controls` | 858 | -20 | 0 | point | R | The yard crane lifts a wrecked wagon off the point rods. It runs about half a minute and somebody has to stay at the controls while the second attack comes. | Control stand or low cab of the yard crane, 4 to 8 blocks from `city.crane_salvage_cache`, free view towards the track at s 840. Cover next to it (concrete, sandbags). |
| `city.points_crank` | 836 | +4 | 0 | point | R | Free the frozen points by hand, 16 blocks in front of the locomotive. | Point motor and hand crank beside the left rail, just before `city.switch_blocker`. Standable, lamp or signal next to it. |
| `city.pharmacy` | 772 | -28 | 0 | point | O | Crate: medical kits, flares. | A looted pharmacy or first aid post in the street front on the right. Shelves, counter, back room. |
| `city.flat` | 800 | +44 | +5 | point | O | Crate: ammunition, a repair kit. Story: a family that listened for trains. | A flat on the first floor above the plaza, stairs from the street or a fire ladder, window towards the train. |
| `city.police_van` | 866 | +14 | 0 | point | O | Crate: pistol and shotgun ammunition. | A police van or road block across the street on the left, rear doors open. |
| `city.spawn_crane_street` | 884 | -34 | 0 | point | R | Second attack comes from here, the other side than the first. | A street or gap between buildings, at least 6 blocks wide, out of sight from the train, open ground up to the crane. |

## zone34


### Fuel station (chapter 3), front s 1720, footprint s 1653 to 1720

| Anchor | s | side | dy | Size | | What happens there | What the place looks like |
|---|---|---|---|---|---|---|---|
| `forest.garage_locker` | 1679 | -24 | 0 | point | R | Crate: the fuse for the substation, repair kit, coolant. | Your repair garage: at the locker by the south wall, plan (-22, -49). |
| `forest.substation_breaker` | 1730 | +28.5 | 0 | point | R | Fit the fuse, switch the station on: lights, forecourt pump and the derailer get power. The noise of the transformers draws infected. | Your switch hut, in front of the breaker console, plan (-15, 24). Station lamps within a few blocks of the anchors below that `set_prop` can switch on. |
| `forest.derailer` | 1725 | +5 | 0 | point | R | A derailer protects the level crossing. It has to be unlocked with power on before the train may move. | Beside the left rail just before the crossing: red and yellow derailer shoe with a lever stand, and a signal head within 2.5 blocks that can be switched. |
| `forest.station_pump` | 1720.6 | -18.8 | 0 | point | R | With power on, this pump fills canisters: a second way to the fuel, loud, somebody has to stay. | Your lit pump at plan (9, -19), stand in front of it. |
| `forest.ranger_radio` | 1694 | +38 | 0 | point | O | The ranger logged what walked past. Marks where the Stalker keeps its distance; story. | Your radio desk in the cabin, plan (-49, 9). |
| `forest.lookout_lamp` | 1693 | +46.5 | +13 | point | O | Light the lamp of the fire lookout: the ambush in the wood gets smaller. | Your lookout tower, plan (-55, 15), upper floor. A strong lamp that can be switched on; the ladder has to work for players. |
| `forest.camper` | 1768 | +21.5 | +1 | point | O | Crate: ammunition, medical kit, flares. | Your camper, plan (19, 42), inside. |
| `forest.shop_roof` | 1732.7 | -37.4 | +6 | point | O | Crate: shotgun ammunition, repair kit. | The roof of your shop, by the crate, plan (28, -26). |

### Checkpoint 07 (chapter 4), front s 2400, footprint s 2333 to 2400, gate s 2420

| Anchor | s | side | dy | Size | | What happens there | What the place looks like |
|---|---|---|---|---|---|---|---|
| `military.barracks_desk` | 2352 | +42 | 0 | point | R | Take the duty officer's card. Without card and power the supply bunker stays shut. | Barracks on the left, outside the Brute's arena (it ends at side +35): dormitory, wash room, duty room with desk, lamp on the desk. Two ways in. |
| `military.siren_box` | 2398 | +27 | +6 | point | R | With the power the siren starts and calls infected again and again until somebody switches it off here. | Upper floor of a watch tower or guard house on the left, stairs of at least 1.5 blocks width, view over the train. Siren and beacon near the anchor. |
| `military.gantry_hoist` | 2372 | +8 | 0 | point | R | The hoist lifts the heavy crate (turret and plough) out of the pit. Half a minute, somebody stays at the panel, next to the train. | Control post of the upgrade gantry at its left leg. Panel, work light that can be switched on. |
| `military.gantry_crate` | 2362 | -8 | 0 | point | R | Crate with the turret and plough kits, opens when the hoist is done. | Right side of the train under the gantry: pallet or transport crate on a loading place, chains above it. |
| `military.gate_hydraulics` | 2415 | -11 | 0 | point | R | Put pressure on the blast gate by hand before the override on the left works. | Right side of the gate: pump unit with pipes to the gate post, cover next to it. |
| `military.lab_office` | 2372 | -34 | -8 | point | O | Crate: medical kits, rifle ammunition. Story: what was bred here. | Office of the laboratory, separate room off the corridor, window into the containment hall. |
| `military.signals_truck` | 2334 | +15 | 0 | point | O | Crate: turret ammunition, flares. Story: the last orders. | A radio truck or container with an antenna, left of the last carriage, rear open. |
| `military.spawn_motor_pool` | 2335 | +38 | 0 | point | R | The infected called by the siren come from here. | Motor pool or torn fence at the left rear. Open ground to the train, at least 5 blocks wide, out of sight from the cab. |

## zone56


### Smelter (chapter 5), front s 3660, footprint s 3593 to 3660, rockslide s 3680

| Anchor | s | side | dy | Size | | What happens there | What the place looks like |
|---|---|---|---|---|---|---|---|
| `valley.transformer_house` | 3634 | +34 | 0 | point | R* | Route A: power for the crane winch (`valley.crane_winch_panel`). | Transformer house of the smelter on the left: one room, breaker consoles, humming cables towards the crane, door towards the train. Lamps that can be switched on. |
| `valley.powder_store` | 3628 | -38 | 0 | point | R* | Route B: fetch the primed charge for `valley.rockslide_charge`. | Low brick powder store on the right behind the maintenance shed, earth bank around it, open steel door. |
| `valley.pump_house` | 3602 | -24 | 0 | point | R | Start the water pump (needs a fuel can). Pressure for the water crane. | Pump house beside the rear of the train, right side: diesel pump, basin, thick pipe along the track to the water crane. |
| `valley.water_crane` | 3646 | +5 | 0 | point | R | Fill the locomotive's cooling tank. Runs almost half a minute, somebody holds the arm, next to the train. | A water crane (standpipe with a swinging arm) at the left side of the locomotive, valve wheel, lamp. The arm stays outside the clearance of the train. |
| `valley.bent_rail` | 3671 | +4 | 0 | point | R | After the rocks are gone one rail is bent: press it straight before the train may go. | Beside the left rail between train and rockslide: rail press, tools, sleepers. Nothing on the track itself. |
| `valley.foreman_office` | 3612 | +27 | +5 | point | O | Crate: rifle and shotgun ammunition. Story: the shift that stayed. | Foreman's office on steel legs, outside stairs, window over the track. |
| `valley.casting_hall` | 3580 | -42 | 0 | point | O | Crate: repair kits, turret ammunition, coolant. | Casting hall on the right behind the last carriage: ladle, cooled iron on the floor, catwalk. A side room with the crate. |
| `valley.spawn_slag_heap` | 3702 | -30 | 0 | point | R | Attack from the front right while the second job runs. | Behind a slag heap, at least 6 blocks of open ground towards the train. |

### Evacuation facility (chapter 6), front s 4550, gate s 4585

| Anchor | s | side | dy | Size | | What happens there | What the place looks like |
|---|---|---|---|---|---|---|---|
| `evac.registry` | 4562 | +49 | 0 | point | R | Find the key of the signal cabin: the switch console on `evac.switch_console` is locked without it. | Ground floor of your third wing: registration desk, key board on the wall, files. Way in from the concourse, 2 blocks wide. |
| `evac.security_office` | 4500 | +48 | 0 | point | R | Take the clearance card for the armoured booth. | Ground floor of your first wing: security office behind the arrivals counter, monitors, lockers. |
| `evac.drain_pump` | 4553 | -34 | 0 | point | R | The substation is under water and live. This pump lowers it; it runs half a minute, somebody stays. Then the breakers can be switched. | Trailer pump on the apron beside the hood of the substation stairs, hoses down the stairs. Outside side -16 to -27, where the Colossus walks. Cover next to it. |
| `evac.points_clamp` | 4573 | +4 | 0 | point | R | Take the clamp off the points in front of the train, after the switch is set. | Beside the left rail between platform end and gate: point clamp with lever, lamp. |
| `evac.service_post` | 4526 | +6 | 0 | point | O | Connect the hose: fuel and cooling water for the last ride. Runs 20 seconds. | Service post on the left platform beside the train: hose reel, valve, lamp. Same height as the platform. |
| `evac.screening_ward` | 4534 | +46 | 0 | point | O | Crate: medical kits, ammunition. Story: who was refused. | Ground floor of your second wing: examination cubicles, curtains, cots. |
| `evac.spawn_gate_breach` | 4582 | -40 | 0 | point | R | Second attack, from the front right. | Behind the containers at the wall on the apron. Not inside the lane of the Colossus. |

## zone7


### Sunrise (chapter 7), front s 6470, footprint s 6403 to 6470

| Anchor | s | side | dy | Size | | What happens there | What the place looks like |
|---|---|---|---|---|---|---|---|
| `sunrise.relay_generator` | 6452 | +16 | 0 | point | R | Start the old generator of the relay hut. The first machine in this story that calls nobody. | Lean-to at the relay hut or a shelter beside the track on the left: generator, bench, grass. |
| `sunrise.relay_radio` | 6472 | +26 | +2 | point | R | Send the message: this is the last train, we are alive. | Wooden relay hut with a radio desk, open door and windows towards the valley, antenna mast (20 to 30 blocks) beside it. Lamp or beacon on the mast that can be switched on. Not the far Summit Relay on the knoll, that stays scenery. |
| `sunrise.signal_fire` | 6488 | -9 | 0 | point | R | Light the signal fire so that others find the place. | Iron basket or stone ring with wood at the edge towards the river, right side. A fire or lamp that can be switched on. |
| `sunrise.memorial` | 6436 | -8 | 0 | point | O | A quiet place for those who did not arrive. | A few stones or a cross with a view, right side beside the rear of the train. No text with names of players, the game shows that. |

## For the owner of `docs/ANCHORS.md` and `anchors.json` (mapkit or lead)

50 new anchors, all points, no destruction zones: 114 + 50 = **164**. My chapter files are refused at load while a name in them is missing from `anchors.json`, so I push the longer chapters
only after these rows are in. Please do this early, the planned positions are enough:

1. Paste the rows below into the table of `docs/ANCHORS.md`.
2. Change the number 114 to 164 in `tools/mapkit/anchors.py` (`export`) and, qa, in `src/test/java/com/thelasttrain/core/AnchorsTest.java`.
3. Run `python tools/mapkit/anchors.py`.

```
| `depot.generator` | 1 | 94 | -27 | 0 | point | The crew fills the diesel generator from a can and starts it |
| `depot.battery_charger` | 1 | 49 | -17 | 0 | point | The battery on the rack is flat |
| `depot.chock_front` | 1 | 86 | -4 | 0 | point | Knock the wheel chock away from the locomotive |
| `depot.chock_rear` | 1 | 28 | +4 | 0 | point | The same at the last carriage, other side of the train |
| `depot.gate_lockbar` | 1 | 107 | -9 | 0 | point | Pull the lock bar of the hall gate |
| `depot.breach_brace` | 1 | 56 | -18 | 0 | point | Brace the cracked wall with timber before the noise starts |
| `depot.parts_store` | 1 | 30 | -16 | +5 | point | Crate |
| `depot.wagon_shop` | 1 | 62 | +33 | 0 | point | Crate |
| `city.relay_fusebox` | 2 | 778 | +24 | 0 | point | The signal tower stays dark after the breaker is on |
| `city.crane_controls` | 2 | 858 | -20 | 0 | point | The yard crane lifts a wrecked wagon off the point rods |
| `city.points_crank` | 2 | 836 | +4 | 0 | point | Free the frozen points by hand, 16 blocks in front of the locomotive |
| `city.pharmacy` | 2 | 772 | -28 | 0 | point | Crate |
| `city.flat` | 2 | 800 | +44 | +5 | point | Crate |
| `city.police_van` | 2 | 866 | +14 | 0 | point | Crate |
| `city.spawn_crane_street` | 2 | 884 | -34 | 0 | point | Second attack comes from here, the other side than the first |
| `forest.garage_locker` | 3 | 1679 | -24 | 0 | point | Crate |
| `forest.substation_breaker` | 3 | 1730 | +28.5 | 0 | point | Fit the fuse, switch the station on |
| `forest.derailer` | 3 | 1725 | +5 | 0 | point | A derailer protects the level crossing |
| `forest.station_pump` | 3 | 1720.6 | -18.8 | 0 | point | With power on, this pump fills canisters |
| `forest.ranger_radio` | 3 | 1694 | +38 | 0 | point | The ranger logged what walked past |
| `forest.lookout_lamp` | 3 | 1693 | +46.5 | +13 | point | Light the lamp of the fire lookout |
| `forest.camper` | 3 | 1768 | +21.5 | +1 | point | Crate |
| `forest.shop_roof` | 3 | 1732.7 | -37.4 | +6 | point | Crate |
| `military.barracks_desk` | 4 | 2352 | +42 | 0 | point | Take the duty officer's card |
| `military.siren_box` | 4 | 2398 | +27 | +6 | point | With the power the siren starts and calls infected again and again until somebody switches it off here |
| `military.gantry_hoist` | 4 | 2372 | +8 | 0 | point | The hoist lifts the heavy crate (turret and plough) out of the pit |
| `military.gantry_crate` | 4 | 2362 | -8 | 0 | point | Crate with the turret and plough kits, opens when the hoist is done |
| `military.gate_hydraulics` | 4 | 2415 | -11 | 0 | point | Put pressure on the blast gate by hand before the override on the left works |
| `military.lab_office` | 4 | 2372 | -34 | -8 | point | Crate |
| `military.signals_truck` | 4 | 2334 | +15 | 0 | point | Crate |
| `military.spawn_motor_pool` | 4 | 2335 | +38 | 0 | point | The infected called by the siren come from here |
| `valley.transformer_house` | 5 | 3634 | +34 | 0 | point | Route A |
| `valley.powder_store` | 5 | 3628 | -38 | 0 | point | Route B |
| `valley.pump_house` | 5 | 3602 | -24 | 0 | point | Start the water pump (needs a fuel can) |
| `valley.water_crane` | 5 | 3646 | +5 | 0 | point | Fill the locomotive's cooling tank |
| `valley.bent_rail` | 5 | 3671 | +4 | 0 | point | After the rocks are gone one rail is bent |
| `valley.foreman_office` | 5 | 3612 | +27 | +5 | point | Crate |
| `valley.casting_hall` | 5 | 3580 | -42 | 0 | point | Crate |
| `valley.spawn_slag_heap` | 5 | 3702 | -30 | 0 | point | Attack from the front right while the second job runs |
| `evac.registry` | 6 | 4562 | +49 | 0 | point | Find the key of the signal cabin |
| `evac.security_office` | 6 | 4500 | +48 | 0 | point | Take the clearance card for the armoured booth |
| `evac.drain_pump` | 6 | 4553 | -34 | 0 | point | The substation is under water and live |
| `evac.points_clamp` | 6 | 4573 | +4 | 0 | point | Take the clamp off the points in front of the train, after the switch is set |
| `evac.service_post` | 6 | 4526 | +6 | 0 | point | Connect the hose |
| `evac.screening_ward` | 6 | 4534 | +46 | 0 | point | Crate |
| `evac.spawn_gate_breach` | 6 | 4582 | -40 | 0 | point | Second attack, from the front right |
| `sunrise.relay_generator` | 7 | 6452 | +16 | 0 | point | Start the old generator of the relay hut |
| `sunrise.relay_radio` | 7 | 6472 | +26 | +2 | point | Send the message |
| `sunrise.signal_fire` | 7 | 6488 | -9 | 0 | point | Light the signal fire so that others find the place |
| `sunrise.memorial` | 7 | 6436 | -8 | 0 | point | A quiet place for those who did not arrive |
```
