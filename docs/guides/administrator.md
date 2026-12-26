# Administrator commands

Everything starts with `/lasttrain`. In the server console, leave out the `/`. All commands except `/lasttrain status` need operator level 2; give it with
`op <name>` in the console. The camera commands use the level set in `recording.permission_level`, also 2 unless you change it.

`Tab` completes names of checkpoints, objectives, encounters, radio lines and places.

## Running the adventure

| Command | What it does |
|---|---|
| `/lasttrain start` | Begins chapter 1 and **deletes all checkpoints**. Refused while an adventure is running |
| `/lasttrain status` | Chapter, time, objectives, train, players and checkpoints. Open to everyone |
| `/lasttrain pause` | Holds the story and the encounters |
| `/lasttrain resume` | Goes on |
| `/lasttrain chapter 3` | Begins a chapter from its start, 1 to 8, for a retake |
| `/lasttrain reset` | Ends the adventure, puts everything back to before chapter 1 and **deletes all checkpoints** |

## Checkpoints

The game saves checkpoints by itself. These commands add your own.

| Command | What it does |
|---|---|
| `/lasttrain checkpoint` | Saves one called `manual` |
| `/lasttrain checkpoint save before_bridge` | Saves one with a name: one word, small letters, digits and underscores |
| `/lasttrain checkpoint list` | Shows the names |
| `/lasttrain restore` | Goes back to the latest |
| `/lasttrain restore before_bridge` | Goes back to a chosen one |

If restoring reports that something was only partly restored, it names the parts. Begin the chapter again if the crew needs them.

## The director

The director decides when creatures come between the scripted moments.

| Command | What it does |
|---|---|
| `/lasttrain director` | What it is doing and why |
| `/lasttrain director off` | No unscripted encounters, for calm takes. `on` brings them back |
| `/lasttrain director intensity 60` | How hard it pushes, 0 to 200 percent |
| `/lasttrain director seed 1234` | Sets the seed. Without a number it shows the current one |
| `/lasttrain director play` | Followed by the name of an encounter: starts it now |

## When something is stuck

Try these in order. Each one interferes more than the one before.

1. `/lasttrain status` shows what the game is waiting for.
2. `/lasttrain debug problems` lists errors in the chapter files and actions that failed.
3. `/lasttrain debug objective ch1_fuel` completes one objective.
4. `/lasttrain debug skip` ends the current step of the story.
5. `/lasttrain restore` goes back to the latest checkpoint.
6. `/lasttrain chapter 1` begins the chapter again.

| Other tools | What it does |
|---|---|
| `/lasttrain debug train 400` | Puts the train at a point of the line, in blocks from its start, 80 to 6490 |
| `/lasttrain debug wipe` | Treats the crew as lost, to test the return to the checkpoint |
| `/lasttrain debug radio ch1_wake` | Plays a radio line |
| `/lasttrain debug weather rain` | Changes the weather for everyone. `auto` gives it back to the story |
| `/lasttrain debug simulate` | Plays all chapters in the background without the game and reports dead ends |

`debug fx`, `debug collapse`, `debug scenery` and `debug action` are for people who build the adventure. A collapse changes the map until it is restored.

## Filming

See the [recording guide](recording.md) for how these are used.

| Command | What it does |
|---|---|
| `/lasttrain cinematic on` | Makes you a recording camera. Add a name to do it for someone else |
| `/lasttrain cinematic off` | Back into the adventure, at the place you left |
| `/lasttrain cinematic goto depot.cam_departure` | Moves the camera to a place |
| `/lasttrain cinematic shot depot.cam_departure 3840 2160` | A picture of that place without interface. Place and size may be left out |
| `/lasttrain cinematic play my_path` | Plays a saved camera path. `stop` ends it |
| `/lasttrain cinematic slowmo 25` | The world at 25 percent speed, for everyone. 100 ends it |

## Server settings

`config/lasttrain-server.toml`, or `world/serverconfig/lasttrain-server.toml` to override it for one world.

| Setting | Default | Meaning |
|---|---|---|
| `players.friendly_fire` | false | Whether players can hurt each other |
| `players.friendly_fire_damage` | 50 | Percent of normal damage when they can |
| `encounters.difficulty` | NORMAL | STORY, NORMAL or HARD: how many creatures come, how much they endure, how hard they hit |
| `director.max_creatures` | 28 | Most hostile creatures at once. Lower it first if the server struggles |
| `director.max_aboard` | 8 | Most of them on the train at once |
| `director.intensity` | 100 | As the command above |
| `director.recovery_seconds` | 25 | Shortest quiet time after a fight |
| `director.emergency_supplies` | true | Refills the supply locker when the crew cannot continue without it |
| `director.emergency_supply_seconds` | 75 | How long they must lack it first |
| `director.straggler_recovery` | true | Brings players who fall far behind back to the train |
| `recording.permission_level` | 2 | Operator level for the camera |
| `recording.slow_motion` | true | Whether cameras may slow the server down |
