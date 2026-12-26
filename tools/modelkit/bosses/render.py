"""Draws boss models the way the game does (GeckoLib's axes, vanilla entity shading, fog, additive glow) on the GPU.

    python render.py MODEL out.png --shots "clip@time:yaw,pitch[,distance[,height]];..." [--size 700] [--mood storm|night|studio|flash]
        [--cols 4] [--train SIDE] [--hide bone,bone] [--black]

MODEL is a name such as colossus; files are taken from src/main/resources. clip may be empty for the bind pose. Yaw 0 looks at the face.
--train SIDE puts a train-sized box SIDE blocks to the creature's left. --black shows the bare silhouette.
"""
import argparse
import json
import math
import os

import moderngl
import numpy as np
from PIL import Image

from rig import Rig
from sculpt import G, NORMAL, Sculpt, euler

ASSETS = os.path.abspath(os.path.join(os.path.dirname(__file__), "../../../src/main/resources/assets/lasttrain"))
MOODS = {  # light colour, sky top, sky low, fog colour, fog start, fog end (blocks)
    "storm": ((0.50, 0.55, 0.62), (0.055, 0.065, 0.085), (0.27, 0.28, 0.30), (0.24, 0.25, 0.27), 20, 130),
    "night": ((0.26, 0.30, 0.40), (0.012, 0.016, 0.030), (0.06, 0.075, 0.10), (0.05, 0.06, 0.08), 20, 120),
    "flash": ((0.95, 0.98, 1.05), (0.42, 0.46, 0.55), (0.78, 0.82, 0.90), (0.66, 0.70, 0.78), 25, 160),
    "studio": ((1, 1, 1), (0.30, 0.33, 0.38), (0.42, 0.45, 0.50), (0.4, 0.43, 0.48), 900, 1000),
    "tunnel": ((0.42, 0.20, 0.17), (0.02, 0.012, 0.012), (0.05, 0.02, 0.02), (0.05, 0.02, 0.02), 8, 60),
}
VERT = """#version 330
uniform mat4 mvp; uniform vec3 eye;
in vec3 pos; in vec3 nrm; in vec2 uv; in vec4 tint;
out vec2 v_uv; out vec3 v_light; out float v_dist; out vec4 v_tint;
void main(){ gl_Position = mvp*vec4(pos,1); v_uv=uv; v_tint=tint; vec3 n=normalize(nrm);
 vec3 a=normalize(vec3(0.2,1,-0.7)), b=normalize(vec3(-0.2,1,0.7));
 v_light=vec3(min(1.0,(max(0.0,dot(a,n))+max(0.0,dot(b,n)))*0.6+0.4)); v_dist=distance(pos,eye); }"""
FRAG = """#version 330
uniform sampler2D tex; uniform vec3 light; uniform vec3 fog; uniform float f0; uniform float f1; uniform float glow; uniform float flat_;
in vec2 v_uv; in vec3 v_light; in float v_dist; in vec4 v_tint; out vec4 frag;
void main(){ vec4 c = flat_>0.5 ? vec4(1) : texture(tex,v_uv); c*=v_tint; if(c.a<0.1) discard;
 float k=smoothstep(f0,f1,v_dist);
 if(glow>0.0) frag=vec4(c.rgb*c.a*glow*(1.0-k),1); else frag=vec4(mix(c.rgb*light*v_light,fog,k),1); }"""
SKY_F = """#version 330
in vec2 q; out vec4 frag; uniform vec3 top; uniform vec3 low; uniform float pitch; uniform float bright;
float h(vec2 p){ return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453); }
float n(vec2 p){ vec2 i=floor(p),f=fract(p); f=f*f*(3.0-2.0*f); return mix(mix(h(i),h(i+vec2(1,0)),f.x),mix(h(i+vec2(0,1)),h(i+vec2(1,1)),f.x),f.y); }
void main(){ float y=clamp((q.y*0.5+0.5)+pitch,0.0,1.0); float c=n(q*vec2(1.6,3.5))*0.5+n(q*vec2(4.0,8.0)+7.0)*0.3+n(q*vec2(9.0,18.0)+3.0)*0.2;
 frag=vec4(mix(low,top,smoothstep(0.1,0.95,y))*(0.72+0.6*c),1); }"""


class Stage:
    def __init__(self, size=700, ss=2):
        self.ctx = moderngl.create_standalone_context()
        self.size, self.ss = size, ss
        w = size * ss
        self.fbo = self.ctx.framebuffer([self.ctx.texture((w, w), 4, dtype="f2")], self.ctx.depth_renderbuffer((w, w)))
        self.glow_fbo = self.ctx.framebuffer([self.ctx.texture((w, w), 4, dtype="f2")], self.fbo.depth_attachment)
        self.prog = self.ctx.program(vertex_shader=VERT, fragment_shader=FRAG)
        self.sky = self.ctx.program(vertex_shader="#version 330\nin vec2 p; out vec2 q; void main(){ q=p; gl_Position=vec4(p,0.9999,1);}", fragment_shader=SKY_F)
        self.quad = self.ctx.vertex_array(self.sky, [(self.ctx.buffer(np.array([-1, -1, 1, -1, -1, 1, 1, 1], "f4").tobytes()), "2f", "p")])

    def texture(self, path):
        im = Image.open(path).convert("RGBA")
        t = self.ctx.texture(im.size, 4, im.tobytes())
        t.filter = (moderngl.NEAREST, moderngl.NEAREST)
        return t

    def _draw(self, tris, tex, glow, flat=False):
        if not len(tris):
            return
        vao = self.ctx.vertex_array(self.prog, [(self.ctx.buffer(tris.astype("f4").tobytes()), "3f 3f 2f 4f", "pos", "nrm", "uv", "tint")])
        self.prog["glow"].value, self.prog["flat_"].value = glow, float(flat)
        if tex:
            tex.use(0)
        vao.render(moderngl.TRIANGLES)
        vao.release()

    def shoot(self, parts, eye, target, fov=50, mood="storm", flat=None, bloom=True, black=False, pulse=1.0):
        """parts: list of (triangles, texture, glow texture). flat: plain coloured triangles."""
        import cv2
        light, top, low, fog, f0, f1 = MOODS[mood]
        eye, target = np.asarray(eye, float), np.asarray(target, float)
        fwd = (target - eye) / np.linalg.norm(target - eye)
        right = np.cross(fwd, (0, 1, 0))
        right /= np.linalg.norm(right)
        up = np.cross(right, fwd)
        view = np.eye(4)
        view[:3, :3] = np.stack([right, up, -fwd])
        view[:3, 3] = -view[:3, :3] @ eye
        n, f, k = 0.1, 600.0, 1 / math.tan(math.radians(fov) / 2)
        proj = np.array([[k, 0, 0, 0], [0, k, 0, 0], [0, 0, (f + n) / (n - f), 2 * f * n / (n - f)], [0, 0, -1, 0]])
        self.prog["mvp"].write((proj @ view).T.astype("f4").tobytes())
        self.prog["eye"].value = tuple(eye)
        self.prog["light"].value = (0, 0, 0) if black else light
        self.prog["fog"].value, self.prog["f0"].value, self.prog["f1"].value = fog, f0 if not black else 1e6, f1 if not black else 2e6
        self.fbo.use()
        self.ctx.enable(moderngl.DEPTH_TEST)
        self.ctx.disable(moderngl.BLEND)
        self.fbo.clear(*low, 1, depth=1)
        self.sky["top"].value, self.sky["low"].value, self.sky["pitch"].value = top, low, float(fwd[1]) * 0.7
        self.ctx.depth_mask = False
        self.quad.render(moderngl.TRIANGLE_STRIP)
        self.ctx.depth_mask = True
        for tris, tex, _ in parts:
            self._draw(tris, tex, 0)
        if flat is not None:
            self._draw(flat, None, 0, True)
        w = self.size * self.ss
        img = np.frombuffer(self.fbo.read(components=3, dtype="f2"), "f2").reshape(w, w, 3)[::-1].astype(np.float32)
        self.glow_fbo.use()
        self.glow_fbo.color_attachments[0].use(1)
        self.ctx.clear(0, 0, 0, 1, viewport=None) if False else self.glow_fbo.color_attachments[0].write(np.zeros((w, w, 4), "f2").tobytes())
        self.ctx.depth_func = "<="
        self.ctx.depth_mask = False
        for tris, _, g in parts:
            if g:
                self._draw(tris, g, pulse)
        self.ctx.depth_mask = True
        self.ctx.depth_func = "<"
        glow = np.frombuffer(self.glow_fbo.read(components=3, dtype="f2"), "f2").reshape(w, w, 3)[::-1].astype(np.float32)
        out = img + glow * 0.85
        if bloom:
            out += cv2.GaussianBlur(glow, (0, 0), 3 * self.ss) * 0.5 + cv2.GaussianBlur(glow, (0, 0), 14 * self.ss) * 0.55
        out = cv2.resize(out, (self.size, self.size), interpolation=cv2.INTER_AREA)
        return np.clip(out, 0, 1)


def triangles(geo, rig, hide=(), tint=None):
    """All faces as triangles in blocks, game space: position, normal, uv, tint."""
    g = geo["minecraft:geometry"][0]
    if not hasattr(rig, "mesh"):
        tw, th = g["description"]["texture_width"], g["description"]["texture_height"]
        rig.mesh = {}
        for b in g["bones"]:
            P, N, U = [], [], []
            for c in b.get("cubes", ()):
                s = np.array(c["size"], float)
                q = dict(s=s, c=np.array(c["origin"], float) + s / 2, rot=tuple(c.get("rotation", (0, 0, 0))))
                piv = np.array(c.get("pivot", q["c"]), float)
                r = euler(*q["rot"])
                for f, uv in c["uv"].items():
                    o, u, v = map(np.array, Sculpt._face(q, f))
                    corners = np.array([o, o + u, o + u + v, o + v]) + q["c"]
                    P.append(((corners - piv) * G) @ r.T + piv * G)
                    N.append(np.tile(np.array(NORMAL[f], float) @ r.T, (4, 1)))
                    (x, y), (w, h) = uv["uv"], uv["uv_size"]
                    U.append(np.array([(x, y), (x + w, y), (x + w, y + h), (x, y + h)]) / (tw, th))
            if P:
                rig.mesh[b["name"]] = (np.concatenate(P), np.concatenate(N), np.concatenate(U))
    out = []
    hidden = set(hide)
    for n in rig.names:
        if rig.parent[n] in hidden:
            hidden.add(n)
        if n in hidden or n not in rig.mesh:
            continue
        p, nn, u = rig.mesh[n]
        m = rig.matrix(n)
        q = np.concatenate([(p @ m[:3, :3].T + m[:3, 3]) / 16, nn @ m[:3, :3].T, u, np.tile((tint or {}).get(n, (1, 1, 1, 1)), (len(p), 1))], 1)
        i = np.arange(0, len(q), 4)[:, None] + np.array([0, 1, 2, 0, 2, 3])
        out.append(q[i.ravel()])
    return np.concatenate(out)


def slab(lo, hi, rgb):
    """A plain box as triangles, in blocks."""
    lo, hi = np.array(lo, float), np.array(hi, float)
    q = dict(s=(hi - lo), c=(lo + hi) / 2, rot=(0, 0, 0))
    rows = []
    for f in NORMAL:
        o, u, v = map(np.array, Sculpt._face(q, f))
        c = (np.array([o, o + u, o + u + v, o + v]) + q["c"] * G) * G
        for i in (0, 1, 2, 0, 2, 3):
            rows.append([*c[i], *NORMAL[f], 0, 0, *rgb, 1])
    return np.array(rows)


def world(train=None, ground=0.0):
    rows = [slab((-90, ground - 1, -90), (90, ground, 90), (0.17, 0.17, 0.16))]
    if train is not None:
        x = -train  # the creature's left is -X in game space
        for i in range(4):
            z = -26 + i * 17
            rows.append(slab((x - 2.5, 1.0, z - 8), (x + 2.5, 5.2, z + 8), (0.30, 0.24, 0.20)))
            for d in (-5, 5):
                rows.append(slab((x - 1.6, 0.55, z + d - 1.6), (x + 1.6, 1.1, z + d + 1.6), (0.12, 0.11, 0.11)))
        rows.append(slab((x - 0.3, 5.2, -14), (x + 0.3, 7.0, -13.6), (0.55, 0.50, 0.42)))  # a player on the roof
    else:
        rows.append(slab((4.2, 0, -6.3), (4.8, 1.8, -6.0), (0.55, 0.50, 0.42)))
    return np.concatenate(rows)


class Subject:
    def __init__(self, stage, name, assets=ASSETS):
        self.geo = json.load(open(f"{assets}/geo/entity/boss/{name}.geo.json"))
        path = f"{assets}/animations/entity/boss/{name}.animation.json"
        self.clips = json.load(open(path))["animations"] if os.path.exists(path) else {}
        t = f"{assets}/textures/entity/boss/{name}.png"
        self.tex, self.glow = stage.texture(t), stage.texture(t[:-4] + "_glowmask.png")
        self.rig = Rig(self.geo)

    def pose(self, clip, t):
        self.rig.apply(self.clips[clip], t) if clip else self.rig.reset()
        return self


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("model")
    ap.add_argument("out")
    ap.add_argument("--shots", default="@0:0,5;@0:90,5;@0:180,5;@0:35,20")
    ap.add_argument("--size", type=int, default=700)
    ap.add_argument("--mood", default="storm")
    ap.add_argument("--cols", type=int, default=4)
    ap.add_argument("--train", type=float)
    ap.add_argument("--hide", default="")
    ap.add_argument("--black", action="store_true")
    ap.add_argument("--dist", type=float, default=24)
    ap.add_argument("--look", type=float, default=7.5, help="height looked at, blocks")
    ap.add_argument("--fov", type=float, default=42)
    ap.add_argument("--ss", type=int, default=2)
    ap.add_argument("--nofloor", action="store_true")
    ap.add_argument("--focus", help="bone to look at instead of the middle of the body")
    a = ap.parse_args()
    stage = Stage(a.size, a.ss)
    sub = Subject(stage, a.model)
    hide = [h for h in a.hide.split(",") if h]
    tiles = []
    flat = None if a.nofloor else world(a.train)
    for shot in a.shots.split(";"):
        what, cam = shot.split(":")
        clip, _, t = what.partition("@")
        sub.pose(clip, float(t or 0))
        v = [float(x) for x in cam.split(",")]
        yaw, pitch = math.radians(v[0]), math.radians(v[1])
        dist = v[2] if len(v) > 2 else a.dist
        look = sub.rig.joint(a.focus) / 16 if a.focus else np.array((0, v[3] if len(v) > 3 else a.look, 0))
        eye = look + dist * np.array((-math.sin(yaw) * math.cos(pitch), math.sin(pitch), -math.cos(yaw) * math.cos(pitch)))
        eye[1] = max(eye[1], 0.3)
        tiles.append(stage.shoot([(triangles(sub.geo, sub.rig, hide), sub.tex, sub.glow)], eye, look, a.fov, a.mood, flat, black=a.black))
    while len(tiles) % a.cols and len(tiles) > a.cols:
        tiles.append(np.zeros_like(tiles[0]))
    cols = min(a.cols, len(tiles))
    rows = [np.hstack(tiles[i:i + cols]) for i in range(0, len(tiles), cols)]
    Image.fromarray((np.vstack(rows) * 255).astype(np.uint8)).save(a.out)
    print(a.out)


if __name__ == "__main__":
    main()
