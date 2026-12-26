![The Last Train](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/banner.png)

**[How to play](https://github.com/MeherBenSalem/the-last-train/blob/main/docs/PLAYING.md) · [Discord](https://discord.gg/TJc3CxR4jK) · [Source and issues](https://github.com/MeherBenSalem/the-last-train)**

## Get it running. Keep it running.

**The Last Train** is a co-op adventure for one to five players. You find an old train in an abandoned depot, get it going,
and drive it through eight chapters towards the last station by the sea. It is a story with a beginning and an end: plan about
an hour for it.

The train is not a cutscene. It is a moving place with four carriages that you walk through, climb on, repair and defend while
the country rolls past.

Minecraft 1.21.1 on NeoForge · needs GeckoLib on client and server · Simple Voice Chat is optional · needs the adventure's own map (see Getting started)

![divider](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/divider.png)

![The train](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/header-train.png)

![You walk on it while it moves](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/card-train.png)

- **Driven by hand.** Battery in, fuel in, hold the ignition, brake off, throttle up. The levers and gauges on the desk are the
  controls; there is no menu for it.
- **It can break.** Fuel lines leak, fuses blow, doors get beaten in and the engine overheats. A wrench, a repair kit, a fuse or
  a coolant canister puts it right, if somebody goes there.
- **It can be improved.** 11 upgrades, and each one is visible on the train.

| Carriage | Upgrades |
|---|---|
| Locomotive | Reinforced plow, performance engine, floodlights |
| Workshop | Cooling system, emergency booster, fuel tank |
| Living car | Steel armour, barred windows, extra storage |
| Defence car | Roof turret, roof cages |

![The story](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/header-story.png)

![Eight chapters, one line](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/card-story.png)

| Chapter | |
|---|---|
| I | The Last Survivors |
| II | Into the Dead City |
| III | The Dark Forest |
| IV | Military Checkpoint 07 |
| V | The Dead Valley |
| VI | There Is No Rescue |
| VII | The Final Ride |
| VIII | The Last Station |

- **Work to share.** Most stops need several things at the same time, so the crew splits up, or stays together and takes longer.
- **Decisions.** Every chapter has one: light the yard or save time, clear the rocks with the winch or with the charge.
- **The radio.** Voices with subtitles tell you what lies ahead. The new lines of the last chapter are text only.
- **Checkpoints.** The game saves by itself. When the whole crew is down, you go back to the last one.

![The infected](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/header-enemies.png)

![They hear the engine](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/card-enemies.png)

| Creature | What to expect |
|---|---|
| Infected | Slow, many, and they beat in doors |
| Runner | Keeps up with the train and leaps aboard |
| Crawler | Climbs the outside and drops from above |
| Stalker | Waits between the trees. Light drives it back |
| The Brute | Wears armour plates that break. Three phases |
| The Colossus | Hunts the train through the canyon. Four phases, and weak points that glow |

A director decides when creatures come between the scripted moments and leaves you quiet time after a fight.

![Your crew](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/header-crew.png)

![Somebody has to drive](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/card-crew.png)

- **Tuned for four.** The adventure counts who is there when it starts, and a fifth player brings more trouble.
- **Weapons and tools.** Pistol, shotgun, rifle, the turret on the roof, pipe, crowbar, wrench, flashlight, radio and flares.
- **Nobody is left behind.** Players who go down can be picked up, and those who fall far behind are brought back to the train.
- **Voice chat.** With Simple Voice Chat installed, group channels sound like a radio while you hold the handheld radio.

![Recording](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/header-camera.png)

![A camera seat on board](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/card-camera.png)

`/lasttrain cinematic on` makes an operator a recording camera: creatures ignore it and it holds nothing. It has keyframe paths,
18 prepared places along the line, a mode that travels with the train, slow motion for the whole server and pictures up to 8K.
`/lasttrain chapter` and `/lasttrain restore` repeat a scene for another take. The
[recording guide](https://github.com/MeherBenSalem/the-last-train/blob/main/docs/guides/recording.md) has a shot list.

The music, sounds and voices are made for this project, without samples from commercial music. You may monetise your videos of it.

![Getting started](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/header-start.png)

**The mod needs the adventure's map.** The server package and the map are attached to the
[release on GitHub](https://github.com/MeherBenSalem/the-last-train/releases).

1. **Players:** download The Last Train from this page and put it in `mods` with GeckoLib for NeoForge 1.21.1. Give the game 6 GB of memory.
2. **Alone:** put the folder from the world zip in `saves`.
3. **With friends:** one of you is the server. Unpack the server package, run `start.bat` or `start.sh` and accept Minecraft's EULA. It needs Java 21 and 4 GB.
4. Everyone joins. An operator types `/lasttrain start`.

| Command | |
|---|---|
| `/lasttrain status` | Chapter, objectives and train |
| `/lasttrain pause`, `/lasttrain resume` | A break |
| `/lasttrain restore` | Back to the latest checkpoint |
| `/lasttrain chapter 3` | Begin a chapter from its start |
| `/lasttrain debug skip` | Ends the current step if something is stuck |

![Settings](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/header-config.png)

- **`O` in the game:** picture quality (Performance, Cinematic, Ultra), camera shake, flashes, distortion, interface size,
  subtitles and volumes.
- **On the server**, in `config/lasttrain-server.toml`: difficulty (Story, Normal, Hard), friendly fire (off by default), how hard
  the director pushes (0 to 200 percent), at most 28 creatures at once and 8 on the train.

![FAQ](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/header-faq.png)

**Does it work in my own world?** No. The story belongs to its map and track.

**Can I play alone?** The adventure starts with one player, but the work is made for a crew. Choose the Story difficulty.

**Does it work with shaders?** It is made to look right without them. Under a shader pack the train is drawn more simply, and this
has not been tested thoroughly.

**How finished is it?** This is version 0.1.1. The story is complete from the first chapter to the last. What was tested and what is
still open is written down in [tests and known issues](https://github.com/MeherBenSalem/the-last-train/blob/main/docs/KNOWN_ISSUES.md).

**May I record it?** Yes, and monetise it.

![Gallery](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/header-gallery.png)

![The depot at night](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/screenshots/depot.jpg)

![The dead city](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/screenshots/city_line.jpg)

![Headlights in the forest](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/screenshots/forest.jpg)

![The Brute at Checkpoint 07](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/screenshots/brute.jpg)

![The Colossus](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/screenshots/colossus.jpg)

![Sunrise](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/screenshots/sunrise.jpg)

![The pass](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/screenshots/snow_pass.jpg)

![Haven Point](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/screenshots/haven.jpg)

![divider](https://raw.githubusercontent.com/MeherBenSalem/the-last-train/main/marketing/images/divider.png)

---

### More from NightBeam Studio

- **[Remnants: Ashen Legacy](https://www.curseforge.com/minecraft/modpacks/remnants-ashen-legacy)**: the story-driven soulslike RPG modpack built on NightBeam's mods
- **[Premium server plugins](https://nightbeam.dev/store)**: anti-cheat, ranked PvP, SMP setups and more on BuiltByBit
- **[NightBeam Pro](https://nightbeam.dev/memberships)**: the model library and NightBeam Forge credits, from $5 a month
- **[Discord](https://discord.gg/TJc3CxR4jK)**: support, bug reports, suggestions and early looks
- **[Support NightBeam](https://nightbeam.dev/support)**: help keep every mod free

**Follow:** [YouTube](https://www.youtube.com/@nightbeamstudio) · [Instagram](https://www.instagram.com/nightbeamstudio/) · [X](https://x.com/NightBeamLLC) · [Facebook](https://www.facebook.com/profile.php?id=61574823331471)
