"""Surfaces of the infected giants. Each function takes a sculpt.Surface and returns rgb, or (rgb, glow rgba)."""
import numpy as np

from sculpt import hexc, mix, noise3, step

VEIN_CORE, VEIN, VEIN_RIM = hexc("#d8ff7a"), hexc("#8ef03c"), hexc("#2f7d1e")


def finish(s, c, light=0.16, ao=1.0, grain=0.05, sky=0.10):
    """Occlusion, worn edges, light from above and a little grit, shared by everything."""
    c = c * (1 - ao + ao * s.ao)[:, None]
    c = c * (1 + light * s.convex * (0.6 + 0.8 * noise3(s.P, 3.0, 5, 1)))[:, None]
    bevel = 1 - 0.22 * (1 - step(s.edge, 0.0, 0.8)) * (s.convex < 0.5)
    c = c * (bevel * (1 - sky + sky * s.N[:, 1]))[:, None]
    g = noise3(s.P, 0.9, 77, 1) - 0.5
    return np.clip(c * (1 + grain * 2 * g)[:, None], 0, 1)


def sheet(q, scale, seed, stretch=(1, 1, 1)):
    """Distance in units to a winding surface through space; where it cuts the skin it draws a line of even width."""
    e = scale * 0.08
    n = noise3(q, scale, seed, 1, stretch)
    g = np.stack([noise3(q + np.float32(d), scale, seed, 1, stretch) - n for d in ((e, 0, 0), (0, e, 0), (0, 0, e))], 1) / e
    return np.abs(n - 0.5) / (np.linalg.norm(g, axis=1) + 0.003)


def veins(s, sources, reach=1.0, scale=17.0, width=0.62, seed=40, base=0.0):
    """Infection lines that spread from the sources over the surface. Returns strength 0..1 and the dead skin around them."""
    near = np.zeros(len(s.P), np.float32) + base
    for p, r in sources:
        near = np.maximum(near, np.exp(-(np.linalg.norm(s.P - np.float32(p), axis=1) / (r * reach)) ** 2))
    warp = np.stack([noise3(s.P, 6, seed + 7 + i, 2) - 0.5 for i in range(3)], 1) * 5
    q = s.P + warp
    a, b = sheet(q, scale, seed, (1, 1.6, 1)), sheet(q, scale * 0.42, seed + 1, (1, 1.4, 1))
    w = width * (0.35 + 0.95 * np.clip(near * 1.3, 0, 1))
    soft = s.px * 0.8
    patch = noise3(s.P, 26, seed + 2, 2)
    gate = step(near + (patch - 0.5) * 0.9, 0.24, 0.42)
    fine = step(near, 0.35, 0.7) * step(patch, 0.35, 0.55)
    big = 1 - step(a, w - soft, w + soft)
    small = (1 - step(b, w * 0.42 - soft, w * 0.42 + soft)) * fine
    line = np.maximum(big, small * 0.75) * gate
    halo = np.maximum(1 - step(a, w, w * 2.2 + 1.2), 0.6 * (1 - step(b, w * 0.4, w + 0.6)) * fine) * gate
    return line, halo, near


def paint_veins(s, c, sources, **kw):
    """Veins glow at most half as bright as a weak point, so that the weak points lead the eye."""
    line, halo, near = veins(s, sources, **kw)
    c = mix(c, hexc("#0c110a")[None], halo * 0.8)
    flow = noise3(s.P, 8, 48, 2)
    v = mix(np.broadcast_to(VEIN_RIM, c.shape), np.broadcast_to(VEIN, c.shape), step(line, 0.45, 1.0) * (0.35 + 0.65 * flow))
    c = mix(c, v * 0.7, line)
    glow = np.concatenate([v, (line * (0.22 + 0.42 * near * flow * 1.6))[:, None]], 1)
    return c, glow


def flesh(sources=(), dark="#221f1f", base="#4a4340", pale="#847764", bruise="#412a30", raw="#6a241c", wounds=0.35, **vk):
    """Dead, stretched muscle: fibres run along each cube's own Y axis."""
    d, b, p, br, rw = map(hexc, (dark, base, pale, bruise, raw))

    def paint(s):
        o = s.L + s.rnd[:, None] * np.float32((311, 173, 97))
        fib = noise3(o, 3.0, 3, 3, (0.8, 8.0, 0.8))
        big = noise3(s.P, 24, 11, 3)
        mot = noise3(s.P, 6, 12, 2)
        c = mix(np.broadcast_to(d, s.P.shape), np.broadcast_to(b, s.P.shape), step(fib * 0.65 + mot * 0.35, 0.28, 0.62))
        c = mix(c, np.broadcast_to(br, s.P.shape), step(big, 0.52, 0.70) * 0.7)
        c = mix(c, np.broadcast_to(p, s.P.shape), step(fib, 0.60, 0.80) * 0.62 + s.convex * 0.20)
        w = step(noise3(s.P, 10, 13, 3), 1 - 0.30 * wounds - 0.24, 1 - 0.30 * wounds - 0.14)
        c = mix(c, np.broadcast_to(rw, s.P.shape) * (0.55 + 0.9 * fib)[:, None], w * 0.85)
        c = c * (1 - 0.35 * (np.abs(fib - 0.42) < 0.035))[:, None]  # creases between fibres
        glow = None
        if sources:
            c, glow = paint_veins(s, c, sources, **vk)
        c = finish(s, c, 0.22)
        return (c, glow) if glow is not None else c
    return paint


def armour(sources=(), dark="#37342d", base="#7a7361", pale="#cbbf9c", moss="#444a30", growth=6.5, **vk):
    """Bone-like growth plates: rings from the rim, cracks, pits, chipped pale edges, stained from below."""
    d, b, p, m = map(hexc, (dark, base, pale, moss))

    def paint(s):
        rim = np.minimum(s.edge, 12)
        wob = noise3(s.P, 7, 21, 2)
        ring = 0.5 + 0.5 * np.sin((rim + wob * 5) * 6.283 / growth)
        big = noise3(s.P, 18, 22, 3)
        c = mix(np.broadcast_to(d, s.P.shape), np.broadcast_to(b, s.P.shape), 0.28 + 0.62 * big + 0.10 * ring)
        c = mix(c, np.broadcast_to(p, s.P.shape), (1 - step(s.edge, 0.3, 1.8)) * (0.10 + 0.5 * wob) * (s.convex > 0.02) + s.convex * 0.45)
        crack = np.abs(noise3(s.P + (wob[:, None] - 0.5) * 5, 11, 23, 2) - 0.5)
        k = 1 - step(crack, 0.006, 0.026)
        c = mix(c, np.broadcast_to(d * 0.35, s.P.shape), k * 0.9)
        c = c * (1 + 0.20 * ((crack > 0.026) & (crack < 0.045)))[:, None]
        pit = step(noise3(s.P, 2.4, 24, 1), 0.74, 0.82)
        c = c * (1 - 0.55 * pit)[:, None]
        st = noise3(s.P, 9, 25, 3, (0.6, 3.0, 0.6))
        c = mix(c, np.broadcast_to(m, s.P.shape), step(st, 0.55, 0.75) * 0.5)
        glow = None
        if sources:
            c, glow = paint_veins(s, c, sources, **vk)
        c = finish(s, c, 0.30)
        return (c, glow) if glow is not None else c
    return paint


def bone(dark="#3a3226", base="#8d8064", pale="#cfc39f", tip=0.0):
    """Exposed bone and claws; streaks run along the cube's Y axis. tip > 0 darkens towards the top end."""
    d, b, p = map(hexc, (dark, base, pale))

    def paint(s):
        o = s.L + s.rnd[:, None] * np.float32((211, 97, 53))
        st = noise3(o, 2.2, 31, 3, (0.7, 9.0, 0.7))
        big = noise3(s.P, 12, 32, 3)
        c = mix(np.broadcast_to(d, s.P.shape), np.broadcast_to(b, s.P.shape), step(st * 0.55 + big * 0.45, 0.25, 0.62))
        c = mix(c, np.broadcast_to(p, s.P.shape), step(st, 0.58, 0.80) * 0.55 + s.convex * 0.45)
        k = 1 - step(np.abs(noise3(s.P, 6, 33, 2, (0.6, 2.4, 0.6)) - 0.5), 0.008, 0.03)
        c = mix(c, np.broadcast_to(d * 0.45, s.P.shape), k * 0.8)
        if tip:
            c = c * (1 - tip * np.clip(0.5 + s.L[:, 1] / (2 * s.H[:, 1]), 0, 1))[:, None]
        return finish(s, c, 0.25)
    return paint


def cyst(strength=1.0, cell=3.4, seed=60):
    """A swollen sac full of light: bright cells behind a dark net of membrane."""
    def paint(s):
        a = np.abs(noise3(s.P, cell * 1.5, seed, 1) - 0.5)
        b = np.abs(noise3(s.P, cell * 0.8, seed + 1, 1) - 0.5)
        net = np.maximum(1 - step(a, 0.012, 0.055), 0.7 * (1 - step(b, 0.010, 0.05)))
        big = noise3(s.P, cell * 3, seed + 2, 2)
        hot = np.clip(0.35 + 0.95 * big - 0.12 * s.convex, 0, 1)
        c = mix(np.broadcast_to(hexc("#4f9a1c"), s.P.shape), np.broadcast_to(hexc("#b6ff52"), s.P.shape), step(hot, 0.45, 0.95))
        c = mix(c, np.broadcast_to(hexc("#f2ffc4"), s.P.shape), step(hot, 0.88, 1.15) * 0.7)
        c = mix(c, np.broadcast_to(hexc("#1c3a10"), s.P.shape), net * 0.85)
        a = np.clip((0.55 + 0.45 * hot) * (1 - 0.82 * net), 0, 1) * strength
        return finish(s, c, 0.05, ao=0.4), np.concatenate([c, a[:, None]], 1)
    return paint


def cavity(glow=0.25):
    """Wet darkness inside the body, lit faintly from within."""
    def paint(s):
        n = noise3(s.P, 5, 71, 3)
        c = mix(np.broadcast_to(hexc("#0d0807"), s.P.shape), np.broadcast_to(hexc("#3a1512"), s.P.shape), step(n, 0.35, 0.75))
        k = 1 - step(np.abs(noise3(s.P, 8, 72, 2) - 0.5), 0.02, 0.06)
        g = np.broadcast_to(VEIN, s.P.shape)
        a = (k * 0.8 + 0.12) * glow
        return finish(s, mix(c, g * 0.6, k * glow), 0.05), np.concatenate([g, a[:, None]], 1)
    return paint


def husk():
    """A weak point after it has burst: black crust with a few dying embers of light."""
    def paint(s):
        n = noise3(s.P, 4, 81, 3)
        c = mix(np.broadcast_to(hexc("#0c0b09"), s.P.shape), np.broadcast_to(hexc("#3a2f22"), s.P.shape), step(n, 0.4, 0.8))
        k = (1 - step(np.abs(noise3(s.P, 5, 82, 2) - 0.5), 0.006, 0.025)) * 0.35
        return finish(s, c, 0.2), np.concatenate([np.broadcast_to(VEIN_RIM, s.P.shape), k[:, None]], 1)
    return paint


def metal(base="#4b4d4e", rust="#6a3a1d", amount=0.55):
    """Steel torn out of the ground with the creature."""
    b, r = hexc(base), hexc(rust)

    def paint(s):
        n = noise3(s.P, 7, 91, 4)
        c = np.broadcast_to(b, s.P.shape) * (0.8 + 0.4 * noise3(s.P, 3, 92, 2))[:, None]
        k = step(n + 0.12 * s.convex, 0.62 - 0.35 * amount, 0.74 - 0.35 * amount)
        c = mix(c, np.broadcast_to(r, s.P.shape) * (0.55 + 0.9 * noise3(s.P, 2, 93, 2))[:, None], k)
        return finish(s, c, 0.28)
    return paint


def concrete(crack=1.0, blood=0.0):
    def paint(s):
        c = np.broadcast_to(hexc("#6d6a63"), s.P.shape) * (0.62 + 0.6 * noise3(s.P, 5, 95, 4))[:, None]
        k = 1 - step(np.abs(noise3(s.P, 8, 96, 2) - 0.5), 0.008 * crack, 0.03 * crack)
        c = c * (1 - 0.6 * k)[:, None]
        if crack < 1:  # stones in the mix, seen where it broke
            c = c * (1 + 0.55 * (step(noise3(s.P, 2.6, 97, 1), 0.66, 0.72) - 0.4 * step(noise3(s.P, 1.7, 98, 1), 0.68, 0.76)))[:, None]
        if blood:
            c = mix(c, np.broadcast_to(hexc("#34100c"), s.P.shape), step(noise3(s.P, 11, 99, 4), 0.62 - 0.3 * blood, 0.70 - 0.3 * blood) * 0.85)
        return finish(s, c, 0.25)
    return paint


def eye():
    def paint(s):
        r = np.linalg.norm(s.L / np.maximum(s.H, 0.1), axis=1) / 1.5
        c = mix(np.broadcast_to(hexc("#fbffe0"), s.P.shape), np.broadcast_to(hexc("#a8ff3c"), s.P.shape), step(r, 0.45, 0.95))
        return c, np.concatenate([c, np.ones((len(c), 1), np.float32)], 1)
    return paint


def scrap(color="#4a4438"):
    """Skin or cloth hanging in rags."""
    b = hexc(color)

    def paint(s):
        o = s.L + s.rnd[:, None] * np.float32((57, 131, 23))
        st = noise3(o, 2.6, 101, 3, (0.7, 7.0, 0.7))
        c = np.broadcast_to(b, s.P.shape) * (0.45 + 1.0 * st)[:, None]
        c = mix(c, np.broadcast_to(hexc("#3d1613"), s.P.shape), step(noise3(s.P, 7, 102, 2), 0.58, 0.75) * 0.7)
        return finish(s, c, 0.2)
    return paint


DIGITS = {"0": "0110 1001 1001 1001 1001 1001 0110", "4": "0010 0110 1010 1010 1111 0010 0010", "7": "1111 0001 0010 0010 0100 0100 0100", "-": "0000 0000 0000 1111 0000 0000 0000"}


def steel(paint_hex="#4d5138", chipped=0.5, hazard=False, stencil="", seed=0):
    """Riveted army plate: paint chipped down to primer and rust, dents, rivets round the rim, runs of old blood."""
    coat, primer, rust, bare = hexc(paint_hex), hexc("#6b3a22"), hexc("#3d2115"), hexc("#8d8f8a")
    rows = [r for r in zip(*[DIGITS[c].split() for c in stencil])] if stencil else []

    def paint(s):
        n = noise3(s.P, 9, 191 + seed, 4)
        fine = noise3(s.P, 2.2, 192 + seed, 2)
        c = np.broadcast_to(coat, s.P.shape) * (0.78 + 0.34 * noise3(s.P, 14, 193, 3))[:, None]
        long = np.where(s.H[:, 0] > s.H[:, 1], 0, 1)
        if hazard:
            band = np.sin((s.L[:, 0] + s.L[:, 1]) * 6.283 / 9.0) > 0
            yellow = np.broadcast_to(hexc("#a8842a"), s.P.shape) * (0.7 + 0.4 * fine)[:, None]
            c = np.where((band & (np.abs(s.L[:, 1]) < s.H[:, 1] * 0.5))[:, None], yellow, c * np.where(np.abs(s.L[:, 1]) < s.H[:, 1] * 0.5, 0.35, 1.0)[:, None])
        if rows:
            cell = s.H[:, 1] * 0.8 / 7
            u = np.floor(s.L[:, 0] / cell + len(stencil) * 2.5).astype(int)
            v = np.floor(3.5 + s.H[:, 1] * 0.38 / cell * -1 - s.L[:, 1] / cell).astype(int)
            on = np.zeros(len(c), bool)
            for y in range(7):
                line = "0".join(rows[y])
                hit = np.array([ch == "1" for ch in line] + [False])
                ok = (v == y) & (u >= 0) & (u < len(line))
                on[ok] = hit[u[ok]]
            c = np.where((on & (fine > 0.34))[:, None], np.broadcast_to(hexc("#b9b49c"), s.P.shape) * (0.75 + 0.3 * n)[:, None], c)
        wear = n + 0.16 * (1 - step(s.edge, 0.2, 2.2)) + 0.25 * s.convex
        c = mix(c, np.broadcast_to(primer, s.P.shape) * (0.7 + 0.6 * fine)[:, None], step(wear, 0.80 - 0.32 * chipped, 0.84 - 0.32 * chipped))
        c = mix(c, np.broadcast_to(rust, s.P.shape) * (0.7 + 0.8 * fine)[:, None], step(wear, 0.90 - 0.32 * chipped, 0.95 - 0.32 * chipped))
        scratch = noise3(s.L + s.rnd[:, None] * 91, 1.3, 194, 1, (0.5, 9, 0.5))
        c = mix(c, np.broadcast_to(bare, s.P.shape), step(scratch, 0.80, 0.86) * 0.55 + s.convex * 0.35)
        a = np.take_along_axis(s.L, long[:, None], 1)[:, 0]
        half = np.take_along_axis(s.H, long[:, None], 1)[:, 0]
        along = np.abs((a + half) % 7.0 - 3.5)
        d = np.hypot(along, s.edge - 2.6)
        wide = np.minimum(s.H[:, 0], s.H[:, 1]) > 5
        c = c * (1 - 0.5 * ((d < 1.35) & (d >= 0.95) & wide))[:, None]
        c = np.where(((d < 0.95) & wide)[:, None], np.broadcast_to(hexc("#7b7a70"), s.P.shape) * (0.65 + 0.5 * fine)[:, None], c)
        run = noise3(s.P, 7, 195, 3, (0.5, 4.5, 0.5))
        c = mix(c, np.broadcast_to(hexc("#2a120e"), s.P.shape), step(run, 0.60, 0.72) * 0.7)
        return finish(s, c, 0.34)
    return paint
