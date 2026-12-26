# The Last Train — Mission Design Specification

Architecture contract: `docs/ARCHITECTURE.md` | Route: `docs/ROUTE_PLAN.md` | Anchors: `docs/ANCHORS.md` | Assets: `docs/ASSETS.md`

This document is the complete, implementation-ready design for all seven chapters. Every map location references an exact anchor from `docs/ANCHORS.md`; every carriage interaction references exact part IDs below; every sound/radio/music/FX/item/creature ID matches `docs/ASSETS.md`.

---

## 1. Master Pacing & Distance Budget (60.0 Minutes)

Train speed facts: **Damaged** (Ch 1–4) = `7.0 b/s` cruise (`3–5 b/s` creep/sputter); **Upgraded** (Ch 5–7, after `0/mount_engine`) = `10.0 b/s` cruise; **Emergency Boost** (after `1/mount_booster`) = `13.0 b/s` (`12 s` duration, `25 s` cooldown, raises engine heat). Route `s = 0..6500` (`6.50 km`); traveled `s = 90..6470` (`6,380` blocks).

| Ch | Title | `s` Range | Dist (m) | Avg Speed | Transit (min) | Stop / Action (min) | Target (min) | Expected 4P Range |
|---|---|---|---:|---:|---:|---:|---:|---:|
| 1 | The Last Survivors | `90→320` | 230 | ~3.8 b/s | 1.00 | 6.00 | **7.0** | 6.0–8.0 |
| 2 | Into the Dead City | `320→1170` | 850 | ~6.4 b/s | 2.20 | 6.80 | **9.0** | 8.0–10.0 |
| 3 | The Dark Forest | `1170→2120` | 950 | ~5.3 b/s | 3.00 | 7.00 | **10.0** | 9.0–11.0 |
| 4 | Military Checkpoint 07 | `2120→2800` | 680 | ~8.1 b/s | 1.40 | 9.60 | **11.0** | 10.0–12.0 |
| 5 | The Dead Valley | `2800→4450` | 1,650 | ~5.5 b/s (climb/horde) | 5.00 | 5.00 | **10.0** | 9.0–11.0 |
| 6 | There Is No Rescue | `4450→4600` | 150 | ~3.8 b/s (arrive/launch) | 0.65 | 5.35 | **6.0** | 5.5–6.5 |
| 7 | The Final Ride | `4600→6470` | 1,870 | ~7.6 b/s (chase/coast) | 7.00* | — | **7.0** | 6.5–7.5 |
| **Total** | | **`90→6470`** | **6,380** | | **20.25** | **39.75** | **60.0** | **55.0–65.0** |

*\*Chapter 7 breaks down into `5.05 min` active moving boss chase & tunnel collapse (`4600→6280`) + `1.95 min` sunrise coast & epilogue overlook (`6280→6470`).*

---

## 2. Shared Carriage Part IDs & Global Anti-Softlock Rules

### Carriage Part IDs (match `carriages/<id>.json`)
- **Controls & systems (21):** `0/throttle`, `0/brake`, `0/ebrake`, `0/ignition`, `0/boost`, `0/horn`, `0/headlights`, `0/battery_slot`, `0/fuel_port`, `0/coolant_port`, `0/engine_panel`, `1/fuse_box`, `1/fuel_line`, `1/cooling_manifold`, `1/door_left`, `1/door_right`, `2/supply_locker`, `2/door_left`, `2/door_right`, `3/turret_mount`, `3/rear_gate`.
- **Upgrade mounts (11):** `0/mount_plow`, `0/mount_engine`, `0/mount_floodlights`, `1/mount_cooling`, `1/mount_booster`, `1/mount_fueltank`, `2/mount_armor`, `2/mount_windows`, `2/mount_storage`, `3/mount_roofcage`, `3/mount_turret`.

### Global Anti-Softlock & Recovery Rules (No Beat May Permanently Block Progress)
1. **Mission Item Protection (`MissionItemTracker`):** Key items (`heavy_battery`, `fuel_canister`, `spare_fuse`, `upgrade_kit_*`) cannot burn, despawn, or fall out of the world. If dropped outside reach for `>10 s`, destroyed, or carried by a disconnected player for `>20 s`, the tracker respawns a fresh copy at its source anchor (or `2/supply_locker` once the train has passed it) and posts a subtle HUD hint.
2. **Straggler Recovery:** When the train moves `>80` blocks ahead of a living/downed player for `15 s` continuously (or when a player reconnects during transit), the server safely places them on Carriage 3's rear deck (`3/rear_gate`) with a brief radio static fade (`fx.camera_shake` off).
3. **Team-Wipe Checkpoint Restore:** Downed players crawl and can be revived with a `3 s` hold (no permanent death). Only if **all** connected players are downed simultaneously does the game display a `4 s` blackout card and atomically restore the latest chapter checkpoint via `CheckpointParticipant` + `WorldJournal` rollback.
4. **Out-of-Order Completion:** Every objective listens continuously for its completion condition starting at chapter load. If players complete a later step early (e.g., looting `military.supply_bunker` or grabbing fuel before the prompt appears), it marks silently complete and skips ahead without stalling.
5. **Director Emergency Resupply:** If all 4 players lack ammo/fuel/coolant/repair kits needed for an active gate for `75 s`, the Dynamic Game Director restocks `2/supply_locker` with the minimum required items and plays a brief radio ping (`radio.squelch`).
6. **Hard Fallback Timers on Boss/Siege Beats:** Every timed holdout or grapple drag has an automatic upper-bound release (e.g., Colossus releases grapple after `45 s` with minor hull damage if weak point is still up) so even panicked or under-equipped crews finish the sequence cleanly.

---

## 3. Mission JSON Action & Condition Vocabulary

Used in `src/main/resources/data/lasttrain/lasttrain/chapters/ch01.json..ch07.json` (`ARCHITECTURE.md` §4):

| Kind | ID | Parameters / Behavior |
|---|---|---|
| Action | `chapter_card` | `{title, subtitle, duration_s}` — displays cinematic chapter intro card |
| Action | `set_blocker` / `clear_blocker` | `{anchor}` — engages/releases `RouteBlocker` at gate/switch/rockslide/blast door anchor |
| Action | `spawn_wave` | `{anchor, mob, count, cap, target}` — spawns bounded creatures toward player/train |
| Action | `spawn_boss` | `{anchor, boss_id, lane_anchors}` — spawns Brute or Colossus |
| Action | `play_radio` | `{sound_id, speaker, subtitle_key}` — plays `radio.*` transmission + subtitle |
| Action | `play_fx` | `{fx_id, anchor, params}` — calls `Fx.play(...)` server→client |
| Action | `set_music` | `{state}` — crossfades `music.exploration|suspense|combat|chase|boss|ending` |
| Action | `set_weather` | `{time, weather, fog_rgb, near, far}` — transitions chapter atmosphere |
| Action | `trigger_collapse` | `{zone_anchor, pattern, delay_s}` — scripted `WorldJournal` collapse inside declared box |
| Action | `train_event` | `{type, value}` — `set_speed_cap`, `damage_part`, `leak_fuel`, `overheat`, `force_stop`, `grant_boost` |
| Action | `give_supply` | `{anchor_or_part, items[]}` — refills station crate or `2/supply_locker` |
| Action | `save_checkpoint` | `{id, anchor}` — atomic `CheckpointParticipant` + `WorldJournal` snapshot |
| Condition | `player_in_box` | `{anchor, count}` — at least `count` players inside anchor box |
| Condition | `train_past_s` | `{s}` — locomotive front `>= s` |
| Condition | `train_stopped_at` | `{anchor, tol}` — train speed `<= 0.1 b/s` within `tol` blocks of anchor |
| Condition | `part_state` | `{part, state}` — carriage part matches `installed|repaired|on|open|fueled|cool` |
| Condition | `interact_done` | `{anchor, id}` — player finished pressing/holding world interactable |
| Condition | `entity_dead` | `{tag}` — named boss/wave tag eliminated |
| Condition | `all_of` / `any_of` | `{conditions[]}` — boolean combinators |

---

## 4. Chapter 1 — The Last Survivors

- **Target Minutes:** `7.0 min` (`6.0 min` depot setup & defense + `1.0 min` boarding/yard departure)
- **Chapter Card:** `CHAPTER I — THE LAST SURVIVORS` / *"Bay 2 • Emergency Broadcast Active"*
- **Atmosphere:** Stormy overcast dusk (`time=13000`), rain, flickering amber lamps, fog `#3A4248`.
- **Checkpoint:** `cp_ch1_start` at `depot.train_start` (`s=90.0`, engine off, battery missing, fuel `5%`, `depot.rail_gate` closed; basic civilian clothing, empty weapon slots).

### Beats in Order
1. **B1 — Awakening (0:00–0:45):** Players spawn in `depot.spawn_room`. `chapter_card` fades in, `music.suspense`, rain strikes roof. Static bursts at `depot.radio_console` play `radio.ch1_wake` (*"Final evacuation convoy departs Military Extraction in sixty minutes..."*). Players descend mezzanine stairs overlooking the rusted locomotive in Bay 2.
2. **B2 — Gear & Train Assessment (0:45–1:45):** Players inspect the train at `depot.train_start` and loot tools from `depot.tool_bench`. Short radio cue `radio.ch1_status` explains missing battery and empty fuel tank.
3. **B3 — Salvage Battery & Fuel (1:45–3:30):** Team splits: fetch `heavy_battery` from `depot.battery_shelf` into `0/battery_slot`, and `fuel_canister` ×2 from `depot.fuel_cage` into `0/fuel_port`. Optional peek at `depot.locker_medbay` supplies.
4. **B4 — Engine Ignition & Breach (3:30–5:30):** Players toggle `0/ignition`. Diesel roars (`train.engine_start`, `fx.exhaust_smoke`, `fx.engine_sparks`), headlights flicker on, and engine noise triggers `music.combat` + breach alarms! Infected smash through `depot.spawn_breach_west` and `depot.spawn_breach_east`. Players decide whether to grab `depot.locker_medbay` or go straight to `depot.gate_control`.
5. **B5 — Gate Open & Moving Boarding (5:30–6:30):** Pulling `depot.gate_control` raises `depot.rail_gate` (10 s noisy motor roll). Driver pushes `0/throttle` to `4 b/s` creep while stragglers sprint alongside and vault aboard `1/door_left` / `2/door_right` / `3/rear_gate` as `depot.spawn_yard_chase` Infected pursue. `radio.ch1_depart` fires.
6. **B6 — Departure Into Dusk (6:30–7:00):** Train accelerates to `7.0 b/s` through curved exit yard (`S02`), rain whipping past windows, crossing `depot.exit_trigger` (`s=320`).

### Objectives

| ID | On-Screen Text | What Players Physically Do | Completion Condition | If Ignored | If Done Out of Order |
|---|---|---|---|---|---|
| `ch1_radio` | *Check the emergency radio* | Interact with `depot.radio_console` in mezzanine | `interact_done(depot.radio_console)` OR any player leaves `depot.spawn_room` | Auto-plays `radio.ch1_wake` once players exit `depot.spawn_room` | Skipped silently if players jump straight down |
| `ch1_find_train` | *Locate the diesel locomotive* | Walk down into Bay 2 beside `depot.train_start` | `player_in_box` near train OR `0/battery_slot` touched | Guidance marker stays on locomotive | Completes immediately upon battery/fuel interact |
| `ch1_battery` | *Install battery in locomotive* | Carry `heavy_battery` from `depot.battery_shelf` and hold-interact `0/battery_slot` (3 s) | `part_state(0/battery_slot, installed)` | Gate remains locked; radio reminder after 90 s | Accepted before `ch1_find_train` completes |
| `ch1_fuel` | *Refuel the locomotive (0/2)* | Carry 2× `fuel_canister` from `depot.fuel_cage` and hold-interact `0/fuel_port` (2.5 s each) | `part_state(0/fuel_port, fueled)` | Ignition coughs and warns *"LOW FUEL"* | Fuel accepted before battery installed |
| `ch1_ignite` | *Start the engine* | Flip `0/ignition` switch inside cab | `part_state(0/ignition, on)` | Depot stays quiet; soft ping pulses cab icon | Requires both battery + fuel; early click plays cough SFX + hint |
| `ch1_gate` | *Open Bay 2 railway gate* | Hold lever at `depot.gate_control` (2 s) to clear `depot.rail_gate` | `interact_done(depot.gate_control)` | Train stops safely at `s=110` gate bumper | If pulled early before ignition, gate stays open & wave spawns at ignition |
| `ch1_depart` | *Board the train & leave the depot* | Board any carriage, release `0/brake`, advance `0/throttle`, cross `depot.exit_trigger` | `train_past_s(320)` | Crew fights infinite trickle capped at 8 until they depart | Auto-teleports stragglers onto `3/rear_gate` if `>80 m` behind |

### Encounters
- **On `0/ignition`:** `6` `infected` (`depot_worker` ×4, `civilian` ×2) from `depot.spawn_breach_west` (`cap=8`).
- **12 s after ignition:** `8` `infected` (`depot_worker` ×4, `civilian` ×4) from `depot.spawn_breach_east` (`cap=10`).
- **On `depot.gate_control` open:** `6` `infected` from `depot.spawn_yard_chase` chasing departing train; despawn once train clears `s=320`.

### Train Events
- Starts dead (`0/ignition=off`, `0/battery_slot=empty`, `fuel=5%`, `speed_cap=7.0`).
- First ignition triggers exhaust plume + sparks (`fx.exhaust_smoke`, `fx.engine_sparks`, `train.engine_start`).
- `depot.rail_gate` acts as physical `RouteBlocker` at `s=110` until raised.
- Auto-door boarding: `1/door_left`, `2/door_right`, and `3/rear_gate` unlock open during `B5`.

### Supplies Placed
- `depot.tool_bench`: `heavy_wrench` ×2, `crowbar` ×2, `improvised_pipe` ×2, `flashlight` ×4, `handheld_radio` ×1, `repair_kit` ×2.
- `depot.battery_shelf`: `heavy_battery` ×1 (tracked/respawnable).
- `depot.fuel_cage`: `fuel_canister` ×3 (only 2 required; 1 spare).
- `depot.locker_medbay` *(optional risk-reward)*: `pistol` ×1, `ammo_pistol` ×3 (36 rounds), `medical_kit` ×3, `emergency_flare` ×4.

### The Choice Players Make
- **Immediate Gate Escape vs. Medbay Locker Detour:** Once the engine roars and Infected breach both flanks, the team chooses whether to run straight to `depot.gate_control` and roll out early (saving HP and ammo) OR send 1–2 players deep to `depot.locker_medbay` for the starter `pistol`, medkits, and flares while teammates hold the doorway. Neither choice blocks departure.

### Moments Designed for Camera
- `depot.cam_intro_pan`: Opening slow pan over rain-slicked depot bay, flickering amber tubes, glowing radio window, and rusted diesel silhouette (FOV 55).
- `depot.cam_departure`: Trackside low hero angle as the steel gate grinds up, headlights pierce storm fog, and crew leaps aboard Carriage 3 while Infected tumble behind (suggest 0.5× slow-mo).

---

## 5. Chapter 2 — Into the Dead City

- **Target Minutes:** `9.0 min` (`2.2 min` urban transit + `6.8 min` switch yard siege & tower run)
- **Chapter Card:** `CHAPTER II — INTO THE DEAD CITY` / *"Downtown Rail Corridor • Signal Fault Ahead"*
- **Atmosphere:** Smoggy amber-gray late afternoon (`time=11800`), ash haze, fog `#5C5349`.
- **Checkpoint:** `cp_ch2_entry` at `city.entry_cp` (`s=400`, moving `7.0 b/s`, `fuel>=60%`, `depot.rail_gate` cleared).

### Beats in Order
1. **B1 — Urban Approach (0:00–1:30):** Crossing `city.entry_cp`, `music.exploration` shifts dark. Train passes flooded highway interchange, burning cars, and `city.rooftop_watchers_a` / `city.rooftop_watchers_b` silhouettes peering down motionless (`alert_scream` echoes).
2. **B2 — Viaduct Spectacle (1:30–2:15):** Entering downtown canyon (`S04`), `city.debris_drop_zone` sheds cracked masonry chunks harmlessly beside the roof (`fx.falling_debris`, `fx.dust_cloud`). Moments later, `city.explosion_building` erupts in a distant orange fireball (`fx.explosion_distant`, `env.explosion_distant`). `radio.ch2_switch` warns of a fouled freight switch ahead.
3. **B3 — Switch Yard Halt (2:15–3:00):** Train decelerates to `city.yard_stop` (`s=820`) short of `city.switch_blocker` (`s=840`). Crew grabs `city.yard_supplies`.
4. **B4 — Maintenance Building & Power Choice (3:00–5:30):** Two scouts enter `city.maint_entrance`, descend to `city.breaker_panel` to restore building power, then pick power routing at `city.power_choice_console`. Simultaneously, train defenders hold off alley/plaza attacks as Infected bash `2/door_left` and trip `1/fuse_box`!
5. **B5 — Signal Tower Lever & Defense (5:30–7:45):** With power routed, at least one player climbs to `city.signal_tower_lever` (opposite side of tracks!) and throws the lever to clear `city.switch_blocker`. Teammates repair `1/fuse_box` and patch `2/door_left`. `radio.ch2_overrun` shouts warnings as wave peaks.
6. **B6 — Boulevard Chase Exit (7:45–9:00):** Crew regroups aboard, rolls past `city.spawn_boulevard_chase` with Runners leaping beside the cars, crosses `city.exit_trigger` (`s=1170`).

### Objectives

| ID | On-Screen Text | What Players Physically Do | Completion Condition | If Ignored | If Done Out of Order |
|---|---|---|---|---|---|
| `ch2_stop_yard` | *Stop at the City Switch Yard* | Brake train near `city.yard_stop` (`s=820`) before `city.switch_blocker` | `train_stopped_at(city.yard_stop, 18)` | Auto-brakes cleanly at `city.switch_blocker` (`s=840`) | N/A |
| `ch2_breaker` | *Restore power in Maintenance Building* | Enter `city.maint_entrance`, hold-interact `city.breaker_panel` (3 s) | `interact_done(city.breaker_panel)` | Signal tower stays dead; subtle amber marker pulses | Can be flipped before train fully finishes stopping |
| `ch2_power_route` | *Route power at console* | Choose **Floodlights** OR **Direct Override** at `city.power_choice_console` | `interact_done(city.power_choice_console)` | Signal lever locked; reminder after 60 s | Direct Override unlocks `city.crane_salvage_cache` immediately |
| `ch2_switch` | *Throw Signal Tower switch lever* | Climb tower and hold `city.signal_tower_lever` (2.5 s) | `interact_done(city.signal_tower_lever)` | `city.switch_blocker` holds train indefinitely | Lever refuses until power routed (plays clunk + hint) |
| `ch2_repair_fuse` | *Replace blown fuse on train* | Install `spare_fuse` into `1/fuse_box` (3 s) | `part_state(1/fuse_box, repaired)` | Train capped at `3.5 b/s` limp mode (still escapable!) | Can install spare fuse before alarm trips |
| `ch2_exit` | *Clear the ruined city* | Depart east past `city.spawn_boulevard_chase` to `city.exit_trigger` | `train_past_s(1170)` | Stragglers auto-teleported to `3/rear_gate` after 15 s | N/A |

### Encounters
- **Spectacle (`s=540–700`):** `6` passive rooftop `infected` (`watch_rooftop`) at `city.rooftop_watchers_a` & `city.rooftop_watchers_b` (despawn behind train).
- **Yard Siege Wave 1 (breaker flipped):** `6` `infected` (`civilian` ×4, `depot_worker` ×2) + `3` `crawler` from `city.spawn_alley_right` (`cap=10`).
- **Yard Siege Wave 2 (power choice):** `4` `infected` + `4` `runner` from `city.spawn_plaza_left` (`cap=12`). *(Direct Override adds +`3` `runner` immediately inside alley.)*
- **Departure Chase (`s=930`):** `6` `runner` from `city.spawn_boulevard_chase` chasing train at `6–7 b/s` (despawn at `s=1170`).

### Train Events
- At breaker flip + 15 s: electrical surge blows `1/fuse_box` (interior lights dim to emergency red; `fx.electrical_arc`) and caps speed to `3.5 b/s` until replaced.
- During Siege Wave 2: Infected bash `2/door_left` open until repaired with `heavy_wrench` or `repair_kit`.
- `city.switch_blocker` at `s=840` clears via animated switch clang once `city.signal_tower_lever` completes.

### Supplies Placed
- `city.yard_supplies`: `spare_fuse` ×2 (tracked), `medical_kit` ×3, `repair_kit` ×2, `ammo_pistol` ×4, `emergency_flare` ×4.
- `city.crane_salvage_cache` *(unlocked by Direct Override choice)*: `shotgun` ×1, `ammo_shotgun` ×3 (24 shells), `repair_kit` ×1.

### The Choice Players Make
- **Yard Floodlights vs. Direct Override + Crane Bay (`city.power_choice_console`):**
  - *Option A — Yard Floodlights + Switch:* Illuminates the entire switch yard brightly (high visibility, safer tower run), runs a standard 45 s defense before switch energizes.
  - *Option B — Direct Override + Crane Bay Unlock:* Cuts exterior yard lights into moody darkness and triggers +3 bonus Runners from `city.spawn_alley_right`, **but** energizes the switch faster (`15 s`) and pops open `city.crane_salvage_cache` containing the **Shotgun** + shells.

### Moments Designed for Camera
- `city.cam_viaduct`: Wide skyline shot as the locomotive curves between leaning twin skyscrapers with rooftop silhouettes, falling masonry dust, and the distant tower explosion.
- `city.cam_yard_defense`: Elevated cross-track angle framing half the team racing between Maintenance Building and Signal Tower while train defenders trade fire from roof and windows.

---

## 6. Chapter 3 — The Dark Forest

- **Target Minutes:** `10.0 min` (`3.0 min` forest crawl & stall/escape + `7.0 min` Stalker fuel hunt)
- **Chapter Card:** `CHAPTER III — THE DARK FOREST` / *"Timber Sector 4 • Fuel Pressure Dropping"*
- **Atmosphere:** Pitch midnight (`time=18000`), thick low fog `#0D1518` (`8m–46m`), headlight beams dominant.
- **Checkpoint:** `cp_ch3_entry` at `forest.entry_cp` (`s=1240`, moving `7.0 b/s`, `1/fuse_box` repaired).

### Beats in Order
1. **B1 — Into Pitch Black (0:00–1:45):** Crossing `forest.entry_cp`, city glow dies behind tall black pines. `music.suspense` enters low bowed drones. At `forest.stalker_glimpse_a` and `forest.stalker_glimpse_b`, the locomotive headlights catch **The Stalker** standing motionless between trunks — looking straight at it makes it slip silently into the dark (`retreat_vanish`)!
2. **B2 — Fuel Leak & Stall (1:45–2:30):** `1/fuel_line` ruptures (`train_event(leak_fuel)`), gauge drops rapidly, engine sputters (`7→4 b/s`) and dies softly right beside the rusted canopy at `forest.fuel_station_stop` (`s=1720`). `radio.ch3_stall` fires through crackling static.
3. **B3 — The Hunt Begins (2:30–4:00):** Players step into the fog (`forest.stalker_prowl_zone`). One engineer seals `1/fuel_line` while scouts assess the fuel choice: 3 quiet hand-canisters scattered across the clearing vs. 1 loud high-octane tanker siphon. The Stalker patrols from `forest.stalker_spawn_north` and `forest.stalker_spawn_south`, emitting misleading radio clicks and distant branch snaps (`mimic_call`).
4. **B4 — Fuel Recovery Choice (4:00–7:30):** Team executes **Quiet Hand-Canisters** (`forest.fuel_can_forecourt`, `forest.fuel_can_shed`, `forest.fuel_can_cabin`) **OR** **Tanker Siphon** (`forest.tanker_pump` + 25 s ambush defense from `forest.spawn_woods_ambush`). Shining a `flashlight` or tossing an `emergency_flare` causes The Stalker to `flinch_light` and retreat briefly — creating tense, jump-scare-fair moments without constant noise!
5. **B5 — Restart & Escape (7:30–10:00):** Pour fuel into `0/fuel_port`, hit `0/ignition`. Headlights flare back on, forcing The Stalker back into the pines as the train climbs the fog-shrouded timber trestle (`S10`) to `forest.exit_trigger` (`s=2120`). `radio.ch3_military` picks up a faint automated Military Checkpoint beacon ahead.

### Objectives

| ID | On-Screen Text | What Players Physically Do | Completion Condition | If Ignored | If Done Out of Order |
|---|---|---|---|---|---|
| `ch3_seal_leak` | *Seal ruptured fuel line* | Hold `heavy_wrench` / `repair_kit` on `1/fuel_line` (4 s) | `part_state(1/fuel_line, repaired)` | Refueled diesel drains back to 10% floor (never softlocks, prompts hint) | Can be repaired immediately before stopping |
| `ch3_get_fuel` | *Recover emergency fuel (0/3)* | Retrieve 3× `fuel_canister` (`forecourt`, `shed`, `cabin`) **OR** hold `forest.tanker_pump` (25 s) | `part_state(0/fuel_port, fueled)` | `forest.reserve_fuel_box` unlocks after 4 min inactivity | Either method counts into the same `0/3` counter |
| `ch3_restart` | *Restart locomotive & escape* | Hit `0/ignition` inside cab and roll to `forest.exit_trigger` | `train_past_s(2120)` | Stalker keeps prowling until departure | N/A |

### Encounters
- **Glimpses (moving, non-hostile):** `1` `stalker` scripted appearance at `forest.stalker_glimpse_a` and `forest.stalker_glimpse_b` (despawns when directly looked at for `0.6 s` or train passes).
- **Fuel Station Hunt:** `1` **The Stalker** (`cap=1`) active inside `forest.stalker_prowl_zone`, cycling between `forest.stalker_spawn_north` and `forest.stalker_spawn_south`. Attacks only isolated players (`>12 m` from teammates) or players standing in unlit areas; `flinch_light` retreats for `18 s` when hit by flare or sustained flashlight beam.
- **If Tanker Siphon chosen:** `8` `infected` + `3` `crawler` from `forest.spawn_woods_ambush` (`cap=12`) plus forced Stalker aggressive lunge until pump finishes or train departs.

### Train Events
- `s=1350`: `train_event(leak_fuel)` opens `1/fuel_line` with spraying smoke/particles; caps speed `4.0 b/s`.
- `s=1720`: Engine cuts out cleanly (`force_stop`), headlights dim to battery reserve amber, `0/headlights` flickers.
- If `forest.tanker_pump` finishes, train gains persistent **+15% fuel efficiency** modifier for Ch 4–7.

### Supplies Placed
- `forest.fuel_can_forecourt`: `fuel_canister` ×1, `emergency_flare` ×2.
- `forest.fuel_can_shed`: `fuel_canister` ×1, `coolant_canister` ×2, `repair_kit` ×1.
- `forest.fuel_can_cabin`: `fuel_canister` ×1, `medical_kit` ×2, `ammo_pistol` ×2.
- `forest.reserve_fuel_box` *(anti-softlock backup)*: `fuel_canister` ×3 (activates if any canister glitches or timer hits 4 min).

### The Choice Players Make
- **Quiet Hand-Canisters vs. High-Octane Tanker Siphon:**
  - *Option A — Quiet Hand-Canisters:* Sweep 3 dark locations (`forecourt`, `shed`, `cabin`) staying grouped with flashlights & flares. Low noise, pure Stalker tension, bonus flares/coolant/medkits.
  - *Option B — High-Octane Tanker Siphon (`forest.tanker_pump`):* Fills all 3 fuel units in one loud `25 s` hold right in the open clearing — grants **+15% fuel efficiency** for the rest of the run, but erupts with a full Stalker + woods ambush (`8` Infected, `3` Crawlers).

### Moments Designed for Camera
- `forest.cam_headlights`: Low trackside shot watching twin warm cones slice through midnight fog and catch The Stalker standing straight as a tree trunk before vanishing.
- `forest.cam_station_fog`: High eerie establishing shot of the stalled train bathing in red canopy beacon light while tiny flashlight beams sweep between black pines.

---

## 7. Chapter 4 — Military Checkpoint 07

- **Target Minutes:** `11.0 min` (`1.4 min` approach/exit + `9.6 min` armory, lab generator, Brute boss & upgrade montage)
- **Chapter Card:** `CHAPTER IV — MILITARY CHECKPOINT 07` / *"Fortified Perimeter • Automated Lockdown"*
- **Atmosphere:** Cold moonlit night (`time=16500`), fog `#25303B`, sweeping red lockdown searchlights.
- **Checkpoint:** `cp_ch4_entry` at `military.entry_cp` (`s=2190`, moving `7.0 b/s`).

### Beats in Order
1. **B1 — Checkpoint Arrival (0:00–1:00):** Passing tank wrecks and dragon's teeth, train halts directly under `military.upgrade_gantry` at `military.checkpoint_stop` (`s=2400`) short of `military.blast_gate` (`s=2420`). `radio.ch4_checkpoint` plays an automated military greeting distorted by static.
2. **B2 — Armory & Underground Lab (1:00–2:30):** Team loots `military.armory_rack` (assault rifle, ammo, tactical armor vests), then descends `military.lab_entrance` into the cold fluorescent subterranean wing.
3. **B3 — Generator & Containment Failure (2:30–3:15):** Flipping `military.generator_switch` restores base power — immediately unlocking `military.supply_bunker` above **AND** shattering `military.brute_containment` glass! `music.boss` slams in; alarms flash red (`env.alarm_military`). **The Brute** charges into `military.brute_arena` alongside lab Infected.
4. **B4 — Brute Encounter Choice (3:15–6:30):** Crew fights The Brute across destructible concrete pillars (`military.brute_arena`), cracking its 3 destructible armor plates (`armor_left`, `armor_right`, `armor_chest`) with shotgun/rifle/grenade-free concentrated fire. Players choose: **Defeat the Brute** (unlocks `military.lab_vault` Fortress Kit!) **OR** run back upstairs, bolt on core upgrades from `military.supply_bunker`, and hit `military.gate_override` to flee under fire!
5. **B5 — Train Upgrade Montage (6:30–9:45):** Under the bright work lamps of `military.upgrade_gantry`, players carry upgrade kits and physically weld them onto carriage attachment points (sparks via `fx.weld_install`, metallic clanks `train.upgrade_install`). Locomotive visibly transforms from rusty wreck to armored war-train!
6. **B6 — Breakthrough (9:45–11:00):** Open `military.blast_gate`, test the upgraded `10.0 b/s` engine (`0/mount_engine`), accelerate past breached watchtowers to `military.exit_trigger` (`s=2800`). `radio.ch4_evac_warning` crackles with dread: *"Evacuation status... unconfirmed..."*

### Objectives

| ID | On-Screen Text | What Players Physically Do | Completion Condition | If Ignored | If Done Out of Order |
|---|---|---|---|---|---|
| `ch4_armory` | *Loot Checkpoint armory* *(optional)* | Interact `military.armory_rack` | `interact_done(military.armory_rack)` | Optional bonus; lab generator still reachable | Completed whenever opened |
| `ch4_generator` | *Start underground generator* | Descend `military.lab_entrance`, hold `military.generator_switch` (3 s) | `interact_done(military.generator_switch)` | `military.supply_bunker` & gate stay locked | N/A |
| `ch4_brute` | *Defeat the Brute OR Override Gate* | Kill Brute in `military.brute_arena` (opens `military.lab_vault`) **OR** hit `military.gate_override` | `any_of(entity_dead(brute), interact_done(military.gate_override))` | Brute pursues only inside `military.brute_arena` | Core upgrades still accessible either way |
| `ch4_core_upgrades` | *Install core train upgrades (0/5)* | Weld kits from `military.supply_bunker` onto `0/mount_engine`, `3/mount_turret`, `1/mount_booster`, `0/mount_plow`, `2/mount_armor` | All 5 mounts installed *(or `military.gate_override` forced after engine installed)* | Gate opens after engine alone as emergency safeguard | Can install in any order |
| `ch4_open_gate` | *Open quarantine blast gate & depart* | Trigger `military.gate_override` to raise `military.blast_gate`, cross `military.exit_trigger` | `train_past_s(2800)` | Safe to stay welding extra Fortress Kit upgrades | If opened early, train leaves once crew boards |

### Encounters
- **Containment Failure (`military.generator_switch`):**
  - `1` **The Brute** spawned at `military.brute_containment` (patrols/charges inside `military.brute_arena`; `3` destructible armor plates; telegraphed `charge_telegraph` before smashing pillars via `WorldJournal`).
  - `6` `infected` (`hazmat` ×4, `depot_worker` ×2) + `4` `crawler` from `military.spawn_lab_infected` (`cap=10`).
- **If Escape-Under-Fire chosen:** Brute breaks up ramp to the upper yard as `military.blast_gate` lifts slowly (12 s), threatening the last player boarding `3/rear_gate`.

### Train Events
- `military.checkpoint_stop` aligns all 4 carriages flush beneath `military.upgrade_gantry`.
- Installing `0/mount_engine` raises cruise speed **`7.0 b/s → 10.0 b/s`**.
- Installing `1/mount_booster` unlocks **`0/boost` (`13.0 b/s`, `12 s` burst / `25 s` cooldown)**.
- Installing `3/mount_turret` enables the mounted defensive weapon on Carriage 3.
- Optional `military.lab_vault` Fortress Kit unlocks: `1/mount_cooling` (+40% heat dissipation), `2/mount_windows` (bars block Crawler entry), `3/mount_roofcage` (protects roof crew), `0/mount_floodlights` (blinds Stalker/lights valley fog), plus `1/mount_fueltank` / `2/mount_storage` bonus slots if installed.

### Supplies Placed
- `military.armory_rack`: `assault_rifle` ×2, `ammo_rifle` ×6, `tactical_armor_vest` ×4, `medical_kit` ×4.
- `military.supply_bunker` *(core 5 kits + ammo)*: `upgrade_kit_engine`, `upgrade_kit_turret`, `upgrade_kit_booster`, `upgrade_kit_plow`, `upgrade_kit_armor`, `ammo_turret` ×3 (300 rds), `coolant_canister` ×3, `repair_kit` ×4, `fuel_canister` ×2.
- `military.lab_vault` *(Brute kill reward)*: `upgrade_kit_cooling`, `upgrade_kit_windows`, `upgrade_kit_roofcage`, `upgrade_kit_floodlights`, `upgrade_kit_fueltank`, `upgrade_kit_storage`, `ammo_rifle` ×4, `ammo_shotgun` ×3, `medical_kit` ×3.

### The Choice Players Make
- **Defeat the Brute vs. Emergency Gate Override & Escape Under Fire:**
  - *Option A — Kill the Brute:* Higher risk & ammo cost inside the destructible lab arena, **but** opens `military.lab_vault` containing the full **Fortress Upgrade Kit** (cooling, window bars, roof cages, floodlights, fuel tank, extra storage) plus heavy ammo.
  - *Option B — Grab Core 5 & Override Gate:* Skip the boss fight, install only the mandatory core kits from `military.supply_bunker`, slap `military.gate_override`, and sprint aboard while the Brute slams the yard behind the closing gate.

### Moments Designed for Camera
- `military.cam_brute_breach`: Low ramp angle framing red strobe lights, shattering bio-containment glass, and The Brute roaring straight toward the camera.
- `military.cam_upgrade_montage`: Iconic 3/4 wide shot of the yellow Upgrade Gantry lighting up the four carriages in a shower of blue-white welding sparks (`fx.weld_install`).

---

## 8. Chapter 5 — The Dead Valley

- **Target Minutes:** `10.0 min` (`5.0 min` moving valley hazards, horde & collapsing bridge + `5.0 min` smelter overheat & rockslide stop)
- **Chapter Card:** `CHAPTER V — THE DEAD VALLEY` / *"Industrial Sector 9 • Toxic Storm Front"*
- **Atmosphere:** Heavy thunderstorm (`time=14200`), sickly yellow-green fog `#556136` inside `valley.toxic_fog_zone`.
- **Checkpoint:** `cp_ch5_entry` at `valley.entry_cp` (`s=2880`, moving `10.0 b/s`, core 5 upgrades assumed present or auto-applied).

### Beats in Order
1. **B1 — Toxic Basin & Gantry Drops (0:00–1:45):** Train drops off the rim into glowing orange smokestacks and acid fog (`valley.toxic_fog_zone`). Exterior exposure ticks gentle toxic damage (masked inside intact carriages). Crawlers drop onto the roofs from `valley.gantry_spawn_a`, then Runners/Infected leap off `valley.gantry_spawn_b`.
2. **B2 — Smelter Climb & Overheat Halt (1:45–2:45):** Climbing the `3.33%` curve (`S16`), engine temperature redlines (`1/cooling_manifold` blows steam `fx.steam_vent`) right before an ore rockslide forces a halt at `valley.smelter_stop` (`s=3660`) ahead of `valley.rockslide_blocker`.
3. **B3 — Rockslide Choice & Resupply (2:45–5:45):** Crew grabs `valley.smelter_supplies`, dumps `coolant_canister` into `0/coolant_port` / repairs `1/cooling_manifold`, then chooses: **Winch Clear (`valley.crane_winch_panel`)** OR **Blast & Plow Ram (`valley.rockslide_charge`)**.
4. **B4 — The Moving Horde (5:45–8:00):** Clearing the rockslide unleashes a massive 360° horde across `valley.horde_lane_left` and `valley.horde_lane_right` while rolling past exploding petrochemical tanks and lightning strikes. Boulders tumble inside `valley.rockfall_zone`! Turret gunner, roof defenders, and cabin engineer juggle repairs and heat simultaneously (`music.chase`).
5. **B5 — The Collapsing Gorge Bridge (8:00–10:00):** Crossing `valley.bridge_trigger` (`s=4130`) arms **4 sequential collapsing truss spans** inside `valley.bridge_zone` (`s=4140..4360`). Spans groan and drop into the 40 m gorge seconds behind Carriage 3! Driver punches `0/boost` (`13 b/s`) as `radio.ch5_bridge` cuts out mid-scream. Train coasts toward `valley.exit_trigger` (`s=4450`).

### Objectives

| ID | On-Screen Text | What Players Physically Do | Completion Condition | If Ignored | If Done Out of Order |
|---|---|---|---|---|---|
| `ch5_cool_engine` | *Cool & repair engine manifold* | Repair `1/cooling_manifold` + pour `coolant_canister` in `0/coolant_port` | `part_state(1/cooling_manifold, repaired)` | Train caps at `5.0 b/s` limp speed (still clears bridge if pushed immediately!) | Can cool while rolling uphill |
| `ch5_clear_slide` | *Clear rockslide ahead* | Hold `valley.crane_winch_panel` (35 s) **OR** plant `valley.rockslide_charge` (10 s) & ram | `interact_done(valley.crane_winch_panel)` OR `interact_done(valley.rockslide_charge)` | Rockslide holds train safely at `s=3680` | Either option immediately clears `valley.rockslide_blocker` |
| `ch5_survive_horde` | *Keep the train moving!* | Hold speed through `S18`, defend windows/roof/turret past `valley.rockfall_zone` | `train_past_s(4120)` | Speed never falls below `3.5 b/s` auto-torque floor | N/A |
| `ch5_cross_bridge` | *Cross the Gorge Bridge!* | Full throttle / Boost across `valley.bridge_zone` before spans drop | `train_past_s(4450)` | Spans always collapse *behind* Carriage 3 unless train stops completely (re-teleports on wipe) | N/A |

### Encounters
- **Gantry Drops (`S15–S16`):** `4` `crawler` at `valley.gantry_spawn_a`; `4` `runner` + `2` `infected` (`hazmat`) at `valley.gantry_spawn_b`.
- **Rockslide & Moving Horde (`valley.horde_lane_left` & `valley.horde_lane_right`):** Total `14` `infected`, `8` `runner`, `6` `crawler` spawned in paced waves (`cap=14` active simultaneously for TPS stability) chasing alongside the moving consist.
- **Bridge Crossing:** Horde despawns/stops at the canyon cliff edge behind `valley.bridge_trigger` (`s=4130`); focus shifts purely to bridge collapse cinematic.

### Train Events
- `s=3450`: Engine overheat event (`train_event(overheat)`), steam plume on `1/cooling_manifold`, speed caps to `5.0 b/s` until cooled.
- `valley.rockfall_zone` (`s=3920..4040`): 4 scripted falling rock impacts (`WorldJournal`), minor `1/door_right` damage if struck.
- `valley.bridge_zone` (`s=4140..4360`): 4 steel truss spans (`55 m` each) drop `2.5 s` after rear carriage passes each span's trigger line (`fx.dust_cloud`, `fx.falling_debris`, `env.bridge_collapse`).

### Supplies Placed
- `valley.smelter_supplies`: `coolant_canister` ×4, `repair_kit` ×4, `ammo_turret` ×4 (400 rds), `ammo_rifle` ×4, `ammo_shotgun` ×3, `medical_kit` ×4, `emergency_flare` ×4.

### The Choice Players Make
- **Winch Clear via Crane Catwalk vs. Blast & Plow Ram:**
  - *Option A — Winch Clear (`valley.crane_winch_panel`):* Climb the catwalk and hold a 35 s elevated defense while the crane lifts the boulder aside. Preserves full locomotive armor integrity (`0%` hull loss).
  - *Option B — Blast & Plow Ram (`valley.rockslide_charge`):* Plant a 10 s charge right at track level, blow the debris apart, and ram through with the front plow — skips straight to the chase faster, **but** draws an instant loud wave (+4 Runners) and costs `15%` locomotive hull integrity.

### Moments Designed for Camera
- `valley.cam_horde_chase`: Iconic lateral tracking shot at full speed — burning refinery stacks, lightning flash, turret tracer fire, toxic green haze, and horde runners leaping onto Carriage 2 & 3.
- `valley.cam_bridge_collapse`: Low wide gorge angle catching the locomotive surging toward camera while massive steel bridge trusses shear off and plunge 40 m behind Carriage 3 (prime slow-mo shot).

---

## 9. Chapter 6 — There Is No Rescue

- **Target Minutes:** `6.0 min` (`0.65 min` arrival/launch + `5.35 min` wrecked terminal, 3-system activation & Colossus reveal)
- **Chapter Card:** `CHAPTER VI — THERE IS NO RESCUE` / *"Evacuation Terminal • Signal Lost"*
- **Atmosphere:** Dark ash-storm pre-dawn (`time=21800`), dying red beacons, dust/ash fog `#2E2422`.
- **Checkpoint:** `cp_ch6_entry` at `evac.terminal_stop` (`s=4550`, stopped short of `evac.departure_gate` at `s=4585`).

### Beats in Order
1. **B1 — The Shattered Terminal (0:00–1:15):** Train glides silently into the ruined concourse (`evac.terminal_stop`). Twisted boarding bridges, smashed glass, and a downed helicopter smoking in the rain. `music.suspense` holds near-silence. Approaching `evac.wrecked_heli_radio` plays `radio.ch6_no_rescue` (*"Evacuation aborted... containment lost... something woke up beneath the hangar... take the mountain emergency tunnel!"*).
2. **B2 — Three Emergency Systems (1:15–4:15):** Team raids `evac.emergency_cache`, then splits to activate **three** systems in ANY order:
   - `evac.switch_console` (Railway Switch Control — upper gantry)
   - `evac.power_substation` (Tunnel Power — sunken flooded room)
   - `evac.blastdoor_booth` (Blast-Door Mechanism — presents **Overcharge vs. Safe Boot** choice!)
   Activating each system sends deep seismic tremors (`fx.camera_shake`), collapses concrete chunks in `evac.tremor_debris_zone`, and draws Infected/Runners from `evac.spawn_concourse_left` and `evac.spawn_concourse_right`.
3. **B3 — The Awakening (4:15–5:15):** On the 3rd system, `evac.departure_gate` begins grinding open. Suddenly, a deafening bass roar splits the storm (`boss.colossus_roar`, `music.boss`). Behind the terminal wall, **The Colossus** erupts upward from `evac.colossus_reveal` with glowing sickly-green infection veins, knocking searchlights sideways! `radio.ch6_run` screams: *"RUN! GET BACK ON THE TRAIN!"*
4. **B4 — Emergency Launch (5:15–6:00):** Players sprint aboard, slam `0/throttle` forward past `evac.departure_gate` and cross `evac.exit_trigger` (`s=4600`).

### Objectives

| ID | On-Screen Text | What Players Physically Do | Completion Condition | If Ignored | If Done Out of Order |
|---|---|---|---|---|---|
| `ch6_heli_radio` | *Investigate crashed evacuation chopper* | Interact `evac.wrecked_heli_radio` | `interact_done(evac.wrecked_heli_radio)` OR any system started | Auto-plays `radio.ch6_no_rescue` on first system interact | Skipped cleanly if players scatter straight to systems |
| `ch6_switch` | *Activate railway switch (1/3)* | Climb gantry, hold `evac.switch_console` (3 s) | `interact_done(evac.switch_console)` | Departure gate stays closed | Any order (1/3, 2/3, 3/3) |
| `ch6_power` | *Restore tunnel power (2/3)* | Enter sunken room, hold `evac.power_substation` (3 s) | `interact_done(evac.power_substation)` | Departure gate stays closed | Any order |
| `ch6_blastdoor` | *Release departure gate (3/3)* | Interact `evac.blastdoor_booth` (**Overcharge** or **Safe Boot**) | `interact_done(evac.blastdoor_booth)` | Departure gate stays closed | Any order |
| `ch6_escape` | *Board the train & escape!* | Board consist, roll through `evac.departure_gate` to `evac.exit_trigger` | `train_past_s(4600)` | Colossus roars from behind wall without killing stalled team (`>60 s` triggers auto-horn push) | Auto-teleports stragglers onto `3/rear_gate` past `s=4620` |

### Encounters
- **Per-System Waves (1st, 2nd, 3rd system):** Total `10` `infected`, `6` `runner`, `4` `crawler` split across `evac.spawn_concourse_left` and `evac.spawn_concourse_right` (`cap=10`).
- **If Overcharge chosen at `evac.blastdoor_booth`:** `+6` bonus `runner` immediately surge from both arches.
- **Colossus Reveal:** Scripted silhouette rise at `evac.colossus_reveal` (`emerge_hangar`, `roar_shockwave`); does NOT enter combat damage loop until Chapter 7 `canyon.start_cp`.

### Train Events
- Each activated system lights one of three green beacon lamps on the departure gantry (`evac.departure_gate`).
- Every system activation triggers tremor debris inside `evac.tremor_debris_zone` (harmless visual edge drops + camera rumble).
- Overcharge choice grants **+1 free pre-charged `0/boost` charge** entering Chapter 7.

### Supplies Placed
- `evac.emergency_cache`: `ammo_turret` ×5 (500 rds), `ammo_rifle` ×6, `ammo_shotgun` ×4, `ammo_pistol` ×4, `medical_kit` ×6, `coolant_canister` ×4, `repair_kit` ×4, `emergency_flare` ×4.

### The Choice Players Make
- **Overcharge Tunnel Capacitors vs. Safe Sequential Boot (`evac.blastdoor_booth`):**
  - *Option A — Overcharge Capacitors:* Snaps `evac.departure_gate` open instantaneously and grants **+1 immediate `0/boost` charge** at the start of Chapter 7, **but** electrical surge lures +`6` extra Runners into the concourse.
  - *Option B — Safe Sequential Boot:* Clean `25 s` holdout with normal spawn counts, preserving team ammo and HP before the Colossus chase.

### Moments Designed for Camera
- `evac.cam_devastation`: High mournful shot over the ruined concourse, downed chopper blades, scattered stretchers, and quiet idling locomotive.
- `evac.cam_colossus_rise`: Signature thumbnail-grade upward shot as the gigantic asymmetrical Colossus rips upward through the shattered hangar wall, green veins pulsing behind lightning flashes.

---

## 10. Chapter 7 — The Final Ride

- **Target Minutes:** `7.0 min` (`5.05 min` Colossus chase & tunnel collapse + `1.95 min` sunrise coast & epilogue overlook)
- **Chapter Card:** `CHAPTER VII — THE FINAL RIDE` / *"Escape Tunnel 0.6 km • Full Power"*
- **Atmosphere:** Stormy pre-dawn (`time=22300`) → enclosed red emergency tunnel (`s=5850..6280`) → golden sunrise (`time=23400→500`, fog `#E8B88A`, `s=6280..6500`).
- **Checkpoints:**
  - `cp_ch7_start` at `canyon.start_cp` (`s=4620`, moving `8.0 b/s`, Colossus spawned at `canyon.colossus_spawn`).
  - `cp_ch7_tunnel` at `tunnel.entry_cp` (`s=5845`, moving `9.0 b/s`, pre-tunnel retake checkpoint).

### Beats in Order
1. **B1 — Phase 1: Parallel Sprint (`s=4600..5150`, 0:00–1:20):** `music.boss` at full intensity. **The Colossus** thunders down `canyon.colossus_lane_right` (`stride_chase`), smashing concrete towers beside the rails and unleashing ground shockwaves (`fx.ground_shockwave`). Turret gunner & riflemen hammer shoulder weak points (`wp_shoulder_l`, `wp_shoulder_r`) to interrupt `slam_locomotive`. `radio.ch7_phase1`.
2. **B2 — Phase 2: Derailment Grapple (`s=5150..5480`, 1:20–2:45):** Crossing `canyon.phase2_trigger`, Colossus lunges onto Carriage 2/3 (`grapple_carriage`), dragging speed down to **`3.0 b/s`**! Impact ruptures `0/engine_panel` and shakes `4` `crawler`s onto the roof (`roof_crawl` shadow). Crew splits: turret/rifle shatter `wp_chest`, engineer wrenches `0/engine_panel`, driver pops `0/boost` to rip the train free! `radio.ch7_grapple`.
3. **B3 — Phase 3: Viaduct Gauntlet (`s=5480..5850`, 2:45–4:00):** At `canyon.phase3_trigger`, Colossus leaps over the train (`leap_over_track`) onto `canyon.colossus_lane_left` and smashes stone arches inside `canyon.viaduct_collapse_zone` (`fx.falling_debris`, `WorldJournal`). Players execute the **Final Speed vs. Stagger Choice** heading into the Mountain Tunnel Portal (`tunnel.entry_cp`, `s=5845`).
4. **B4 — Phase 4: Collapsing Tunnel & Blast Door (`s=5850..6280`, 4:00–5:05):** Passing `tunnel.mouth_trigger` plunges the train into strobing red ribs. Overhead concrete collapses right behind the cab inside `tunnel.collapse_zone`. At `s=5920`, Colossus jams one glowing arm into Carriage 3 (`grapple_carriage`) — players shatter final weak point `wp_forearm` and slam the final `0/boost`! Locomotive clears `s=6187` so Carriage 3 clears `tunnel.blast_door` (`s=6120`) by inches as the massive steel door slams shut (`sever_retreat_tunnel`, `boss.colossus_sever`)! Silence falls.
5. **B5 — Epilogue: Sunrise Valley (`s=6280..6470`, 5:05–7:00):** Emerging past `tunnel.exit_portal` directly East (`heading 0.0°`), dark storm dissolves into golden morning mist, alpine pines, and calm river light. `music.ending` swells gently; `radio.ch7_sunrise` delivers one final quiet sign-off. Train glides to `sunrise.final_stop` (`s=6470`). Players step out onto `sunrise.overlook_view` to see the battered fortress train and final run statistics (time, downs/revives, kills, upgrades installed, chapter choices).

### Objectives

| ID | On-Screen Text | What Players Physically Do | Completion Condition | If Ignored | If Done Out of Order |
|---|---|---|---|---|---|
| `ch7_phase1` | *Outrun the Colossus! Shoot shoulder weak points* | Drive `8–10 b/s`, fire turret/rifles at `wp_shoulder_l` & `wp_shoulder_r` | `train_past_s(5150)` | Shockwaves deal recoverable door/hull hits; auto-advances at `s=5150` | Early weak-point damage carries into Phase 2 |
| `ch7_grapple` | *Break Colossus grip & repair engine!* | Shatter `wp_chest`, wrench `0/engine_panel`, trigger `0/boost` (or stay at full throttle) | `train_past_s(5480)` | Auto-releases after `45 s` with minor hull hit (`no softlock`) | Engine repair can occur before weak point breaks |
| `ch7_viaduct` | *Reach the Mountain Escape Tunnel!* | Choose **Overload Boost** (`13 b/s` + coolant) **OR** **Stagger Volley** (`wp_shoulder_r` + `7–8 b/s`) | `train_past_s(5850)` | Viaduct debris hits roof harmlessly with sparks if slow | N/A |
| `ch7_blast_door` | *Escape before the blast door closes!* | Break `wp_forearm`, punch `0/boost`, clear `tunnel.blast_door` (`front s>=6187`) | `train_past_s(6187)` | Auto-releases claw after `35 s` so door always closes dramatically behind rear carriage | N/A |
| `ch7_epilogue` | *Step out onto the overlook* | Coast past `tunnel.exit_portal` to `sunrise.final_stop`, walk onto `sunrise.overlook_view` | `player_in_box` or `train_stopped_at(sunrise.final_stop, 25)` | Stats display after `20 s` even if players stay aboard cheering | N/A |

### Encounters
- **Boss:** `1` **The Colossus** (`canyon.colossus_spawn`), tracking along `canyon.colossus_lane_right` (`4620..5480`), leaping to `canyon.colossus_lane_left` (`5480..5850`), chasing into `tunnel.collapse_zone` (`5850..6120`).
- **Phase 2 Boarding:** `4` `crawler` dropped onto Carriage 2/3 roofs during grapple (`cap=6`).
- **Tunnel Chase:** Pure Colossus climax (zero extra mobs to keep frame rate and shot framing crystal clean).

### Train Events
- Phase 2 grapple (`canyon.phase2_trigger`): `train_event(set_speed_cap, 3.0)` + `damage_part(0/engine_panel)` until repaired/weak point broken/`45 s` cap.
- Tunnel entry (`tunnel.mouth_trigger`): Interior lights switch to pulsing red emergency strobe; `tunnel.collapse_zone` drops ceiling ribs behind locomotive front.
- Blast door close (`front s >= 6187`): `set_blocker(tunnel.blast_door)` slams downward behind Carriage 3 (`fx.dust_cloud`, `fx.camera_shake`, `env.blast_door_slam`), ending chase music and triggering `music.ending` at `tunnel.exit_portal` (`s=6280`).

### Supplies Placed
- Auto-restocked inside `2/supply_locker` at `cp_ch7_start` (and `cp_ch7_tunnel`): `ammo_turret` ×6 (600 rds), `ammo_rifle` ×6, `ammo_shotgun` ×4, `coolant_canister` ×5, `repair_kit` ×4, `medical_kit` ×5, `fuel_canister` ×2.

### The Choice Players Make
- **Overload Emergency Boost vs. Concentrated Stagger Volley (Phase 3, `s=5480..5850`):**
  - *Option A — Overload Emergency Boost (`13.0 b/s`):* Leaves the Colossus' smashing fists behind on pure engine speed — **requires** engineer actively pouring `coolant_canister` into `0/coolant_port` as heat slams redline (risking temporary stall if neglected).
  - *Option B — Concentrated Stagger Volley (`7–8 b/s`):* Hold cooler steady speed while defenders focus turret + rifle fire onto the exposed glowing weak point to stagger the Colossus backward before the tunnel portal.

### Moments Designed for Camera
- `canyon.cam_colossus_chase`: Parallel side helicopter shot racing alongside the locomotive and towering Colossus throwing glowing shockwaves in pre-dawn lightning.
- `tunnel.cam_blast_door`: Dead-center track camera just inside `tunnel.blast_door` capturing Carriage 3's rear taillight whipping through as the giant steel door slams down inches behind the Colossus' severed claw (iconic finale slow-mo).
- `sunrise.cam_ending`: Golden sunrise wide vista pulling back from the scarred, armored fortress train parked silently beside the overlook deck as all four survivors look east into the dawn.
