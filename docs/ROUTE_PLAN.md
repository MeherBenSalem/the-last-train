# The Last Train — Route Plan

Architecture contract: `docs/ARCHITECTURE.md` | Anchors: `docs/ANCHORS.md` | Missions: `docs/MISSIONS.md`

This document defines the exact continuous railway line (`main`) from `s = 0` to `s = 6500` (`6.50 km`) consumed by `tools/mapkit` to generate `src/main/resources/lasttrain/route/main.json`. Both the map builder and the game read the exact same `main.json` spline table.

---

## 1. Global Route Conventions

| Property | Value | Source / Constraint |
|---|---|---|
| Total arc length | `6,500` blocks (`6.50 km`, `s = 0..6500`) | Matches target `6–6.5 km` |
| Train start (`s_start`) | `s = 90.0` (locomotive front) | Rear bogie of carriage 3 stays at `s >= 23.0` (`>= 0`) |
| Train final stop (`s_end`) | `s = 6470.0` (end buffer at `s = 6495.0`) | Total distance traveled = `6,380` blocks |
| Train consist order | `0` locomotive (`[s-16..s]`), `1` engineering (`[s-33..s-17]`), `2` living (`[s-50..s-34]`), `3` defensive (`[s-67..s-51]`) | Total length `67.0` blocks (`CarriageDef.LENGTH = 16`, `GAP = 1`) |
| Lateral offset convention (`side`) | `+` = LEFT of track facing `+s`, `-` = RIGHT of track, `0` = centerline | Matches `CarriagePose` local `+X = left` |
| Elevation offset (`dy`) | Blocks above rail top (`0.0` = top of rail) | Matches `CarriagePose` origin on rail top |
| Heading convention | `0.0°` = Due East (`+X`); `+` = turning Left (Northward / `-Z`); `-` = turning Right (Southward / `+Z`) | Keeps route monotonic East (`[-45.4°, +38.6°]`), zero self-intersection |
| Track clearance envelope | `9.0` blocks wide (`side -4.5..+4.5`), `8.0` blocks high (`dy 0..+8.0`) | Completely clear except named `RouteBlocker` gates/switches/rockslides/blast doors |
| Terrain corridor width | `±200` blocks each side of centerline | Fog hides corridor edge (`ARCHITECTURE.md` §5) |
| Minimum curve radius | `180` blocks | Exceeds `120` block minimum (`ARCHITECTURE.md` §1) |
| Maximum grade | `3.33%` (S16 climb) | Below `4.0%` maximum (`ARCHITECTURE.md` §1) |
| Damaged / Upgraded / Boost speed | `7.0 b/s` / `10.0 b/s` / `13.0 b/s` | Boost: `12 s` duration, `25 s` cooldown, spikes engine heat |
| Vertical curve easing | `15.0` blocks smooth transition at every grade change | Prevents sudden pitch snap across `BOGIE = 5.0` |

### Spline Export Format (`src/main/resources/lasttrain/route/main.json`)

Must match `com.thelasttrain.railway.RailRoute`:

```json
{
  "spacing": 1.0,
  "samples": [x0, y0, z0, x1, y1, z1, "... 6501 triplets (s = 0..6500 inclusive)"]
}
```

- Start origin recommendation: `(x, y, z) = (0.0, 64.0, 0.0)` at `s = 0`, initial tangent `(+1, 0, 0)` (Due East).
- Arc-length parameterization must be exact within `±0.01` blocks per sample after horizontal curve integration and vertical grade easing.
- Curve angle formula per circular arc segment of length `L` and radius `R`: `Δθ = ±(L / R) * (180 / π)` (`+` for Left, `-` for Right). Note that `S22–S24` are solved to land at exactly `0.0°` entering `S25` so the mountain tunnel and sunrise overlook face Due East into the Minecraft sunrise.

---

## 2. Segment Table (`s = 0..6500`)

| Seg | s Range | Len | Ch | Environment | Curve (Dir, R) | Grade | Rail Y (Start→End) | End Hdg | Train Speed | Landmark | Stopping Positions / Blockers |
|---|---|---|---|---|---|---|---|---|---|---|---|
| S01 | 0–180 | 180 | Ch 1 | Depot Interior & Bay 2 Apron | Straight | 0.00% | 64.0→64.0 | 0.0° | 0→5 b/s | Maintenance Depot Bay 2 & Overhead Crane | **Start/Stop: s=90** (Blocker `depot.rail_gate` at s=110) |
| S02 | 180–320 | 140 | Ch 1 | Depot Freight Yard Exit | Right, R=240 | 0.00% | 64.0→64.0 | -33.4° | 5→7 b/s | Burning Rail Yard & Signal Gantry | — |
| S03 | 320–540 | 220 | Ch 2 | Outer Urban Suburbs | Straight | +1.36% | 64.0→67.0 | -33.4° | 7 b/s | Flooded Highway Interchange | (Ch 2 CP `city.entry_cp` at s=400, moving) |
| S04 | 540–730 | 190 | Ch 2 | Downtown Skyscraper Canyon | Left, R=180 | +1.58% | 67.0→70.0 | +27.1° | 7 b/s | Leaning Twin Glass Skyscrapers & Burning Viaduct | — |
| S05 | 730–930 | 200 | Ch 2 | City Maintenance & Switch Yard | Straight | 0.00% | 70.0→70.0 | +27.1° | 7→0→7 b/s | Central Signal Tower & Fouled Freight Switch | **Stop: s=820** (Blocker `city.switch_blocker` at s=840) |
| S06 | 930–1170 | 240 | Ch 2 | Ruined Boulevard & Outskirts | Right, R=220 | -1.25% | 70.0→67.0 | -35.4° | 6–7 b/s | Collapsed Concrete Highway Overpass | — |
| S07 | 1170–1310 | 140 | Ch 3 | Forest Edge Threshold | Straight | 0.00% | 67.0→67.0 | -35.4° | 7 b/s | Overgrown Timber Crossing Gate | (Ch 3 CP `forest.entry_cp` at s=1240, moving) |
| S08 | 1310–1620 | 310 | Ch 3 | Deep Infected Pine Woods | Left, R=240 | -1.29% | 67.0→63.0 | +38.6° | 7→4 b/s (sputter) | Dead Pine Hollow & Fallen Radio Mast | — |
| S09 | 1620–1820 | 200 | Ch 3 | Abandoned Fuel Station Clearing | Straight | 0.00% | 63.0→63.0 | +38.6° | 4→0→6 b/s | Rusted Roadside Fuel Canopy & Wrecked Tanker | **Stop: s=1720** (Fuel stall / `forest.fuel_station_stop`) |
| S10 | 1820–2120 | 300 | Ch 3 | Ravine Mist & Perimeter Woods | Right, R=275 | +1.67% | 63.0→68.0 | -23.9° | 6→7 b/s | Fog-Shrouded Timber Trestle | — |
| S11 | 2120–2260 | 140 | Ch 4 | Military Outer Approach | Straight | +1.43% | 68.0→70.0 | -23.9° | 7 b/s | Concrete Dragon's Teeth & Wrecked Tank Column | (Ch 4 CP `military.entry_cp` at s=2190, moving) |
| S12 | 2260–2520 | 260 | Ch 4 | Military Checkpoint 07 Yard | Straight | 0.00% | 70.0→70.0 | -23.9° | 7→0→10 b/s | Checkpoint 07 Blast Gate, Radar Dome & Upgrade Gantry | **Stop: s=2400** (Blocker `military.blast_gate` at s=2420) |
| S13 | 2520–2800 | 280 | Ch 4 | Quarantine Wall & Ridge Overlook | Left, R=280 | +1.43% | 70.0→74.0 | +33.4° | 10 b/s | Breached Perimeter Watchtowers | — |
| S14 | 2800–3000 | 200 | Ch 5 | Dead Valley Rim & Descent | Straight | -3.00% | 74.0→68.0 | +33.4° | 9–10 b/s | Burning Smokestack Vista (Valley Overlook) | (Ch 5 CP `valley.entry_cp` at s=2880, moving) |
| S15 | 3000–3330 | 330 | Ch 5 | Toxic Chemical Basin | Right, R=240 | -1.82% | 68.0→62.0 | -45.4° | 8–9 b/s | Cracked Acid Storage Silos & Toxic Fog Flats | — |
| S16 | 3330–3570 | 240 | Ch 5 | Smelter Ridge Climb | Left, R=180 | +3.33% | 62.0→70.0 | +31.0° | 4.5–7 b/s (climb/heat) | Molten Slag Conveyors & Hanging Iron Gantries | — |
| S17 | 3570–3760 | 190 | Ch 5 | Smelter Overpass & Rockslide | Straight | 0.00% | 70.0→70.0 | +31.0° | 5→0→8 b/s | Collapsed Ore Crane & Cooling Tower | **Stop: s=3660** (Blocker `valley.rockslide_blocker` at s=3680) |
| S18 | 3760–4120 | 360 | Ch 5 | Refinery Flats (Moving Horde) | Right, R=320 | +1.11% | 70.0→74.0 | -33.5° | 6.5–9 b/s | Exploding Petrochemical Tanks & Electrical Storm | — |
| S19 | 4120–4450 | 330 | Ch 5 | The Collapsing Gorge Bridge | Straight | 0.00% | 74.0→74.0 | -33.5° | 10–13→4 b/s | Steel Truss Gorge Viaduct (40m drop; collapsing spans s=4140–4360) | — |
| S20 | 4450–4600 | 150 | Ch 6 | Destroyed Evacuation Facility | Straight | 0.00% | 74.0→74.0 | -33.5° | 4→0→8 b/s | Shattered Evac Concourse, Fallen Helicopter & Departure Gate | **Stop: s=4550** (Blocker `evac.departure_gate` at s=4585) |
| S21 | 4600–4700 | 100 | Ch 7 | Canyon Launch Apron | Straight | -1.00% | 74.0→73.0 | -33.5° | 8–10 b/s | Ruined Quarantine Launch Wall | (Ch 7 CP `canyon.start_cp` at s=4620, moving) |
| S22 | 4700–5150 | 450 | Ch 7 | Shattered Canyon Causeway (Phase 1) | Left, R=386 | -1.56% | 73.0→66.0 | +33.3° | 8–10 b/s | Collapsing Pipeline Bridges & Canyon Watchtowers | — |
| S23 | 5150–5500 | 350 | Ch 7 | Quarry Shelf & Derailment Curve (Phase 2) | Right, R=260 | -1.14% | 66.0→62.0 | -43.8° | 3–8 b/s (grapple) | Flooded Quarry Cliffside & Ruined Substation | — |
| S24 | 5500–5770 | 270 | Ch 7 | Canyon Viaduct Gauntlet (Phase 3) | Left, R=353 | +2.22% | 62.0→68.0 | 0.0° | 5.5–13 b/s (boost) | Shattered Canyon Viaduct & Signal Arch | — |
| S25 | 5770–5850 | 80 | Ch 7 | Mountain Escape Tunnel Portal | Straight | 0.00% | 68.0→68.0 | 0.0° | 8–10 b/s | Reinforced Concrete Tunnel Portal | (Ch 7 Tunnel CP `tunnel.entry_cp` at s=5845, moving) |
| S26 | 5850–6280 | 430 | Ch 7 | Collapsing Mountain Escape Tunnel | Straight | +0.93% | 68.0→72.0 | 0.0° | 3→13→7 b/s | Collapsing Tunnel Ribs & Containment Blast Doors (s=6120) | (Blast door slams shut behind rear carriage after front clears s=6187) |
| S27 | 6280–6500 | 220 | Ch 7 | Sunrise Valley Overlook (Epilogue) | Straight | 0.00% | 72.0→72.0 | 0.0° | 7→0 b/s | Sunlit Alpine Meadow, Pine Ridge & River Bend | **Final Stop: s=6470** (End Buffer s=6495) |

---

## 3. Stopping Position & Checkpoint Straight-Track Verification

Every full stop requires the entire 67-block train footprint `[s_stop - 67, s_stop]` to sit cleanly inside a **Straight, 0.00% grade** segment so doors align with platforms, boarding/combat boxes match ground level, and the Upgrade Gantry fits flush over all four carriages.

| Type | Anchor | Front `s` | Train Footprint `[s-67, s]` | Hosting Segment (Range) | Curve / Grade | Status |
|---|---|---|---|---|---|---|
| Stop 1 (Start) | `depot.train_start` | `90` | `[23, 90]` | S01 (`0–180`) | Straight / `0.00%` | PASS |
| CP (Ch 2, moving) | `city.entry_cp` | `400` | `[333, 400]` | S03 (`320–540`) | Straight / `+1.36%` | PASS (straight, gentle grade) |
| Stop 2 | `city.yard_stop` | `820` | `[753, 820]` | S05 (`730–930`) | Straight / `0.00%` | PASS |
| CP (Ch 3, moving) | `forest.entry_cp` | `1240` | `[1173, 1240]` | S07 (`1170–1310`) | Straight / `0.00%` | PASS |
| Stop 3 (Fuel stall) | `forest.fuel_station_stop` | `1720` | `[1653, 1720]` | S09 (`1620–1820`) | Straight / `0.00%` | PASS |
| CP (Ch 4, moving) | `military.entry_cp` | `2190` | `[2123, 2190]` | S11 (`2120–2260`) | Straight / `+1.43%` | PASS (straight, gentle grade) |
| Stop 4 (Upgrades) | `military.checkpoint_stop` | `2400` | `[2333, 2400]` | S12 (`2260–2520`) | Straight / `0.00%` | PASS |
| CP (Ch 5, moving) | `valley.entry_cp` | `2880` | `[2813, 2880]` | S14 (`2800–3000`) | Straight / `-3.00%` | PASS (straight, descent rim) |
| Stop 5 (Rockslide) | `valley.smelter_stop` | `3660` | `[3593, 3660]` | S17 (`3570–3760`) | Straight / `0.00%` | PASS |
| Stop 6 (Evac) | `evac.terminal_stop` | `4550` | `[4483, 4550]` | S20 (`4450–4600`) | Straight / `0.00%` | PASS |
| CP (Ch 7, moving) | `canyon.start_cp` | `4620` | `[4553, 4620]` | S20–S21 (`4450–4700`) | Straight / `0.00%→-1.00%` | PASS (straight) |
| CP (Ch 7 Tunnel, moving) | `tunnel.entry_cp` | `5845` | `[5778, 5845]` | S25 (`5770–5850`) | Straight / `0.00%` | PASS |
| Stop 7 (Final) | `sunrise.final_stop` | `6470` | `[6403, 6470]` | S27 (`6280–6500`) | Straight / `0.00%` | PASS |

### RouteBlocker Clearance Check

- `depot.rail_gate` (`s=110`): `20` blocks ahead of `s=90`.
- `city.switch_blocker` (`s=840`): `20` blocks ahead of `s=820`.
- `military.blast_gate` (`s=2420`): `20` blocks ahead of `s=2400`.
- `valley.rockslide_blocker` (`s=3680`): `20` blocks ahead of `s=3660`.
- `evac.departure_gate` (`s=4585`): `35` blocks ahead of `s=4550` (extra apron for Colossus reveal framing).
- `tunnel.blast_door` (`s=6120`): open during entry; triggers close once locomotive front passes `s=6187` (so rear carriage at `6187 - 67 = 6120` clears the door plane cleanly).

---

## 4. Atmospheric, Sky, Fog & Time-of-Day Transitions

Time-of-day is frozen/stepped smoothly per chapter by the `fx` module (server-synced, shader-independent vanilla fallback plus Iris enhanced atmosphere).

| Chapter / Zone | `s` Range | Time of Day (MC ticks) | Weather | Fog Color (RGB Hex) & Near/Far | Key Lighting Mood |
|---|---|---|---|---|---|
| Ch 1 — Depot | `0–320` | `13000` (stormy dusk) | Rain + light thunder | `#3A4248` (`18m–95m`) | Flickering warm amber emergency lamps, cold rainy skylight |
| Ch 2 — Dead City | `320–1170` | `11800` (smoggy late afternoon) | Dry ash haze | `#5C5349` (`24m–130m`) | Orange building fires, electrical sparks, dusty gray skyline |
| Ch 3 — Dark Forest | `1170–2120` | `18000` (pitch midnight) | Light mist / fog | `#0D1518` (`8m–46m`) | Train headlights & red fuel-station beacon dominate darkness |
| Ch 4 — Military Checkpoint 07 | `2120–2800` | `16500` (cold moonlit night) | Clear overcast | `#25303B` (`20m–115m`) | Blue-white moonlight, sweeping red lockdown searchlights |
| Ch 5 — Dead Valley | `2800–4450` | `14200` (storm twilight) | Heavy thunderstorm | `#556136` (`14m–80m` in `toxic_fog_zone`), `#3B342E` outside | Sickly yellow-green acid fog, orange smelter glow, lightning |
| Ch 6 — Evac Facility | `4450–4600` | `21800` (ash-storm pre-dawn) | Heavy ash / thunder | `#2E2422` (`14m–78m`) | Dying red evac beacons, emergency floodlights, tremor dust |
| Ch 7a — Canyon Chase | `4600–5850` | `22300` (stormy pre-dawn) | Thunderstorm | `#32292A` (`20m–120m`) | Flashes of lightning silhouetting the Colossus, glowing green veins |
| Ch 7b — Escape Tunnel | `5850–6280` | `18000` (enclosed dark) | Dry (interior) | `#1A0E0E` (`10m–52m`) | Red pulsing tunnel ribs, collapsing dust, floodlight beams |
| Ch 7c — Sunrise Valley | `6280–6500` | `23400→500` (golden sunrise) | Clear | `#E8B88A` (`45m–220m`) | Warm golden sunrise directly ahead (`+X`, heading `0.0°`) |

---

## 5. `tools/mapkit` Generation Notes

1. **Corridor terrain:** Generate heightmaps smoothly sloping from the ballast bed (surface 0.31 to 0.38 below the rail top, see `docs/reference/map-track-bed.md`; 0.55 at most beside a standing train, or nobody can board) out to `±200` blocks. Keep `±4.5` horizontal, `0..+8` vertical strictly clear of solid blocks except declared `RouteBlocker` gates/switches/rockslides/blast doors.
2. **Track cross-section:** Standard ballast bed (`width 7`), wooden/concrete ties every `1` block, dual steel rails (custom `trainart`/`map` block models or baked track mesh), catenary/signal gantries clearing `dy >= 9.0`.
3. **Bridge & viaduct clearance (`S19`, `S24`):** `valley.bridge_zone` spans a `40`-block-deep gorge (`rail Y=74`, gorge floor `Y=34`). Truss beams outside the rail gauge must stay outside `side ±4.5` or below `dy = 0.0`.
4. **Boss lanes (`S21–S25`):** Build `canyon.colossus_lane_right` (`side -36..-12`) and `canyon.colossus_lane_left` (`side +12..+36`) as broad terraced canyon shelves/causeways so the Colossus never clips underground or falls out of view.
5. **Pre-map validation:** `tools/mapkit` must emit an automated geometry check report verifying: `0` clearance violations, `R_min >= 120`, `max |grade| <= 4.0%`, `heading` continuous within `0.1°`, and exact `6501` sample triplets in `main.json`.
