"""The Infected: one skeleton, three looks built separately so that each has its own outline."""
from common import Animations, Model, animation, box, loop, paths, wave
from motion import Rig, gait, settle
from paint import GLOW, SKIN, bone, cloth, dot, flesh, growth, hair, on_face, rubber, solid_glow
from kit import Mat

LOOKS = ("depot_worker", "civilian", "hazmat")


def face(skin, veins, left_eye=True, right_eye=True, mouth=True):
    """Sunken sockets, a hole for a nose, lips drawn back from the teeth. The model's left eye is on the right of the picture."""
    def draw(img, g, w, h, rng):
        m = w // 2
        y = int(h * 0.36)
        for side, lit in ((-1, right_eye), (1, left_eye)):
            x = m + (-5 if side < 0 else 1)
            dot(img, g, x, y - 1, 4, 5, "#1d1513")
            dot(img, g, x, y + 4, 3, 1, "#3a2520")
            if lit:
                dot(img, g, x + 1, y + 1, 2, 2, "#3f7d24", 0.55)
                dot(img, g, x + (1 if side > 0 else 2), y + 1, 1, 2, "#b9ff7a", 1.0)
            else:
                dot(img, g, x + 1, y + 1, 2, 2, "#090606")
        dot(img, g, m - 1, y + 4, 2, 2, "#20120f")
        if mouth:
            b = h - 3
            dot(img, g, m - 3, b, 6, 3, "#1c0807")
            dot(img, g, m - 4, b + 1, 1, 2, "#3a1512")
            dot(img, g, m + 3, b, 1, 2, "#3a1512")
            for i, x in enumerate(range(m - 3, m + 3)):
                if i != 3:
                    dot(img, g, x, b, 1, 1, ("#a39367", "#8a7a52", "#b3a474")[i % 3])
    return on_face(flesh(skin, veins * 0.35, 0.35), "north", draw)


def shell(b, at, size, skin, cover, puff=0.45, **kw):
    """Flesh with clothing round it. The holes in the clothing are real."""
    b.cube(at, size, skin, **kw)
    if cover:
        b.cube(at, size, cover, inflate=puff, **kw)


def build(look):
    m = Model(f"infected_{look}", density=2, seed=LOOKS.index(look))
    haz, dep, civ = look == "hazmat", look == "depot_worker", look == "civilian"
    tone = SKIN["grey"] if dep else SKIN["pale"] if civ else SKIN["wax"]
    skin = flesh(tone, 0.35, 0.35)
    sick = flesh(tone, 0.95, 0.4)
    claw = bone("#6d6350", 0.8)
    if dep:
        top = cloth("#3a4650", 0.34, blood=0.35, seams=(0.5,), stripes=((0.56, 0.70, "#a9a792", 0.10),))
        sleeve = cloth("#3a4650", 0.38, hem=0.25, stripes=((0.55, 0.72, "#a9a792", 0.10),))
        trousers = cloth("#343e47", 0.30, seams=(0.15,), dirt=0.75)
        shin = cloth("#343e47", 0.42, hem=0.45, dirt=0.95, stripes=((0.2, 0.36, "#9a9884", 0.08),))
        boot = rubber("#2b231c")
    elif civ:
        top = cloth("#5a4632", 0.42, blood=0.6, seams=(0.44, 0.56), pockets=((0.08, 0.62, 0.36, 0.86), (0.64, 0.62, 0.92, 0.86)))
        sleeve = cloth("#5a4632", 0.45, hem=0.5, blood=0.5)
        trousers = cloth("#2f3a4a", 0.36, seams=(0.88,), blood=0.4)
        shin = cloth("#2f3a4a", 0.5, hem=0.6, dirt=0.9)
        boot = rubber("#3b2e26")
    else:
        top = cloth("#a28a38", 0.2, blood=0.4, seams=(0.5,), weave=False, dirt=0.65)
        sleeve = cloth("#a28a38", 0.24, hem=0.12, weave=False, dirt=0.7)
        trousers = cloth("#97802f", 0.18, weave=False, dirt=0.8)
        shin = cloth("#97802f", 0.24, weave=False, dirt=0.95)
        boot = rubber("#1d2220", 0.2)

    root = m.bone("root")
    hips = m.bone("hips", "root", (0, 13.5, 0))
    shell(hips, *box(0, 12.6, 0, 7.4, 3.8, 4.4), skin, trousers, 0.5)
    if dep:  # tool belt with a pouch and a dangling spanner
        hips.cube(*box(0, 15.2, 0, 8.8, 1.4, 5.8), rubber("#33261a"))
        hips.cube(*box(4.6, 12.6, -0.4, 1.8, 3.2, 3.2), Mat.cloth("#4a3624", 0.7), rot=(0, 0, 8))
        hips.cube(*box(-4.7, 10.2, 0.6, 0.6, 5.2, 1.2), Mat.steel("#6f7276", 0.6), rot=(6, 0, -10))
    if civ:  # shirt tails under the jacket
        hips.cube(*box(0, 10.2, 0, 7.8, 5.4, 5.0), cloth("#77705f", 0.45, hem=0.75, blood=0.7), inflate=0.55, faces=("north", "south", "east", "west"))

    # Trunk: narrow waist, sprung ribs, one side opened by the infection.
    torso = m.bone("torso", "hips", (0, 16, 0.2), (11, -5, 4))
    shell(torso, *box(0, 15.6, 0.1, 6.6, 4.0, 3.9), sick, None if civ else top, 0.45)
    chest = flesh(tone, 0.85, 0.5, ribs=4)
    shell(torso, *box(0, 19.2, 0, 8.4, 6.0, 4.9), chest, top, 0.55)
    torso.cube(*box(0, 24.6, 0.4, 6.0, 1.4, 3.6), skin)
    if civ:  # ribs standing out of the open left side
        for i in range(4):
            torso.cube(*box(3.5, 19.4 + i * 1.35, -2.75, 3.4 - i * 0.35, 0.65, 0.8), bone(), rot=(0, -24, -9), pivot=(1.6, 19.6 + i * 1.35, -2.6))
        torso.cube(*box(2.5, 19.6, -2.0, 3.0, 4.8, 1.4), growth(heat=0.9))
        torso.cube(*box(0, 13.6, 0.1, 8.6, 6.4, 5.2), cloth("#5a4632", 0.5, hem=0.7, blood=0.5), inflate=0.6, faces=("east", "west", "south"))
        torso.cube(*box(0, 24.0, 2.3, 7.0, 3.0, 1.6), cloth("#4b3a29", 0.3, hem=0.3), rot=(-14, 0, 0))  # torn collar
    if dep:
        torso.cube(*box(-4.6, 23.0, 0.2, 4.4, 3.6, 4.6), growth(heat=0.8), rot=(0, 0, 14))
        torso.cube(*box(-3.0, 25.4, 1.4, 2.6, 2.4, 2.6), growth(heat=1.0), rot=(12, 20, 0))
        torso.cube(*box(-5.6, 25.6, 0.0, 1.0, 3.0, 1.0), bone(), rot=(8, 0, 26))
        torso.cube(*box(2.6, 18.8, -2.85, 1.0, 7.0, 0.5), rubber("#5c5a4c"), rot=(0, 0, -6))  # overall strap, hanging by one end
        torso.cube(*box(3.6, 15.0, -3.2, 1.0, 4.2, 0.4), rubber("#5c5a4c"), rot=(-8, 0, 16))
    if haz:
        torso.cube(*box(1.9, 17.2, 4.4, 3.6, 8.4, 3.4), Mat.painted("#6b7468", 0.7, stripe=(0.2, 0.3, "#a28a38")), rot=(0, 0, 5))  # one cylinder left
        torso.cube(*box(1.9, 25.4, 4.4, 1.6, 1.4, 1.6), Mat.steel("#7d8076", 0.5), rot=(0, 0, 5))
        torso.cube(*box(-2.3, 17.6, 3.2, 1.6, 6.6, 1.2), Mat.steel("#4b4f48", 0.8), rot=(0, 0, -9))  # empty bracket
        torso.cube(*box(-3.4, 20.0, -2.9, 3.4, 3.6, 1.0), growth(heat=1.0), rot=(0, 0, 9))
        torso.cube(*box(2.2, 21.4, -3.1, 2.8, 2.0, 0.5), Mat.painted("#d0cbb4", 0.5), rot=(0, 0, -7))  # badge

    head = m.bone("head", "torso", (0, 25.2, -0.4), (-6, 7, 9))
    head.cube(*box(0, 24.8, -0.2, 3.4, 2.4, 3.2), sick)  # neck
    if haz:
        hood(head)
    else:
        head.cube(*box(0, 27.6, -0.9, 6.6, 5.6, 7.0), face(tone, 0.5, left_eye=not civ))
        head.cube(*box(0, 26.6, -1.9, 5.2, 1.4, 4.6), flesh(tone, 0.6, 0.7))  # cheeks falling in towards the jaw
    jaw = m.bone("jaw", "head", (0, 27.2, 0.6), (16 if civ else 8, 0, -5))
    if not haz:
        jaw.cube(*box(0, 25.5, -2.3, 4.8, 1.3, 4.0), flesh(tone, 0.4, 0.8))
        jaw.cube(*box(0, 26.6, -3.7, 4.0, 0.8, 0.7), bone("#a99a6c", 0.7))
    if dep:
        hat(m)
    if civ:
        head.cube(*box(0, 29.6, 0.2, 7.0, 4.2, 6.4), hair("#241d18", 1.0, 0.45), inflate=0.3)
        head.cube(*box(-3.3, 24.4, 0.6, 1.0, 8.0, 5.4), hair("#241d18", 1.0, 0.8), rot=(0, 0, -5))
        head.cube(*box(0.2, 23.6, 3.0, 6.8, 9.6, 1.0), hair("#241d18", 1.0, 0.7), rot=(7, 0, 0))
        head.cube(*box(2.4, 30.2, -4.5, 2.6, 3.4, 0.6), hair("#241d18", 1.0, 0.9), rot=(-4, 0, 12))

    # Left arm: nearly human. Right arm: longer, heavier, changed.
    arm_l = m.bone("arm_l", "torso", (4.9, 24.2, 0.1), (-8, 0, 9))
    shell(arm_l, *box(5.5, 17.6, 0.1, 2.9, 7.4, 3.1), skin, sleeve, 0.45)
    fore_l = m.bone("forearm_l", "arm_l", (5.5, 17.9, 0.4), (-20, 0, 0))
    shell(fore_l, *box(5.5, 11.6, 0.2, 2.3, 6.4, 2.4), sick, sleeve if haz else None, 0.4)
    hand(m, "hand_l", "forearm_l", 5.5, 11.8, 0.2, 1.0, skin if not haz else rubber("#1d2220"), claw)
    arm_r = m.bone("arm_r", "torso", (-4.9, 23.8, 0.1), (-14, 0, -11))
    shell(arm_r, *box(-5.7, 16.6, 0.0, 3.4, 8.0, 3.6), sick, None if civ else sleeve, 0.45)
    if civ:
        arm_r.cube(*box(-5.7, 21.4, 0.0, 3.4, 3.4, 3.6), sleeve, inflate=0.5)
    fore_r = m.bone("forearm_r", "arm_r", (-5.7, 16.9, 0.3), (-26, 0, 0))
    fore_r.cube(*box(-5.7, 9.2, 0.1, 3.0, 7.8, 3.1), flesh(tone, 1.0, 0.55))
    fore_r.cube(*box(-6.9, 11.2, 0.5, 1.5, 4.6, 2.4), growth(heat=0.7), rot=(0, 0, 7))
    fore_r.cube(*box(-6.6, 13.6, 1.6, 0.8, 3.6, 0.8), bone(), rot=(-30, 0, 14))
    hand(m, "hand_r", "forearm_r", -5.7, 9.4, 0.1, 1.35, flesh(tone, 0.7, 0.6), claw)

    for side, s in (("l", 1), ("r", -1)):
        x = 2.1 * s
        leg = m.bone(f"leg_{side}", "hips", (x, 13.4, 0), (-6 if s > 0 else 3, 0, 1.5 * s))
        shell(leg, *box(x, 7.0, 0, 3.4, 6.8, 3.7), skin, trousers, 0.45)
        low = m.bone(f"shin_{side}", f"leg_{side}", (x, 7.2, 0.2), (12 if s > 0 else 5, 0, 0))
        bare = civ and s > 0
        shell(low, *box(x, 1.4, 0.3, 2.7, 6.0, 2.9), sick if bare else skin, shin, 0.42)
        foot = m.bone(f"foot_{side}", f"shin_{side}", (x, 1.6, 0.5), (-6 if s > 0 else -8, 6 * s, 0))
        if bare or dep and s < 0:
            foot.cube(*box(x, 0, -0.9, 2.8, 1.5, 4.8), flesh(tone, 0.6, 0.8))
            foot.cube(*box(x, 0, -3.6, 2.6, 0.9, 1.2), claw)
        else:
            foot.cube(*box(x, 0, -0.8, 3.4, 1.9, 5.6), boot)
            foot.cube(*box(x, 1.6, 0.6, 3.6, 2.6 if not haz else 4.0, 3.7), boot)
    m.save(*paths(f"infected_{look}"))


def hand(m, name, parent, x, y, z, k, skin, claw):
    s = 1 if x > 0 else -1
    b = m.bone(name, parent, (x, y, z), (-10, 0, -4 * s))
    b.cube(*box(x, y - 2.2 * k, z, 1.5 * k, 2.4 * k, 2.4 * k), skin)
    for i, dz in enumerate((-0.85, 0, 0.85)):
        b.cube(*box(x - 0.1 * s, y - (4.3 + 0.4 * (i == 1)) * k, z + dz * k, 0.65 * k, 2.4 * k, 0.6 * k), skin, rot=(dz * 7, 0, 9 * s), pivot=(x, y - 2.0 * k, z + dz * k))
        b.cube(*box(x + 0.25 * s * k, y - (5.3 + 0.5 * (i == 1)) * k, z + dz * k, 0.42 * k, 1.5 * k, 0.42 * k), claw, rot=(dz * 7, 0, -6 * s), pivot=(x, y - 4.0 * k, z + dz * k))
    b.cube(*box(x - 0.9 * s * k, y - 3.0 * k, z - 0.9 * k, 0.6 * k, 1.9 * k, 0.6 * k), skin, rot=(-20, 0, 34 * s), pivot=(x - 0.6 * s, y - 1.4 * k, z - 0.8 * k))


def hat(m):
    """A cracked hard hat, half off, with a dead lamp. Its own bone, so that some workers can have lost it."""
    b = m.bone("extra", "head", (0, 32, 0), (-7, 4, 6))
    shell_ = Mat.painted("#a8842a", 0.75, "#5b4524", scratches=True)
    b.cube(*box(0, 32.2, -0.5, 7.8, 2.9, 8.2), shell_)
    b.cube(*box(0, 34.9, -0.4, 5.6, 1.0, 6.4), shell_)
    b.cube(*box(0, 35.6, -0.4, 1.2, 0.7, 7.0), shell_)
    b.cube(*box(0, 31.8, -5.2, 7.0, 0.7, 2.6), shell_, rot=(9, 0, 0))
    b.cube(*box(0.4, 33.0, -5.2, 2.6, 2.0, 1.4), rubber("#2c2d2e"))
    b.cube(*box(0.4, 33.4, -6.0, 1.7, 1.3, 0.4), Mat.glass("#4a5250", 1.0, cracks=2))


def hood(head):
    """Bio-suit hood: a cracked visor lit from inside by what looks out of it, and a mask with one filter."""
    suit = cloth("#a28a38", 0.10, weave=False, dirt=0.7, blood=0.35)
    head.cube(*box(0, 27.0, -0.6, 6.4, 6.0, 6.2), flesh(SKIN["wax"], 0.8, 0.5))
    head.cube(*box(0, 26.0, 0.0, 8.0, 8.4, 7.4), suit)
    head.cube(*box(0, 33.6, 0.4, 5.6, 1.4, 5.8), suit)
    head.cube(*box(0, 25.0, 0.4, 9.0, 2.0, 7.4), cloth("#8d772c", 0.2, hem=0.5, weave=False, dirt=0.9))

    def visor(img, g, w, h, rng):
        for side, x in ((-1, 2), (1, w - 6)):
            dot(img, g, x, h // 2 - 2, 4, 4, "#2f4a20", 0.35)
            if side > 0:
                dot(img, g, x + 1, h // 2 - 1, 2, 2, GLOW, 1.0)
                dot(img, g, x + 1, h // 2 - 1, 1, 1, "#f2ffd6", 1.0)
            else:
                dot(img, g, x + 1, h // 2, 2, 1, "#5fae35", 0.7)
        x, y = 1, h - 1
        for _ in range(w):  # a crack from corner to corner
            dot(img, g, x, y, 1, 1, "#aebaa6", 0.12)
            x, y = x + 1, y - int(rng.integers(0, 2))
        for _ in range(9):
            dot(img, g, int(rng.integers(0, w)), int(rng.integers(0, h)), 1, 1, "#3d100e")
    head.cube(*box(0, 28.6, -3.9, 6.8, 3.9, 0.9), on_face(Mat.flat("#15201a", 0.06), "north", visor))
    rim = rubber("#24282a", 0.2)
    for at in (box(0, 32.3, -4.1, 7.6, 0.8, 1.2), box(0, 27.9, -4.1, 7.6, 0.8, 1.2), box(3.7, 28.4, -4.1, 0.8, 4.2, 1.2), box(-3.7, 28.4, -4.1, 0.8, 4.2, 1.2)):
        head.cube(*at, rim)
    head.cube(*box(0, 25.6, -4.7, 3.8, 3.0, 2.6), rubber("#2b2f30", 0.2))
    head.cube(*box(2.9, 25.0, -5.3, 2.8, 2.8, 2.8), Mat.steel("#59605a", 0.6), rot=(0, -28, 12))
    head.cube(*box(3.6, 25.3, -6.7, 2.0, 2.0, 0.7), Mat.vents("#3b403c", 2), rot=(0, -28, 12), pivot=(2.9, 26.4, -5.3))
    head.cube(*box(-2.4, 24.8, -4.9, 1.6, 1.6, 1.4), growth(heat=1.0), rot=(0, 20, 0))  # where the other filter was
    for i in range(4):  # hose, torn off
        head.cube(*box(-1.6 - i * 0.5, 23.8 - i * 1.7, -4.7 + i * 0.35, 1.3, 1.9, 1.3), rubber("#1b1e1f", 0.25), rot=(10 + i * 7, 0, -12 - i * 3))


def animate():
    a = Animations()
    # ---------------------------------------------------------------- standing
    L = 3.2
    a.clip("idle", L, True)
    a.rot("idle", "torso", wave(L, (3, 0, 0), (2.4, 2.5, 1.5)))
    a.rot("idle", "head", loop({0: (4, -6, 4), 0.9: (8, 4, -3), 1.25: (2, 13, -11), 1.5: (4, 12, -9), 2.3: (9, -9, 6)}, L))
    a.rot("idle", "jaw", loop({0: (4, 0, 0), 1.2: (13, 0, 2), 1.6: (3, 0, 0), 2.6: (9, 0, -2)}, L))
    a.rot("idle", "arm_l", wave(L, (2, 0, 2), (4, 0, 2), 0.2))
    a.rot("idle", "arm_r", wave(L, (-3, 0, -3), (5, 0, 2), 0.55))
    a.rot("idle", "forearm_r", loop({0: (-6, 0, 0), 1.3: (-6, 0, 0), 1.42: (-22, 0, -6), 1.6: (-4, 0, 0)}, L))
    a.pos("idle", "hips", wave(L, (0.2, -0.35, 0), (0.45, 0.25, 0)))
    a.rot("idle", "leg_l", wave(L, (0, 0, 1), (1, 0, 1)))
    a.rot("idle", "leg_r", wave(L, (0, 0, -1), (-1, 0, 1)))
    # ---------------------------------------------------------------- walking: the right leg drags
    L = 1.3
    a.clip("walk", L, True)
    a.rot("walk", "leg_l", loop({0: (-33, 0, 0), 0.3: (-4, 0, 0), 0.65: (32, 0, 0), 0.95: (4, 0, 0), 1.12: (-30, 0, 0)}, L))
    a.rot("walk", "shin_l", loop({0: (4, 0, 0), 0.3: (6, 0, 0), 0.65: (14, 0, 0), 0.92: (48, 0, 0), 1.15: (12, 0, 0)}, L))
    a.rot("walk", "foot_l", loop({0: (-12, 0, 0), 0.15: (2, 0, 0), 0.65: (18, 0, 0), 0.95: (0, 0, 0)}, L))
    a.rot("walk", "leg_r", loop({0: (27, 0, -4), 0.35: (8, 0, -9), 0.6: (-18, 0, -8), 0.7: (-22, 0, -2), 1.0: (3, 0, 0)}, L))
    a.rot("walk", "shin_r", loop({0: (6, 0, 0), 0.35: (17, 0, 0), 0.6: (6, 0, 0), 0.75: (3, 0, 0)}, L))
    a.rot("walk", "foot_r", loop({0: (30, 22, 0), 0.4: (26, 30, 0), 0.68: (0, 14, 0), 1.0: (6, 10, 0)}, L))
    a.pos("walk", "hips", loop({0: (0.2, -0.9, 0), 0.3: (0.9, 0.1, 0), 0.65: (-0.3, -1.4, 0), 0.75: (-0.7, -1.5, 0), 1.0: (-0.6, -0.4, 0)}, L))
    a.rot("walk", "hips", loop({0: (0, -7, 0), 0.3: (0, 0, -4), 0.68: (3, 8, 7), 1.0: (0, 0, 3)}, L))
    a.rot("walk", "torso", loop({0: (7, 9, -3), 0.32: (4, 0, 3), 0.7: (13, -11, -7), 1.0: (7, 0, -2)}, L))
    a.rot("walk", "head", loop({0: (-2, -5, 4), 0.35: (2, 0, -4), 0.72: (12, 6, 9), 0.9: (-3, 4, 3)}, L))
    a.rot("walk", "jaw", wave(L, (8, 0, 0), (5, 0, 0), 0.3))
    a.rot("walk", "arm_l", loop({0: (15, 0, 3), 0.65: (-22, 0, 6), 1.0: (-6, 0, 3)}, L))
    a.rot("walk", "forearm_l", wave(L, (-14, 0, 0), (9, 0, 0), 0.5))
    a.rot("walk", "arm_r", loop({0: (-13, 0, -4), 0.7: (15, 0, -9), 0.85: (10, 0, -3)}, L))
    a.rot("walk", "forearm_r", wave(L, (-9, 0, 0), (8, 0, 0)))
    a.event("walk", 0.02, "step").event("walk", 0.68, "drag")
    # ---------------------------------------------------------------- running: thrown forward, arms reaching
    L = 0.62
    a.clip("run", L, True)
    for side, ph in (("l", 0.0), ("r", 0.5)):
        t = lambda f: round(((f + ph) % 1) * L, 4)
        leg = {t(0): (-46, 0, 0), t(0.25): (-4, 0, 0), t(0.5): (38, 0, 0), t(0.75): (-10, 0, 0)}
        shin = {t(0): (16, 0, 0), t(0.25): (14, 0, 0), t(0.5): (32, 0, 0), t(0.75): (82, 0, 0)}
        foot = {t(0): (-14, 0, 0), t(0.25): (0, 0, 0), t(0.5): (28, 0, 0), t(0.75): (10, 0, 0)}
        for bone_, keys in ((f"leg_{side}", leg), (f"shin_{side}", shin), (f"foot_{side}", foot)):
            a.rot("run", bone_, loop(dict(sorted(keys.items())), L))
    a.pos("run", "hips", wave(L, (0, -0.9, 0), (0, -1.1, 0), 0.08, twice=True))
    a.rot("run", "hips", wave(L, (6, 0, 0), (0, -11, 5)))
    a.rot("run", "torso", wave(L, (24, 0, 0), (0, 15, -6)))
    a.rot("run", "head", wave(L, (-24, 0, 2), (0, -9, 7)))
    a.rot("run", "jaw", wave(L, (20, 0, 0), (6, 0, 0), 0.2))
    a.rot("run", "arm_l", wave(L, (-46, 0, 12), (26, 0, 6), 0.5))
    a.rot("run", "forearm_l", wave(L, (-26, 0, 0), (16, 0, 0), 0.4))
    a.rot("run", "arm_r", wave(L, (-62, 0, -10), (22, 0, 5)))
    a.rot("run", "forearm_r", wave(L, (-14, 0, 0), (14, 0, 0), 0.1))
    a.rot("run", "hand_r", wave(L, (-14, 0, 0), (18, 0, 0), 0.2))
    a.event("run", 0.03, "step").event("run", 0.34, "step")
    # ---------------------------------------------------------------- blows
    a.clip("attack_swipe", 0.95)
    a.rot("attack_swipe", "torso", {0: (0, 0, 0), 0.3: (-9, -34, -6), 0.42: (-10, -37, -7), 0.55: (26, 34, 9), 0.68: (24, 28, 8), 0.95: (0, 0, 0)})
    a.rot("attack_swipe", "hips", {0: (0, 0, 0), 0.35: (0, -12, 0), 0.55: (4, 14, 0), 0.95: (0, 0, 0)})
    a.pos("attack_swipe", "hips", {0: (0, 0, 0), 0.35: (0, -0.8, 1.2), 0.55: (0, -1.6, -2.6), 0.95: (0, 0, 0)})
    a.rot("attack_swipe", "arm_r", {0: (0, 0, 0), 0.3: (-118, 0, 34), 0.42: (-126, 0, 42), 0.55: (-44, 28, 26), 0.68: (-12, 30, 30), 0.95: (0, 0, 0)})
    a.rot("attack_swipe", "forearm_r", {0: (0, 0, 0), 0.38: (-46, 0, 0), 0.55: (4, 0, 0), 0.95: (0, 0, 0)})
    a.rot("attack_swipe", "hand_r", {0: (0, 0, 0), 0.38: (30, 0, 0), 0.55: (-34, 0, 0), 0.95: (0, 0, 0)})
    a.rot("attack_swipe", "arm_l", {0: (0, 0, 0), 0.35: (-34, 0, 14), 0.55: (26, 0, 20), 0.95: (0, 0, 0)})
    a.rot("attack_swipe", "head", {0: (0, 0, 0), 0.35: (-10, 26, 6), 0.55: (-16, -18, -8), 0.95: (0, 0, 0)})
    a.rot("attack_swipe", "jaw", {0: (0, 0, 0), 0.3: (10, 0, 0), 0.5: (34, 0, 0), 0.75: (20, 0, 0), 0.95: (0, 0, 0)})
    a.rot("attack_swipe", "leg_l", {0: (0, 0, 0), 0.35: (4, 0, 0), 0.55: (-26, 0, 0), 0.95: (0, 0, 0)})
    a.rot("attack_swipe", "leg_r", {0: (0, 0, 0), 0.35: (-8, 0, 0), 0.55: (20, 0, 0), 0.95: (0, 0, 0)})
    a.event("attack_swipe", 0.5, "hit")

    a.clip("attack_door_bash", 1.1)
    for t0, big in ((0, 1.0), (0.55, 1.15)):
        pass
    a.rot("attack_door_bash", "torso", {0: (4, 0, 0), 0.32: (-22, 6, 0), 0.4: (-24, 7, 0), 0.5: (24, -3, 0), 0.6: (16, 0, 0), 0.72: (20, 0, 0), 1.1: (4, 0, 0)})
    a.pos("attack_door_bash", "hips", {0: (0, 0, 0), 0.38: (0, 0.2, 2.2), 0.5: (0, -1.2, -1.4), 0.6: (0, -1.0, -0.4), 1.1: (0, 0, 0)})
    a.rot("attack_door_bash", "arm_l", {0: (-60, 0, 0), 0.32: (-168, 0, 12), 0.4: (-172, 0, 12), 0.5: (-88, 0, -4), 0.6: (-94, 0, 0), 1.1: (-60, 0, 0)})
    a.rot("attack_door_bash", "arm_r", {0: (-60, 0, 0), 0.34: (-162, 0, -10), 0.41: (-168, 0, -12), 0.5: (-84, 0, 6), 0.6: (-90, 0, 0), 1.1: (-60, 0, 0)})
    a.rot("attack_door_bash", "forearm_l", {0: (-30, 0, 0), 0.36: (-58, 0, 0), 0.5: (-16, 0, 0), 1.1: (-30, 0, 0)})
    a.rot("attack_door_bash", "forearm_r", {0: (-30, 0, 0), 0.38: (-52, 0, 0), 0.5: (-10, 0, 0), 1.1: (-30, 0, 0)})
    a.rot("attack_door_bash", "head", {0: (0, 0, 0), 0.36: (18, 0, 8), 0.5: (-14, 0, -4), 0.6: (4, 0, 0), 1.1: (0, 0, 0)})
    a.rot("attack_door_bash", "jaw", {0: (4, 0, 0), 0.4: (6, 0, 0), 0.52: (30, 0, 0), 0.8: (12, 0, 0), 1.1: (4, 0, 0)})
    a.rot("attack_door_bash", "leg_l", {0: (0, 0, 0), 0.38: (-12, 0, 0), 0.5: (12, 0, 0), 1.1: (0, 0, 0)})
    a.rot("attack_door_bash", "leg_r", {0: (0, 0, 0), 0.38: (8, 0, 0), 0.5: (22, 0, 0), 1.1: (0, 0, 0)})
    a.event("attack_door_bash", 0.5, "bash")
    # ---------------------------------------------------------------- climbing: facing the wall, hand over hand
    L = 1.1
    a.clip("climb", L, True)
    a.rot("climb", "torso", wave(L, (-10, 0, 0), (0, 7, 6)))
    a.rot("climb", "head", wave(L, (-13, 0, 0), (4, -6, 4), 0.25))
    a.rot("climb", "jaw", wave(L, (12, 0, 0), (6, 0, 0), 0.4))
    a.rot("climb", "arm_l", loop({0: (-142, 0, 6), 0.45: (-76, 0, 2), 0.6: (-66, 0, 12), 0.85: (-122, 0, -16)}, L))
    a.rot("climb", "forearm_l", loop({0: (4, 0, 0), 0.45: (-44, 0, 0), 0.6: (-46, 0, 0), 0.85: (-50, 0, 0)}, L))
    a.rot("climb", "arm_r", loop({0: (-66, 0, -8), 0.1: (-60, 0, -14), 0.32: (-116, 0, 18), 0.55: (-138, 0, -6), 1.0: (-72, 0, -4)}, L))
    a.rot("climb", "forearm_r", loop({0: (-34, 0, 0), 0.1: (-38, 0, 0), 0.32: (-44, 0, 0), 0.55: (8, 0, 0), 1.0: (-30, 0, 0)}, L))
    a.rot("climb", "leg_l", wave(L, (-46, 0, 10), (30, 0, 4), 0.5))
    a.rot("climb", "shin_l", wave(L, (66, 0, 0), (34, 0, 0), 0.0))
    a.rot("climb", "leg_r", wave(L, (-46, 0, -10), (30, 0, 4), 0.0))
    a.rot("climb", "shin_r", wave(L, (66, 0, 0), (34, 0, 0), 0.5))
    a.pos("climb", "hips", wave(L, (0, 0, 0.4), (0.7, 0.8, 0), 0.1))
    a.rot("climb", "hips", wave(L, (-4, 0, 0), (0, 0, 6)))
    a.event("climb", 0.04, "grab").event("climb", 0.56, "grab")
    # ---------------------------------------------------------------- hurt, dying
    a.clip("stagger", 0.85)
    a.rot("stagger", "torso", {0: (0, 0, 0), 0.1: (-32, 20, 12), 0.3: (-20, 14, 10), 0.55: (22, -6, -5), 0.85: (0, 0, 0)})
    a.rot("stagger", "head", {0: (0, 0, 0), 0.08: (-36, -18, -14), 0.35: (16, 6, 12), 0.85: (0, 0, 0)})
    a.pos("stagger", "hips", {0: (0, 0, 0), 0.12: (0.8, -1.0, 2.6), 0.4: (0.4, -2.4, 1.6), 0.85: (0, 0, 0)})
    a.rot("stagger", "arm_l", {0: (0, 0, 0), 0.12: (-50, 0, 48), 0.4: (-20, 0, 24), 0.85: (0, 0, 0)})
    a.rot("stagger", "arm_r", {0: (0, 0, 0), 0.12: (-64, 0, -40), 0.4: (10, 0, -18), 0.85: (0, 0, 0)})
    a.rot("stagger", "leg_l", {0: (0, 0, 0), 0.15: (-24, 0, 6), 0.4: (-32, 0, 4), 0.85: (0, 0, 0)})
    a.rot("stagger", "shin_l", {0: (0, 0, 0), 0.15: (22, 0, 0), 0.4: (52, 0, 0), 0.85: (0, 0, 0)})
    a.rot("stagger", "leg_r", {0: (0, 0, 0), 0.15: (26, 0, -4), 0.4: (10, 0, -4), 0.85: (0, 0, 0)})
    a.rot("stagger", "shin_r", {0: (0, 0, 0), 0.4: (28, 0, 0), 0.85: (0, 0, 0)})
    a.event("stagger", 0.14, "step").event("stagger", 0.42, "step")

    a.clip("death", 1.5, "hold_on_last_frame")
    a.rot("death", "root", {0: (0, 0, 0), 0.35: (0, 0, 0), 0.62: (24, 6, 4), 0.86: (84, 10, 6), 0.95: (81, 10, 6), 1.05: (84, 10, 6), 1.5: (84, 10, 6)})
    a.pos("death", "root", {0: (0, 0, 0), 0.62: (0, -0.5, 0), 0.86: (0, 2.3, 6), 0.95: (0, 3.1, 6), 1.05: (0, 2.2, 6), 1.5: (0, 2.2, 6)})
    a.pos("death", "hips", {0: (0, 0, 0), 0.3: (0, -4.6, 1.0), 0.45: (0, -5.6, 1.4), 0.86: (0, -1.0, 0), 1.5: (0, 0, 0)})
    a.rot("death", "torso", {0: (0, 0, 0), 0.12: (-22, 14, 6), 0.42: (20, -4, 0), 0.86: (-8, 4, 3), 1.05: (-10, 6, 5), 1.5: (-9, 6, 5)})
    a.rot("death", "head", {0: (0, 0, 0), 0.12: (-30, 10, 0), 0.45: (28, 0, 8), 0.86: (-34, 30, 8), 1.0: (-12, 44, 10), 1.5: (-10, 46, 10)})
    a.rot("death", "jaw", {0: (0, 0, 0), 0.2: (26, 0, 0), 1.0: (20, 0, 6), 1.5: (17, 0, 6)})
    a.rot("death", "arm_l", {0: (0, 0, 0), 0.15: (-46, 0, 34), 0.5: (-18, 0, 12), 0.86: (-150, 0, -20), 1.05: (-166, 0, -38), 1.5: (-166, 0, -38)})
    a.rot("death", "forearm_l", {0: (0, 0, 0), 0.5: (-20, 0, 0), 0.95: (12, 0, 0), 1.5: (12, 0, 0)})
    a.rot("death", "arm_r", {0: (0, 0, 0), 0.15: (-20, 0, -40), 0.5: (12, 0, -10), 0.86: (20, 0, -34), 1.05: (24, 0, -26), 1.5: (24, 0, -26)})
    a.rot("death", "forearm_r", {0: (0, 0, 0), 0.5: (-20, 0, 0), 0.95: (28, 0, 0), 1.5: (28, 0, 0)})
    a.rot("death", "leg_l", {0: (0, 0, 0), 0.32: (-40, 0, 6), 0.45: (-46, 0, 8), 0.86: (-10, 0, 10), 1.5: (-6, 0, 12)})
    a.rot("death", "shin_l", {0: (0, 0, 0), 0.32: (88, 0, 0), 0.45: (100, 0, 0), 0.86: (24, 0, 0), 1.5: (16, 0, 0)})
    a.rot("death", "leg_r", {0: (0, 0, 0), 0.32: (-22, 0, -4), 0.45: (-26, 0, -4), 0.86: (4, 0, -14), 1.5: (2, 0, -16)})
    a.rot("death", "shin_r", {0: (0, 0, 0), 0.32: (72, 0, 0), 0.45: (84, 0, 0), 0.86: (40, 0, 0), 1.5: (34, 0, 0)})
    a.event("death", 0.42, "knees").event("death", 0.86, "fall")
    # ---------------------------------------------------------------- the alarm
    a.clip("alert_scream", 1.7)
    a.rot("alert_scream", "torso", {0: (0, 0, 0), 0.35: (26, 0, 0), 0.55: (-26, 0, 0), 0.8: (-29, 3, 2), 1.0: (-27, -3, -2), 1.25: (-28, 2, 1), 1.7: (0, 0, 0)})
    a.rot("alert_scream", "head", {0: (0, 0, 0), 0.35: (22, 0, 0), 0.55: (-34, 0, 0), 0.7: (-36, 7, 5), 0.85: (-36, -7, -5), 1.0: (-36, 7, 4), 1.15: (-35, -5, -4), 1.7: (0, 0, 0)})
    a.rot("alert_scream", "jaw", {0: (0, 0, 0), 0.35: (2, 0, 0), 0.55: (44, 0, 0), 1.25: (40, 0, 0), 1.7: (0, 0, 0)})
    a.rot("alert_scream", "arm_l", {0: (0, 0, 0), 0.35: (-16, 0, -4), 0.58: (30, 0, 46), 1.25: (26, 0, 42), 1.7: (0, 0, 0)})
    a.rot("alert_scream", "arm_r", {0: (0, 0, 0), 0.35: (-20, 0, 6), 0.58: (24, 0, -50), 1.25: (20, 0, -46), 1.7: (0, 0, 0)})
    a.rot("alert_scream", "forearm_l", {0: (0, 0, 0), 0.58: (-34, 0, 0), 1.25: (-30, 0, 0), 1.7: (0, 0, 0)})
    a.rot("alert_scream", "forearm_r", {0: (0, 0, 0), 0.58: (-30, 0, 0), 1.25: (-26, 0, 0), 1.7: (0, 0, 0)})
    a.pos("alert_scream", "hips", {0: (0, 0, 0), 0.35: (0, -1.6, 0.6), 0.55: (0, 0.3, -0.4), 1.3: (0, 0.2, -0.3), 1.7: (0, 0, 0)})
    a.rot("alert_scream", "leg_l", {0: (0, 0, 0), 0.35: (-14, 0, 4), 0.55: (4, 0, 6), 1.7: (0, 0, 0)})
    a.rot("alert_scream", "shin_l", {0: (0, 0, 0), 0.35: (26, 0, 0), 0.55: (4, 0, 0), 1.7: (0, 0, 0)})
    a.rot("alert_scream", "leg_r", {0: (0, 0, 0), 0.35: (-14, 0, -4), 0.55: (4, 0, -6), 1.7: (0, 0, 0)})
    a.rot("alert_scream", "shin_r", {0: (0, 0, 0), 0.35: (26, 0, 0), 0.55: (4, 0, 0), 1.7: (0, 0, 0)})
    a.event("alert_scream", 0.52, "scream")
    # ---------------------------------------------------------------- on the rooftops: almost still, following the train with the head
    L = 6.0
    a.clip("watch_rooftop", L, True)
    a.rot("watch_rooftop", "torso", wave(L, (12, 0, 2), (1.6, 3, 1.5)))
    a.rot("watch_rooftop", "head", loop({0: (14, -4, 14), 2.2: (15, 5, 16), 2.45: (12, 3, -12), 4.4: (15, -6, -14), 4.6: (14, -4, 13)}, L))
    a.rot("watch_rooftop", "jaw", wave(L, (6, 0, 0), (4, 0, 0), 0.3))
    a.rot("watch_rooftop", "arm_l", wave(L, (10, 0, 1), (2, 0, 1), 0.2))
    a.rot("watch_rooftop", "arm_r", wave(L, (9, 0, -1), (2, 0, 1), 0.6))
    a.pos("watch_rooftop", "hips", wave(L, (0, -0.2, 0), (0.5, 0.1, 0)))
    rig = Rig(paths("infected_hazmat")[0])
    feet = ("foot_l", "foot_r")
    for clip in ("idle", "walk", "attack_swipe", "attack_door_bash", "stagger", "alert_scream", "watch_rooftop"):
        settle(a, rig, clip, names=feet)
    settle(a, rig, "run", {0: 0.3, 0.1: 0, 0.2: 0.2, 0.27: 1.3, 0.31: 0.3, 0.41: 0, 0.51: 0.2, 0.58: 1.3, 0.62: 0.3}, names=feet)
    settle(a, rig, "death", names=("foot_l", "foot_r", "shin_l", "shin_r", "torso", "head", "hips"), depth=0.4)
    print("walk", gait(a, rig, "walk", feet), "run", gait(a, rig, "run", feet), "climb", gait(a, rig, "climb", ("hand_l", "hand_r"), axis=1, away=1))
    a.save(animation("infected"))


def main():
    for look in LOOKS:
        build(look)
    animate()


if __name__ == "__main__":
    main()
