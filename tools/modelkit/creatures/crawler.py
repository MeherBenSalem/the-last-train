"""The Crawler: a body broken off at the waist that learned to walk on its hands. Elbows stand higher than the back; the spine trails behind."""
import math

from common import Animations, Model, animation, box, loop, paths, wave
from motion import Rig, gait, settle
from paint import bone, cloth, dot, flesh, growth, hair, on_face

SKIN = "#6f7a70"
RAW = "#5c2f2b"
LIMBS = ("limb_fl", "limb_fr", "limb_bl", "limb_br")
HANDS = ("hand_fl", "hand_fr", "hand_bl", "hand_br")


def face(img, g, w, h, rng):
    m = w // 2
    dot(img, g, 1, 1, w - 2, 4, "#100b0a")  # one long dark hollow with too many lights in it
    for x, y, c, k in ((m - 4, 2, "#c4ff8a", 1.0), (m + 2, 1, "#c4ff8a", 1.0), (m + 3, 3, "#5fae35", 0.6), (m - 2, 3, "#4b8a2a", 0.5), (m - 5, 4, "#4b8a2a", 0.4)):
        dot(img, g, x, y, 1, 1, c, k)
    dot(img, g, m - 1, 5, 2, 2, "#1d0f0d")


def build():
    m = Model("crawler", density=2, seed=23)
    skin, sick, raw = flesh(SKIN, 0.4, 0.45), flesh(SKIN, 0.95, 0.5), flesh(RAW, 0.6, 0.9, wet=0.35)
    back, claw = flesh(SKIN, 0.7, 0.5, ribs=4), bone("#5f5641", 0.7)
    shirt = cloth("#38423c", 0.55, hem=0.5, blood=0.6, dirt=0.8)
    m.bone("root")
    body = m.bone("body", "root", (0, 8, 0))
    spine = m.bone("spine", "body", (0, 8, 0), (4, 0, -4))
    spine.cube(*box(0, 5.4, -3.4, 7.8, 4.6, 6.6), back)
    spine.cube(*box(0, 5.6, -3.4, 7.8, 4.6, 6.6), shirt, inflate=0.5)
    spine.cube(*box(-2.6, 9.0, -3.8, 4.2, 2.2, 4.6), growth(heat=0.75), rot=(0, 0, 13))  # a hump of infection over one shoulder blade
    spine.cube(*box(-1.6, 10.6, -2.6, 2.2, 1.7, 2.4), growth(heat=1.0), rot=(10, 20, 16))
    spine.cube(*box(0.2, 5.8, 2.0, 5.2, 3.4, 5.4), sick)
    for i in range(5):
        spine.cube(*box(0.5, 9.6 - i * 0.18, -5.6 + i * 2.5, 1.1, 1.9 - i * 0.15, 1.2), bone("#8f8464", 0.6), rot=(-24, 0, 6))
    for i in range(3):  # ribs that no longer meet
        for s in (1, -1):
            spine.cube(*box(3.0 * s, 4.5, -4.6 + i * 2.1, 0.7, 3.6, 0.8), bone(), rot=(0, 0, -28 * s), pivot=(3.8 * s, 7.6, -4.6 + i * 2.1))
    tail = m.bone("tail", "spine", (0.3, 7.4, 4.4), (-10, 9, 0))
    tail.cube(*box(0.3, 6.0, 5.8, 3.6, 2.4, 3.2), raw)
    tail.cube(*box(0.3, 6.4, 6.4, 4.2, 2.6, 3.4), cloth("#2b2d30", 0.4, hem=0.8, dirt=0.9), inflate=0.4)
    for i in range(4):
        tail.cube(*box(0.3 + i * 0.25, 6.6 - i * 0.3, 7.9 + i * 1.5, 1.5 - i * 0.2, 1.3 - i * 0.12, 1.2), bone("#9c9070", 0.8), rot=(0, 8 * i, 0))
    end = m.bone("tail_end", "tail", (1.2, 5.8, 13.2), (-12, 14, 0))
    for i in range(4):
        end.cube(*box(1.3 + i * 0.2, 5.4 - i * 0.2, 13.9 + i * 1.35, 1.0 - i * 0.12, 0.9 - i * 0.1, 1.1), bone("#9c9070", 0.6))
    end.cube(*box(0.2, 5.0, 14.6, 0.8, 0.6, 4.6), raw, rot=(6, -16, 0))

    head = m.bone("head", "spine", (0, 8.4, -6.4), (4, -6, 14))
    head.cube(*box(0, 6.9, -7.0, 3.0, 2.8, 3.2), raw)
    skull = flesh(SKIN, 0.3, 0.5)
    head.cube(*box(0, 6.6, -10.2, 5.6, 4.6, 5.0), on_face(skull, "north", face))
    head.cube(*box(0, 7.6, -7.4, 6.0, 4.4, 3.6), skull)
    head.cube(*box(0, 6.2, -12.2, 4.6, 1.0, 1.6), bone("#a2966c", 0.7))
    for x, l in ((-1.8, 1.9), (-0.7, 1.1), (0.5, 1.3), (1.7, 2.2)):
        head.cube(*box(x, 6.3 - l, -12.6, 0.6, l, 0.6), bone("#a2966c", 0.5))
    lock = hair("#15171a", 1.0, 0.85)
    for x, y, z, l, a, b in ((-3.1, 11.8, -8.2, 6.0, -8, 8), (3.1, 11.6, -7.6, 7.0, 4, -10), (-1.5, 12.0, -5.8, 6.4, 40, 6), (1.4, 12.0, -5.6, 7.4, 46, -6)):
        head.cube(*box(x, y - l, z, 0.7 if abs(x) > 2 else 2.6, l, 2.8 if abs(x) > 2 else 0.7), lock, rot=(a, 0, b), pivot=(x, y, z))
    jaw = m.bone("jaw", "head", (0, 7.0, -7.6), (20, 0, 6))
    jaw.cube(*box(0, 5.4, -10.0, 4.6, 1.2, 4.8), raw)
    for x in (-1.6, -0.4, 0.9, 1.8):
        jaw.cube(*box(x, 6.4, -12.0, 0.5, 1.3, 0.5), bone("#a2966c", 0.6))

    # Shoulder, elbow high above the back, forearm coming down to a hook. Every limb has its own proportions.
    limb(m, "fl", 1, 3.6, 7.6, -5.2, 7.4, 44, 38, 26, skin, sick, claw, 1.15)
    limb(m, "fr", -1, -3.6, 7.6, -4.8, 8.6, 52, 46, 31, sick, raw, claw, 1.35)
    limb(m, "bl", 1, 2.6, 7.0, 2.4, 7.0, 42, -40, 25, sick, skin, claw, 1.0)
    limb(m, "br", -1, -2.4, 7.0, 3.0, 6.4, 38, -48, 28, skin, sick, claw, 1.0)
    m.save(*paths("crawler"))


def limb(m, name, s, x, y, z, up, rise, fan, lean, a, b, claw, k):
    """limb_ turns the whole limb round (fan: + forward, - back), rise_ lifts the upper part, fore_ hangs from its end and leans outwards,
    hand_ lies flat again. Three hinges in one plane, so the hand stays level whatever the turn."""
    m.bone(f"limb_{name}", "spine", (x, y, z), (0, fan * s, 0))
    top = m.bone(f"rise_{name}", f"limb_{name}", (x, y, z), (0, 0, rise * s))
    top.cube((x if s > 0 else x - up, y - 0.9 * k, z - 0.9 * k), (up, 1.8 * k, 1.8 * k), a)
    top.cube(*box(x + 1.5 * s, y - 1.4, z, 3.2, 2.8, 3.0), a)
    ex = x + (up - 0.4) * s
    down = (y + (up - 0.4) * math.sin(math.radians(rise)) - 1.0) / math.cos(math.radians(lean))
    low = m.bone(f"fore_{name}", f"rise_{name}", (ex, y, z), (0, 0, (lean - rise) * s))
    low.cube(*box(ex, y - down * 0.55, z, 1.7 * k, down * 0.55 + 0.9, 1.8 * k), b)
    low.cube(*box(ex - 0.1 * s, y - down, z + 0.1, 1.1 * k, down * 0.52, 1.2 * k), b)
    low.cube(*box(ex + 0.3 * s, y + 0.2, z + 0.2, 0.8, 2.6, 0.8), bone("#8f8464", 0.7), rot=(0, 0, -16 * s))  # elbow spur
    hy = y - down
    hand = m.bone(f"hand_{name}", f"fore_{name}", (ex, hy, z), (0, -fan * 0.7 * s, -lean * s))
    hand.cube(*box(ex, hy - 0.9, z - 0.3, 1.9 * k, 1.1, 2.3 * k), a)
    for i, dx in enumerate((-0.75, 0.05, 0.85)):
        far = 1.0 + 0.2 * (i == 1)
        hand.cube(*box(ex + dx * k, hy - 0.5, z - 2.3 * k * far, 0.55 * k, 0.7, 2.6 * k * far), b, rot=(14, -dx * 16, 0), pivot=(ex + dx * k, hy - 0.2, z - k))
        hand.cube(*box(ex + dx * 1.3 * k, hy - 0.2, z - 4.6 * k * far, 0.42 * k, 0.6, 2.6 * k * far), claw, rot=(-22, -dx * 16, 0), pivot=(ex + dx * k, hy + 0.3, z - 3.4 * k * far))


def swing(a, clip, name, keys):
    """Keys for one limb, written for the left side: (unused, turn, lift)."""
    s = 1 if name.endswith("l") else -1
    a.rot(clip, f"limb_{name}", {t: (0, y * s, 0) for t, (_, y, z) in keys.items()})
    a.rot(clip, f"rise_{name}", {t: (0, 0, z * s) for t, (_, y, z) in keys.items()})


def step_cycle(a, clip, L, turn, lift, order, duty=0.62):
    """Hands go round: pulled back on the ground for ``duty`` of the cycle, then lifted and thrown forward."""
    for name, ph in zip(("fl", "fr", "bl", "br"), order):
        s = 1 if name.endswith("l") else -1
        keys, fore = {}, {}
        for f, y, up in ((0, 1, 0), (duty / 3, 0.36, 0), (duty * 2 / 3, -0.34, 0), (duty, -1, 0), (duty + (1 - duty) * 0.5, 0.1, 1), (0.96, 1.02, 0.25)):
            t = round(((f + ph) % 1) * L, 4)
            keys[t] = (0, turn * y, lift * up)
            fore[t] = (0, 0, -lift * 0.35 * up * s)
        swing(a, clip, name, loop(dict(sorted(keys.items())), L))
        a.rot(clip, f"fore_{name}", loop(dict(sorted(fore.items())), L))


def mirror(a, clip, bone_, keys, names=("fl", "fr")):
    """Keys are written for the left side."""
    for n in names:
        if bone_ == "limb":
            swing(a, clip, n, keys)
        else:
            s = 1 if n.endswith("l") else -1
            a.rot(clip, f"{bone_}_{n}", {t: (x, y * s, z * s) for t, (x, y, z) in keys.items()})


def animate():
    a = Animations()
    front, rear, all4 = ("fl", "fr"), ("bl", "br"), ("fl", "fr", "bl", "br")
    # ---------------------------------------------------------------- waiting, low to the ground
    L = 3.0
    a.clip("idle_crouch", L, True)
    a.pos("idle_crouch", "body", wave(L, (0, -0.8, 0), (0, 0.5, 0)))
    a.rot("idle_crouch", "head", loop({0: (0, 0, 0), 0.7: (-6, 12, 10), 0.8: (4, -18, -26), 1.7: (2, -20, -24), 1.8: (-10, 8, 14), 2.4: (-6, 4, 8)}, L))
    a.rot("idle_crouch", "jaw", wave(L, (0, 0, 0), (8, 0, 2), 0.2, twice=True))
    a.rot("idle_crouch", "tail", wave(L, (0, 0, 0), (3, 12, 0), 0.3))
    a.rot("idle_crouch", "tail_end", wave(L, (0, 0, 0), (4, 20, 0), 0.5))
    swing(a, "idle_crouch", "fl", loop({0: (0, 0, 0), 1.9: (0, 0, 0), 2.0: (0, 6, 14), 2.12: (0, 10, 0)}, L))
    # ---------------------------------------------------------------- crawling and scurrying
    for clip, L, turn, lift, order, duty, sway in (("crawl", 0.86, 30, 24, (0, 0.5, 0.75, 0.25), 0.66, 7), ("scurry_fast", 0.36, 40, 26, (0, 0.5, 0.56, 0.06), 0.55, 9)):
        a.clip(clip, L, True)
        step_cycle(a, clip, L, turn, lift, order, duty)
        a.rot(clip, "body", wave(L, (0, 0, 0), (0, sway, sway * 0.5), 0.1))
        a.rot(clip, "head", wave(L, (-6 if L < 0.5 else 0, 0, 0), (3, -sway * 1.3, 6), 0.15))
        a.rot(clip, "jaw", wave(L, (8, 0, 0), (7, 0, 0), 0.4))
        a.rot(clip, "tail", wave(L, (0, 0, 0), (2, -sway * 1.8, 0), 0.3))
        a.rot(clip, "tail_end", wave(L, (0, 0, 0), (3, -sway * 2.6, 0), 0.5))
        a.event(clip, 0.02, "step").event(clip, round(L * 0.52, 3), "step")
        if L > 0.5:
            a.event(clip, 0.23, "drag").event(clip, 0.66, "step")
    # ---------------------------------------------------------------- on a wall (the renderer stands the body upright against it)
    L = 0.72
    a.clip("climb_vertical", L, True)
    step_cycle(a, "climb_vertical", L, 36, 24, (0, 0.5, 0.5, 0), 0.62)
    a.rot("climb_vertical", "body", wave(L, (0, 0, 0), (0, 11, 0), 0.1))
    a.rot("climb_vertical", "head", wave(L, (-22, 0, 0), (4, -12, 10), 0.2))
    a.rot("climb_vertical", "jaw", wave(L, (6, 0, 0), (6, 0, 0), 0.4))
    a.rot("climb_vertical", "tail", wave(L, (10, 0, 0), (2, -16, 0), 0.3))
    a.rot("climb_vertical", "tail_end", wave(L, (12, 0, 0), (2, -20, 0), 0.5))
    a.event("climb_vertical", 0.02, "grab").event("climb_vertical", 0.38, "grab")

    L = 3.6
    a.clip("hang_window", L, True)
    a.rot("hang_window", "body", wave(L, (0, 0, 0), (1.5, 5, 3)))
    a.pos("hang_window", "body", wave(L, (0, 0, 0), (0.5, 0.3, 0.6), 0.2))
    a.rot("hang_window", "head", loop({0: (-34, 8, 0), 1.0: (-38, 14, 26), 1.12: (-36, -16, -34), 2.2: (-34, -12, -30), 2.32: (-44, 4, 8), 3.0: (-40, 8, 4)}, L))
    a.rot("hang_window", "jaw", loop({0: (4, 0, 0), 1.3: (24, 0, 0), 2.0: (6, 0, 0), 2.4: (16, 0, 0), 3.0: (2, 0, 0)}, L))
    swing(a, "hang_window", "fr", loop({0: (0, 0, 0), 2.5: (0, 0, 0), 2.62: (0, 10, 18), 2.74: (0, 14, 0), 2.86: (0, 8, 16), 2.98: (0, 14, 0), 3.2: (0, 0, 0)}, L))  # one hook tapping the glass
    a.rot("hang_window", "tail", wave(L, (12, 0, 0), (3, 14, 0), 0.4))
    a.rot("hang_window", "tail_end", wave(L, (14, 0, 0), (3, 22, 0), 0.6))
    a.event("hang_window", 2.74, "tap").event("hang_window", 2.98, "tap")
    # ---------------------------------------------------------------- flat under something, only the eyes moving
    L = 4.0
    a.clip("hide_ambush", L, True)
    a.pos("hide_ambush", "body", wave(L, (0, -3.6, 0), (0, 0.12, 0)))
    a.rot("hide_ambush", "head", loop({0: (-8, 0, 0), 1.6: (-8, 4, 3), 1.9: (-8, -10, -5), 3.4: (-8, -8, -4)}, L))
    a.rot("hide_ambush", "jaw", wave(L, (-12, 0, 0), (2, 0, 0)))
    mirror(a, "hide_ambush", "limb", {0: (0, 0, -30), L: (0, 0, -30)}, all4)
    mirror(a, "hide_ambush", "fore", {0: (0, 0, 84), L: (0, 0, 84)}, all4)
    mirror(a, "hide_ambush", "hand", {0: (0, 0, -54), L: (0, 0, -54)}, all4)
    a.rot("hide_ambush", "tail", wave(L, (8, 0, 0), (0, 3, 0)))
    # ---------------------------------------------------------------- the lunge
    a.clip("lunge_bite", 1.0)
    a.pos("lunge_bite", "body", {0: (0, 0, 0), 0.22: (0, -2.6, 3.4), 0.34: (0, -2.9, 3.8), 0.46: (0, 1.6, -3.4), 0.62: (0, 0.6, -3.0), 0.74: (0, -1.2, -1.4), 1.0: (0, 0, 0)})
    a.rot("lunge_bite", "body", {0: (0, 0, 0), 0.3: (8, 0, 0), 0.44: (-26, 0, 0), 0.6: (-10, 0, 0), 0.72: (10, 0, 0), 1.0: (0, 0, 0)})
    a.rot("lunge_bite", "head", {0: (0, 0, 0), 0.3: (-16, 0, -14), 0.46: (6, 0, -10), 0.62: (-4, 0, 0), 0.7: (12, 0, 8), 0.78: (8, 14, 14), 0.86: (8, -14, -10), 1.0: (0, 0, 0)})
    a.rot("lunge_bite", "jaw", {0: (0, 0, 0), 0.3: (10, 0, 0), 0.46: (48, 0, 0), 0.6: (52, 0, 0), 0.68: (-16, 0, 0), 0.88: (-12, 0, 0), 1.0: (0, 0, 0)})
    mirror(a, "lunge_bite", "limb", {0: (0, 0, 0), 0.3: (0, -10, 14), 0.45: (0, 40, 6), 0.62: (0, 34, -8), 0.74: (0, 14, 8), 1.0: (0, 0, 0)}, front)
    mirror(a, "lunge_bite", "fore", {0: (0, 0, 0), 0.3: (0, 0, -16), 0.45: (0, 0, 40), 0.62: (0, 0, 14), 0.74: (0, 0, -8), 1.0: (0, 0, 0)}, front)
    mirror(a, "lunge_bite", "limb", {0: (0, 0, 0), 0.3: (0, 16, 16), 0.45: (0, -34, -20), 0.62: (0, -20, -10), 1.0: (0, 0, 0)}, rear)
    mirror(a, "lunge_bite", "fore", {0: (0, 0, 0), 0.3: (0, 0, -18), 0.45: (0, 0, 36), 0.62: (0, 0, 16), 1.0: (0, 0, 0)}, rear)
    a.rot("lunge_bite", "tail", {0: (0, 0, 0), 0.3: (-14, 0, 0), 0.5: (18, 10, 0), 1.0: (0, 0, 0)})
    a.event("lunge_bite", 0.38, "leap").event("lunge_bite", 0.66, "land")
    # ---------------------------------------------------------------- raking at a pane or a door
    a.clip("claw_window", 0.8)
    swing(a, "claw_window", "fr", {0: (0, 0, 0), 0.26: (0, 26, 44), 0.36: (0, 32, 50), 0.46: (0, 6, -8), 0.6: (0, -16, -2), 0.8: (0, 0, 0)})
    a.rot("claw_window", "fore_fr", {0: (0, 0, 0), 0.3: (0, 0, -30), 0.46: (0, 0, 14), 0.8: (0, 0, 0)})
    a.rot("claw_window", "body", {0: (0, 0, 0), 0.32: (-6, 10, 8), 0.46: (4, -8, -6), 0.8: (0, 0, 0)})
    a.rot("claw_window", "head", {0: (0, 0, 0), 0.32: (-20, 0, 16), 0.46: (4, 0, -8), 0.8: (0, 0, 0)})
    a.rot("claw_window", "jaw", {0: (0, 0, 0), 0.4: (30, 0, 0), 0.55: (8, 0, 0), 0.8: (0, 0, 0)})
    a.event("claw_window", 0.45, "bash")

    a.clip("stagger", 0.55)
    a.rot("stagger", "body", {0: (0, 0, 0), 0.08: (-10, 16, 26), 0.28: (4, -8, -8), 0.55: (0, 0, 0)})
    a.pos("stagger", "body", {0: (0, 0, 0), 0.1: (1.2, -1.4, 2.4), 0.55: (0, 0, 0)})
    a.rot("stagger", "head", {0: (0, 0, 0), 0.08: (-26, 20, 20), 0.3: (10, -8, -10), 0.55: (0, 0, 0)})
    a.rot("stagger", "jaw", {0: (0, 0, 0), 0.1: (34, 0, 0), 0.55: (0, 0, 0)})
    mirror(a, "stagger", "limb", {0: (0, 0, 0), 0.1: (0, 10, 22), 0.3: (0, -4, 4), 0.55: (0, 0, 0)}, all4)
    # ---------------------------------------------------------------- flips over and curls up like an insect
    a.clip("death", 1.3, "hold_on_last_frame")
    a.rot("death", "body", {0: (0, 0, 0), 0.1: (-10, 0, -14), 0.32: (-6, 10, 80), 0.5: (0, 14, 168), 0.6: (0, 14, 188), 0.7: (0, 14, 180), 1.3: (0, 14, 180)})
    a.rot("death", "head", {0: (0, 0, 0), 0.3: (-30, 0, 0), 0.6: (-40, 0, 10), 0.8: (-20, 12, 20), 1.3: (-16, 14, 22)})
    a.rot("death", "jaw", {0: (0, 0, 0), 0.2: (40, 0, 0), 0.8: (10, 0, 0), 1.3: (18, 0, 0)})
    mirror(a, "death", "limb", {0: (0, 0, 0), 0.3: (0, 0, 30), 0.6: (0, 0, -30), 0.8: (0, 10, -62), 0.95: (0, 10, -54), 1.3: (0, 12, -72)}, all4)
    mirror(a, "death", "fore", {0: (0, 0, 0), 0.4: (0, 0, 50), 0.7: (0, 0, 10), 0.9: (0, 0, -30), 1.05: (0, 0, -16), 1.3: (0, 0, -52)}, all4)
    a.rot("death", "tail", {0: (0, 0, 0), 0.5: (14, 20, 0), 1.3: (-6, 10, 0)})
    a.event("death", 0.55, "fall")

    rig = Rig(paths("crawler")[0])
    for clip in ("idle_crouch", "crawl", "scurry_fast", "claw_window", "stagger", "climb_vertical", "hang_window"):
        settle(a, rig, clip, names=HANDS)
    settle(a, rig, "hide_ambush", names=("spine", "jaw", *HANDS))
    settle(a, rig, "lunge_bite", names=("hand_fl", "hand_fr", "hand_bl", "hand_br", "spine"))
    settle(a, rig, "death", names=("spine", "head", *HANDS, "fore_fl", "fore_fr", "fore_bl", "fore_br"), depth=0.4)
    print("crawl", gait(a, rig, "crawl", HANDS, duty=0.66), "scurry", gait(a, rig, "scurry_fast", HANDS, duty=0.55), "climb", gait(a, rig, "climb_vertical", HANDS, duty=0.62))
    a.save(animation("crawler"))


if __name__ == "__main__":
    build()
    animate()
