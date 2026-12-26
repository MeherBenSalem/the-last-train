"""Writes GeckoLib / Blockbench animation files.

    a = Animations()
    a.clip("walk", length=1.0, loop=True)
    a.rot("walk", "leg_l", {0: (30, 0, 0), 0.5: (-30, 0, 0), 1.0: (30, 0, 0)})
    a.pos("walk", "torso", {0: (0, 0, 0), 0.25: (0, 0.6, 0), 0.5: (0, 0, 0)})
    a.save("x.animation.json")

Rotations are degrees, positions model units. Keys are smoothed (catmull-rom) unless smooth=False. loop: True, False or "hold_on_last_frame".
"""
import json
import os


class Animations:
    def __init__(self):
        self.clips = {}

    def clip(self, name, length, loop=False):
        self.clips[name] = dict(loop=loop, animation_length=length, bones={})
        return self

    def _set(self, clip, bone, channel, keys, smooth):
        ch = self.clips[clip]["bones"].setdefault(bone, {}).setdefault(channel, {})
        for t, v in keys.items():
            v = [round(float(x), 3) for x in v]
            ch[f"{float(t):.4g}" if t else "0.0"] = {"post": {"vector": v}, "lerp_mode": "catmullrom"} if smooth else {"vector": v}
        return self

    def rot(self, clip, bone, keys, smooth=True):
        return self._set(clip, bone, "rotation", keys, smooth)

    def pos(self, clip, bone, keys, smooth=True):
        return self._set(clip, bone, "position", keys, smooth)

    def scale(self, clip, bone, keys, smooth=True):
        return self._set(clip, bone, "scale", keys, smooth)

    def event(self, clip, t, instruction):
        """Fires a custom instruction in code, for example a footstep or the frame a blow lands."""
        self.clips[clip].setdefault("timeline", {})[f"{float(t):.4g}"] = instruction + ";"
        return self

    def save(self, path):
        os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
        json.dump({"format_version": "1.8.0", "animations": self.clips, "geckolib_format_version": 2}, open(path, "w"), indent=1)
        print(f"{os.path.basename(path)}: {', '.join(self.clips)}")
