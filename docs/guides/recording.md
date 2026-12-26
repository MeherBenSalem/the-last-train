# Recording guide

For the person who makes the video. Installation is in [installation.md](installation.md), all commands are in [administrator.md](administrator.md).

## Who does what

| Person | Account | Records |
|---|---|---|
| Driver, engineer, defender, scout | One each | Their own view, with their own voice on a separate track |
| Camera operator | A fifth, with operator level 2 | Wide shots, retakes, pictures |

The camera operator is not a player: creatures do not see the camera, it holds and uses nothing, and the adventure does not count it. If the connection
drops, it comes back as a camera. Without a fifth person, one of the four can film during a retake and return with `/lasttrain cinematic off`.

## Before the day

1. Everyone installs the same mods and joins once. Say something: voice chat needs its own open port.
2. `op <camera operator>` in the server console.
3. Everyone sets **Adventure settings** (`O`): quality, sound, subtitles, and camera shake to taste.
4. Play chapter 1 as a rehearsal, then `/lasttrain reset`.
5. Copy the `world` folder while the server is stopped. That is your clean spare.
6. Record one minute on every computer and look at it. Check that the voice is there and the picture does not stutter.

### Picture and sound

- 1920 × 1080 at 60 frames for the players. Automated players that never talk or look around needed about 40 minutes, so allow at least an hour; retakes come on top. Leave room on the drive: an hour at 40 Mbit/s is about 18 GB.
- Record game, own voice and voice chat on separate tracks, if your recorder can.
- Turn Minecraft's own music off. The adventure brings its own; its loudness is in the settings under **Sound**, so a version without music is possible.
- Clap once together at the start of every recording. It makes lining up five videos easy.
- Set flashes and camera shake lower if you expect sensitive viewers. Say so in the video if you leave them at full.

### Quality and shaders

| Computer | Setting |
|---|---|
| Player who records | **Cinematic**, no shaders |
| Slower computer | **Performance** |
| Camera operator | **Ultra**; shaders if the computer keeps up |

The adventure is made to look right without shaders. A shader pack replaces the game's light, fog and sky, so ours may be lost or doubled under it. Use one
for the camera only, and only after comparing the same place with and without: `/lasttrain cinematic shot depot.cam_intro_pan` gives you the two pictures.
Under a shader pack, turn **Screen effects** off first, then lower **Fog volumes**, if the picture gets too dark or milky.

## The camera

`/lasttrain cinematic on` starts it, `/lasttrain cinematic off` puts you back where you were.

| Key | |
|---|---|
| Mouse wheel | Flying speed. With `Alt`: field of view |
| `Ctrl` | Four times as fast |
| `M` | Camera panel: path, places, world, camera, keys |
| `F` | Travel with the train: the camera keeps its place beside a carriage through every curve |
| `G` | Keep what is in the middle of the picture in view |
| `K` / `L` | Add or remove a keyframe |
| `N` | Record your own flying as a path |
| `P` | Play or stop the path. Everything on screen disappears while it plays |
| `Z` / `X`, `R` | Tilt; level again with a normal lens |
| `U` | Slow motion on or off |
| `I` | Picture without interface, up to 8K |
| `V` | Viewfinder on or off |

All keys can be changed in Minecraft's controls. Players hide their whole interface with `H`, for thumbnails.

While you film, the camera takes the keys `M`, `N`, `G` and `V` away from Simple Voice Chat, which uses them for muting, switching off, groups and its
window. Mute yourself before you start the camera, or give Voice Chat other keys.

**A tracking shot in one minute:** fly beside the train, press `F`, choose a view, press `K`, fly on, press `K` again, then `P`. Paths are kept as files in
`lasttrain/camera_paths` in the game folder and can be shared or used again after a restart.

**Slow motion** slows the whole server, for everyone, and ends by itself after 90 seconds. Voices do not slow down, so tell the crew before you use it.

**World** in the panel changes time of day, weather and fog for this camera only. The players notice nothing.

## Retakes

| You want | Do this |
|---|---|
| The same chapter again | `/lasttrain chapter 3`. The crew gets what it would have at that point |
| The same moment again | Before it: `/lasttrain checkpoint save bridge`. Afterwards, as often as you like: `/lasttrain restore bridge` |
| The same surprises again | `/lasttrain director seed 1234` before the chapter. The same number picks the same unscripted encounters |
| A calm scene | `/lasttrain director off`, and `on` again afterwards |
| A break | `/lasttrain pause` and `/lasttrain resume` |

`/lasttrain start` and `/lasttrain reset` delete all checkpoints, also yours. For retakes use `chapter` and `restore`.

If a player drops out, keep recording: they come back where they were, or aboard if the train has left. If the server crashes, start it
again: it goes back to the newest checkpoint by itself.

## Shot list

The places are built into the map; `/lasttrain cinematic goto` and the name takes you there, and the panel lists them under **Places**.

| Chapter | Place | Shot | Lens and speed |
|---|---|---|---|
| 1 | `depot.cam_intro_pan` | Slow pan over the wet depot: flickering lamps, the lit radio window, the dark locomotive. Take it before the crew moves | Field of view 55, a 12-second path |
| 1 | `depot.cam_departure` | Low beside the track: the gate rises, headlights cut through the fog, the crew jumps onto the last carriage | 50 % slow motion |
| 2 | `city.cam_viaduct` | Skyline while the train curves between the leaning towers and the distant explosion | Wide |
| 2 | `city.cam_yard_defense` | From above: half the crew runs between the buildings, the others fire from roof and windows | Wide, still |
| 3 | `forest.cam_headlights` | Low beside the track: two beams in the fog, and something standing in them | Long lens, still |
| 3 | `forest.cam_station_fog` | The stopped train under the red light, flashlights between the trees | Wide, very slow |
| 4 | `military.cam_brute_breach` | Low on the ramp: red strobes, breaking glass, the Brute coming at the camera | 40 field of view |
| 4 | `military.cam_upgrade_montage` | The four carriages in a shower of welding sparks. Film every upgrade from here and cut them together | Still, same view each time |
| 5 | `valley.cam_horde_chase` | Beside the train at full speed: burning tanks, tracers, runners leaping aboard | Press `F` to travel along |
| 5 | `valley.cam_bridge_collapse` | Low in the gorge: the locomotive comes closer while the bridge falls behind the last carriage | 25 to 50 % slow motion |
| 6 | `evac.cam_devastation` | High over the ruined concourse and the wrecked helicopter. No talking | Wide, slow |
| 6 | `evac.cam_colossus_rise` | From below: the Colossus breaks out behind the train. **The thumbnail** | Picture in 4K, then the take |
| 7 | `canyon.cam_colossus_chase` | Beside train and Colossus, like from a helicopter | Press `F` to travel along |
| 7 | `tunnel.cam_blast_door` | From inside: the last carriage shoots through as the door comes down | 25 % slow motion |
| 7 | `sunrise.cam_ending` | The scarred train at the overlook, the crew looking at the sunrise. Pull back slowly and hold for 20 seconds | Wide |
| 8 | `pass.cam_snow` | The train comes out of the avalanche gallery into the falling snow, the frozen lake below | Wide, still |
| 8 | `haven.cam_lighthouse` | Night side of the gate: the lamp catches, the beam turns over the siege and the waiting train | Wide. Start before the lamp is lit |
| 8 | `haven.cam_ending` | Haven Point: the train rolls into the last station, one window after the other lights up, the ship answers | Wide, hold for 20 seconds |

The two moments that cannot be repeated by simply walking back are the bridge and the blast door. Save a checkpoint about a minute before each.

### Also worth having

- Each player's hands: the fuse, the fuel can, the ignition. Record them from the player's own view with `H`.
- The four faces of the crew at the end of chapter 6, and again at the end of chapters 7 and 8.
- Ten seconds of the running train without anyone speaking, from inside every carriage, for the sound.

## On the day

1. Start the server, everyone joins, `/lasttrain status`.
2. `/lasttrain cinematic on` for the operator.
3. All recorders on, clap together.
4. `/lasttrain start`.
5. The operator writes down the time of every good moment and every mistake.
6. After each chapter: check that all recorders still run.
7. After the end: stop the recorders first, then the server with `stop`, then copy all files to a second drive.
