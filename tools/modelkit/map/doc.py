"""Writes docs/MAP_BLOCKS.md from blocks.json."""
import os

import mapblocks as mb

TITLES = dict(ground="Ground", masonry="Masonry", metal="Metal", structure="Structure", pipes="Pipes and cables", windows="Windows", fences="Fences", consoles="Consoles and machines",
              lamps="Lamps", storage="Storage and yard goods", furniture="Furniture and clutter", barricades="Barricades", wrecks="Wrecks and vehicle parts", signs="Signs", decals="Decals and plants",
              infection="Infection", gates="Gates")
SHORT = {"axis": "`axis` x y z", "flat_axis": "`axis` x z", "stairs": "stairs: `facing` `half` `shape` `waterlogged`", "slab": "slab: `type` `waterlogged`", "pane": "`north` `east` `south` `west` `waterlogged`",
         "edge": "`north` `east` `south` `west`", "pipe": "`north` `east` `south` `west` `up` `down`", "multiface": "`north` `east` `south` `west` `up` `down`", "plate": "`half` top bottom",
         "ladder": "`facing` `waterlogged`", "door": "`facing` `half` upper lower, `hinge`, `open`, `powered`", "cube": "none", "cross": "none", "gate_core": "none", "invisible": "none"}

HEAD = """# Map blocks

Every decorative block of the map, for zone builders and `tools/mapkit`. All ids are in the namespace `lasttrain:`. The data is in
`src/main/resources/lasttrain/blocks.json`; this page is generated with it by `python tools/modelkit/map/blocks.py`. {count} blocks.

## Use from Python

`tools/modelkit/map/mapblocks.py` needs nothing but `blocks.json`:

```python
import mapblocks as mb
mb.properties("sandbags_barricade")   # allowed block states: {{"facing": [...], "turn": [...], "variant": [...]}}
mb.default("steel_grating")           # {{"half": "top"}}
mb.prop("wrecked_car", yaw=-66)       # every block of a large prop: [((dx, dy, dz), state), ...]
mb.boxes("ballast", {{"layers": "11"}}) # collision boxes in 1/16 block
mb.light("tube_light", {{"mode": "on"}})
mb.occludes("cracked_concrete")       # full and opaque
```

## Rules

- **Looks vary by themselves.** Surfaces have up to five pictures that the game mixes by position. There is nothing to set.
- **Props** (consoles, furniture, wrecks) may fill many blocks. Always place them with `mb.prop`, which returns one state per block. Their front
  looks along `yaw` (0 south, 90 west, 180 north, -90 east), in steps of 22.5 degrees: `facing` plus `turn`. Props without `turn` stand against a
  wall and take quarter turns only. A prop's position is the middle of its footprint, on the ground. "Size" is width x height x length.
- **`mode`** is `off`, `on` or `fault` on everything electrical, and the light changes with it. A block whose table row names two modes looks `off` in `fault`.
  In play, `set_prop` (action) or `worldgen.WorldProps.set` changes every such block beside an anchor, so place consoles within 2 blocks of theirs.
- **Decals** (`north`, `up` and so on) sit in the empty block next to the surface: `down=true` lies on the block below, `north=true` on the block to
  the north. They have no collision. One block can carry several sides.
- **`railing`** goes in the block above the floor, on the edges you name. It cannot be jumped. **`steel_grating`** `half=top` is level with a full block.
- **`steel_ladder`** and vanilla ladders: `facing` looks away from the wall.
- **Pipes** draw an arm for each side that is true. Set both neighbours, or the joint has a gap.
- **`ballast`** has 16 heights per block. The surface under the track lies 0.31 to 0.38 below the rail top (docs/reference/map-track-bed.md).
- Full blocks stop light. Everything else lets it pass, also `truss`, beams, gratings and grated stairs.

## Gates and blockers

Put one `gate_core` in the middle of the opening at each of these anchors: the block that contains the anchor's `pos` plus one block up
(`floor(x), floor(y + 1), floor(z)`). It is invisible and has no collision. The game draws the gate along the track's true direction and fills the
opening with invisible solid blocks while it is closed. It only fills air, so leave the opening (5 blocks to each side, 8 high) empty above the track
bed. Without the core the gate appears only once a mission uses it. Frames stand from 4.6 blocks sideways; let them cut into walls or stand free.

| Anchor | Needs around it |
|---|---|
{gates}

`valley.rockslide_blocker` has no gate. Fill the anchor's box with real rubble (`broken_concrete`, `cobblestone`, `rubble_layer`, `i_beam_rusted`);
`clear_blocker` removes what is inside the box, `set_blocker` puts it back.

"""
NEEDS = {"depot.rail_gate": "Posts at 4.6 to 5.8 on both sides, roller housing from 8.4 to 10.4 up", "city.switch_blocker": "Flat, empty ground from side -6 to -10, 3 blocks before to 6 blocks after the anchor, 3 high: the flatcar comes to rest there",
         "military.blast_gate": "Pockets of 10.6 blocks to each side, 9.8 high, 3.3 deep", "evac.departure_gate": "Tower from 4.6 to 6.8 on both sides, 14.2 high; the lower half sinks 4.7 into the ground",
         "tunnel.blast_door": "Solid ceiling above 8.6 that hides the raised door (it reaches 16.4). World starts with it open",
         "haven.sea_gate": "Pockets of 10.6 blocks to each side inside the sea wall, 9.8 high, 3.3 deep, like `military.blast_gate`"}


def states(name):
    b = mb.BLOCKS[name]
    k = b["kind"]
    if k == "layers":
        return f"`layers` 1..{b['layers']}"
    if k == "mounted":
        return "`facing` (6 sides, away from its surface), `mode` " + " ".join(b["modes"])
    if k == "prop":
        s = ["`facing`"]
        if b.get("turns"):
            s.append("`turn` 0..3")
        if b.get("modes"):
            s.append("`mode` " + " ".join(b["modes"]))
        if b.get("variants"):
            s.append(f"`variant` 0..{b['variants'] - 1}")
        if b.get("parts", 1) > 1:
            s.append(f"`part` 0..{b['parts'] - 1}")
        return ", ".join(s)
    return SHORT[k]


def main():
    out = [HEAD.format(count=len(mb.BLOCKS), gates="\n".join(f"| `{a}` | {t} |" for a, t in NEEDS.items()))]
    for g, title in TITLES.items():
        names = [n for n, b in mb.BLOCKS.items() if b["group"] == g]
        if not names:
            continue
        sized = any(mb.BLOCKS[n]["kind"] == "prop" for n in names)
        out.append(f"## {title}\n\n| Id | " + ("Size | " if sized else "") + "Block states | Light | Use |\n|---|" + ("---|" if sized else "") + "---|---|---|\n")
        for n in names:
            b = mb.BLOCKS[n]
            l = str(b.get("light", "")) or "/".join(map(str, b.get("light_by_mode", [])))
            use = b["about"] + (". No collision" if b.get("collision") is False and b["kind"] in ("prop", "cross") else "")
            out.append(f"| `{n}` | " + (("x".join(map(str, b["size"])) if "size" in b else "1x1x1") + " | " if sized else "") + f"{states(n)} | {l or '-'} | {use} |\n")
        out.append("\n")
    with open(os.path.join(mb.ROOT, "docs/MAP_BLOCKS.md"), "w", encoding="utf-8", newline="\n") as f:
        f.write("".join(out).rstrip() + "\n")
    print("docs/MAP_BLOCKS.md written")


if __name__ == "__main__":
    main()
