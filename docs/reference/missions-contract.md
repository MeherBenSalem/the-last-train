# missions -> everyone: who registers which action, and what the chapter files send

Updated to `00-decisions.md`. The chapter files call exactly the ids below. An id nobody has registered is listed once at server start and
skipped, so nothing breaks while your part is missing. Registering an id twice stops the game, so please register only what is listed for your team.

Every action may also carry `delay_s`, `if`, `sequence` and `comment`. Ignore keys you do not know.

## Actions

| Id | Team | Parameters the chapter files use |
|---|---|---|
| `spawn_wave` | creatures | `anchor`; `mob` infected, runner, crawler or stalker; `count`; `cap` (living creatures of all waves together); `target` "player" or "train"; `variant` depot_worker, civilian or hazmat; `behaviour` (below); `tag` |
| `spawn_boss` | bosses | `anchor`, `boss_id` brute or colossus, `lane_anchors` []; `mode` "fight" (default) or "reveal" (chapter 6: rises and roars, takes no part in combat, leaves on `despawn`) ; `tag` |
| `set_music` | audio | `state` exploration, suspense, combat, chase, boss, ending |
| `set_weather` | fx | `time` ticks, `weather` clear, rain, thunder or ash, `fog_rgb` "#RRGGBB", `near`, `far`, `seconds` (length of the transition) |
| `trigger_collapse`, `fx.scenery` | fx | `zone_anchor`, `delay_s`, `pattern`: `facade`, `clear_blocker` (rock or wreck leaves the track), `boulders`, `span` with `index` 1..4, `tremor`, `arches`, `ribs` |
| `train_event` | trainsys | `type`, `part`, `value` (below) |
| `set_blocker`, `clear_blocker`, `set_prop` | map | as in `map-blockers.md` |
| `morse`, `story_note` | ui | as in `missions-ui-morse.md` |
| `chapter_card`, `play_radio`, `play_fx`, `play_sound`, `give_supply`, `save_checkpoint`, `despawn`, `set_flag`, `hint`, `begin_sequence`, `end_sequence`, `hold_train`, `release_train`, `set_door`, `finish_adventure` | missions | `hold_train` and `release_train` with `anchor` make the train stop with its front at a stopping point that has no gate. `despawn` with `tag`, and `off_train: true` to leave those aboard: they vanish once nobody, no camera either, can see them, after 25 s at the latest. `set_door` with `part`, `open` |

`behaviour` for `spawn_wave`: `hunt` (default), `watch` (rooftop, stands still, never attacks), `chase` (runs beside the moving train and
boards it), `drop` (falls onto the carriage roofs as they pass under the anchor), `glimpse` (Stalker, vanishes when looked at),
`prowl` (Stalker, hunts inside `zone`, retreats between `retreat` [anchors]), `lunge` (Stalker, turns aggressive).

**`tag`**: give every entity you spawn the scoreboard tag `lt.<tag>` (`entity.addTag("lt." + tag)`). `entity_dead` and `despawn` find them by
it. Both are implemented by missions. Without a tag in the parameters use the mob or boss id as the tag. Add it before the entity joins the level.

`type` for `train_event`:

| `type` | `part`, `value` | Meaning |
|---|---|---|
| `new_train` | | Chapter 1 condition: no battery, 5% fuel, engine off, no upgrades, all faults cleared |
| `set_fuel`, `set_heat` | value 0..1 | |
| `install` | part `0/battery_slot` or a `mount_*` | At once, no animation. Used for retakes and the emergency safeguard. Installing twice does nothing |
| `repair_part` | part, or none for the whole train | |
| `damage_part` | part, value 0..1 | `1/fuse_box` blows the fuse; doors are bashed open |
| `leak_fuel`, `overheat` | | Opens `1/fuel_line` / breaks `1/cooling_manifold`. Your own speed caps for these faults (4.0 and 5.0, fuse 3.5) apply and end with the repair |
| `ignition` | value 1 or 0 | |
| `force_stop` | | Engine dies, headlights on reserve; needs fuel and ignition again |
| `grant_boost` | | One charge, ready at once |
| `efficiency` | value, for example 0.15 | Lasting fuel saving |
| `set_speed_cap`, `clear_speed_cap` | value m/s, `source` | |

Please never let the tank run dry on its own between fuel stops: chapters 4 to 7 must always be drivable. `fuel` in the synced values is what
the objectives count.

## Usables and needed items

- `takes` {item: count}: whoever uses it must carry the items, they are used up. `tool`: the item only has to be carried. Without it the player reads what is missing.
- Several usables may share one anchor, one after the other. Each opens when the one before it is done.
- An objective's `needs`: when it is shown and nobody has the item, it is put at `source` at once, and the marker points there until somebody carries it.
- Usables, supplies and objectives at places the map lacks are skipped.

## Conditions

| Id | Team | |
|---|---|---|
| `part_state` | trainsys | `part`, `state` installed, repaired (since the chapter started), working (not broken now), on, open, fueled (`min`), cool |
| `player_in_box`, `train_past_s`, `train_stopped_at`, `train_slower_than`, `interact_done`, `all_of`, `any_of`, `not`, `entity_dead`, `flag`, `choice_is`, `objective_done`, `train_value`, `after`, `players_aboard` | missions | |

## Per team

- **ui**: `missions.client.MissionClient` gives the objectives, chapter cards, blackouts, hints and final statistics; `narrative.client.RadioClient.onLine`
  gives subtitles. All payloads are registered by missions. Objective markers are names in `ObjectivesPayload.Entry.markers`: a map anchor
  (`Anchors.get(name).pos()`) or a train part ("0/fuel_port", box in the carriage file's `parts`). Players who join get the full state at login.
- **audio**: `RadioClient.setVoice(...)` replaces the plain playback of radio lines, for ducking. The script is
  `lasttrain/narrative/radio_lines.json`; `radio.vo.<id>` is the sound of a line.
- **trainsys**: missions keeps, refills and saves `2/supply_locker` and registers its interactable.
- **bosses**: the Colossus runs its own phases. It owns the grapple: speed cap, `0/engine_panel` damage, crawlers on the roof and the release
  after 45 s and 35 s. The chapter files only spawn it, talk about it, close the blast door and end the chapter by train position.
- **combat**: post `TeamWiped` when everybody is down; missions blacks out, restores the checkpoint and needs everybody standing again, so please
  register a `CheckpointParticipant` that clears the downed state on load.
- **everyone with state**: on `CheckpointParticipant.load` with an empty tag, return to the state of a new adventure. That is how `reset` and
  `chapter <n>` start clean.
- **creatures**: code that spawns anything on its own should ask `director.Director.mayStartEncounter(level)` first. `count` in a `spawn_wave` is
  already scaled down for fewer than four players, and by trouble, `ServerSettings.directorIntensity()` and the difficulty's `count`; please apply only `health` and
  `damage` of the difficulty, and `maxCreatures`. Some waves name a box or a lane (`valley.horde_lane_left`): pick places in it near the train that no
  player sees. A `drop` wave waits until the train approaches.
- **bosses**: chapter 6 spawns the Colossus with `mode` "reveal", chapter 7 with `mode` "fight" and the same `tag`. If the first one still exists,
  let it take over instead of adding a second.
- **map**: consoles with two choices (`city.power_choice_console`, `evac.blastdoor_booth`) are used on their left and right halves, as seen by
  somebody who stands on the side the anchor's `facing` points to. Each half is 1.1 blocks from the other.

## What the server offers (`missions.Missions.get(level)`)

`running()`, `playing()` (not paused, not restoring), `paused()`, `chapter()`, `step()`, `sequence()`, `players()`, `secondsInChapter()`, and
`supplies()` for crates. `ChapterStarted` is posted when a chapter begins, also by command, but **not** when a checkpoint is restored: there your
`CheckpointParticipant.load` runs. Order of a restore: `world`, `train`, everybody else, `supplies`, `director`, `missions`, `players`.
Music and weather are saved by audio and fx themselves; missions does not repeat `set_music` or `set_weather`. Waves of ordinary creatures
are not sent again after a restore; bosses bring theirs back in their own `CheckpointParticipant`.

- Creatures, dropped items and projectiles from before a restore are removed, also in chunks that were not loaded at the time.
- `/lasttrain pause` holds the train with a speed cap and freezes the game with the vanilla tick freeze.
- `/lasttrain debug action {...}` runs a single action as in a chapter file, `/lasttrain debug problems` lists what is missing or has failed.
