"""Draws the metal of moving machinery: rust, dark steel, warning stripes and grating, one quarter each of a 64 px texture."""
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[3]
OUT = ROOT / "src/main/resources/assets/lasttrain/textures/fx/machines.png"
N = 32


def noise(rng, cells):
    small = rng.random((cells, cells))
    img = Image.fromarray((small * 255).astype("uint8")).resize((N, N), Image.BICUBIC)
    return np.asarray(img) / 255.0


def paint(rng, ramp, strength=1.0):
    n = noise(rng, 5) * 0.5 + noise(rng, 11) * 0.3 + rng.random((N, N)) * 0.2
    n = np.clip((n - 0.5) * strength * 1.7 + 0.5, 0, 0.999)
    idx = (n * len(ramp)).astype(int)
    return np.array(ramp, float)[idx]


def bevel(a):
    a[0, :] *= 1.28
    a[:, 0] *= 1.16
    a[-1, :] *= 0.62
    a[:, -1] *= 0.72
    return a


def main():
    rng = np.random.default_rng(11)
    rust = bevel(paint(rng, [(46, 30, 24), (66, 41, 30), (88, 52, 34), (104, 63, 40), (78, 66, 58)]))
    steel = bevel(paint(rng, [(30, 32, 35), (39, 42, 45), (49, 52, 55), (60, 62, 64)], 0.8))
    for y, x in ((4, 4), (4, 27), (27, 4), (27, 27)):
        steel[y, x] = (92, 92, 90)
        steel[y + 1, x] = (22, 23, 25)
    yy, xx = np.mgrid[0:N, 0:N]
    stripes = np.where((((xx + yy) // 6) % 2 == 0)[..., None], np.array((158, 116, 34.0)), np.array((33, 32, 31.0)))
    wear = noise(rng, 9)
    stripes = stripes * (0.72 + 0.4 * wear[..., None])
    stripes[wear > 0.74] = (84, 58, 40)
    stripes = bevel(stripes)
    grate = paint(rng, [(44, 46, 49), (56, 58, 60), (70, 66, 60)])
    alpha = np.full((N * 2, N * 2), 255.0)
    holes = (xx % 8 > 1) & (yy % 8 > 1)
    grate[(yy % 8 == 0) | (xx % 8 == 0)] *= 1.25
    alpha[N:, N:][holes] = 0
    img = np.zeros((N * 2, N * 2, 4))
    img[:N, :N, :3] = rust
    img[:N, N:, :3] = steel
    img[N:, :N, :3] = stripes
    img[N:, N:, :3] = grate
    img[..., 3] = alpha
    Image.fromarray(np.clip(img, 0, 255).astype("uint8")).save(OUT)
    preview = Image.fromarray(np.clip(img, 0, 255).astype("uint8")).resize((512, 512), Image.NEAREST)
    (ROOT / "build").mkdir(exist_ok=True)
    preview.save(ROOT / "build/fx_machines.png")


if __name__ == "__main__":
    main()
