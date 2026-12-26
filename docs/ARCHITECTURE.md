# The Last Train: Architecture

How the pieces fit together.

## 0. Pinned versions (verified against the repositories on 2026-12-25)

| Component | Version | Source |
|---|---|---|
| Minecraft Java | 1.21.1 | |
| NeoForge | 21.1.268 | maven.neoforged.net |
| ModDevGradle | 2.0.151 | plugin portal / maven.neoforged.net |
| Java toolchain | 21 | `C:/Program Files/Java/jdk-21` |
| GeckoLib | 4.9.6 | dl.cloudsmith.io/public/geckolib3 |
| Simple Voice Chat | mod 2.6.28, API 2.6.27 | maven.maxhenkel.de, Modrinth |
| Sodium / Iris (optional, client) | 0.6.13 / 1.8.12 (both stable; 0.8.14 and newer refuse Iris below 1.8.13) | Modrinth |
| ReplayMod / Flashback | **no 1.21.1 NeoForge build exists** | we ship our own spectator recorder |

Mod id `lasttrain`, root package `com.thelasttrain`.

## 1. The moving train

Decision: **the train is a function of one number.** `s` is the arc length in blocks along a fixed route table.
Every carriage pose is `pose(i) = f(s - offset_i)`, computed from two bogie positions on the spline.

- The server owns `s`, speed and acceleration. Clients get `{s, v, a}` a few times a second and run the same function,
  steering their own `s` towards the server value. Couplings cannot drift, because no carriage has its own position.
- Carriages are entities only so that rendering, tracking and shader pipelines work normally. They are `noSave`.
  `TrainManager` (SavedData) is the source of truth and respawns them.

**Moving platform: local-frame attachment, not teleporting.** An entity whose feet are in a carriage's attach volume is *attached*:

1. At the start of its tick it is carried by the carriage's rigid motion: `p' = pose_now * pose_prev^-1 * p`.
2. Its own movement is collided in carriage-local space against the carriage's static boxes. This happens in one mixin on
   `Entity.collide`, so vanilla walking, jumping, sneaking, stepping, falling and knockback all still work.
3. The local player sends **carriage-relative** positions. The server checks them in carriage space and places the player at
   `serverPose * local`. Latency therefore never moves a player relative to the train.
4. Attached mobs, items and other players are synced to clients as carriage-relative positions and drawn at `clientPose * local`.
5. On leaving, the entity inherits the train's velocity.

Carriage-local axes: origin at carriage centre on the rail top, `+Z` forward (direction of travel), `+Y` up, `+X` left.
Yaw is Minecraft yaw in degrees. World position = `pose.toWorld(local)`.

### Train dimensions (blocks)

| | |
|---|---|
| Order, front to rear | 0 locomotive, 1 engineering, 2 living/storage, 3 defensive |
| Carriage length / coupling gap | 16.0 / 1.0 (total 67) |
| Outer width / inner width | 5.0 / 4.4 |
| Floor top above rail top | 1.25 |
| Interior clear height | 3.0 (ceiling at 4.25), roof top at 4.6 |
| Locomotive interior | cab z +3..+7.6, engine room walkway z -7.6..+3 |
| Track clearance the map must keep empty | 9 wide, 8 high above rail top, centred on the route |
| Minimum curve radius / maximum grade | 120 / 4% |

Players can walk from cab to rear without going outside, and reach the roof by ladders and a hatch.

### Shared train data

`src/main/resources/lasttrain/carriages/<id>.json`, loaded on both sides from the jar. The train model generator writes both this
file and the geometry, so they always match:
`boxes` (static collision), `dynamic` (named boxes such as doors, switched by part state), `ladders`, `parts` (interaction boxes),
`nav` (nodes and links for creatures), `lights`, `emitters`, `mounts` (upgrade attachment points), `seats`.

`src/main/resources/lasttrain/route/main.json`: route samples every 1.0 block, written by `tools/mapkit`. Java interpolates them.
The table is the only definition of the route for both the map builder and the game.

## 2. Packages

| Package | Contents | Team |
|---|---|---|
| `core`, `railway`, `train`, `physics`, `networking` | bootstrap, API, route, train state, platform physics, sync | core |
| `mechanical`, `upgrades`, `interaction` | fuel, heat, power, damage, repairs, upgrades, physical controls | trainsys |
| `combat` | weapons, items, downed and revive | combat |
| `creatures` | infected, runner, crawler, stalker, shared AI, boarding | creatures |
| `creatures.boss` | brute, colossus | bosses |
| `director`, `missions`, `narrative`, `persistence`, `commands` | pacing, chapters, dialogue, checkpoints | missions |
| `environment`, `rendering.fx` | fog, weather, particles, hazards, structure collapse | fx |
| `rendering.train` | train, track and upgrade rendering | trainart |
| `ui`, `cinematics`, `configuration` | HUD, chapter cards, recording tools, settings | ui |
| `audio` | playback engine, mixer, music states | audio |
| `worldgen` | decorative blocks, map loading, anchors | map |
| `testing` | automated clients, game tests, profiling | qa |

Client-only classes live in a `client` subpackage and are only reached through `@EventBusSubscriber(value = Dist.CLIENT)` or the
module's client entry point. Each package has one `XxxModule` class with `static void init(IEventBus modBus)`, already listed in
`core.Modules`.

## 3. Contracts between modules

The code is the reference: read the Javadoc of these classes before using them.

| Need | Use |
|---|---|
| Mission actions and conditions | `core.ActionRegistry`, `core.ConditionRegistry`; ids are in MISSIONS.md section 3 |
| Places on the map | `core.Anchors.get("depot.gate_control")`; never write coordinates in code or chapter files. `contains()` follows curves |
| Things players use | `interaction.Interactable` and `Interactions` (server), `ClientInteractions` (client) |
| Events | `core.event.LastTrainEvent.*` on `NeoForge.EVENT_BUS` |
| Effects | server `core.Fx.play(level, "fx.dust_cloud", FxTarget...)`; client `Fx.registerClient` |
| Sounds | `core.LTSounds.get / play / playOnTrain`. **`sounds.json` is the only list of valid ids.** ASSETS.md section 7 uses older names; use the closest id that exists in `sounds.json` |
| Checkpoints | `core.CheckpointParticipant.register(...)` |
| Changing blocks | `core.WorldJournal.set` (reversible scripted change) or `.destroy` (only in the 10 zones marked `journal_zone`) |
| The train on the server | `TrainManager.get(level).train()`: `setBarrier(anchor)`, `clearBarrier`, `setSpeedCap(source, m/s)`, `clearSpeedCap`, `setEngine`, `setOpen(carriage, part, open)`, `setValue(key, v)` |
| The train on either side | `TrainAccess.get(level)`: poses, `value(key)`, `isOpen`, `speed()` in blocks per tick |
| Riding | `physics.TrainPhysics.ride(e).carriage`, `localPosition(e)`, `place(player, carriage, local, yaw, pitch)` |
| Beside the line | `RailRoute.pointAt(s, side, dy)`, side positive to the **left** of travel |

### Synced train values

`trainsys` is the only writer. Art, HUD and audio read them.

| Key | Range |
|---|---|
| `0/throttle`, `0/brake`, `0/ebrake` | 0..1 lever position |
| `0/ignition`, `0/headlights`, `0/horn`, `power` | 0 or 1 |
| `0/boost` | 0..1, share of the current boost left |
| `boost_ready` | 0..1, 1 when it can be used |
| `rpm`, `fuel`, `battery`, `brake_condition` | 0..1 |
| `temperature` | 0..1; warning at 0.8, damage at 1 |
| `0/hull` to `3/hull` | 0..1 |
| `<carriage>/<part>/fault` | 1 while broken, for example `1/fuse_box/fault` |
| `<carriage>/mount_<name>` | 0..1 while being installed; 1 when installed |

Doors, windows, hatches and other removable solids are not values: use `setOpen` and `isOpen` with the names under `dynamic` in the carriage file.

## 4. Map

An offline Python builder (`tools/mapkit`) writes a 1.21.1 world save. It is deterministic, can be previewed without the game, and
is rebuilt with one command. Terrain is a corridor of about 200 blocks each side of the route. Fog hides the edge.

## 5. Art pipeline

Python generators in `tools/modelkit` write Blockbench-compatible Bedrock geometry (`.geo.json`), animations and textures. Creatures
and weapons use GeckoLib. The train uses the same files through its own baked renderer. `tools/modelkit/preview.py` renders a model
to PNG, and artists must look at their own renders. No third-party art.
