"""Fails when a clip, bone, weak point or texture the game relies on is missing. Run: python check.py"""
import json
import os
import sys

from PIL import Image

ASSETS = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../../src/main/resources/assets/lasttrain"))
CLIPS = {
    "brute": "idle walk_heavy roar_phase_shift charge_telegraph charge_run charge_impact slam_ground swipe_heavy armor_break_stagger stunned death",
    "colossus": "emerge_hangar idle_tower stride_chase leap_over_track smash_structure slam_locomotive grapple_carriage roof_crawl roar_shockwave weakpoint_flinch sever_retreat_tunnel"}
LIMBS = "hips abdomen chest neck head jaw arm_l1 arm_l2 hand_l arm_r1 arm_r2 hand_r leg_l1 leg_l2 leg_l3 foot_l leg_r1 leg_r2 leg_r3 foot_r"
BONES = {"brute": LIMBS + " armor_left armor_right armor_chest",
         "colossus": LIMBS + " arm_r3 wp_shoulder_l wp_shoulder_r wp_chest wp_forearm husk_shoulder_l husk_shoulder_r husk_chest husk_forearm"}
bad = []
for m in CLIPS:
    geo = json.load(open(f"{ASSETS}/geo/entity/boss/{m}.geo.json"))["minecraft:geometry"][0]
    clips = json.load(open(f"{ASSETS}/animations/entity/boss/{m}.animation.json"))["animations"]
    names = {b["name"]: b for b in geo["bones"]}
    want, have = set(CLIPS[m].split()), set(clips)
    bad += [f"{m}: clip {c} missing" for c in want - have] + [f"{m}: clip {c} is not in ASSETS.md" for c in have - want]
    bad += [f"{m}: bone {b} missing" for b in set(BONES[m].split()) - set(names)]
    bad += [f"{m}: bone {b['name']} hangs from unknown {b['parent']}" for b in geo["bones"] if b.get("parent") and b["parent"] not in names]
    bad += [f"{m}: {c} moves unknown bone {b}" for c, v in clips.items() for b in v["bones"] if b not in names]
    bad += [f"{m}: {c} has no length" for c, v in clips.items() if not v.get("animation_length")]
    size = geo["description"]["texture_width"], geo["description"]["texture_height"]
    glow = 0
    for t in ("", "_glowmask"):
        img = Image.open(f"{ASSETS}/textures/entity/boss/{m}{t}.png")
        if img.width / size[0] != img.height / size[1]:
            bad.append(f"{m}{t}.png is {img.size}, the model expects {size}")
        glow = sum(img.getchannel("A").histogram()[8:])
    if glow < 500:
        bad.append(f"{m}: nothing glows")
    for b in geo["bones"]:
        for c in b.get("cubes", []):
            for f, q in c["uv"].items():
                if q["uv"][0] + q["uv_size"][0] > size[0] or q["uv"][1] + q["uv_size"][1] > size[1]:
                    bad.append(f"{m}: {b['name']} face {f} lies outside the texture")
    print(f"{m}: {len(have & want)}/{len(want)} clips, {len(names)} bones, {sum(len(b.get('cubes', [])) for b in geo['bones'])} cubes, texture {size}, {glow} glowing texels")
print("\n".join(bad) or "all names present")
sys.exit(bool(bad))
