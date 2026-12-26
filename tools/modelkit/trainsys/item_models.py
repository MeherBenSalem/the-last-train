"""Writes the item model files (display transforms) of the train supplies. Geometry comes from supplies.py.

    python tools/modelkit/trainsys/item_models.py
"""
import json
import os

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
PACK = f"{ROOT}/src/main/resources/assets/lasttrain/trainsys/pack"
KITS = ["plow", "engine", "turret", "booster", "armor", "cooling", "windows", "roofcage", "floodlights", "fueltank", "storage"]
HEAVY = ["fuel_canister", "coolant_canister", "heavy_battery"] + [f"upgrade_kit_{k}" for k in KITS]
LIGHT = ["repair_kit", "spare_fuse"]


def display(name):
    heavy, scale = name in HEAVY, 1.35 if name == "spare_fuse" else 1.0
    s = lambda v: [round(v * scale, 3)] * 3
    d = {
        "gui": {"rotation": [28, 215, 0], "translation": [0, -5.2 if heavy else -3.4, 0], "scale": s(0.88 if heavy else 1.0)},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 0.5, 0], "scale": s(0.62)},
        "fixed": {"rotation": [0, 180, 0], "translation": [0, -5, 0], "scale": s(0.9)},
        "head": {"rotation": [0, 180, 0], "translation": [0, 7, 0], "scale": s(0.9)},
    }
    if heavy:
        # Only seen in the off hand or on something that is not a player; players carry these in both hands.
        hand = {"rotation": [75, 0, 0], "translation": [0, -2, 1], "scale": s(0.5)}
        d["thirdperson_righthand"] = d["thirdperson_lefthand"] = hand
        d["firstperson_righthand"] = {"rotation": [0, 190, 0], "translation": [1, -3, 0], "scale": s(0.55)}
        d["firstperson_lefthand"] = {"rotation": [0, 170, 0], "translation": [1, -3, 0], "scale": s(0.55)}
    elif name == "repair_kit":  # hangs from the hand by its handle, long side along the way
        d["thirdperson_righthand"] = d["thirdperson_lefthand"] = {"rotation": [90, 90, 0], "translation": [0, -1.5, -4.5], "scale": s(0.55)}
        d["firstperson_righthand"] = {"rotation": [6, 205, 0], "translation": [-1.2, 0.2, 0], "scale": s(0.52)}
        d["firstperson_lefthand"] = {"rotation": [6, 155, 0], "translation": [-1.2, 0.2, 0], "scale": s(0.52)}
    else:
        d["thirdperson_righthand"] = d["thirdperson_lefthand"] = {"rotation": [20, 0, 0], "translation": [0, -0.5, 0.5], "scale": s(0.36)}
        d["firstperson_righthand"] = {"rotation": [12, 200, -14], "translation": [-0.6, 1.6, 0], "scale": s(0.38)}
        d["firstperson_lefthand"] = {"rotation": [12, 160, 14], "translation": [-0.6, 1.6, 0], "scale": s(0.38)}
    return d


def main():
    os.makedirs(f"{PACK}/assets/lasttrain/models/item", exist_ok=True)
    json.dump({"pack": {"pack_format": 34, "description": "Models of the train supplies"}}, open(f"{PACK}/pack.mcmeta", "w"), indent=1)
    for name in HEAVY + LIGHT:
        model = {"parent": "builtin/entity", "gui_light": "side", "display": display(name)}
        json.dump(model, open(f"{PACK}/assets/lasttrain/models/item/{name}.json", "w"), indent=1)
    print(len(HEAVY + LIGHT), "item models")


if __name__ == "__main__":
    main()
