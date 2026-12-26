![The Last Train](marketing/images/banner.png)

A cinematic co-op adventure for Minecraft. One to five players get an old train running and drive it 7.7 kilometres through eight chapters,
from an abandoned depot to the last station by the sea. The train is a real moving place: you walk, fight, repair and climb on it while it rolls.

**Minecraft 1.21.1 · NeoForge 21.1 · Java 21 · needs [GeckoLib](https://www.curseforge.com/minecraft/mc-mods/geckolib) 4.9 or newer · Simple Voice Chat is optional**

![The Colossus beside the train](marketing/images/screenshots/colossus.jpg)

## Play

**Download the mod from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/the-last-train-co-op-adventure).** Every player needs it, together with
[GeckoLib](https://www.curseforge.com/minecraft/mc-mods/geckolib) for NeoForge 1.21.1.

The adventure also needs its map, which is not inside the mod. The [release](../../releases) here has it:

| File | For |
|---|---|
| `the-last-train-<version>-world.zip` | The map, to play alone |
| `the-last-train-<version>-server.zip` | The server to play with friends, with the map |

When everyone has joined, an operator types `/lasttrain start`. Allow about an hour.

| Guide | |
|---|---|
| [Playing](docs/PLAYING.md) | Start, controls, commands on one page |
| [Installation](docs/guides/installation.md) | Clients, server, ports, problems |
| [Administrator](docs/guides/administrator.md) | Every command and setting |
| [Recording](docs/guides/recording.md) | The camera, retakes and a shot list |
| [Tests and known issues](docs/KNOWN_ISSUES.md) | What was tested, what was not |

## Build

JDK 21 is all you need.

```
./gradlew build -x test     # build/libs/lasttrain-<version>.jar
./gradlew test              # two tests are known to fail, see docs/KNOWN_ISSUES.md
./gradlew runClient
```

The map comes from Python scripts and is not checked in. `python tools/mapkit/build_world.py` writes it; [docs/MAP.md](docs/MAP.md) explains how.

## Where things are

| Folder | |
|---|---|
| `src/main/java` | The mod, one package per subject. [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) explains the moving train and the packages |
| `src/main/resources/data` | Chapters, encounters, weather, weapons and train values as JSON |
| `src/test` | Unit tests |
| `tools/mapkit` | Builds the map |
| `tools/modelkit` | Builds models, textures, animations and lettering |
| `tools/audio` | Synthesises music, sounds and voices |
| `tools/play_test.py`, `tools/qa` | Automated players on a real local server |
| `tools/package` | Builds the player packs and the server package |
| `docs/reference` | Formats and contracts the code refers to |
| `marketing` | CurseForge page, artwork and how the pictures were taken |

## Licence

All rights reserved; see [LICENSE](LICENSE). Recording and monetising videos is allowed. Work by others is listed in [THIRD_PARTY.md](THIRD_PARTY.md).

Bugs and questions: [issues](../../issues) or the [NightBeam Discord](https://discord.gg/TJc3CxR4jK).
