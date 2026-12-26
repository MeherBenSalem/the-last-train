# Carriage files: format of the extended sections (information, from `trainart`)

Files: `src/main/resources/lasttrain/carriages/<id>.json`, read through `CarriageDef.raw`. Written by `tools/modelkit/train_layout.py`, which
refuses to write a file in which a walkable link is blocked, a node cannot be reached, or a link names an unknown part.
All positions are carriage-local: `+Z` forward, `+Y` up, `+X` left, origin on the rail top.

| Section | Contents |
|---|---|
| `boxes`, `dynamic`, `ladders`, `ride`, `parts` | As before. All part and dynamic names are unchanged. `boxes` now includes furniture and equipment. |
| `nav.nodes[]` | `{id, kind, pos}`. `kind`: `floor`, `gangway`, `roof`, `step` (outside a side door), `hang` (clinging to the hull, no floor), `ground` (beside the track; `y` is nominal, snap to the terrain). |
| `nav.links[]` | `{a, b, kind, part?}`, usable both ways. `kind`: `walk`, `door`, `window`, `hatch`, `ladder`, `climb`. When `part` is given, the way is free only while `train.isOpen(carriage, part)`; otherwise the creature must break or open it first. |
| `nav.next[]` | Links from this carriage (`a`) to the one **behind** it (`b` is a node id there): `walk` over the gangway, `jump` along the roofs. |
| `lights[]` | `{id, group, kind, pos, color, radius, dir?, angle?, mount?}`. `group`: `mains` (lit while `power` = 1), `emergency` (red, while `power` = 0), `headlights` (`0/headlights`), `instrument`, `fire`, `beacon`. |
| `emitters[]` | `{id, kind, pos, dir, part?, mount?}`. `kind`: `exhaust`, `smoke`, `steam`, `sparks`, `arc`, `leak`, `wheel` (one per wheel, where it meets the rail), `tail` (rear end of the train, for the dust wake), `booster`, `muzzle`. With `mount`, only once that upgrade is installed. `exhaust_up_*` replace `exhaust_*` after `0/mount_engine`. |
| `mounts{}` | `{model, box, solids[], weld[]}` per upgrade. `weld` are the points for sparks. `solids` are extra collision boxes of the installed upgrade (see below). |
| `seats[]` | `{id, pos, yaw}`. `pos` is where the hips rest, `yaw` is relative to the carriage in Minecraft degrees. |

Moved parts: `1/fuse_box` and `1/cooling_manifold` now sit on the wall between two windows instead of in front of one (about 1 block).
The last carriage has a railed platform behind the rear gate, reaching to z = -9.4.

## Collision of installed upgrades

`mounts.<name>.solids` become solid when the value `<carriage>/<name>` reaches 1 (in core since 18:35).

## Checks

`python tools/modelkit/train/check.py [carriage ...]` reports faces that would flicker, solid boxes with nothing to see at them, visible things
in the walking line, and path links that lead through furniture. All four carriages are clean. Run it after any change of the layout.
