"""Clips of the mounted gun: python tools/modelkit/combat/turret.py

The mesh belongs to the train (upgrade.mounted_defensive_weapon). Bones it may have: gun (cradle, turns with the pitch), barrel_l, barrel_r, belt,
drum, cover, handle. Axes are those of weaponkit.py with the barrels along -Z; combat.client.TurretRig turns them into the gun's own.
"""
from weaponkit import ASSETS, Item


def turret():
    it = Item("mounted_turret")
    # The gun fires every 0.1 s from alternate barrels, so each has 0.2 s: thrown back at once, home again before its next round.
    for side, name in ((-1, "l"), (1, "r")):
        it.clip(f"turret_fire_{name}", .2)
        it.pos(f"barrel_{name}", {0: (0, 0, 0), .025: (0, 0, 4.2), .06: (0, 0, 3.4), .15: (0, 0, .3), .2: (0, 0, 0)}, smooth=False)
        it.rot("gun", {0: (0, 0, 0), .03: (.55, -.28 * side, 0), .1: (.12, -.06 * side, 0), .2: (0, 0, 0)}, smooth=False)
        it.pos("gun", {0: (0, 0, 0), .03: (0, 0, .35), .2: (0, 0, 0)}, smooth=False)
        it.pos("belt", {0: (0, 0, 0), .1: (-.9, 0, 0), .101: (0, 0, 0), .2: (0, 0, 0)}, smooth=False)
        it.rot("cover", {0: (0, 0, 0), .03: (-1.2, 0, 0), .12: (0, 0, 0), .2: (0, 0, 0)}, smooth=False)

    # Locked open: barrels stand back, the cover is raised to let the heat out, and the cradle ticks as the metal shrinks.
    it.clip("turret_overheat", 1.6, True)
    for name, d in (("l", 0), ("r", .12)):
        it.pos(f"barrel_{name}", {0: (0, 0, 3.6), .4 + d: (0, 0, 3.75), .8 + d: (0, 0, 3.6), 1.2 + d: (0, 0, 3.7), 1.6: (0, 0, 3.6)})
    it.rot("cover", {0: (-24, 0, 0), .5: (-25.5, 0, 0), .9: (-23.5, 0, 0), 1.6: (-24, 0, 0)})
    it.rot("gun", {0: (-1.6, 0, 0), .31: (-1.6, 0, 0), .34: (-1.35, .1, 0), .42: (-1.6, 0, 0), 1.02: (-1.6, 0, 0), 1.05: (-1.4, -.1, 0), 1.14: (-1.6, 0, 0), 1.6: (-1.6, 0, 0)}, smooth=False)
    it.pos("handle", {0: (0, 0, 3), 1.6: (0, 0, 3)})

    # 3.1 s like reload_ticks 62; the rounds count at 2.0 s (insert_tick 40), when the new drum sits.
    it.clip("turret_reload", 3.1)
    it.rot("cover", {0: (0, 0, 0), .12: (-6, 0, 0), .38: (-82, 0, 0), .46: (-76, 0, 0), .54: (-78, 0, 0), 2.32: (-78, 0, 0), 2.52: (-4, 0, 0), 2.56: (0, 0, 0), 2.6: (-2.5, 0, 0), 2.66: (0, 0, 0), 3.1: (0, 0, 0)}, smooth=False)
    it.scale("belt", {0: 1, .56: 1, .6: 0, 2.04: 0, 2.08: 1, 3.1: 1}, smooth=False)
    it.pos("belt", {0: (0, 0, 0), 2.06: (3.5, 1.6, 0), 2.24: (.6, .7, 0), 2.32: (0, 0, 0), 3.1: (0, 0, 0)}, smooth=False)
    it.pos("drum", {0: (0, 0, 0), .55: (0, 0, 0), .68: (.6, .5, 0), .95: (6, -1.5, 1), 1.15: (10, -12, 3), 1.42: (10, -13, 3), 1.72: (6, -1.2, 1), 1.9: (.7, .6, 0), 2.0: (0, -.25, 0), 2.08: (0, 0, 0), 3.1: (0, 0, 0)}, smooth=False)
    it.rot("drum", {0: (0, 0, 0), .55: (0, 0, 0), .95: (0, 0, -14), 1.15: (0, 0, -40), 1.42: (0, 0, -34), 1.72: (0, 0, -12), 1.9: (0, 0, -3), 2.0: (0, 0, 0), 3.1: (0, 0, 0)}, smooth=False)
    it.scale("drum", {0: 1, 1.12: 1, 1.16: 0, 1.4: 0, 1.44: 1, 3.1: 1}, smooth=False)
    it.pos("handle", {0: (0, 0, 0), 2.62: (0, 0, 0), 2.78: (0, 0, 5), 2.84: (0, 0, 5), 2.9: (0, 0, 0), 3.1: (0, 0, 0)}, smooth=False)
    for name in "lr":
        it.pos(f"barrel_{name}", {0: (0, 0, 0), 2.64: (0, 0, 0), 2.78: (0, 0, 3), 2.84: (0, 0, 3), 2.9: (0, 0, 0), 3.1: (0, 0, 0)}, smooth=False)
    it.rot("gun", {0: (0, 0, 0), .3: (-2.5, 0, 0), .4: (-4.5, 0, 0), .6: (-4, 0, 0), 1.9: (-4, 0, 0), 2.0: (-5.2, 0, -.6), 2.12: (-4, 0, 0), 2.5: (-4.8, 0, 0), 2.75: (-3, 0, 0), 2.9: (-.6, 0, 0), 3.1: (0, 0, 0)}, smooth=False)
    it.anims.save(f"{ASSETS}/animations/item/mounted_turret.animation.json")


if __name__ == "__main__":
    turret()
