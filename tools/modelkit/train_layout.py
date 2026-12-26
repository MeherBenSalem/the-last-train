"""Collision layout of the four carriages and everything other systems need to know about their geometry.

    python tools/modelkit/train_layout.py            # writes src/main/resources/lasttrain/carriages/<id>.json

Coordinates are carriage-local: +Z forward, +Y up, +X left, origin on the rail top. The file format is described in
docs/reference/trainart-carriage-format.md. tools/modelkit/train builds the visible model on the same constants.
"""
import json
import os

HL, HW, WALL = 8.0, 2.5, 0.3          # half length, half width, wall thickness
FLOOR, CEIL, ROOF = 1.25, 4.25, 4.6
IN = HW - WALL                        # inner half width
GAUGE = 1.1                           # rail centre line, left and right
SILL, HEAD = 2.35, 3.35               # window opening
HATCH = (-2.1, -6.7, -1.0, -5.6)
WINDOWS = [(3.6, 5.0), (1.6, 2.8), (-2.8, -1.6), (-5.0, -3.6)]
LOCO_WINDOWS = [(5.2, 6.4), (-1.6, -0.4), (-4.6, -3.4)]
DOOR, LOCO_DOOR = (-0.8, 0.8), (3.4, 4.7)
DECK = -9.4                           # end of the rear platform on the last carriage
OUT = "src/main/resources/lasttrain/carriages"


def box(x0, y0, z0, x1, y1, z1):
    a = [min(x0, x1), min(y0, y1), min(z0, z1), max(x0, x1), max(y0, y1), max(z0, z1)]
    return [round(v, 4) for v in a]


def rect_minus(z0, z1, holes):
    """Splits [z0, z1] around holes and yields the remaining spans."""
    at = z0
    for a, b in sorted(holes):
        if a > at:
            yield at, a
        at = max(at, b)
    if at < z1:
        yield at, z1


def side_wall(boxes, dyn, side, name, z0, z1, windows, doors):
    xa, xb = side * (HW - WALL), side * HW
    for a, b in rect_minus(z0, z1, windows + doors):
        boxes.append(box(xa, FLOOR, a, xb, CEIL, b))
    for i, (a, b) in enumerate(windows):
        boxes.append(box(xa, FLOOR, a, xb, SILL, b))
        boxes.append(box(xa, HEAD, a, xb, CEIL, b))
        dyn[f"window_{name}{i}"] = [box(xa + side * 0.1, SILL, a, xb - side * 0.1, HEAD, b)]
    for i, (a, b) in enumerate(doors):
        boxes.append(box(xa, 3.5, a, xb, CEIL, b))
        dyn["door_left" if name == "l" else "door_right"] = [box(xa + side * 0.05, FLOOR, a, xb - side * 0.05, 3.5, b)]


def end_wall(boxes, dyn, end, name, deck=False):
    za, zb = end * (HL - WALL), end * HL
    for s in (-1, 1):
        boxes.append(box(s * 0.6, FLOOR, za, s * HW, CEIL, zb))
    boxes.append(box(-0.6, 3.4, za, 0.6, CEIL, zb))
    dyn[f"door_{name}"] = [box(-0.6, FLOOR, za + end * 0.08, 0.6, 3.4, zb - end * 0.08)]
    if deck:
        # Rear platform of the last carriage: railed, open in the middle, with a step down to the track.
        boxes.append(box(-2.3, 1.05, zb, 2.3, FLOOR, DECK))
        for s in (-1, 1):
            boxes.append(box(s * 2.2, 1.05, zb, s * 2.3, 2.3, DECK))
            boxes.append(box(s * 0.55, 1.05, DECK + 0.1, s * 2.3, 2.3, DECK))
        boxes.append(box(-0.55, 0.45, DECK, 0.55, 0.65, DECK - 0.35))
        return
    # Gangway plate and hand rails; the two plates of neighbouring carriages overlap across the 1.0 gap.
    boxes.append(box(-0.95, 1.05, zb, 0.95, FLOOR, end * (HL + 0.56)))
    for s in (-1, 1):
        boxes.append(box(s * 0.95, 1.05, zb, s * 1.05, 2.45, end * (HL + 0.56)))


def shell(cid, windows, doors, hatch, front=True, deck=False, extra=()):
    boxes, dyn, ladders = [], {}, []
    boxes.append(box(-HW, 0.95, -HL, HW, FLOOR, HL))
    boxes.append(box(-2.0, 0.3, -7.5, 2.0, 0.95, 7.5))
    for side, n in ((1, "l"), (-1, "r")):
        side_wall(boxes, dyn, side, n, -HL + WALL, HL - WALL, list(windows), list(doors))
    if front:
        end_wall(boxes, dyn, 1, "front")
    end_wall(boxes, dyn, -1, "rear", deck)
    if hatch:
        hx0, hz0, hx1, hz1 = hatch
        boxes += [box(-HW, CEIL, -HL, HW, ROOF, hz0), box(-HW, CEIL, hz1, HW, ROOF, HL),
                  box(-HW, CEIL, hz0, hx0, ROOF, hz1), box(hx1, CEIL, hz0, HW, ROOF, hz1)]
        dyn["hatch"] = [box(hx0, CEIL + 0.1, hz0, hx1, ROOF, hz1)]
        ladders.append(box(hx0 - 0.1, FLOOR, hz0, hx1, ROOF + 0.35, hz1))
    else:
        boxes.append(box(-HW, CEIL, -HL, HW, ROOF, HL))
    # Outside ladder on the right-hand side near the rear, and a step under each side door.
    ladders.append(box(-HW - 0.55, 0.0, -7.4, -HW + 0.05, ROOF + 0.35, -6.5))
    for a, b in doors:
        for s in (-1, 1):
            boxes.append(box(s * HW, 0.45, a, s * (HW + 0.4), 0.65, b))
    boxes += [box(*b) for b in extra]
    ride = [box(-HW - 0.05, 0.9, -HL - 0.5, HW + 0.05, 7.6, HL + 0.5), box(-HW - 0.6, 0.35, -7.5, -HW, 6.0, -6.4)]
    for a, b in doors:
        ride += [box(-HW - 0.45, 0.6, a, -HW, 3.5, b), box(HW, 0.6, a, HW + 0.45, 3.5, b)]
    if deck:
        ride.append(box(-2.4, 0.4, DECK - 0.4, 2.4, 7.6, -HL))
    return dict(id=cid, boxes=boxes, dynamic=dyn, ladders=ladders, ride=ride)


# Solid equipment and furniture, by name. The model generator puts the visible object exactly here.
FURNITURE = {
    "locomotive": dict(
        engine=(-2.2, FLOOR, -5.9, 0.35, 3.3, 1.6), cabinet=(-2.2, FLOOR, 1.75, -0.5, 3.5, 2.6), day_tank=(-2.2, FLOOR, -7.6, -0.95, 3.2, -6.0),
        batteries=(-2.05, FLOOR, 2.9, -0.95, 2.05, 3.38), desk=(-2.2, FLOOR, 6.7, 2.2, 2.3, 7.7),
        seat_driver=(0.7, FLOOR, 5.5, 1.2, 1.78, 6.0), seat_mate=(-1.45, FLOOR, 5.5, -0.95, 1.78, 6.0),
        stack_a=(-1.7, ROOF, -1.3, -1.3, 5.35, -0.9), stack_b=(-1.7, ROOF, -2.5, -1.3, 5.35, -2.1),
        fan_l=(0.75, ROOF, -6.3, 2.15, 4.85, -4.5), fan_r=(-2.15, ROOF, -6.3, -0.75, 4.85, -4.5)),
    "engineering": dict(
        generator=(1.15, FLOOR, -7.5, 2.2, 2.65, -5.2), switchgear=(1.5, FLOOR, 5.2, 2.2, 3.3, 7.5), workbench=(-2.2, FLOOR, 5.2, -1.4, 2.15, 7.5),
        fuel_pipes=(-2.2, FLOOR, 2.4, -1.85, 1.95, 3.95), manifold=(-2.2, FLOOR, -3.6, -1.6, 2.95, -2.8),
        tool_cabinet=(1.7, FLOOR, -3.6, 2.2, 2.9, -2.8), barrels=(-2.2, FLOOR, -7.6, -1.45, 2.15, -6.85)),
    "living": dict(
        locker=(1.5, FLOOR, -5.0, 2.2, 3.15, -3.6), bunk_a_low=(1.3, FLOOR, 5.4, 2.2, 1.75, 7.5), bunk_a_top=(1.3, 2.9, 5.4, 2.2, 3.1, 7.5),
        bunk_b_low=(1.3, FLOOR, -7.5, 2.2, 1.75, -5.3), bunk_b_top=(1.3, 2.9, -7.5, 2.2, 3.1, -5.3),
        stove=(-2.2, FLOOR, 2.85, -1.55, 2.25, 3.55), table=(1.6, 1.95, 2.85, 2.2, 2.05, 3.55), crates=(-2.2, FLOOR, -3.6, -1.45, 2.05, -2.8),
        pantry=(-2.2, FLOOR, -7.6, -1.35, 2.3, -6.85), chimney=(-2.05, ROOF, 3.05, -1.75, 5.2, 3.35)),
    "defensive": dict(
        ammo_locker=(1.5, FLOOR, 5.2, 2.2, 3.1, 7.5), bench=(-2.2, FLOOR, 5.2, -1.6, 1.75, 7.5), ammo_crates=(1.3, FLOOR, -7.4, 2.2, 2.05, -5.4),
        bags_l0=(1.85, FLOOR, 3.5, 2.2, 2.2, 5.1), bags_l1=(1.85, FLOOR, 1.5, 2.2, 2.2, 2.9), bags_l2=(1.85, FLOOR, -2.9, 2.2, 2.2, -1.5),
        bags_l3=(1.85, FLOOR, -5.1, 2.2, 2.2, -3.5), bags_r0=(-2.2, FLOOR, 3.5, -1.85, 2.2, 5.1), bags_r1=(-2.2, FLOOR, 1.5, -1.85, 2.2, 2.9),
        bags_r2=(-2.2, FLOOR, -2.9, -1.85, 2.2, -1.5), turret_ring=(-0.8, ROOF, -2.3, 0.8, 4.72, -0.7)),
}


def locomotive():
    f = FURNITURE["locomotive"]
    c = shell("locomotive", windows=LOCO_WINDOWS, doors=[LOCO_DOOR], hatch=None, front=False, extra=[
        *f.values(),
        box(-2.2, FLOOR, 2.6, 0.55, CEIL, 2.9), box(1.95, FLOOR, 2.6, 2.2, CEIL, 2.9),  # cab bulkhead
        box(0.55, 3.4, 2.6, 1.95, CEIL, 2.9),
        box(-HW, FLOOR, 7.7, HW, 2.45, HL), box(-HW, 3.75, 7.7, HW, CEIL, HL),    # nose above and below the windscreen
        box(-HW, 2.45, 7.7, -2.2, 3.75, HL), box(2.2, 2.45, 7.7, HW, 3.75, HL),
        box(-1.9, 0.35, HL, 1.9, 1.4, HL + 0.5)])                                 # buffer beam
    c["dynamic"]["windscreen"] = [box(-2.2, 2.45, 7.8, 2.2, 3.75, 7.9)]
    c["dynamic"]["door_cab"] = [box(0.55, FLOOR, 2.7, 1.95, 3.4, 2.8)]
    return c


def panel(x, y, z, w=0.5, h=0.5, d=0.5):
    """An interaction box centred on a point."""
    return box(x - w / 2, y - h / 2, z - d / 2, x + w / 2, y + h / 2, z + d / 2)


# Interaction boxes for every part id in docs/MISSIONS.md section 2.
PARTS = {
    "locomotive": dict(
        throttle=panel(0.9, 2.5, 6.8, 0.35, 0.6, 0.5), brake=panel(1.5, 2.5, 6.8, 0.35, 0.6, 0.5), ebrake=panel(2.0, 2.7, 6.3, 0.3, 0.5, 0.4),
        ignition=panel(0.35, 2.45, 6.8, 0.3, 0.4, 0.4), boost=panel(-0.1, 2.45, 6.8, 0.35, 0.4, 0.4), horn=panel(1.2, 3.75, 6.6, 0.4, 0.7, 0.4),
        headlights=panel(-0.55, 2.45, 6.8, 0.3, 0.4, 0.4), battery_slot=panel(-1.5, 1.9, 3.3, 1.0, 1.1, 0.8),
        fuel_port=panel(0.45, 2.0, -4.9, 0.4, 0.9, 0.9), coolant_port=panel(0.45, 2.3, -2.6, 0.4, 0.8, 0.8),
        engine_panel=panel(0.45, 2.3, 0.4, 0.4, 1.2, 1.4), mount_plow=panel(0, 1.0, 8.9, 3.6, 2.0, 1.2),
        mount_engine=panel(-0.6, 3.6, -2.0, 2.2, 0.8, 2.4), mount_floodlights=panel(0, 4.9, 6.8, 3.0, 0.7, 0.8)),
    # The fuse box and the manifold sit on the wall between two windows.
    "engineering": dict(
        fuse_box=panel(2.05, 2.6, 3.2, 0.4, 0.9, 0.75), fuel_line=panel(-2.0, 1.7, 3.2, 0.5, 0.8, 1.4), cooling_manifold=panel(-1.85, 2.1, -3.2, 0.7, 1.7, 0.9),
        door_left=panel(2.35, 2.4, 0, 0.5, 2.2, 1.6), door_right=panel(-2.35, 2.4, 0, 0.5, 2.2, 1.6),
        mount_cooling=panel(0, 5.0, 2.5, 3.2, 0.8, 3.0), mount_booster=panel(0, 5.0, -3.6, 1.6, 0.8, 2.0), mount_fueltank=panel(2.6, 0.75, 3.8, 0.8, 1.1, 3.0)),
    "living": dict(
        supply_locker=panel(1.85, 2.2, -4.3, 0.7, 1.9, 1.4), door_left=panel(2.35, 2.4, 0, 0.5, 2.2, 1.6), door_right=panel(-2.35, 2.4, 0, 0.5, 2.2, 1.6),
        mount_armor=panel(2.7, 1.8, 3.3, 0.7, 2.2, 3.0), mount_windows=panel(-2.6, 2.85, 3.0, 0.6, 1.2, 3.4), mount_storage=panel(-1.85, 2.0, 5.6, 0.8, 1.6, 2.0)),
    "defensive": dict(
        turret_mount=panel(0, 5.4, -1.5, 1.4, 1.4, 1.4), rear_gate=panel(0, 2.3, -7.9, 1.4, 2.2, 0.7), door_left=panel(2.35, 2.4, 0, 0.5, 2.2, 1.6),
        door_right=panel(-2.35, 2.4, 0, 0.5, 2.2, 1.6), mount_roofcage=panel(0, 5.0, 3.6, 3.4, 0.9, 3.0), mount_turret=panel(0, 5.2, -1.5, 1.6, 1.2, 1.6)),
}

# Solid volumes an installed upgrade adds. They are not in "boxes": see "solids" in the format description.
MOUNTS = {
    "locomotive": dict(
        mount_plow=dict(model="plow", solids=[(-2.3, 0.15, 8.5, 2.3, 1.6, 9.5)], weld=[(-1.6, 1.1, 8.5), (1.6, 1.1, 8.5), (0, 0.6, 9.3)]),
        mount_engine=dict(model="engine", solids=[(-1.75, 3.3, -3.2, 0.3, 4.05, -0.8)], weld=[(0.2, 3.35, -1.0), (0.2, 3.35, -3.0), (-0.8, 3.9, -2.0)]),
        mount_floodlights=dict(model="floodlights", solids=[(-1.9, 4.6, 6.55, 1.9, 5.3, 7.05)], weld=[(-1.6, 4.65, 6.8), (1.6, 4.65, 6.8)])),
    "engineering": dict(
        mount_cooling=dict(model="cooling", solids=[(-1.6, 4.6, 1.0, 1.6, 5.15, 4.0)], weld=[(-1.5, 4.65, 1.1), (1.5, 4.65, 1.1), (1.5, 4.65, 3.9), (-1.5, 4.65, 3.9)]),
        mount_booster=dict(model="booster", solids=[(-0.95, 4.6, -4.7, 0.95, 5.2, -2.5)], weld=[(-0.8, 4.65, -4.4), (0.8, 4.65, -2.8)]),
        mount_fueltank=dict(model="fueltank", solids=[(2.0, 0.2, 2.35, 2.95, 1.2, 5.25)], weld=[(2.5, 1.15, 2.7), (2.5, 1.15, 4.9)])),
    "living": dict(
        mount_armor=dict(model="armor", solids=[], weld=[(2.65, 2.2, 2.2), (2.65, 1.2, 3.3), (2.65, 2.2, 4.6)]),
        mount_windows=dict(model="windows", solids=[], weld=[(-2.6, 3.4, 1.7), (-2.6, 2.3, 2.7), (-2.6, 3.4, 4.9), (-2.6, 2.3, 3.7)]),
        mount_storage=dict(model="storage", solids=[(-2.2, 1.25, 4.6, -1.45, 3.0, 6.6)], weld=[(-1.5, 1.4, 4.7), (-1.5, 2.9, 6.5)])),
    "defensive": dict(
        mount_roofcage=dict(model="roofcage", solids=[(-2.35, 4.6, 0.6, -2.25, 5.6, 7.4), (2.25, 4.6, 0.6, 2.35, 5.6, 7.4)],
                            weld=[(-2.3, 4.65, 2.1), (2.3, 4.65, 2.1), (-2.3, 4.65, 5.1), (2.3, 4.65, 5.1)]),
        mount_turret=dict(model="turret", solids=[(-0.55, 4.6, -2.05, 0.55, 5.5, -0.95)], weld=[(-0.6, 4.75, -1.5), (0.6, 4.75, -1.5), (0, 4.75, -2.1)])),
}

WARM, WHITE, RED, FIRE, COLD, GREEN = (1.0, 0.72, 0.42), (1.0, 0.93, 0.8), (1.0, 0.16, 0.10), (1.0, 0.46, 0.14), (0.75, 0.88, 1.0), (0.4, 1.0, 0.5)


def light(id, group, kind, pos, color, radius, dir=None, angle=None, mount=None):
    e = dict(id=id, group=group, kind=kind, pos=list(pos), color=list(color), radius=radius)
    if dir:
        e.update(dir=list(dir), angle=angle)
    if mount:
        e["mount"] = mount
    return e


LIGHTS = {
    "locomotive": [
        light("cab", "mains", "bulkhead", (0.0, 4.12, 5.2), WARM, 5.0),
        light("desk", "instrument", "glow", (0.6, 2.75, 6.9), WARM, 1.6),
        light("engine_a", "mains", "bulkhead", (1.3, 4.12, 0.6), WARM, 5.0), light("engine_b", "mains", "bulkhead", (1.3, 4.12, -3.4), WARM, 5.0),
        light("rear", "mains", "bulkhead", (0.4, 4.12, -6.8), WARM, 4.0),
        light("emergency_cab", "emergency", "beacon", (-1.9, 3.9, 3.05), RED, 5.0), light("emergency_engine", "emergency", "beacon", (2.05, 3.9, -2.4), RED, 6.0),
        light("head_l", "headlights", "head", (1.55, 1.95, 8.12), WHITE, 48, (0.0, -0.06, 1.0), 16), light("head_r", "headlights", "head", (-1.55, 1.95, 8.12), WHITE, 48, (0.0, -0.06, 1.0), 16),
        light("head_top", "headlights", "head", (0.0, 4.35, 8.1), WHITE, 56, (0.0, -0.09, 1.0), 13),
        light("beacon", "beacon", "beacon", (-1.6, 4.82, 5.6), (1.0, 0.55, 0.12), 8),
        *(light(f"flood_{i}", "headlights", "flood", (x, 5.0, 6.98), COLD, 60, (dx, -0.10, 1.0), 20, "mount_floodlights")
          for i, (x, dx) in enumerate(((1.5, 0.22), (0.5, 0.05), (-0.5, -0.05), (-1.5, -0.22))))],
    "engineering": [
        light("front", "mains", "bulkhead", (0.0, 4.12, 5.6), WARM, 5.0), light("mid", "mains", "bulkhead", (0.0, 4.12, 1.6), WARM, 5.0),
        light("aft", "mains", "bulkhead", (0.0, 4.12, -2.4), WARM, 5.0), light("rear", "mains", "bulkhead", (0.3, 4.12, -6.2), WARM, 4.5),
        light("bench", "mains", "task", (-1.7, 3.5, 6.4), WHITE, 2.6),
        light("switchgear", "instrument", "glow", (1.4, 2.7, 6.3), GREEN, 1.5),
        light("emergency_front", "emergency", "beacon", (0.0, 3.95, 7.55), RED, 6.0), light("emergency_rear", "emergency", "beacon", (0.0, 3.95, -7.55), RED, 6.0),
        light("side_l", "mains", "exterior", (2.62, 3.85, 0.0), WARM, 4.0), light("side_r", "mains", "exterior", (-2.62, 3.85, 0.0), WARM, 4.0)],
    "living": [
        light("front", "mains", "bulkhead", (0.0, 4.12, 5.6), WARM, 5.0), light("mid", "mains", "bulkhead", (0.0, 4.12, 1.4), WARM, 5.0),
        light("aft", "mains", "bulkhead", (0.0, 4.12, -2.6), WARM, 5.0), light("rear", "mains", "bulkhead", (0.3, 4.12, -6.4), WARM, 4.5),
        light("stove", "fire", "fire", (-1.45, 1.72, 3.2), FIRE, 3.2), light("lantern", "fire", "lantern", (1.75, 2.3, 3.0), WARM, 2.6),
        light("emergency_front", "emergency", "beacon", (0.0, 3.95, 7.55), RED, 6.0), light("emergency_rear", "emergency", "beacon", (0.0, 3.95, -7.55), RED, 6.0),
        light("side_l", "mains", "exterior", (2.62, 3.85, 0.0), WARM, 4.0), light("side_r", "mains", "exterior", (-2.62, 3.85, 0.0), WARM, 4.0)],
    "defensive": [
        light("front", "mains", "bulkhead", (0.0, 4.12, 5.6), WARM, 5.0), light("mid", "mains", "bulkhead", (0.0, 4.12, 1.6), WARM, 5.0),
        light("aft", "mains", "bulkhead", (0.0, 4.12, -3.8), WARM, 5.0), light("rear", "mains", "bulkhead", (0.3, 4.12, -6.6), WARM, 4.5),
        light("emergency_front", "emergency", "beacon", (0.0, 3.95, 7.55), RED, 6.0), light("emergency_rear", "emergency", "beacon", (0.0, 3.95, -7.55), RED, 6.0),
        light("side_l", "mains", "exterior", (2.62, 3.85, 0.0), WARM, 4.0), light("side_r", "mains", "exterior", (-2.62, 3.85, 0.0), WARM, 4.0),
        light("deck", "mains", "exterior", (0.0, 3.8, -8.15), WARM, 5.0),
        light("tail_l", "headlights", "tail", (2.05, 1.6, -8.1), RED, 5.0), light("tail_r", "headlights", "tail", (-2.05, 1.6, -8.1), RED, 5.0),
        light("rear_flood_l", "headlights", "flood", (1.9, 4.75, -7.9), COLD, 40, (0.12, -0.18, -1.0), 22), light("rear_flood_r", "headlights", "flood", (-1.9, 4.75, -7.9), COLD, 40, (-0.12, -0.18, -1.0), 22)],
}


def emitter(id, kind, pos, dir, **more):
    return dict(id=id, kind=kind, pos=list(pos), dir=list(dir), **more)


def wheels(axles, r, x=GAUGE):
    """One point where each wheel meets the rail; sparks and dust fly backwards."""
    out = []
    for end, c in (("f", 5.0), ("r", -5.0)):
        for i, a in enumerate(axles):
            for s, n in ((1, "l"), (-1, "r")):
                out.append(emitter(f"wheel_{end}{i}_{n}", "wheel", (s * x, 0.02, round(c + a - r * 0.35, 3)), (0.0, 0.35, -1.0)))
    return out


LOCO_AXLES, AXLES = (1.35, 0.0, -1.35), (1.05, -1.05)
LOCO_WHEEL, WHEEL = 0.46, 0.42
EMITTERS = {
    "locomotive": [
        emitter("exhaust_a", "exhaust", (-1.5, 5.4, -1.1), (0, 1, 0)), emitter("exhaust_b", "exhaust", (-1.5, 5.4, -2.3), (0, 1, 0)),
        emitter("exhaust_up_a", "exhaust", (-1.15, 6.25, -1.4), (0, 1, 0), mount="mount_engine"), emitter("exhaust_up_b", "exhaust", (-1.15, 6.25, -2.6), (0, 1, 0), mount="mount_engine"),
        emitter("steam_l", "steam", (2.3, 0.55, 1.6), (1, 0.1, 0)), emitter("steam_r", "steam", (-2.3, 0.55, 1.6), (-1, 0.1, 0)),
        emitter("radiator_l", "steam", (1.45, 4.9, -5.4), (0, 1, 0)), emitter("radiator_r", "steam", (-1.45, 4.9, -5.4), (0, 1, 0)),
        emitter("engine_top", "sparks", (-0.9, 3.4, -1.0), (0, 1, 0)), emitter("engine_side", "sparks", (0.4, 2.3, 0.4), (1, 0.4, 0)),
        emitter("desk", "arc", (-1.0, 2.35, 7.1), (0, 1, 0)), *wheels(LOCO_AXLES, LOCO_WHEEL)],
    "engineering": [
        emitter("fuse_box", "arc", (1.85, 2.6, 3.2), (-1, 0, 0), part="fuse_box"), emitter("fuel_line", "leak", (-1.82, 1.6, 3.2), (1, 0, 0), part="fuel_line"),
        emitter("manifold", "steam", (-1.55, 2.6, -3.2), (1, 0.4, 0), part="cooling_manifold"), emitter("generator", "sparks", (1.6, 2.7, -6.3), (0, 1, 0)),
        emitter("booster_l", "booster", (0.45, 4.95, -4.85), (0, 0, -1), mount="mount_booster"), emitter("booster_r", "booster", (-0.45, 4.95, -4.85), (0, 0, -1), mount="mount_booster"),
        emitter("cooling_l", "steam", (0.8, 5.25, 2.5), (0, 1, 0), mount="mount_cooling"), emitter("cooling_r", "steam", (-0.8, 5.25, 2.5), (0, 1, 0), mount="mount_cooling"),
        emitter("brake_l", "steam", (2.05, 0.5, -1.8), (1, 0, 0)), emitter("brake_r", "steam", (-2.05, 0.5, -1.8), (-1, 0, 0)), *wheels(AXLES, WHEEL)],
    "living": [
        emitter("chimney", "smoke", (-1.9, 5.3, 3.2), (0, 1, 0)),
        emitter("brake_l", "steam", (2.05, 0.5, -1.8), (1, 0, 0)), emitter("brake_r", "steam", (-2.05, 0.5, -1.8), (-1, 0, 0)), *wheels(AXLES, WHEEL)],
    "defensive": [
        emitter("turret_l", "muzzle", (0.17, 5.55, 0.35), (0, 0, 1), mount="mount_turret"), emitter("turret_r", "muzzle", (-0.17, 5.55, 0.35), (0, 0, 1), mount="mount_turret"),
        emitter("tail", "tail", (0.0, 0.3, DECK), (0, 0.15, -1)),
        emitter("brake_l", "steam", (2.05, 0.5, -1.8), (1, 0, 0)), emitter("brake_r", "steam", (-2.05, 0.5, -1.8), (-1, 0, 0)), *wheels(AXLES, WHEEL)],
}


def seat(id, x, y, z, yaw=0.0):
    """pos is where the hips rest; yaw is relative to the carriage, 0 looks forward, 90 looks right (Minecraft sense)."""
    return dict(id=id, pos=[x, y, z], yaw=yaw)


SEATS = {
    "locomotive": [seat("driver", 0.95, 1.78, 5.75), seat("mate", -1.2, 1.78, 5.75)],
    "engineering": [],
    "living": [seat("bunk_a", 1.6, 1.75, 6.2, 90.0), seat("bunk_a2", 1.6, 1.75, 7.0, 90.0), seat("bunk_b", 1.6, 1.75, -6.0, 90.0), seat("bunk_b2", 1.6, 1.75, -6.8, 90.0)],
    "defensive": [seat("bench_a", -1.85, 1.75, 5.7, -90.0), seat("bench_b", -1.85, 1.75, 6.4, -90.0), seat("bench_c", -1.85, 1.75, 7.1, -90.0)],
}


class Nav:
    """Places a creature can stand, hang or jump to, and the ways between them."""

    def __init__(self):
        self.nodes, self.links = {}, []

    def node(self, id, kind, x, y, z):
        self.nodes[id] = dict(id=id, kind=kind, pos=[round(x, 3), round(y, 3), round(z, 3)])
        return id

    def link(self, a, b, kind, part=None):
        e = dict(a=a, b=b, kind=kind)
        if part:
            e["part"] = part
        self.links.append(e)


def build_nav(cid, windows, doors, hatch, deck):
    n = Nav()
    loco = cid == "locomotive"
    if loco:
        line = [("cab", -0.1, 4.3), ("cab_left", 1.25, 4.3), ("cab_door_in", 1.25, 3.3), ("cab_door_out", 1.25, 2.1), ("aisle_0", 1.25, 0.0), ("aisle_1", 1.25, -2.4),
                ("aisle_2", 1.25, -4.8), ("aisle_3", 1.25, -6.8), ("rear", 0.0, -7.1)]
    else:
        line = [("front", 0.0, 7.1)] + [(f"aisle_{i}", 0.0, z) for i, z in enumerate((5.6, 4.3, 2.2, 0.0, -2.2, -4.3, -6.15))] + [("rear", 0.0, -7.1)]
    for i, (name, x, z) in enumerate(line):
        n.node(name, "floor", x, FLOOR, z)
        if i:
            door = "door_cab" if name == "cab_door_out" else None
            n.link(line[i - 1][0], name, "door" if door else "walk", door)
    if loco:
        n.node("driver", "floor", 0.95, FLOOR, 6.36)
        n.node("cab_front", "floor", -0.1, FLOOR, 6.2)
        n.link("cab", "cab_front", "walk")
        n.link("cab_front", "driver", "walk")

    def nearest(z, x=None):
        names = [k for k in n.nodes if n.nodes[k]["kind"] == "floor" and (k in dict((a, 0) for a, _, _ in line))]
        return min(names, key=lambda k: abs(n.nodes[k]["pos"][2] - z) + 0.3 * abs(n.nodes[k]["pos"][0] - (x or 0)))

    # Gangways lead to the neighbouring carriage; the last one has a platform instead.
    if not loco:
        n.node("gang_front", "gangway", 0, FLOOR, 8.3)
        n.link("front", "gang_front", "door", "door_front")
    n.node("gang_rear", "gangway", 0, FLOOR, -8.3 if not deck else -8.7)
    n.link("rear", "gang_rear", "door", "rear_gate" if deck else "door_rear")
    if deck:
        n.node("deck_ground", "ground", 0, -0.4, -10.3)
        n.link("deck_ground", "gang_rear", "climb")
    # Side doors: from the ground onto the step, then in.
    for a, b in doors:
        z = (a + b) / 2
        for s, nm in ((1, "left"), (-1, "right")):
            i, o, g = f"door_{nm}_in", f"door_{nm}_out", f"door_{nm}_ground"
            n.node(i, "floor", s * 1.6, FLOOR, z)
            n.node(o, "step", s * 2.7, 0.65, z)
            n.node(g, "ground", s * 3.5, -0.4, z)
            n.link(nearest(z, s * 1.25), i, "walk")
            n.link(i, o, "door", f"door_{nm}")
            n.link(g, o, "climb")
    # Windows: a creature hangs outside, then climbs through once the glass is gone.
    for s, nm in ((1, "l"), (-1, "r")):
        for k, (a, b) in enumerate(windows):
            if loco and nm == "r" and k > 0:
                continue  # the engine stands behind these
            z = (a + b) / 2
            i, o, g = f"window_{nm}{k}_in", f"window_{nm}{k}_out", f"window_{nm}{k}_ground"
            x = 1.45 if not (cid == "living" and nm == "l" and k == 3) else 1.1
            cab = loco and k == 0  # beside the cab seats, reached along the wall from the side door
            if cab:
                x = 1.85
            n.node(i, "floor", s * x, FLOOR, z)
            n.node(o, "hang", s * 2.8, 1.75, z)
            n.node(g, "ground", s * 3.5, -0.4, z)
            n.link(("door_left_in" if s > 0 else "door_right_in") if cab else nearest(z, s * 1.25), i, "walk")
            n.link(i, o, "window", f"window_{nm}{k}")
            n.link(g, o, "climb")
    # Roof line, with the jump to the next carriage at each end.
    roof = [("roof_front", 0.0, 7.4), ("roof_0", 0.0, 4.6), ("roof_1", 0.0, 2.4), ("roof_2", 0.0, 0.2), ("roof_3", 0.0, -2.9), ("roof_4", 0.0, -5.2), ("roof_rear", 0.0, -7.4)]
    if cid == "defensive":  # around the turret
        roof[4] = ("roof_3", 1.35, -1.5)
    for i, (name, x, z) in enumerate(roof):
        n.node(name, "roof", x, ROOF, z)
        if i:
            n.link(roof[i - 1][0], name, "walk")
    for id in [k for k in n.nodes if k.startswith("window_") and k.endswith("_out")]:  # from the roof edge down to a window
        z, s = n.nodes[id]["pos"][2], 1 if n.nodes[id]["pos"][0] > 0 else -1
        edge = n.node(id[:-4] + "_edge", "roof", s * 2.3, ROOF, z)
        n.link(edge, id, "climb")
        n.link(min((q for q, _, _ in roof), key=lambda q: abs(n.nodes[q]["pos"][2] - z)), edge, "walk")
    if hatch:
        hx, hz = (hatch[0] + hatch[2]) / 2, (hatch[1] + hatch[3]) / 2
        n.node("hatch_base", "floor", hx + 0.95, FLOOR, hz)
        n.node("hatch_top", "roof", hx + 1.0, ROOF, hz)
        n.link("aisle_6", "hatch_base", "walk")
        n.link("hatch_base", "hatch_top", "hatch", "hatch")
        n.link("hatch_top", "roof_4", "walk")
        n.link("hatch_top", "roof_rear", "walk")
    n.node("ladder_base", "ground", -3.2, -0.4, -6.95)
    n.node("ladder_top", "roof", -2.15, ROOF, -7.2)
    n.link("ladder_base", "ladder_top", "ladder")
    n.link("ladder_top", "roof_rear", "walk")
    # Bare hull a clawed creature can scale, and drop down from.
    for s, nm in ((1, "l"), (-1, "r")):
        for k, z in enumerate((6.9, 1.9, -3.2, -7.0) if loco else (6.2, 1.2, -1.2, -6.0)):
            if nm == "r" and k == 3:
                continue  # the ladder is here
            g, h, t = f"climb_{nm}{k}_ground", f"climb_{nm}{k}_side", f"climb_{nm}{k}_top"
            n.node(g, "ground", s * 3.5, -0.4, z)
            n.node(h, "hang", s * 2.8, 2.4, z)
            n.node(t, "roof", s * 1.95, ROOF, z)
            n.link(g, h, "climb")
            n.link(h, t, "climb")
            r = min((q for q, _, _ in roof), key=lambda q: abs(n.nodes[q]["pos"][2] - z))
            n.link(t, r, "walk")
    out = dict(nodes=list(n.nodes.values()), links=n.links, next=[dict(a="gang_rear", b="gang_front", kind="walk"), dict(a="roof_rear", b="roof_front", kind="jump")])
    if deck:
        out["next"] = []
    return out


def blocked(c, a, b, half=0.3, height=1.9):
    """True when a creature walking straight from a to b would hit something solid that is not a door or window."""
    steps = max(2, int(max(abs(a[i] - b[i]) for i in range(3)) / 0.05))
    for k in range(steps + 1):
        x, y, z = (a[i] + (b[i] - a[i]) * k / steps for i in range(3))
        for q in c["boxes"]:
            if x + half > q[0] and x - half < q[3] and y + height > q[1] and y + 0.55 < q[4] and z + half > q[2] and z - half < q[5]:
                return q
    return None


def check(c):
    """The promises other teams build on. Fails loudly instead of writing a broken file."""
    nodes = {n["id"]: n for n in c["nav"]["nodes"]}
    for l in c["nav"]["links"]:
        a, b = nodes[l["a"]], nodes[l["b"]]
        if l["kind"] in ("walk", "door") and "step" not in (a["kind"], b["kind"]):
            hit = blocked(c, a["pos"], b["pos"])
            assert hit is None, f"{c['id']}: {l} passes through {hit}"
        if "part" in l:
            assert l["part"] in c["dynamic"], l
    reach, todo = set(), [c["nav"]["nodes"][0]["id"]]
    while todo:
        k = todo.pop()
        if k not in reach:
            reach.add(k)
            todo += [l["b"] for l in c["nav"]["links"] if l["a"] == k] + [l["a"] for l in c["nav"]["links"] if l["b"] == k]
            if nodes[k]["kind"] == "ground":  # the open ground joins all of these
                todo += [i for i, m in nodes.items() if m["kind"] == "ground"]
    assert reach == set(nodes), (c["id"], set(nodes) - reach)
    for name in c["mounts"]:
        assert name in c["parts"], name


def build():
    cars = [locomotive()] + [shell(n, WINDOWS, [DOOR], HATCH, deck=n == "defensive", extra=FURNITURE[n].values()) for n in ("engineering", "living", "defensive")]
    cars[3]["dynamic"]["rear_gate"] = cars[3]["dynamic"].pop("door_rear")
    for c in cars:
        i = c["id"]
        c["parts"] = PARTS[i]
        c["mounts"] = {k: dict(model=v["model"], box=PARTS[i][k], solids=[box(*b) for b in v["solids"]], weld=[list(w) for w in v["weld"]]) for k, v in MOUNTS[i].items()}
        c["nav"] = build_nav(i, LOCO_WINDOWS if i == "locomotive" else WINDOWS, [LOCO_DOOR if i == "locomotive" else DOOR], None if i == "locomotive" else HATCH, i == "defensive")
        c["lights"], c["emitters"], c["seats"] = LIGHTS[i], EMITTERS[i], SEATS[i]
        check(c)
    return cars


def dump(c):
    """One list entry per line keeps the file readable and small."""
    out = []
    for k, v in c.items():
        if isinstance(v, list):
            out.append(f' "{k}": [\n' + ",\n".join("  " + json.dumps(e) for e in v) + "\n ]")
        elif isinstance(v, dict) and k != "nav":
            out.append(f' "{k}": {{\n' + ",\n".join(f"  {json.dumps(n)}: {json.dumps(e)}" for n, e in v.items()) + "\n }")
        elif k == "nav":
            out.append(' "nav": {\n' + ",\n".join(f'  "{n}": [\n' + ",\n".join("   " + json.dumps(x) for x in e) + "\n  ]" for n, e in v.items()) + "\n }")
        else:
            out.append(f' "{k}": {json.dumps(v)}')
    return "{\n" + ",\n".join(out) + "\n}\n"


def main():
    os.makedirs(OUT, exist_ok=True)
    for c in build():
        with open(f"{OUT}/{c['id']}.json", "w", newline="\n") as f:
            f.write(dump(c))
        print(f"{c['id']}: {len(c['boxes'])} boxes, {len(c['dynamic'])} moving parts, {len(c['nav']['nodes'])} nav nodes, {len(c['nav']['links'])} links, "
              f"{len(c['lights'])} lights, {len(c['emitters'])} emitters")


if __name__ == "__main__":
    main()
