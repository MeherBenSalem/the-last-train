"""Checks the published creature files against ASSETS.md section 2 and against what the game code relies on. Exits 1 on any fault."""
import json
import os
import re
import sys

from common import ASSETS, animation, paths
from motion import Rig

HUMAN = "head torso arm_l arm_r leg_l leg_r"
SPEC = {
    "infected": (["infected_depot_worker", "infected_civilian", "infected_hazmat"], HUMAN,
                 dict(idle="", walk="step", run="step", attack_swipe="hit", attack_door_bash="bash", climb="", stagger="", death="", alert_scream="scream", watch_rooftop="")),
    "runner": (["runner"], HUMAN, dict(idle="", sprint="step", zig_zag_dodge="", leap_attack="leap land", chase_train="step", climb_side="", stagger="", death="", claw_attack="hit", batter="bash")),
    "crawler": (["crawler"], "head spine limb_fl limb_fr limb_bl limb_br",
                dict(idle_crouch="", crawl="step", scurry_fast="step", climb_vertical="", hang_window="", lunge_bite="leap land", hide_ambush="", death="", claw_window="bash", stagger="")),
    "stalker": (["stalker"], "head ribcage arm_l arm_r leg_l leg_r",
                dict(idle_watch="", stalk_slow="step", lunge_sprint="step", retreat_vanish="", mimic_call="call", slash_attack="hit", flinch_light="", death="")),
}
JAVA = os.path.normpath(os.path.join(ASSETS, "../../../java/com/thelasttrain/creatures"))
faults = []


def expect(ok, text):
    if not ok:
        faults.append(text)


for species, (geos, bones, clips) in SPEC.items():
    data = json.load(open(animation(species)))["animations"]
    code = open(os.path.join(JAVA, species.capitalize() + ".java"), encoding="utf-8").read()
    for name in set(re.findall(r'"([a-z]+(?:_[a-z]+)*)"', code)) & {c for s in SPEC.values() for c in s[2]}:
        expect(name in data or name in ("idle", "run", "walk", "climb"), f"{species}: the code plays {name}, which does not exist")
    for clip, events in clips.items():
        expect(clip in data, f"{species}: no clip {clip}")
        beats = [v.strip(";") for v in data.get(clip, {}).get("timeline", {}).values()]
        for e in events.split():
            expect(e in beats, f"{species}.{clip}: no beat '{e}' (has {beats})")
    for g in geos:
        geo, tex = paths(g)
        rig = Rig(geo)
        expect(os.path.exists(tex) and os.path.exists(tex[:-4] + "_glowmask.png"), f"{g}: texture or glow mask missing")
        for b in bones.split():
            expect(b in rig.bones, f"{g}: no bone {b}")
        for clip, c in data.items():
            for b in c["bones"]:
                expect(b in rig.bones or b == "extra", f"{g}: {clip} moves {b}, which does not exist")
            if c["loop"] is True:  # no jump where a loop closes
                for b, ch in c["bones"].items():
                    for kind, keys in ch.items():
                        v = [k["post"]["vector"] for k in keys.values()]
                        expect(max(abs(x - y) for x, y in zip(v[0], v[-1])) < 0.05, f"{species}.{clip}: {b} {kind} does not close")
    print(f"{species}: {len(data)} clips, strides " + ", ".join(f"{k} {v['stride']}" for k, v in data.items() if "stride" in v))
print("\n".join(faults) or "all creature files agree with the asset list and the code")
sys.exit(bool(faults))
