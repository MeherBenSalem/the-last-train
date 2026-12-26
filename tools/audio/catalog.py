"""The public sound contract. Single-letter flags: * loop, + 3 takes, # 5 takes."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / 'src/main/resources/assets/lasttrain'
SOUNDS = ASSETS / 'sounds'
LANG = ROOT / 'src/main/lang/audio.json'
SCRIPT = ROOT / 'src/main/resources/lasttrain/narrative/radio_lines.json'
BEDS = 'depot rain_light rain_heavy rain_roof wind wind_train city city_fire forest_night forest_dread military lab valley toxic evac tunnel sunrise'.split()
COMMON = 'idle+ alert+ attack# hurt# death+ step# '
SETS = dict(
    train="""engine_start engine_start_fail+ engine_stop engine_idle* engine_low* engine_mid* engine_high* engine_strain* engine_damaged* turbo*
    wheels_slow* wheels_mid* wheels_fast* rail_joint# curve_squeal* brake_squeal* brake_release+ emergency_brake coupling_clank+
    carriage_creak# metal_rattle# interior_hum* horn_start horn_loop* horn_end boost_ignite boost_loop* boost_end overheat_alarm* warning_beep
    fuse_blow+ steam_vent+ fuel_leak* generator_loop* fan_loop* derail_grind* hull_hit_light# hull_hit_heavy# door_slide+ door_bang+
    door_break+ window_break+ lever+ switch+ gauge_tick+ bell+""",
    upgrade="attach+ drill* weld* complete plow_hit#",
    tool="""wrench_hit# repair_loop* repair_done fuel_pour+ coolant_pour+ fuse_insert+ flashlight_on+ flashlight_off+ medkit+ bandage+
    crowbar_pry+ flare_ignite+ flare_loop* crate_open+ pickup+""",
    ui="objective_new objective_done chapter_card warning checkpoint stats_tick+",
    infected=COMMON+"door_bang# scream_distant+ horde_loop*",
    runner=COMMON+"leap+",
    crawler=COMMON+"skitter+ hiss+",
    stalker=COMMON+"mimic+ breath+ presence* reveal+",
    brute="idle+ step# roar+ charge+ slam+ armor_break+ hurt+ death phase",
    colossus="awaken step# run_loop* roar+ breath+ climb+ swipe+ slam+ weakpoint_hit# hurt+ tunnel_scream fall",
    weapon="""pistol_fire# pistol_reload+ shotgun_fire# shotgun_pump+ shotgun_shell+ rifle_fire# rifle_reload+ dry_fire+
    mounted_fire# mounted_spin* mounted_overheat+ melee_swing# melee_hit_flesh# melee_hit_metal# bullet_flesh# bullet_metal#
    bullet_concrete# bullet_wood# bullet_whiz# casing#""",
    player="downed+ heartbeat_loop* revive_loop* revived breath_hurt+",
    ambient=' '.join(i+'*' for i in BEDS)+""" thunder_near+ thunder_far+ alarm_military* alarm_containment* electric_arc# electric_hum* machinery*
    debris_small# debris_large+ collapse+ explosion_near+ explosion_far+ bridge_groan+ bridge_collapse blast_door searchlight_hum*
    glass_crunch# drip# generator_start power_restore switch_motor rail_switch+""",
    radio="static_loop* open+ close+ interference+ distorted+",
    music="depot* explore* suspense* forest* combat* chase* boss_1* boss_2* ending credits* stinger_scare stinger_reveal stinger_success")
TAKES, LOOPS = {}, set()
for group, values in SETS.items():
    for token in values.split():
        key = group+'.'+token.rstrip('*+#')
        TAKES[key] = {'+':3,'#':5}.get(token[-1],1)
        if token.endswith('*'):
            LOOPS.add(key)

LOOPS.add('train.metal_rattle')

def channels(key):
    return 2 if key.startswith('music.') or (key.startswith('ambient.') and key[8:] in BEDS) else 1

def target(key):
    if key in ('stalker.mimic','infected.scream_distant'): return -26
    if key.startswith('radio.vo.'):
        return -18
    if key.startswith('music.'):
        return -22
    if channels(key)==2:
        return -27
    if key in LOOPS:
        return -21 if key in ('train.horn_loop','colossus.run_loop','train.overheat_alarm') else -24
    return {'ui':-22,'weapon':-17,'colossus':-17,'brute':-18,'radio':-23}.get(key.split('.')[0],-20)

CABIN='engine_idle engine_low engine_mid engine_high wheels_slow wheels_mid wheels_fast horn_loop brake_squeal turbo'.split()
LOOPS.update('train.cab_'+name for name in CABIN)
