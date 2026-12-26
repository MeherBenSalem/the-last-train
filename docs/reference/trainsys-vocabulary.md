# trainsys -> everyone: what the mechanical and upgrades modules provide

Information, not a request. Follows `00-decisions.md`; the station crates and the locker belong to missions.

## Item ids

`fuel_canister`, `coolant_canister`, `repair_kit`, `heavy_battery`, `spare_fuse`, and `upgrade_kit_` + `plow`, `engine`, `turret`, `booster`,
`armor`, `cooling`, `windows`, `roofcage`, `floodlights`, `fueltank`, `storage`. `heavy_wrench` (combat) is looked up by id as a repair tool.

Canisters, the battery and the upgrade kits are heavy: they do not stack, are carried in both hands and slow the player, also from the pack.

## `train_event {type, ...}`

`part` names the part; a numeric `value` beside it is the amount.

| type | other parameters |
|---|---|
| `new_train`, `reset` | no battery, 5 % fuel, engine off, no upgrades, no faults, doors and windows shut |
| `set_fuel`, `set_heat`, `refuel` | `value` 0..1 (`refuel` adds) |
| `install`, `install_upgrade` | `part` (or a text `value`) = `0/battery_slot`, `0/mount_engine`, `engine`, `core` (the five) or `all`. Installed ones are skipped |
| `damage_part` | `part` such as `0/engine_panel`, `2/door_left`, `2/hull`; `value` 0..1. Without a value, or at 1, a part breaks whatever protects it; less wears it down through armour and bars |
| `repair_part` | `part`, or none for the whole train, hulls included |
| `leak_fuel` | opens `1/fuel_line`; the tank drains to 10 % and speed is limited to 4 m/s until it is sealed |
| `blow_fuse` | as `damage_part` on `1/fuse_box`. A spare fuse fitted in advance takes over |
| `overheat` | temperature to 1 and `1/cooling_manifold` bursts; 5 m/s until repaired and cooled |
| `ignition` | `value` 1: runs at once, with a battery and enough fuel to run; 0: off |
| `force_stop` | cuts the engine and brings the train to a halt; optional `value` = share of fuel left in the tank (chapter 3: 0.1) |
| `grant_boost` | `value` = number of free charges, default 1; usable without the cooldown and without the booster |
| `efficiency`, `fuel_efficiency` | `value` 0.15 = 15 % less fuel used from now on |
| `set_speed_cap`, `clear_speed_cap` | `value` m/s, optional `source` |
| `torque_floor` | `value` m/s below which the train never falls, whatever fails or whoever brakes; 0 ends it (chapter 5 horde: 3.5) |
| `open_part`, `close_part` | `part`, for example `1/door_left` |
| `set_controls` | any of `throttle`, `brake` (0..1), `ebrake`, `headlights` (true or false) |

A train created on route `main` starts in the `new_train` state by itself. Trains on other routes are left alone unless
`TrainSystems.get(level).simulate(true)` is called. `Train.setThrottle`, `setBrake` and `setEmergencyBrake` still work: the lever follows. The
engine must run (`ignition`) for the throttle to do anything.

## `part_state {part, state}`

`installed`, `missing`, `repaired`, `working`, `broken`, `on`, `off`, `open`, `closed`, `fueled`, `cool`, `hot`.
`fueled` is 60 % unless `min` is given. One `fuel_canister` is 30 % of the tank, 21 % with the bigger tank.

## Sounds and effects

trainsys plays one-shots on the train when something changes: levers, switches, engine start, cough, stop and stall, boost
ignite and end, emergency brake, doors, hull hits, breaking and repairing parts, pouring, welding. It never plays loops. Loops follow from the
synced values and belong to `audio`: engine beds (`rpm`, `0/ignition`), `train.boost_loop` (`0/boost` > 0), `train.fuel_leak_spray`
(`1/fuel_line/fault`), `train.steam_hiss` (`1/cooling_manifold/fault`), `train.overheat_alarm` (`temperature` >= 1), `train.engine_damaged`
(`0/engine_panel/fault`). `0/horn` is 1 for 1.6 s with each pull: `audio` sounds the horn from it, trainsys plays nothing itself.

Effects: trainsys sends single bursts with `Fx.play` at the moment something starts or breaks, and `fx.weld_install` at the weld points while
somebody welds or repairs. Lasting effects belong to `fx`, from the emitters: `part` while `<carriage>/<part>/fault` = 1, `booster` while
`0/boost` > 0, `exhaust` by `rpm`.

## Extra synced values

`0/headlight_level` (0..1, brightness of the headlights: 1 with the engine running, 0.35 to 0.21 on the battery; `0/headlights` stays 0 or 1),
`cooling` (1 = original system in order), `0/battery_slot` (1 = battery in place). Broken doors and windows also carry
`<carriage>/<part>/fault` = 1 and are open.

## For missions

`TrainSystems.get(level).lockerRows()` is 3, or 6 once `2/mount_storage` is installed. Please use it for the size of `2/supply_locker`, so that the
storage upgrade does something.

## For creatures and bosses

Hurt the train only through `LastTrainEvent.TrainDamaged(level, "2/door_left", 0.1F, "infected")`. Doors and windows have 1.0 of health, half the
damage reaches doors once armour is installed, and none reaches the windows of the living carriage behind bars. A part at zero opens by itself.

## For combat

A window breaks by the same event, for example `"2/window_l1"` with cause `"bullet"`. `3/mount_turret` at 1 means the turret is there. The client
class `mechanical.client.WorkPoses` tells which players are repairing, pouring or welding, for `tp_repair` and `fp_repair_loop` of the wrench.
