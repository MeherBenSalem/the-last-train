"""Draws a built stretch with its real block models: perspective pictures with light and fog, and a map seen from above."""
import json
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from . import light, track
from .models import SIZE, Library
from .states import CUSTOM, NAMES, PARSED, ROOT, T
from .world import BIOMES

# docs/ROUTE_PLAN.md section 4: (from s, name, time, fog colour, near, far, extra light on everything)
MOODS = [(-999, "depot", 13000, "#3A4248", 18, 95), (320, "city", 11800, "#5C5349", 24, 130), (1170, "forest", 18000, "#0D1518", 8, 46), (2120, "military", 16500, "#25303B", 20, 115),
         (2800, "valley", 14200, "#3B342E", 14, 95), (2950, "toxic", 14200, "#556136", 14, 80), (3550, "valley", 14200, "#3B342E", 14, 95), (4450, "evac", 21800, "#2E2422", 14, 78),
         (4600, "canyon", 22300, "#32292A", 20, 120), (5850, "tunnel", 18000, "#1A0E0E", 10, 52), (6280, "sunrise", 23600, "#E8B88A", 45, 220),
         (6500, "pass", 1000, "#C9D6E2", 35, 190), (7120, "haven", 1200, "#D3D9DC", 45, 220)]

VERT = """#version 330
uniform mat4 cam; uniform vec3 eye; uniform sampler2D quads; uniform vec3 tints[8];
in vec3 at; in int quad; in vec3 colour; in float dim;
out vec3 uvl; out vec3 where_; out vec3 normal_; flat out float glow; out vec3 tint; flat out float full_;
const vec3 N[6] = vec3[](vec3(0,-1,0), vec3(0,1,0), vec3(0,0,-1), vec3(0,0,1), vec3(-1,0,0), vec3(1,0,0));
void main() {
    int k = int[](0, 1, 2, 0, 2, 3)[gl_VertexID];
    vec4 a = texelFetch(quads, ivec2(k * 2, quad), 0), b = texelFetch(quads, ivec2(k * 2 + 1, quad), 0);
    vec3 p = at + a.xyz;
    int side = int(b.z + 0.5);
    where_ = p; normal_ = N[side]; uvl = vec3(b.xy, a.w); tint = colour; full_ = dim;
    glow = b.w;
    gl_Position = cam * vec4(p - eye, 1);
}"""
FRAG = """#version 330
uniform sampler2DArray tex; uniform sampler3D lamp; uniform vec3 box0; uniform vec3 box1; uniform vec3 eye;
uniform vec3 fogc; uniform vec2 fog; uniform float day; uniform vec3 sun; uniform float cut; uniform vec3 beam; uniform vec3 beamd; uniform float beamk; uniform float boost;
in vec3 uvl; in vec3 where_; in vec3 normal_; flat in float glow; in vec3 tint; flat in float full_;
out vec4 col;
float curve(float l) { return l / (4.0 - 3.0 * l); }
void main() {
    vec4 t = texture(tex, uvl);
    if (t.a < cut) discard;
    vec3 q = where_ + normal_ * (full_ > 0.5 ? 0.5 : 0.08);
    vec2 l = texture(lamp, (q - box0) / box1).rg * 255.0 / 15.0;
    if (full_ < 0.5) l = max(l, texture(lamp, (floor(where_ - normal_ * 0.02) + 0.5 - box0) / box1).rg * 255.0 / 15.0);
    l = clamp(l, 0.0, 1.0);
    float b = curve(l.r) * 1.5, s = curve(l.g) * (day * 0.95 + 0.05);
    vec3 c = vec3(b, b * ((b * 0.6 + 0.4) * 0.6 + 0.4), b * (b * b * 0.6 + 0.4));
    c += mix(vec3(day, day, 1.0), vec3(1), 0.35) * s;
    c = mix(c, vec3(0.75), 0.04);
    c = clamp(c, 0.0, 1.0);
    vec3 g = 1.0 - pow(1.0 - c, vec3(4));
    c = mix(c, g, 0.5) * boost;
    if (beamk > 0.0) {
        vec3 d = where_ - beam; float r = length(d); float a = dot(d / r, beamd);
        c += vec3(1.0, 0.93, 0.78) * beamk * smoothstep(0.86, 0.97, a) * exp(-r / 60.0) * max(0.25, dot(normal_, -d / r));
    }
    float shade = normal_.y > 0.5 ? 1.0 : normal_.y < -0.5 ? 0.5 : abs(normal_.z) > 0.5 ? 0.8 : 0.6;
    if (full_ < 0.5 && abs(normal_.y) < 0.5) shade = mix(shade, 1.0, 0.3);
    vec3 o = t.rgb * tint * c * shade;
    if (glow > 0.5) o = t.rgb * tint * 1.25;
    float r = length(where_.xz - eye.xz);
    r = max(r, abs(where_.y - eye.y));
    float f = clamp((r - fog.x) / (fog.y - fog.x), 0.0, 1.0);
    o = mix(o, fogc, glow > 0.5 ? f * f : f);
    col = vec4(o, t.a);
}"""
POST_V = "#version 330\nin vec2 p; out vec2 uv; void main() { uv = p * 0.5 + 0.5; gl_Position = vec4(p, 0, 1); }"
BRIGHT = "#version 330\nuniform sampler2D a; in vec2 uv; out vec4 c; void main() { vec3 v = texture(a, uv).rgb; float l = max(v.r, max(v.g, v.b)); c = vec4(v * smoothstep(0.75, 1.15, l), 1); }"
BLUR = "#version 330\nuniform sampler2D a; uniform vec2 d; in vec2 uv; out vec4 c; void main() { vec3 v = vec3(0); float w = 0; for (int i = -12; i <= 12; i++) { float k = exp(-i * i / 50.0); v += texture(a, uv + d * i).rgb * k; w += k; } c = vec4(v / w, 1); }"
FINAL = """#version 330
uniform sampler2D a; uniform sampler2D b; uniform float grade; in vec2 uv; out vec4 c;
void main() { vec3 v = texture(a, uv).rgb + texture(b, uv).rgb * 0.7 * grade; vec2 q = uv - 0.5; v *= 1.0 - dot(q, q) * 0.45 * grade; float l = dot(v, vec3(.3, .59, .11)); v = mix(v, mix(vec3(l), v, 0.88), grade); c = vec4(v, 1); }"""


def _hex(c):
    return np.array([int(c[i:i + 2], 16) for i in (1, 3, 5)]) / 255


def mood_at(s):
    return [m for m in MOODS if m[0] <= s][-1]


def day_factor(ticks):
    """Brightness of the sky light at a time, as Minecraft computes it."""
    f = (ticks / 24000 - 0.25) % 1
    a = (f * 2 + (0.5 - np.cos(f * np.pi) / 2)) / 3
    k = np.clip(1 - (np.cos(a * 2 * np.pi) * 2 + 0.2), 0, 1)
    return (1 - k) * 0.8 + 0.2


class Scene:
    """The part of a world around a place, ready to be drawn from any point inside it."""
    gl = None
    lib = None

    def __init__(self, b, x0, x1, z0, z1, train=None, gates=True):
        self.b, w = b, b.w
        if Scene.lib is None:
            Scene.lib = Library()
        lo, hi = (w.x.min(), w.z.min()), (w.x.max() + 1, w.z.max() + 1)
        x0, x1, z0, z1 = max(x0, lo[0]), min(x1, hi[0]), max(z0, lo[1]), min(z1, hi[1])
        c = w.col(np.arange(x0, x1, 8)[:, None], np.arange(z0, z1, 8)[None]).ravel()
        c = np.unique(c[c >= 0] >> 8)
        if not len(c):
            raise SystemExit("The camera is outside the built stretch")
        used = w.vox.reshape(w.n, 256, 256)[c].any(2)
        top = min(255, int(np.flatnonzero(used.any(0)).max()) + 18)
        low = max(1, int((w.y_full.reshape(w.n, 256)[c][w.inside.reshape(w.n, 256)[c]]).min()) - 14)
        self.box = light.Box(w, x0, x1, z0, z1, low, top)
        self.lamps, self.sky = light.compute(self.box)
        self._mesh(train, gates)

    def _mesh(self, train, gates):
        a, box, lib, w = self.box.a, self.box, self.lib, self.b.w
        op = T.opaque[a]
        nx, ny, nz = box.shape
        bits = np.zeros(a.shape, np.uint8)
        bits[:, 1:] |= (~op[:, :-1]).astype(np.uint8)
        bits[:, :-1] |= (~op[:, 1:]).astype(np.uint8) << 1
        bits[:, :, 1:] |= (~op[:, :, :-1]).astype(np.uint8) << 2
        bits[:, :, :-1] |= (~op[:, :, 1:]).astype(np.uint8) << 3
        bits[1:] |= (~op[:-1]).astype(np.uint8) << 4
        bits[:-1] |= (~op[1:]).astype(np.uint8) << 5
        # the cut sides of the box are not drawn
        seen = (a != 0) & (bits != 0)
        seen[[0, -1]] = seen[:, [0, -1]] = seen[:, :, [0, -1]] = False
        flat = np.flatnonzero(seen)
        st = a.ravel()[flat]
        order = np.argsort(st, kind="stable")
        flat, st = flat[order], st[order]
        cut = np.flatnonzero(np.r_[True, st[1:] != st[:-1], True])
        xyz = box.place(flat)
        bt = bits.ravel()[flat]
        same = np.array(["glass" in n or "water" in n or "ice" in n for n in NAMES])
        col = w.col(xyz[:, 0], xyz[:, 2])
        biome = np.where(col >= 0, w.biome[np.maximum(col, 0) >> 8, (np.maximum(col, 0) >> 6 & 3) << 2 | np.maximum(col, 0) >> 2 & 3], 0)
        solid, blend = [], []
        from .noise import rnd
        for i, j in zip(cut[:-1], cut[1:]):
            state = int(st[i])
            alts = lib.variants(state)
            p, e = xyz[i:j], bt[i:j]
            if same[state]:  # no faces between equal panes of glass or water
                f = flat[i:j]
                for d, o in enumerate((-nz, nz, -1, 1, -ny * nz, ny * nz)):
                    e = np.where(a.ravel()[f + o] == state, e & (255 ^ 1 << d), e).astype(np.uint8)
            pick = (rnd(p[:, 0], p[:, 1], p[:, 2], 99) * len(alts)).astype(int) if len(alts) > 1 else np.zeros(len(p), int)
            for k, quads in enumerate(alts):
                m = pick == k if len(alts) > 1 else slice(None)
                pp, ee, bb = p[m], e[m], biome[i:j][m]
                if not len(quads) or not len(pp):
                    continue
                for q in quads:
                    info = lib.quads[q]
                    g = ee >> info[4] & 1 == 1 if info[4] >= 0 else slice(None)
                    at = pp[g]
                    if not len(at):
                        continue
                    if info[5]:
                        tint = self._tints(info[5], bb[g])
                    else:
                        tint = np.ones((len(at), 3), np.float32)
                    kind = blend if lib.see_through[info[2]] == "blend" else solid
                    kind.append((at, np.full(len(at), q), tint, np.full(len(at), 1.0 if T.opaque[state] or info[4] >= 0 else 0.0)))
        extra = self._track() + (self._train(train) if train else []) + (self._gates() if gates else [])
        solid += extra
        self.solid, self.blend = self._pack(solid), self._pack(blend)

    def _tints(self, kind, biome):
        fixed = {3: (0x61, 0x99, 0x61), 4: (0x80, 0xA7, 0x55), 5: (180, 20, 10), 6: (0x20, 0x80, 0x30)}
        if kind in fixed:
            return np.tile(np.array(fixed[kind], np.float32) / 255, (len(biome), 1))
        table = np.array([self.lib.biome_tints(n)[{1: 0, 2: 1, 7: 2}[kind]] for n in BIOMES], np.float32)
        return table[biome]

    @staticmethod
    def _pack(parts):
        if not parts:
            return None
        n = sum(len(p[0]) for p in parts)
        out = np.zeros(n, [("at", "f4", 3), ("quad", "i4"), ("colour", "f4", 3), ("dim", "f4")])
        for k, name in enumerate(("at", "quad", "colour", "dim")):
            out[name] = np.concatenate([p[k] for p in parts])
        return out

    # ---- things the map does not contain ----

    def _solid(self, corners, colour, texture="minecraft:block/iron_block"):
        """Quads of a box given by its 8 corners (x+, y+, z+ order bits 1, 2, 4)."""
        lib, out = self.lib, []
        layer = lib.layer(texture)
        c = np.array(corners, float)
        o = np.floor(c.mean(0))
        for f in ((0, 1, 5, 4), (6, 7, 3, 2), (2, 3, 1, 0), (7, 6, 4, 5), (6, 2, 0, 4), (3, 7, 5, 1)):
            p = c[list(f)]
            n = np.cross(p[1] - p[0], p[2] - p[0])
            if (p.mean(0) - c.mean(0)) @ n < 0:
                p = p[::-1]
                n = -n
            from .models import NORMAL
            side = int(np.argmax(NORMAL @ n))
            lib.quads.append((p - o, np.array([(0, 0), (0, .5), (.5, .5), (.5, 0)], float), layer, side, -1, 0, 0))
            out.append((o[None], np.array([len(lib.quads) - 1]), np.array([colour], np.float32), np.array([0.0])))
        return out

    def _bar(self, s, s1, w0, w1, y0, y1, colour, texture="minecraft:block/iron_block"):
        """A box between two places of the line, in side and dy."""
        a = [track.point_at(q, w, y) for q in (s, s1) for w in (w0, w1) for y in (y0, y1)]
        # bits: 1 = s, 2 = dy, 4 = side
        return self._solid([a[(i & 1) * 4 + (i >> 2 & 1) * 2 + (i >> 1 & 1)] for i in range(8)], colour, texture)

    def _track(self):
        s0, s1 = self._span()
        out = []
        for s in np.arange(np.floor(s0), s1):
            if -1 <= s < track.LENGTH - 4:
                for g in (-1, 1):
                    out += self._bar(s, s + 1.0, g * 1.05 - .09, g * 1.05 + .09, -.16, 0, (.55, .5, .48))
                out += self._bar(s + .3, s + .62, -1.75, 1.75, -.42, -.18, (.45, .36, .28), "minecraft:block/dark_oak_planks")
        return out

    def _span(self):
        b = self.box
        c = self.b.w.columns(-300, track.LENGTH + 300, -3, 3)
        x, z = self.b.w.x[c], self.b.w.z[c]
        m = (x > b.x0) & (x < b.x0 + b.shape[0] - 1) & (z > b.z0) & (z < b.z0 + b.shape[2] - 1)
        s = self.b.w.s[c][m]
        return (s.min(), s.max()) if len(s) else (0, 0)

    def _train(self, front):
        """The four carriages as plain boxes, to judge the scale."""
        out = []
        for i, colour in enumerate(((.42, .2, .14), (.3, .33, .3), (.32, .3, .24), (.26, .3, .33))):
            f = front - 17 * i
            for n in range(4):
                a, b_ = f - 16 + n * 4, f - 12 + n * 4
                out += self._bar(a, b_, -2.5, 2.5, 0.9, 4.6 if i or n > 2 else 4.2, colour, "minecraft:block/polished_andesite")
                out += self._bar(a + .6, b_ - .6, -2.0, 2.0, 0.1, 0.9, (.12, .12, .12))
        return out

    def _gates(self):
        """Closed gates of blocks.json as plain slabs."""
        from . import anchors
        path = os.environ.get("MAPKIT_BLOCKS") or f"{ROOT}/src/main/resources/lasttrain/blocks.json"
        if not os.path.exists(path):
            return []
        s0, s1 = self._span()
        out = []
        for name, g in json.load(open(path, encoding="utf-8")).get("blockers", {}).items():
            a = anchors.plan().get(name)
            if a and s0 < a["s"] < s1 and "solid" in g:
                q = g["solid"]
                y1 = q[3] if g["initial"] == "closed" else q[3] + 7
                out += self._bar(a["s"] + q[4], a["s"] + q[5], q[0], q[1], q[2] if g["initial"] == "closed" else q[3], y1, (.36, .34, .3), "minecraft:block/iron_block")
        return out

    # ---- drawing ----

    def _gpu(self):
        import moderngl
        if Scene.gl is None:
            Scene.gl = moderngl.create_standalone_context()
            Scene.prog = Scene.gl.program(vertex_shader=VERT, fragment_shader=FRAG)
            Scene.post = [Scene.gl.program(vertex_shader=POST_V, fragment_shader=f) for f in (BRIGHT, BLUR, FINAL)]
        gl, lib = Scene.gl, self.lib
        n = len(lib.quads)
        q = np.zeros((n, 8, 4), np.float32)
        for i, (p, uv, layer, side, _, _, glow) in enumerate(lib.quads):
            q[i, 0::2, :3], q[i, 0::2, 3] = p, layer
            q[i, 1::2, :2], q[i, 1::2, 2], q[i, 1::2, 3] = uv, side, glow
        self.quads = gl.texture((8, n), 4, q.tobytes(), dtype="f4")
        self.quads.filter = (moderngl.NEAREST, moderngl.NEAREST)
        self.tex = gl.texture_array((SIZE, SIZE, len(lib.images)), 4, np.stack(lib.images).tobytes())
        self.tex.build_mipmaps(max_level=4)
        self.tex.filter = (moderngl.NEAREST_MIPMAP_LINEAR, moderngl.NEAREST)
        self.tex.anisotropy = 4
        s = self.box.shape
        l = np.stack([self.lamps, self.sky], -1).transpose(2, 1, 0, 3)
        self.lamp = gl.texture3d(s, 2, np.ascontiguousarray(l).tobytes(), alignment=1)
        self.lamp.filter = (moderngl.LINEAR, moderngl.LINEAR)
        self.lamp.repeat_x = self.lamp.repeat_y = self.lamp.repeat_z = False
        self.vaos = []
        for d in (self.solid, self.blend):
            if d is None:
                self.vaos.append(None)
                continue
            vbo = gl.buffer(d.tobytes())
            self.vaos.append((gl.vertex_array(Scene.prog, [(vbo, "3f 1i 3f 1f /i", "at", "quad", "colour", "dim")]), len(d)))

    def picture(self, eye, yaw, pitch, path, size=(1280, 720), fov=70, mood=None, vanilla=False, headlights=None, bright=1.0):
        """eye: world position. yaw, pitch: Minecraft angles. vanilla: the fog and colours of the plain game, to compare with a screenshot."""
        import moderngl
        if not hasattr(self, "quads"):
            self._gpu()
        gl, prog = Scene.gl, Scene.prog
        eye = np.array(eye, float)
        s, _, _ = track.nearest(np.array([eye[0]]), np.array([eye[2]]))
        m = mood or mood_at(s[0])
        if isinstance(m, str):
            m = [q for q in MOODS if q[1] == m][0]
        fogc, near, far, time = _hex(m[3]), m[4], m[5], m[2]
        day = day_factor(time)
        if vanilla:
            view = float(vanilla) * 16
            night = np.clip(np.cos((((time / 24000 - .25) % 1) * 2 + (.5 - np.cos(((time / 24000 - .25) % 1) * np.pi) / 2)) / 3 * 2 * np.pi) * 2 + .5, 0, 1)
            fogc = np.array([.75, .85, 1.0]) * (night * np.array([.94, .94, .91]) + np.array([.06, .06, .09]))
            near, far = view - np.clip(view / 10, 4, 64), view
        w, h = size
        yr, pr = np.radians(yaw), np.radians(pitch)
        fwd = np.array([-np.sin(yr) * np.cos(pr), -np.sin(pr), np.cos(yr) * np.cos(pr)])
        right = np.cross(fwd, [0, 1, 0])
        right /= np.linalg.norm(right)
        up = np.cross(right, fwd)
        t = 1 / np.tan(np.radians(fov) / 2)
        n0, f0 = 0.05, max(400, far * 1.6)
        view = np.eye(4)
        view[:3, :3] = np.stack([right, up, -fwd])
        proj = np.array([[t * h / w, 0, 0, 0], [0, t, 0, 0], [0, 0, -(f0 + n0) / (f0 - n0), -2 * f0 * n0 / (f0 - n0)], [0, 0, -1, 0]])
        prog["cam"].write((proj @ view).T.astype("f4").tobytes())

        def put(name, v):
            if name in prog:
                prog[name] = v
        for name, v in dict(eye=tuple(eye), quads=0, tex=1, lamp=2, box0=(self.box.x0, self.box.y0, self.box.z0), box1=self.box.shape, fogc=tuple(fogc), fog=(near, far), day=day, boost=bright, beamk=0.0).items():
            put(name, v)
        if headlights is not None:
            p, q = track.point_at(headlights, 0, 2.6), track.point_at(headlights + 6, 0, 2.2)
            put("beam", tuple(p)), put("beamd", tuple((q - p) / np.linalg.norm(q - p))), put("beamk", 0.9)
        self.quads.use(0), self.tex.use(1), self.lamp.use(2)
        colour = gl.texture((w, h), 4, samples=0, dtype="f2")
        ms = gl.framebuffer([gl.renderbuffer((w, h), 4, samples=4, dtype="f2")], gl.depth_renderbuffer((w, h), samples=4))
        flat = gl.framebuffer([colour])
        ms.use()
        gl.enable(moderngl.DEPTH_TEST)
        gl.disable(moderngl.BLEND | moderngl.CULL_FACE)
        ms.clear(*fogc, 1.0)
        put("cut", 0.35)
        if self.vaos[0]:
            self.vaos[0][0].render(moderngl.TRIANGLES, 6, instances=self.vaos[0][1])
        if self.vaos[1]:
            gl.enable(moderngl.BLEND)
            gl.blend_func = moderngl.SRC_ALPHA, moderngl.ONE_MINUS_SRC_ALPHA
            ms.depth_mask = False
            put("cut", 0.02)
            self.vaos[1][0].render(moderngl.TRIANGLES, 6, instances=self.vaos[1][1])
            ms.depth_mask = True
            gl.disable(moderngl.BLEND)
        gl.copy_framebuffer(flat, ms)
        gl.disable(moderngl.DEPTH_TEST)
        tri = gl.buffer(np.array([-1, -1, 3, -1, -1, 3], "f4").tobytes())
        small = [gl.texture((w // 4, h // 4), 4, dtype="f2") for _ in range(2)]
        fb = [gl.framebuffer([x]) for x in small]
        bright_, blur, final = Scene.post
        colour.use(0)
        bright_["a"] = 0
        fb[0].use()
        gl.simple_vertex_array(bright_, tri, "p").render()
        for k, d in enumerate(((4 / w, 0), (0, 4 / h))):
            small[k].use(0)
            blur["a"], blur["d"] = 0, d
            fb[1 - k].use()
            gl.simple_vertex_array(blur, tri, "p").render()
        out = gl.framebuffer([gl.renderbuffer((w, h), 3)])
        out.use()
        colour.use(0), small[0].use(1)
        final["a"], final["b"], final["grade"] = 0, 1, 0.0 if vanilla else 1.0
        gl.simple_vertex_array(final, tri, "p").render()
        img = Image.frombytes("RGB", (w, h), out.read(components=3)).transpose(Image.FLIP_TOP_BOTTOM)
        for x in (colour, *small, tri, out, ms, flat, *fb):
            x.release()
        os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
        img.save(path)
        return img


def look_at(eye, target):
    """(yaw, pitch) from one place to another."""
    d = np.asarray(target, float) - np.asarray(eye, float)
    return np.degrees(np.arctan2(-d[0], d[2])), -np.degrees(np.arctan2(d[1], np.hypot(d[0], d[2])))


def top_view(b, path, s0=None, s1=None, scale=None, labels=True, cut=None):
    """The stretch from above with shading, water, the line with its metres, and the anchors. cut: ignore everything higher than this above the rail (to look into
    buildings and tunnels)."""
    if Scene.lib is None:
        Scene.lib = Library()
    w, lib = b.w, Scene.lib
    s0, s1 = b.w.window if s0 is None else (s0, s1)
    m = w.inside & (w.s >= s0) & (w.s <= s1)
    x0, x1, z0, z1 = w.x[m].min(), w.x[m].max() + 1, w.z[m].min(), w.z[m].max() + 1
    vox = w.vox.reshape(w.n, 256, 256)
    see = np.arange(len(NAMES)) != 0
    ys = np.arange(256)[None, :, None]
    top = np.zeros(w.n * 256, int)
    for i in range(0, w.n, 64):
        k = see[vox[i:i + 64]]
        if cut is not None:
            k &= ys < (w.rail.reshape(w.n, 1, 256)[i:i + 64] + cut)
        top[i << 8:min(i + 64, w.n) << 8] = np.where(k.any(1), 255 - k[:, ::-1].argmax(1), 0).ravel()
    c = np.arange(w.n * 256)
    st = w.vox[w.at(c, top)]
    table, tint = np.zeros((len(NAMES), 3)), np.zeros(len(NAMES), int)
    for i in np.unique(st):
        table[i], tint[i] = lib.average(int(i))
    col = table[st]
    bio = w.biome[c >> 8, (c >> 6 & 3) << 2 | c >> 2 & 3]
    for t, k in ((1, 0), (2, 1), (7, 2)):
        q = tint[st] == t
        col[q] *= np.array([lib.biome_tints(n)[k] for n in BIOMES])[bio[q]]
    for t, v in ((3, (.38, .6, .38)), (4, (.5, .65, .33))):
        col[tint[st] == t] *= v
    img = np.zeros((z1 - z0, x1 - x0, 3)) + _hex("#101214")
    hgt = np.zeros((z1 - z0, x1 - x0))
    q = m & (st != 0)
    img[w.z[q] - z0, w.x[q] - x0] = col[q]
    hgt[w.z[m] - z0, w.x[m] - x0] = top[m]
    gx, gz = np.gradient(hgt)[::-1]
    shade = np.clip(1 - (gx * .5 + gz * .5) * 0.22, 0.45, 1.6)
    img = np.clip(img * shade[..., None] * 1.35, 0, 1)
    k = scale or max(1, int(1800 / max(img.shape[:2])))
    im = Image.fromarray((img * 255).astype(np.uint8)).resize((img.shape[1] * k, img.shape[0] * k), Image.NEAREST)
    d = ImageDraw.Draw(im)
    try:
        font = ImageFont.truetype("arial.ttf", 13)
    except OSError:
        font = ImageFont.load_default()

    def px(s, side=0):
        p = track.point_at(s, side)
        return (p[0] - x0) * k, (p[2] - z0) * k
    d.line([px(s) for s in np.arange(max(s0, -20), min(s1, track.LENGTH) + 1)], fill=(230, 60, 40), width=max(1, k // 2))
    for s in range(int(np.ceil(max(s0, 0) / 20)) * 20, int(min(s1, track.LENGTH)) + 1, 20):
        d.line([px(s, -6), px(s, 6)], fill=(230, 60, 40))
        if s % 40 == 0 or s1 - s0 < 160:
            d.text(px(s, 14), str(s), fill=(255, 190, 170), font=font, stroke_width=2, stroke_fill=(0, 0, 0))
    if labels:
        from . import anchors
        for name, a in anchors.resolve(b.anchors).items():
            if s0 <= a["s"] <= s1:
                x, y = px(a["s"], a["side"])
                if "track_box" in a and a["side"] == a["side"]:
                    t = a["track_box"]
                    e = [px(s, t[2]) for s in np.linspace(max(t[0], s0), min(t[1], s1), 20)] + [px(s, t[3]) for s in np.linspace(min(t[1], s1), max(t[0], s0), 20)]
                    d.polygon(e, outline=(255, 210, 60) if not a["journal_zone"] else (90, 230, 90))
                d.ellipse([x - 3, y - 3, x + 3, y + 3], fill=(80, 200, 255), outline=(0, 0, 0))
                d.text((x + 5, y - 7), name.split(".")[1], fill=(200, 240, 255), font=font, stroke_width=2, stroke_fill=(0, 0, 0))
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    im.save(path)
    return im
