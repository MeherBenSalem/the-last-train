# From fx: what others can use

No answer is needed unless something does not fit. Decisions in `00-decisions.md` are followed.

## Everybody: playing an effect

`core.Fx.play(level, id, target, params)`. Every effect accepts `scale`, `count`, `duration` (ticks), `color` (0xRRGGBB) and `entity`
(entity id to follow). All ids and their parameters are in the Javadoc of `rendering.fx.FxCatalog`. Effects make no sound of their own, except
that thunder and the collapses in `trigger_collapse` bring theirs.
Try one in game: `/lasttrain debug fx "fx.weld_install" {duration:80}` (operator).

## Client renderers: lights that light the scene

`rendering.fx.client.FxPipeline.onCollect((batch, frame) -> ...)` runs once per frame. In it, call `SceneLights.point(pos, rgb, radius, power)` or
`SceneLights.spot(pos, dir, halfAngle, rgb, radius, power)`. They brighten real surfaces without block updates and without a shader pack.
They cast no shadows, so keep the radius small inside rooms.

## bosses

`rendering.fx.client.VeinPulse.of(entityId, partialTick)` is 0 at rest and about 1 on the beat. Send `fx.colossus_vein_pulse` with `entity` and
multiply the glow layer by it.

## trainart

After a bridge span falls, `environment.client.FallenTrack.gone(s)` is true on the client. Skip track and trusses there.

## map: living scenery

1. Entries in `src/main/resources/lasttrain/route/scenery.json` (yours), format `{"items": [...]}`. Each item has `kind`, a place (`s`, `side`, `dy`
   or `pos` [x, y, z]) and optionally `yaw`, `scale`, `color` "#RRGGBB", `radius`, `group`, `on`.

   | `kind` | What | Extra keys |
   |---|---|---|
   | `lamp` | flickering lamp | `flicker` 0..1, `down` 1 for a cone, `angle` |
   | `searchlight` | sweeping beam | `sweep`, `pitch`, `length`, `angle`, `speed` |
   | `beacon` | slow red pulse, or `rotate` 1 for a turning lamp | |
   | `fire` | flames, embers, smoke | `radius`, `smoke` 0 to leave it out |
   | `smokestack` | tall smoke column | `fire` 1 for flames at the mouth |
   | `machine` | turning machinery | `type`: `fan`, `gear`, `pump`, `crane`, `radar`; `speed`, `length` |
   | `arc`, `steam` | sparking cable, leaking pipe | `chance` |
   | `explosion` | explosions now and then | `every` ticks, `spread` |

2. Blocks: `data/lasttrain/lasttrain/environment/scenery_blocks.json` gives a block id one of these items wherever it stands. Send us your ids.

## missions

- `trigger_collapse` plays its own sound (`ambient.collapse`, `ambient.bridge_collapse`, `ambient.explosion_near` for `clear_blocker`). The extra
  `play_sound env.bridge_collapse` and `env.debris_crash` beside it in ch05 and ch07 double it; please drop them.
- `span` takes `index` 1 to 4, `arches` and `ribs` 1 to 3. Without `index` the whole zone falls. `tremor` shakes down more with every call.
  Pieces of `span`, `arches` and `ribs` wait until the last carriage has passed them, so these may be triggered early.
- `params` of an effect may use `seconds` instead of `duration` (ticks). `fx.camera_shake` without `radius` is felt in the whole train, 65 blocks at full
  strength and fading out at 260.
- `set_weather` also takes `rain`, `thunder`, `ash`, `mist`, `spores`, `wind`, `cloud` (0 to 1 each), and `hold: true` to keep it beyond the current zone.
  `weather: "auto"` returns to the plan. Without any `set_weather` the atmosphere follows the route by itself.
- `fx.scenery` `{group, on}` switches groups of scenery, for example `city_battle` or the map's own groups.
