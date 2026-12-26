# Installing The Last Train

Four players, Minecraft Java Edition 1.21.1, NeoForge 21.1.268, Java 21. One computer runs the server; it may be one of the four.

| File | For |
|---|---|
| The Last Train, from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/the-last-train-co-op-adventure) | Every player |
| GeckoLib 4.9.6 for NeoForge 1.21.1, from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/geckolib) | Every player |
| `the-last-train-<version>-server.zip`, from the [GitHub release](https://github.com/MeherBenSalem/the-last-train/releases) | The server, with the map |
| `the-last-train-<version>-world.zip`, from the same release | The map alone, to play on a single computer |

## Players

1. Install NeoForge 21.1.268 for Minecraft 1.21.1 from https://neoforged.net. Take 1.21.1, not 1.21.11.
2. Put The Last Train and GeckoLib in the `mods` folder of the game (`%appdata%\.minecraft\mods` on Windows). Simple Voice Chat 2.6.28 for NeoForge 1.21.1
   is optional.
3. Give the game 6 GB of memory: in the launcher, **Installations**, edit the NeoForge profile, **More options**, and change `-Xmx2G` to `-Xmx6G`.
4. To play with friends, open **Multiplayer** and add the address of the server.
5. To play alone, extract the world zip and put the folder `The Last Train` in `saves`. Open it under **Singleplayer** and type `/lasttrain start`.

## The server

It needs Java 21 (https://adoptium.net), 4 GB of free memory and, on its first start, an internet connection.

1. Unpack `the-last-train-<version>-server.zip` into an empty folder.
2. Start `start.bat` on Windows or `./start.sh` on Linux. The first start downloads Simple Voice Chat, which its author does not allow us to include, and
   installs NeoForge. Both downloads are checked before they are used. This takes one to three minutes.
3. The server then stops and asks you to accept Minecraft's EULA. Read it at https://aka.ms/MinecraftEULA, write `eula=true` in `eula.txt` and start again.
4. When the console shows `Done`, players can join.

`stop` in the console saves and ends the server. Closing the window does not save the last moments.

### Letting friends in

| Port | Protocol | For |
|---|---|---|
| 25565 | TCP | The game |
| 24454 | **UDP** | Voice chat |

Open both in the firewall, and forward both in the router if friends join over the internet. If everybody can play but nobody hears anything, it is
nearly always the second one. Its number is in `config/voicechat/voicechat-server.properties` after the first start.

Add your friends with `whitelist add <name>` and `whitelist on` before you make the address public.

### Settings worth knowing

- Memory: `user_jvm_args.txt`. 4 GB is the default.
- `server.properties`: leave `allow-flight=true`. Without it the vanilla server may throw out players who ride a moving train.
- `max-players` is 6: up to five players and one camera operator. The adventure is made for four.

## Moving to a new version

Keep the `world` folder and `server.properties`, unpack the new server package into an empty folder and copy the two back. Players replace the mod with the same version.

## When something does not work

| What you see | Reason and remedy |
|---|---|
| `SETUP FAILED: Java 21 or newer is needed` | An older Java is first in the path. Install Java 21, or set `JAVA_HOME` to it |
| `SETUP FAILED: ... arrived damaged` | The download was cut off or altered. Start again; nothing was installed |
| `NeoForge could not be installed` | See `setup/install.log`; mostly a missing connection to `maven.neoforged.net` or `piston-data.mojang.com` |
| The game closes at the loading screen and names Sodium and Iris | The two versions do not belong together. Remove both, they are only needed for shaders |
| "Mismatched mod" when joining | Client and server come from different versions of the mod |
