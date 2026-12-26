"""Additional event spellings and emitter-specific renders for ASSETS.md section 7."""
from catalog import *

ALIASES={}
def alias(src,dst,keys):
    for item in keys.split():
        pair=item.split('=')
        ALIASES[src+'.'+pair[0]]=dst+'.'+pair[-1]

alias('train','train','engine_stall=engine_stop engine_accel=engine_mid wheel_clack=wheels_mid brake_screech=emergency_brake door_bash=door_bang lever_clunk=lever')
alias('train','upgrade','upgrade_install=attach')
alias('amb','infected','city_distant_screams=scream_distant')
alias('amb','ambient','forest_night valley_industrial=valley tunnel_rumble=tunnel sunrise_meadow=sunrise')
alias('env','ambient','explosion_distant=explosion_far thunder_crack=thunder_near alarm_military bridge_collapse rockslide_blast=explosion_near blast_door_slam=blast_door electric_spark=electric_arc debris_crash=debris_large')
alias('mob','infected','infected_groan=idle infected_attack=attack infected_scream=alert')
alias('mob','runner','runner_shriek=leap')
alias('mob','stalker','stalker_mimic=mimic stalker_stinger=reveal stalker_slash=attack')
alias('boss','brute','brute_roar=roar brute_step=step brute_charge=charge brute_armor_break=armor_break')
alias('boss','colossus','colossus_roar=roar colossus_step=step colossus_slam=slam colossus_weakpoint=weakpoint_hit colossus_sever=tunnel_scream')
alias('wpn','weapon','pistol_fire pistol_reload shotgun_fire shotgun_pump rifle_fire rifle_reload turret_fire=mounted_fire turret_overheat=mounted_overheat melee_swing melee_hit=melee_hit_flesh')
alias('wpn','tool','flare_ignite')
alias('item','tool','flashlight_click=flashlight_on medkit_use=medkit fuel_pour coolant_pour repair_wrench=repair_loop')
alias('player','player','downed_thud=downed revive_complete=revived')
alias('ui','ui','objective_update=objective_new warning_beep=warning')
alias('radio','radio','squelch=open')
alias('music','music','exploration=explore boss=boss_1')
SPECIAL={'train.horn_blast':'Horn blares','train.steam_hiss':'Steam escapes','train.fuel_leak_spray':'Fuel sprays',
         'amb.rain_roof':'Rain hits metal','amb.wind_window':'Wind buffets window','env.gate_roll':'Gate rolls open',
         'mob.crawler_skitter':'Claws skitter'}
LOOPS.update(set(SPECIAL)-{'train.horn_blast','env.gate_roll'})
LOOPS.add('train.metal_rattle')

def sync_names(registry,lang):
    for key,base in ALIASES.items():
        if base not in registry: continue
        label='subtitles.lasttrain.'+key
        registry[key]=dict(registry[base],subtitle=label)
        lang[label]=lang[registry[base]['subtitle']]

def custom(key):
    from effects import noise,horn,hit,t,env,assemble,osc,roomed,drift,thump,add,rand,cross,zero,flex,bed,stride,drop
    if key=='train.horn_blast':
        y=horn(2.65,'start')*env(2.65,.033,.49)
        return roomed(y,'valley',.32)
    if key=='env.gate_roll':
        y=assemble(9.2,(0,hit(105,.146)),(.21,noise(8.55,58,460)*env(8.55,.38,.78),.44),
                    (.28,osc(176+drift(8.1,7)*3)*env(8.1,.53,.63),.31),(8.42,thump(48,.75),1.63))
        for i in range(27): add(y,.19+.31*i,hit(rand(141,218),.058),rand(.29,.56))
        return roomed(y,'depot',.23)
    if key.startswith('amb.'):
        mono=bed('rain_roof' if key=='amb.rain_roof' else 'wind_train').mean(axis=1)
        # Static mono loops leave streaming channels for radio, score and wide beds.
        return cross(mono[:round(7.8*44100)],7)
    if key=='mob.crawler_skitter':
        y=zero(3.8)
        for i in range(43): add(y,i*.088,stride('crawler'),rand(.36,1))
        return cross(y,3.168)
    y=noise(4.45,704,9700)*(.73+.16*drift(4.45,14))
    if key=='train.fuel_leak_spray':
        for i in range(31): add(y,rand(0,4.4),drop(rand(414,1270)),1.47)
        y+=.45*noise(4.45,240,940)
    else: y+=.41*noise(4.45,2100,5300)
    return cross(y,4)

if __name__=='__main__':
    from dsp import seed,encode,SR,load,save
    registry=load(ASSETS/'sounds.json')
    lang=load(LANG)
    for key,text in SPECIAL.items():
        seed(key)
        y=custom(key)
        rel=key.replace('.','/')
        encode(SOUNDS/(rel+'.ogg'),y,key)
        source={'name':'lasttrain:'+rel}
        if len(y)>8*SR: source['stream']=True
        registry[key]={'subtitle':'subtitles.lasttrain.'+key,'sounds':[source]}
        lang[registry[key]['subtitle']]=text
    sync_names(registry,lang)
    save(ASSETS/'sounds.json',registry)
    save(LANG,lang)
    print(len(SPECIAL),'emitter renders,',len(ALIASES),'alternate names')

