# The Last Train — Named Map Anchors

Architecture contract: `docs/ARCHITECTURE.md` §4 | Route: `docs/ROUTE_PLAN.md` | Missions: `docs/MISSIONS.md`

This file is the single source of truth for all **114** named map anchors. The `map` team builds to this table and exports `lasttrain/anchors.json`. `MISSIONS.md`, encounters, cameras, triggers, and `WorldJournal` destruction zones reference **only** these exact names, never raw world coordinates.

---

## 1. Coordinate Convention & Export Schema

- `s`: arc length along `route/main.json` (`0..6500`).
- `side`: perpendicular offset from track centerline in blocks — **`+` = LEFT** facing `+s`, **`-` = RIGHT** facing `+s`, **`0` = centerline** (matches `CarriagePose` local `+X = left`).
- `dy`: vertical offset above rail top at `s` (`0` = rail top level; negative = underground/basement).
- `facing`: optional yaw hint stored in `anchors.json` (`+s` along track, `toward_track`, or compass/target direction for camera & prop alignment).
- `Type`:
  - `point` — single `(x, y, z)` position plus `facing`.
  - `box (W×H×L)` — axis/track-aligned volume centered at `(s, side, dy)` (or exact `s`/`side`/`dy` span given) with width `W` (lateral), height `H` (vertical), length `L` (along `s`).
- `[WorldJournal]` marks the **10** declared destructive zones. Per `ARCHITECTURE.md` §4, any scripted or boss block destruction outside these boxes is refused by `WorldJournal`.

### `src/main/resources/lasttrain/anchors.json` Schema

```json
{
  "version": 1,
  "route": "main",
  "anchors": {
    "depot.battery_shelf": {
      "pos": [46.0, 64.0, 18.0],
      "facing": 180.0,
      "box": null,
      "s": 46.0,
      "side": -18.0,
      "dy": 0.0,
      "journal_zone": false
    },
    "valley.bridge_zone": {
      "pos": [4250.0, 74.0, 0.0],
      "facing": 0.0,
      "box": { "min": [4140, 62, -10], "max": [4360, 86, 10] },
      "s": 4250.0,
      "side": 0.0,
      "dy": 0.0,
      "journal_zone": true
    }
  }
}
```

*(Example coordinates above are illustrative; `tools/mapkit` emits the true world coordinates computed from `route/main.json` plus `RailRoute.pointAt(s, side, dy)`.)*

---

## 2. Master Anchor Table (114 Anchors)

### Chapter 1 — The Last Survivors (`depot.*` — 15 anchors)

| Name | Ch | `s` | `side` | `dy` | Type | What Is There |
|---|---|---|---|---|---|---|
| `depot.spawn_room` | 1 | 78 | +18 | +4 | box (8×4×10) | Mezzanine office overlooking Bay 2; broken windows, flickering tube lights, where all 4 players awaken |
| `depot.train_start` | 1 | 90 | 0 | 0 | point | Initial locomotive front position (`train [23..90]`); rusted consist resting in Bay 2 |
| `depot.radio_console` | 1 | 82 | +14 | +4 | point | Emergency dispatch radio desk inside spawn mezzanine (plays `radio.ch1_wake`) |
| `depot.tool_bench` | 1 | 66 | -10 | 0 | point | Maintenance workbench beside locomotive engine bay (wrench, crowbar, flashlight, pipe, spares) |
| `depot.battery_shelf` | 1 | 46 | -18 | 0 | point | Heavy-duty electrical rack in rear bay alcove holding the Heavy Battery |
| `depot.fuel_cage` | 1 | 104 | -16 | 0 | point | Chain-link hazardous-liquid cage near Bay 2 exit holding emergency diesel canisters |
| `depot.locker_medbay` | 1 | 32 | +16 | 0 | point | Optional first-aid & security locker room (starter pistol, ammo, medkits, flares) |
| `depot.gate_control` | 1 | 108 | +10 | +1 | point | Industrial pull-lever box mounted by the depot steel rail gate |
| `depot.rail_gate` | 1 | 110 | 0 | 0 | box (9×8×3) | Motorized steel rolling depot gate (`RouteBlocker`, cleared by `depot.gate_control`) |
| `depot.spawn_breach_west` | 1 | 55 | -26 | 0 | point | Shattered freight bay wall where Infected breach toward the engine bay |
| `depot.spawn_breach_east` | 1 | 92 | +26 | 0 | point | Collapsed side roller door flanking the mezzanine stairs |
| `depot.spawn_yard_chase` | 1 | 140 | -14 | 0 | point | Outer yard loading platform where Infected lunge at the departing train |
| `depot.exit_trigger` | 1 | 320 | 0 | 0 | box (12×10×10) | Invisible chapter exit gate crossing from Freight Yard into Outer Suburbs |
| `depot.cam_intro_pan` | 1 | 98 | +14 | +6 | point | Camera bookmark framing locomotive nose, rain, flickering lights, and spawn mezzanine |
| `depot.cam_departure` | 1 | 138 | +12 | +4 | point | Camera bookmark tracking train smashing past the open gate with chasing Infected |

### Chapter 2 — Into the Dead City (`city.*` — 19 anchors)

| Name | Ch | `s` | `side` | `dy` | Type | What Is There |
|---|---|---|---|---|---|---|
| `city.entry_cp` | 2 | 400 | 0 | 0 | point | Chapter 2 moving checkpoint on straight suburb approach |
| `city.rooftop_watchers_a` | 2 | 580 | +18 | +14 | box (12×4×30) | Left-side collapsed apartment rooftop ledge where silhouetted Infected watch the train |
| `city.rooftop_watchers_b` | 2 | 660 | -20 | +16 | box (12×4×30) | Right-side office balcony ledge with watching Infected and burning sign |
| `city.debris_drop_zone` | 2 | 635 | -7 | +18 | box (10×20×16) | **[WorldJournal]** Cracked masonry facade that sheds scripted falling debris beside track |
| `city.explosion_building` | 2 | 700 | +35 | +12 | point | Distant skyscraper upper floor triggered for fireball explosion VFX & sound |
| `city.yard_stop` | 2 | 820 | 0 | 0 | point | City switch-yard stopping marker (`train [753..820]`) facing fouled freight rail switch |
| `city.switch_blocker` | 2 | 840 | 0 | 0 | box (9×8×6) | Fouled freight switch rail lock / stalled flatcar bumper (`RouteBlocker`) |
| `city.maint_entrance` | 2 | 832 | -18 | 0 | point | Broken glass doorway into the abandoned railway maintenance building |
| `city.breaker_panel` | 2 | 845 | -32 | -4 | point | Basement electrical main breaker box that restores building power |
| `city.power_choice_console` | 2 | 842 | -30 | -4 | point | Power routing console adjacent to breaker: Floodlights vs Direct Override + Crane Bay |
| `city.crane_salvage_cache` | 2 | 865 | -24 | 0 | point | Locked crane bay storage unlocked only by the Direct Override choice (Shotgun + ammo) |
| `city.yard_supplies` | 2 | 815 | +16 | 0 | point | Abandoned cargo crates across the yard platform (spare fuse, medkits, ammo, wrench) |
| `city.signal_tower_lever` | 2 | 848 | +22 | +8 | point | Second-floor Signal Tower manual switch lever that clears `city.switch_blocker` |
| `city.spawn_alley_right` | 2 | 810 | -36 | 0 | point | Narrow alleyway behind maintenance building feeding Infected & Crawlers |
| `city.spawn_plaza_left` | 2 | 800 | +32 | 0 | point | Cracked concrete plaza feeding Infected & Runners toward the train doors |
| `city.spawn_boulevard_chase` | 2 | 960 | -16 | 0 | point | Ruined boulevard ramp where Runners pursue the accelerating train |
| `city.exit_trigger` | 2 | 1170 | 0 | 0 | box (12×10×10) | Chapter 2 exit volume transitioning from City Outskirts to Forest Edge |
| `city.cam_viaduct` | 2 | 640 | +22 | +10 | point | Camera bookmark framing burning skyscrapers, leaning towers, and falling facade |
| `city.cam_yard_defense` | 2 | 805 | +20 | +9 | point | Camera bookmark framing train under siege between Signal Tower and Maintenance Building |

### Chapter 3 — The Dark Forest (`forest.*` — 16 anchors)

| Name | Ch | `s` | `side` | `dy` | Type | What Is There |
|---|---|---|---|---|---|---|
| `forest.entry_cp` | 3 | 1240 | 0 | 0 | point | Chapter 3 moving checkpoint on straight forest threshold |
| `forest.stalker_glimpse_a` | 3 | 1380 | +14 | 0 | point | Dense pine tree line where headlights briefly reveal The Stalker (vanishes when viewed) |
| `forest.stalker_glimpse_b` | 3 | 1540 | -14 | 0 | point | Fallen radio mast ridge for second Stalker silhouette glimpse & distant mimic cue |
| `forest.fuel_station_stop` | 3 | 1720 | 0 | 0 | point | Fuel stall stop point (`train [1653..1720]`) beside rusted roadside fuel canopy |
| `forest.fuel_can_forecourt` | 3 | 1715 | -22 | 0 | point | Fuel canister #1 tucked behind a wrecked hatchback under the flickering canopy |
| `forest.fuel_can_shed` | 3 | 1755 | -38 | 0 | point | Fuel canister #2 inside the dark timber maintenance shed west of the canopy |
| `forest.fuel_can_cabin` | 3 | 1695 | +34 | 0 | point | Fuel canister #3 on the porch of an abandoned ranger cabin across the tracks |
| `forest.tanker_pump` | 3 | 1745 | +28 | 0 | point | High-octane wrecked diesel tanker siphon pump (loud 25 s single-hold alternative) |
| `forest.reserve_fuel_box` | 3 | 1710 | -12 | 0 | point | Anti-softlock reserve emergency fuel drum crate near the station curb |
| `forest.stalker_prowl_zone` | 3 | 1725 (1660..1790) | 0 (-55..+55) | 0 | box (110×14×130) | Stalker hunting arena encompassing canopy, shed, cabin, tanker, and surrounding pines |
| `forest.stalker_spawn_north` | 3 | 1765 | +42 | 0 | point | Northern pine tree-line Stalker emerge/retreat node |
| `forest.stalker_spawn_south` | 3 | 1680 | -44 | 0 | point | Southern ravine pine-line Stalker emerge/retreat node |
| `forest.spawn_woods_ambush` | 3 | 1740 | +48 | 0 | point | Forest treeline ambush spawn triggered by the loud tanker siphon |
| `forest.exit_trigger` | 3 | 2120 | 0 | 0 | box (12×10×10) | Chapter 3 exit volume crossing the timber trestle toward Military Approach |
| `forest.cam_headlights` | 3 | 1410 | +6 | +3 | point | Low trackside camera framing headlight cones piercing thick pine fog |
| `forest.cam_station_fog` | 3 | 1735 | -28 | +7 | point | High moody camera framing stopped train under red canopy beacon & mist |

### Chapter 4 — Military Checkpoint 07 (`military.*` — 16 anchors)

| Name | Ch | `s` | `side` | `dy` | Type | What Is There |
|---|---|---|---|---|---|---|
| `military.entry_cp` | 4 | 2190 | 0 | 0 | point | Chapter 4 moving checkpoint past concrete dragon's teeth |
| `military.checkpoint_stop` | 4 | 2400 | 0 | 0 | point | Checkpoint 07 stop point (`train [2333..2400]`) centered beneath the Upgrade Gantry |
| `military.blast_gate` | 4 | 2420 | 0 | 0 | box (9×8×4) | Heavy military quarantine steel blast gate (`RouteBlocker`) |
| `military.gate_override` | 4 | 2412 | +12 | +2 | point | Guard booth emergency blast-gate override console (escape-under-fire choice) |
| `military.armory_rack` | 4 | 2375 | +24 | 0 | point | Checkpoint security armory (assault rifle, ammo, tactical armor vests, medkits) |
| `military.lab_entrance` | 4 | 2390 | -22 | 0 | point | Floodlit bunker stairwell descending to Underground Lab (`dy = -8`) |
| `military.generator_switch` | 4 | 2405 | -42 | -8 | point | Main underground diesel generator starter switch (unlocks bunker & containment breach) |
| `military.brute_containment` | 4 | 2382 | -40 | -8 | point | Shattered reinforced glass bio-containment cell where The Brute spawns |
| `military.brute_arena` | 4 | 2390 (2340..2440) | -6.5 (-48..+35) | +1 (-8..+10) | box (83×18×100) | **[WorldJournal]** Underground lab corridor + upper yard concrete pillars destructible by Brute charges |
| `military.supply_bunker` | 4 | 2365 | -26 | 0 | point | Main fortified supply bunker holding the 5 Core Train Upgrade Kits |
| `military.lab_vault` | 4 | 2415 | -46 | -8 | point | Experimental vault behind containment (4 Fortress Upgrade Kits + bonus rifle ammo; unlocks on Brute kill) |
| `military.upgrade_gantry` | 4 | 2369 (2333..2405) | 0 (-6..+6) | +4 (0..+8) | box (12×8×72) | Overhead yellow steel gantry framing all 4 carriages with work lights & catwalks |
| `military.spawn_lab_infected` | 4 | 2360 | -44 | -8 | point | Side bio-vent corridor feeding Infected & Crawlers during generator breach |
| `military.exit_trigger` | 4 | 2800 | 0 | 0 | box (12×10×10) | Chapter 4 exit volume past breached quarantine watchtowers into Dead Valley |
| `military.cam_brute_breach` | 4 | 2388 | -18 | +5 | point | Camera bookmark looking down bunker ramp as The Brute smashes containment |
| `military.cam_upgrade_montage` | 4 | 2370 | +14 | +6 | point | Side 3/4 camera framing the entire Upgrade Gantry & spark-welding montage |

### Chapter 5 — The Dead Valley (`valley.*` — 17 anchors)

| Name | Ch | `s` | `side` | `dy` | Type | What Is There |
|---|---|---|---|---|---|---|
| `valley.entry_cp` | 5 | 2880 | 0 | 0 | point | Chapter 5 moving checkpoint at Burning Smokestack Overlook |
| `valley.toxic_fog_zone` | 5 | 3250 (2950..3550) | 0 (-60..+60) | +10 (-10..+30) | box (120×40×600) | Acid basin volume driving toxic yellow-green fog, spore VFX & mild exterior damage |
| `valley.gantry_spawn_a` | 5 | 3220 | +10 | +8 | point | Overhead corroded pipe gantry above track where Crawlers drop onto carriage roofs |
| `valley.gantry_spawn_b` | 5 | 3460 | -10 | +8 | point | Molten slag conveyor bridge where Runners & Infected leap onto the train |
| `valley.smelter_stop` | 5 | 3660 | 0 | 0 | point | Smelter Overpass stop point (`train [3593..3660]`) before ore rockslide |
| `valley.rockslide_blocker` | 5 | 3680 | 0 | 0 | box (9×8×8) | **[WorldJournal]** Fallen ore pile & crushed crane boom blocking track (`RouteBlocker`) |
| `valley.crane_winch_panel` | 5 | 3672 | +18 | +5 | point | Elevated smelter crane cab winch panel (quiet clear choice, 35 s holdout) |
| `valley.rockslide_charge` | 5 | 3676 | -5 | 0 | point | Demolition charge placement point on boulder base (fast blast + plow choice) |
| `valley.smelter_supplies` | 5 | 3650 | -16 | 0 | point | Industrial maintenance shed cache (coolant, repair kits, turret ammo, flares, medkits) |
| `valley.horde_lane_left` | 5 | 3870 (3620..4120) | +21 (+14..+28) | 0 | box (14×8×500) | Flat gravel service road left of refinery tracks for moving horde runners |
| `valley.horde_lane_right` | 5 | 3870 (3620..4120) | -21 (-28..-14) | 0 | box (14×8×500) | Flat slag embankment right of refinery tracks for moving horde runners |
| `valley.rockfall_zone` | 5 | 3980 (3920..4040) | 0 (-12..+12) | +12 (0..+24) | box (24×24×120) | **[WorldJournal]** Steep cliff cut dropping scripted boulders beside & onto the roof |
| `valley.bridge_zone` | 5 | 4250 (4140..4360) | 0 (-10..+10) | 0 (-12..+12) | box (20×24×220) | **[WorldJournal]** Steel truss gorge viaduct divided into 4 sequentially collapsing spans |
| `valley.bridge_trigger` | 5 | 4130 | 0 | 0 | box (12×10×8) | Trigger entering Gorge Bridge that arms sequential span collapse behind train |
| `valley.exit_trigger` | 5 | 4450 | 0 | 0 | box (12×10×10) | Chapter 5 exit volume entering the Destroyed Evacuation Facility apron |
| `valley.cam_horde_chase` | 5 | 3960 | +18 | +6 | point | Side tracking camera framing upgraded train blazing past flaming tanks & horde |
| `valley.cam_bridge_collapse` | 5 | 4280 | -26 | +8 | point | Dramatic low-angle gorge camera capturing truss spans tumbling behind rear carriage |

### Chapter 6 — There Is No Rescue (`evac.*` — 14 anchors)

| Name | Ch | `s` | `side` | `dy` | Type | What Is There |
|---|---|---|---|---|---|---|
| `evac.terminal_stop` | 6 | 4550 | 0 | 0 | point | Evac concourse stop point (`train [4483..4550]`) inside ruined terminal |
| `evac.departure_gate` | 6 | 4585 | 0 | 0 | box (9×8×5) | Heavy armored emergency departure gate leading to Canyon Launch (`RouteBlocker`) |
| `evac.wrecked_heli_radio` | 6 | 4545 | +16 | 0 | point | Downed evacuation helicopter cockpit with sputtering black-box radio (`radio.ch6_no_rescue`) |
| `evac.switch_console` | 6 | 4572 | +26 | +6 | point | Emergency System 1: upper gantry railway switch control console |
| `evac.power_substation` | 6 | 4535 | -30 | -2 | point | Emergency System 2: sunken flooded tunnel power substation breaker bank |
| `evac.blastdoor_booth` | 6 | 4578 | -14 | +2 | point | Emergency System 3: armored blast-door booth (Overcharge vs Safe Sequential choice) |
| `evac.emergency_cache` | 6 | 4525 | +14 | 0 | point | Triage tent supply crate (turret ammo, rifle/shotgun ammo, medkits, coolant, repair kits) |
| `evac.tremor_debris_zone` | 6 | 4540 (4500..4580) | 0 (-32..+32) | +9 (0..+18) | box (64×18×80) | **[WorldJournal]** Shattered terminal roof beams & concrete chunks shaken down by tremors |
| `evac.spawn_concourse_left` | 6 | 4565 | +38 | 0 | point | Fallen concourse archway feeding Infected & Runners from left |
| `evac.spawn_concourse_right` | 6 | 4520 | -40 | 0 | point | Collapsed luggage tunnel feeding Infected & Crawlers from right |
| `evac.colossus_reveal` | 6 | 4465 | -28 | 0 | point | Ruined hangar pit behind the terminal where The Colossus erupts to full height |
| `evac.exit_trigger` | 6 | 4600 | 0 | 0 | box (12×10×10) | Chapter 6 exit volume launching into the Final Ride canyon |
| `evac.cam_devastation` | 6 | 4555 | +24 | +10 | point | Wide concourse camera showing wreckage, downed chopper, rain/ash, and stopped train |
| `evac.cam_colossus_rise` | 6 | 4515 | +16 | +7 | point | Low upward hero camera framing The Colossus bursting free behind the train |

### Chapter 7 — The Final Ride (`canyon.*`, `tunnel.*`, `sunrise.*` — 17 anchors)

| Name | Ch | `s` | `side` | `dy` | Type | What Is There |
|---|---|---|---|---|---|---|
| `canyon.start_cp` | 7 | 4620 | 0 | 0 | point | Chapter 7 start checkpoint immediately past the cleared evac gate |
| `canyon.colossus_spawn` | 7 | 4565 | -22 | 0 | point | Initial spawn anchor for The Colossus pursuing the train down the canyon |
| `canyon.colossus_lane_right` | 7 | 5230 (4620..5840) | -24 (-36..-12) | +8 (-4..+20) | box (24×24×1220) | **[WorldJournal]** Terraced right canyon shelf where Colossus strides & smashes props |
| `canyon.colossus_lane_left` | 7 | 5345 (4850..5840) | +24 (+12..+36) | +8 (-4..+20) | box (24×24×990) | **[WorldJournal]** Terraced left canyon shelf used after Colossus leaps track in Phase 3 |
| `canyon.phase2_trigger` | 7 | 5150 | 0 | 0 | box (12×10×10) | Trigger starting Colossus Phase 2 (Carriage grapple, derailment drag, Crawlers) |
| `canyon.phase3_trigger` | 7 | 5480 | 0 | 0 | box (12×10×10) | Trigger starting Colossus Phase 3 (Track leap & viaduct arch smashing) |
| `canyon.viaduct_collapse_zone` | 7 | 5655 (5550..5760) | 0 (-18..+18) | +12 (0..+24) | box (36×24×210) | **[WorldJournal]** Overhead stone signal arches & canyon ribs shattered by Colossus |
| `tunnel.entry_cp` | 7 | 5845 | 0 | 0 | point | Pre-tunnel retry checkpoint allowing retakes of the final escape climax |
| `tunnel.mouth_trigger` | 7 | 5850 | 0 | 0 | box (12×10×10) | Trigger entering Mountain Escape Tunnel (lights flip red, collapse arms) |
| `tunnel.collapse_zone` | 7 | 6060 (5860..6260) | 0 (-8..+8) | +10 (+6..+14) | box (16×8×400) | **[WorldJournal]** Tunnel ceiling concrete ribs collapsing behind the train |
| `tunnel.blast_door` | 7 | 6120 | 0 | 0 | box (9×8×5) | Massive inner containment blast door; slams shut when locomotive front clears `s=6187` |
| `tunnel.exit_portal` | 7 | 6280 | 0 | 0 | box (12×10×10) | Eastern tunnel exit portal opening onto Sunrise Valley (`heading 0.0°` East) |
| `sunrise.final_stop` | 7 | 6470 | 0 | 0 | point | Final peaceful stop point (`train [6403..6470]`) overlooking the sunlit alpine river |
| `sunrise.overlook_view` | 7 | 6485 | +14 | +2 | point | Wooden rail-side overlook deck where players stand to view sunrise & stats |
| `canyon.cam_colossus_chase` | 7 | 4920 | +24 | +10 | point | Dramatic parallel tracking camera showing train & Colossus side-by-side at speed |
| `tunnel.cam_blast_door` | 7 | 6140 | +5 | +4 | point | Inside-tunnel hero camera watching Carriage 3 clear as the blast door slams shut |
| `sunrise.cam_ending` | 7 | 6492 | +18 | +8 | point | Final wide golden-hour camera framing battered train, surviving crew & rising sun |

---

## 3. Anchor Counts Summary

| Prefix | Chapter | Points | Boxes | WorldJournal Zones | Total |
|---|---|---:|---:|---:|---:|
| `depot.*` | 1 | 12 | 3 | 0 | 15 |
| `city.*` | 2 | 14 | 5 | 1 | 19 |
| `forest.*` | 3 | 14 | 2 | 0 | 16 |
| `military.*` | 4 | 12 | 4 | 1 | 16 |
| `valley.*` | 5 | 9 | 8 | 3 | 17 |
| `evac.*` | 6 | 11 | 3 | 1 | 14 |
| `canyon.*`, `tunnel.*`, `sunrise.*` | 7 | 8 | 9 | 4 | 17 |
| **Total** | **1–7** | **80** | **34** | **10** | **114** |
