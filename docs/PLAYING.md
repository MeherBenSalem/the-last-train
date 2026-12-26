# Playing The Last Train

Four players bring a train through eight chapters. Allow an hour. Minecraft Java Edition 1.21.1, Java 21. More detail is in `docs/guides/`.

## Install (every player)

1. Install NeoForge 21.1.268 for Minecraft 1.21.1.
2. Put The Last Train from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/the-last-train-co-op-adventure) and GeckoLib 4.9.6 for NeoForge 1.21.1 in `mods`. Simple Voice Chat 2.6.28 is optional.
3. Give the game 6 GB of memory.

The server package and the map are in the [GitHub release](https://github.com/MeherBenSalem/the-last-train/releases). Playing alone: put the map in `saves`.

## Start the server

1. Unpack `the-last-train-<version>-server.zip` into an empty folder and run `start.bat` (Windows) or `./start.sh` (Linux). The first start downloads
   NeoForge and the voice chat.
2. Read Minecraft's EULA, write `eula=true` in `eula.txt` and start again. Wait for `Done`.
3. In the console: `op <your name>`. Friends need port 25565 (TCP), and 24454 (UDP) for voice.
4. Everyone joins: **Multiplayer**, then the address of the server. On the same computer that is `localhost`.

`stop` in the console saves and ends the server.

## Start the adventure

When everyone is in, an operator types `/lasttrain start`. The first objective appears at the top left, amber marks show the way, and the radio begins to speak.
The game saves checkpoints by itself, and goes back to the latest one when the whole crew is down.

| Command (operator) | |
|---|---|
| `/lasttrain status` | Chapter, objectives, train, players. Open to everyone |
| `/lasttrain pause`, `/lasttrain resume` | A break |
| `/lasttrain restore` | Back to the latest checkpoint |
| `/lasttrain chapter 3` | Begin a chapter from its start, 1 to 8 |
| `/lasttrain debug skip` | Ends the current step, if something is stuck |
| `/lasttrain reset` | Ends the adventure and deletes the checkpoints |

## Controls

Minecraft's own keys, and these. They can be changed under **Options > Controls**; letters are for an English keyboard.

| | |
|---|---|
| **Use** (right mouse button) | Everything you can work shows its name when you look at it. Keep holding while the ring fills |
| **Mouse wheel** on throttle or brake | More or less. A click also works: throttle up, with Sneak down; brake full or off |
| **Weapons** | Attack fires, Use aims, `R` reloads. The gun on the roof of the last carriage: Use to man it, Sneak to leave |
| `G` | Flashlight on or off. Hold Use with a medical kit to heal; with a radio to mark the place you look at for the crew |
| `H` | Hide the whole interface, for clean pictures |
| `J` | Final statistics, after the end |
| `O` | Adventure settings: picture quality, shake and flashes, interface, subtitles, five volumes. Also in the pause menu |

**Leaving with the train:** battery in, fuel in, hold the ignition, brake off, throttle up. Damage, heat and low fuel appear at the top right. Repairs need a heavy wrench or a
repair kit, a blown fuse a spare fuse or a repair kit, and an overheated engine a coolant canister.
**Somebody is down:** go there, look at them and hold Use.

**After the sunrise** the adventure goes on: listen to the radio in Summit Relay and turn its antenna. The message appears letter by letter and stands complete for five seconds.
At Haven Point three jobs wait at the same time, so split up. The winch turns only while somebody stands beside it. The final statistics come at the very end, on the quay.

## Recording

For a fifth player with operator rights, or one of the four. Creatures ignore the camera, and it uses nothing up.

| Command | |
|---|---|
| `/lasttrain cinematic on`, `off` | Become a camera; go back to where you were |
| `/lasttrain cinematic goto tunnel.cam_blast_door` | Fly to a prepared place; `Tab` lists them |
| `/lasttrain cinematic shot [place] [width height]` | Picture without interface, in `screenshots` |
| `/lasttrain cinematic play <path>`, `stop` | Run a saved camera path |
| `/lasttrain cinematic slowmo 25` | Slow motion in percent, for everyone on the server. `100` ends it, as do 90 seconds |

| Key while filming | |
|---|---|
| `M` | Panel: path, places, time of day and fog, camera, keys. The zones' own rain may stay whatever weather you choose |
| Wheel, `Alt`+wheel, `Ctrl` | Flying speed, field of view, four times as fast |
| `F` / `G` | Travel with the train / keep the target in view |
| `K`, `L`, `P`, `N` | Add or remove a keyframe, play the path, record your own flight |
| `Z`, `X`, `R` | Tilt left, tilt right, level again |
| `U`, `I`, `V` | Slow motion, picture, viewfinder on or off |

A tracking shot: fly beside the train, `F`, `K`, fly on, `K`, `P`. Use `restore` or `chapter` for retakes. A shot list is in `docs/guides/recording.md`.
