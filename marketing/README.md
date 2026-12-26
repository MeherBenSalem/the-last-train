# Marketing kit

Everything the listing uses.

| Path | What it is |
|---|---|
| `curseforge/description.md` | The page for CurseForge and Modrinth: paste it into the Markdown editor |
| `curseforge/summary.txt` | The short summary, under 250 characters |
| `images/banner.png` | 1800 x 600, top of the page |
| `images/icon.png` | 512 x 512, project icon |
| `images/card-*.png` | 1600 x 900, one per subject |
| `images/header-*.png`, `images/divider.png` | Transparent section headings and divider |
| `images/screenshots/*.jpg` | In-game pictures, also for the gallery |
| `source/render.cjs`, `source/fonts/` | Draws banner, icon, cards and headings |
| `source/icon-train.png` | The part of the forest picture that the icon shows |
| `source/capture.py`, `source/shots.txt` | Takes the pictures |

The page loads its images from the `main` branch of this repository, so they appear only while the repository is public. To use CurseForge's own image
hosting instead, upload `images/` there and replace the addresses.

## How the pictures were taken

All of them show the game itself, without shader packs, resource packs or image editing. They come from a private server on one computer with the
finished map, on 26 December 2026.

- **Staged by command:** the train was placed with `/lasttrain debug train` and stands still with its lamps on, creatures and bosses were called with
  commands, and the recording camera took the picture. Nobody was playing. The Brute stands beside the train in the yard, where it does not start its fight in the story.
- **Size:** most were taken at 3840 x 2160 and scaled down to 1920 x 1080.
- **From a played session:** `hud_bridge.jpg` was taken in version 0.1.0 while four automated players drove through chapter 5, hence the name "Bot2".
- **Cards and banner:** the pictures in them are cropped and framed, the banner's and the icon's are brightened, and backgrounds are blurred. No generated images are used.

## Doing it again

```
./gradlew classes createLaunchScripts
python marketing/source/capture.py start <world folder>             # keeps running; stop it with Ctrl+C
python marketing/source/capture.py run marketing/source/shots.txt   # in a second terminal, when the game has joined
```

The pictures are written to `run/marketing/shots/`. `shots.txt` collects the positions and commands of the published pictures; choose, scale and copy
them to `images/screenshots/` yourself. Then draw the artwork:

```
node marketing/source/render.cjs              # everything
node marketing/source/render.cjs card-train   # one
```

It uses Playwright if installed, and otherwise Edge or Chrome.
