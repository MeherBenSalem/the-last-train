"""Render one or more sound banks, publishing the manifest after each bank."""
import sys
from dsp import *

captions={}
def labels(group,lines):
    keys=[k for k in TAKES if k.startswith(group+'.')]
    captions.update(zip(keys,lines.split('|'),strict=True))

labels('train',"Diesel catches|Starter sputters|Engine shuts down|Diesel idles|Engine turns over|Diesel accelerates|Engine races|Engine labors|Engine misfires|Turbo whistles|Wheels roll slowly|Wheels clatter|Wheels thunder|Wheels strike rail joint|Flanges squeal|Brakes screech|Brakes hiss|Emergency brakes engage|Couplers lock|Carriage flexes|Metal rattles|Carriage hums|Horn sounds|Horn blares|Horn echoes|Boost ignites|Booster surges|Boost vents|Engine overheating|Warning beeps|Fuse blows|Steam vents|Fuel drips|Generator runs|Fan whirs|Chassis grinds|Hull rings|Hull buckles|Door slides|Door bangs|Door gives way|Glass shatters|Lever shifts|Switch clicks|Gauge ticks|Bell rings")

def assemble(d,*parts):
    y=zero(d)
    for part in parts: add(y,*part)
    return y

def glass(d=1.2,count=38):
    y=zero(d)
    for _ in range(count):
        add(y,rand()**2*d*.8,hit(rand(1450,5900),rand(.018,.115),'glass'),rand(.09,.65))
    return y+spray(d,count*4,3200,13200)*2

def hiss(d,l=950,h=9200):
    return noise(d,l,h)*(.84+.19*drift(d,15))*env(d,min(d*.15,.07),d*.35)

def flex(d,f):
    # Stick/slip movement sends irregular packets into a bowed metal delay line.
    x=t(d)
    pulses=np.maximum(osc(f*.19*(1+.34*drift(d,8))),0)**6
    z=guide(noise(d,100,4200)*pulses,f,.945)
    return (z+ring(z,f*1.87,14)*.42+.28*noise(d,100,1100))*env(d,d*.13,d*.27)

def diesel(d,hz,damage=False,load=1):
    x=t(d)
    cycle=phase(hz*(1+.017*drift(d,6)+.004*drift(d,48)),d)
    pulse=(np.exp(-cycle*14)-.071)*(.86+.18*drift(d,42))
    if damage: pulse*=np.clip(.48+drift(d,8),.05,1.4)
    block=ring(pulse,88,2)+.52*ring(pulse,176,3)+.25*ring(pulse,408,4)
    valve=(noise(d,680,5400)+.6*noise(d,180,530))*np.exp(-((cycle-.29)*12)**2)
    manifold=noise(d,37,150)*(.6+.17*drift(d,6))
    shaft=osc(hz*.5*(1+.012*drift(d,4)))+.4*osc(hz*1.5*(1+.01*drift(d,7)))
    whine=ring(noise(d),670*load,35)*.08
    y=np.tanh((block*.78+shaft*.46+manifold*.5)*load)+valve*.27*load+whine
    if damage:
        for i in np.arange(.07,d,.37):
            add(y,i+rand(-.109,.092),hit(rand(135,168),.06),rand(.4,2.3))
    return y

def horn(d,section):
    x=t(d)
    pitch={'start':curve(x,0,.73,.09,.91,.18,1.007,.32,1),'end':curve(x,0,1,.14,.98,.35,.72)}.get(section,1)
    shape={'start':curve(x,0,0,.075,.09,.16,1),'end':curve(x,0,1,.18,.28,.39,0)}.get(section,1)
    y=zero(d)
    for i,f in enumerate((219.4,276.6,329.8,392.9)):
        p=phase(f*pitch*(1+.002*drift(d,10)+.0005*drift(d,75)))
        brass=np.tanh(2.1*np.sin(p*TAU)+.76*np.sin(2*p*TAU+.2))
        air=guide(noise(d,145,2300),f,.962,.47)
        y+=(brass+.27*air+.2*ring(brass,f*3.1,4))*(.92+.075*drift(d,6))/(1+i*.25)
    return y*shape+.13*hiss(d,330,5800)*(1 if section!='end' else np.exp(-x*6))

def train(g,k,j):
    loop='train.'+k in LOOPS
    d=6.55 if loop else 1.
    x=t(d)
    r=rand(.9,1.12)
    room='cab'
    if k in ('engine_start','engine_start_fail','engine_stop'):
        d={'engine_start':4.5,'engine_start_fail':2.65,'engine_stop':3.2}[k]
        x=t(d)
        speed={'engine_start':(0,8,1.25,19,1.48,12,1.75,53,2.1,59,3.5,40),
               'engine_start_fail':(0,8,1,17,1.5,12,1.9,6,2.4,1),
               'engine_stop':(0,46,.55,38,2,8,2.7,1)}[k]
        hz=curve(x,*speed)*r
        motor=diesel(d,hz)
        if k!='engine_stop':
            motor*=curve(x,0,.08,.3,.32,1.52,.32,1.73,1 if k=='engine_start' else .22)
            motor+=ring(noise(d),540,12)*.22*curve(x,0,.1,.1,1,1.47,1,1.67,0)
            add(motor,0,hit(311,.075))
            add(motor,1.63,thump(53,.8))
        if k!='engine_start':
            motor*=curve(x,0,1,d-.8,.66,d-.43,0)
            add(motor,d-.62,hit(113,.112),.7)
        y=motor*env(d,.006,.32)
        room='depot'
    elif k.startswith('engine_') or k=='generator_loop':
        hz,load={'engine_idle':(39,.8),'engine_low':(52,.91),'engine_mid':(72,1.04),'engine_high':(93,1.26),
                 'engine_strain':(66,1.58),'engine_damaged':(34,.75),'generator_loop':(61,.65)}[k]
        y=diesel(d,hz,k=='engine_damaged',load)
        if k=='engine_strain': y+=.32*ring(noise(d),275,11)*(.7+drift(d,3)*.42)
    elif k.startswith('horn_'):
        part=k[5:]
        y=horn({'start':.42,'loop':d,'end':1.32}[part],part)
        if part=='start': return roomed(y,'cab',.12)[:len(y)]
        room='valley' if part=='end' else 'cab'
    elif k.startswith('wheels_') or k=='rail_joint':
        d=d if loop else .56
        gap={'wheels_slow':1.,'wheels_mid':.6,'wheels_fast':.375}.get(k,.46)
        y=.44*noise(d,54,245)+.24*ring(noise(d),631,6) if loop else zero(d)
        for at in np.arange(0,d,gap):
            for off in (0,.146,.58,.72) if loop else (0,.19):
                time=at+gap*off
                add(y,time,hit(rand(84,119),.048),rand(.76,1.16))
                add(y,time+.008,hit(rand(509,671),.032),rand(.17,.4))
                add(y,time,thump(77,.13),.63)
    elif k in ('curve_squeal','brake_squeal','emergency_brake','derail_grind'):
        d=d if loop else 3.65
        x=t(d)
        base={'curve_squeal':1024,'brake_squeal':715,'emergency_brake':592,'derail_grind':225}[k]
        slip=curve(x,0,1,1.95,.93,3.35,.36) if not loop else 1
        f=base*slip*(1+.024*drift(d,7)+.004*drift(d,75))
        y=(osc(f)+.38*osc(f*1.992)+.3*ring(noise(d),base*1.25,15))*np.clip(.49+.32*drift(d,5),0,1)
        y+=.47*noise(d,91,810)+.21*spray(d,450,1300,7700,.027)
        if not loop:
            y*=env(d,.04,.67)
            add(y,.015,hiss(1.22),.78)
            add(y,3.24,hit(74,.154),2)
    elif k in ('brake_release','steam_vent','fuel_leak'):
        d=d if loop else (1.85 if k=='steam_vent' else .87)*r
        y=hiss(d,740,11300)+.52*ring(noise(d),1330*r,3)*env(d,.02,.34)
        if loop:
            y=.11*noise(d,600,3000)
            for a in np.arange(.05,d,.38):
                add(y,a+rand(0,.16),drop(rand(430,770)))
        else:
            add(y,.004,hit(322,.052),1.45)
    elif k in ('interior_hum','fan_loop','turbo','boost_loop','boost_ignite','boost_end'):
        f={'interior_hum':57,'fan_loop':96,'turbo':1415}.get(k,363)
        sweep={'boost_ignite':(.24,1.04),'boost_end':(1,.21)}.get(k,(1,1))
        p=f*(1+drift(d,3)*.013)*curve(x,0,sweep[0],.85,sweep[1])
        y=noise(d,45,285 if k=='interior_hum' else 920)*(.85+.17*osc(p/9))
        y+=.47*osc(p)+.18*osc(p*2.01)+.45*ring(noise(d),f*1.56,9)
        if k.startswith('boost'):
            y+=.87*noise(d,38,100)+.26*noise(d,780,5800)
            if not loop: add(y,.02 if k.endswith('ignite') else .32,thump(46,.68),3)
    elif k in ('overheat_alarm','warning_beep'):
        y=zero(d)
        for a in np.arange(0,d,1.5) if loop else [0]:
            for i,f in enumerate([837,1058] if loop else [713]):
                add(y,a+i*.25,np.tanh(1.3*osc(f,.19)+.17*osc(f*2,.19))*env(.19,.012,.04))
        if not loop: y=y[:n(.25)]
    elif k=='carriage_creak':
        y=flex(1.3*r,rand(122,243))+.26*flex(1.3*r,399*r)
    elif k=='metal_rattle':
        y=.15*noise(d,141,610)
        for a in np.arange(.015,d,.51):
            for _ in range(6):
                add(y,a+rand(0,.23),hit(rand(423,832),.046),rand(.24,1))
    elif k=='window_break':
        y=glass()+assemble(1.2,(0,hit(331,.061,'glass'),2),(.02,thump(102,.29),2))
    elif k=='fuse_blow':
        y=assemble(.55,(0,hit(653,.044)),(.014,hiss(.08,1500),2),(.06,spray(.41,32,1830,10500),2.2))
    elif k=='bell':
        y=hit(rand(548,570),.62,'bell')
        room='depot'
    else:
        base,decay,off={'coupling_clank':(89,.24,.106),'hull_hit_light':(236,.14,.016),'hull_hit_heavy':(74,.27,.041),
            'door_slide':(234,.095,.78),'door_bang':(151,.127,.042),'door_break':(129,.16,.261),
            'lever':(330,.069,.136),'switch':(883,.028,.039),'gauge_tick':(1531,.017,.008)}[k]
        y=assemble(decay*5+off,(0,hit(base*r,decay),.8),(off,hit(base*1.71*r,decay*.58),.69),
                   (off*.45,thump(base*.59,decay*2),.86))
        if k=='door_slide': add(y,.018,flex(.75,152*r),.45)
        if k=='door_break': add(y,.083,glass(.71,14),.68)
    return roomed(cross(y,6) if loop else y,room,.17 if loop else .29,loop)

def drop(f):
    x=t(.105)
    return (osc(f*(1+5*x))+.26*noise(.105,330,4200))*np.exp(-x*51)*env(.105,.001,.009)


labels('upgrade','Mount locks|Drill spins|Welder crackles|Upgrade fitted|Plow strikes')
labels('tool','Wrench strikes|Ratchet turns|Repair complete|Fuel glugs|Coolant pours|Fuse clicks into place|Flashlight turns on|Flashlight turns off|Medical kit opens|Bandage unwinds|Crowbar strains|Flare strikes|Flare burns|Crate opens|Item collected')
labels('ui','New objective|Objective complete|Chapter begins|Warning|Checkpoint saved|Counter ticks')

def chime(notes,step=.11,tail=.64):
    y=zero(len(notes)*step+tail)
    for i,note in enumerate(notes):
        f=440*2**((note-69)/12)
        add(y,i*step,hit(f,tail*.22,'bell'),.67)
        add(y,i*step,osc(f/2,tail)*env(tail,.018,tail*.91),.74)
        add(y,i*step,hit(f*2.03,.033,'wood'),.37)
    return y

def utility(g,k,j):
    r=rand(.91,1.11)
    if k in ('stats_tick','gauge_tick'):
        return hit(971*r,.021,'wood')
    if g=='ui' or k in ('complete','repair_done'):
        notes={'objective_new':[62,69],'objective_done':[62,69,76],'chapter_card':[38,45,52,53],
               'warning':[65,64],'checkpoint':[57,62,64],'complete':[50,57,62,69],'repair_done':[69,74]}[k]
        y=chime(notes,.28 if k=='chapter_card' else .105,1.63 if k=='chapter_card' else .63)
        if k=='chapter_card': add(y,0,thump(47,1.98),1.7)
        return roomed(y,'depot',.27)
    if k in ('drill','weld','repair_loop','flare_loop'):
        d=4.42
        x=t(d)
        if k=='drill':
            f=319*(1+.034*drift(d,7))
            y=np.tanh(1.5*osc(f))+.2*osc(f*4.03)+.6*noise(d,450,2100)*(.7+.29*osc(f*.19))
        elif k=='repair_loop':
            y=.08*noise(d,145,740)
            for a in np.arange(.02,d,.8):
                add(y,a,hit(373*r,.072))
                add(y,a+.036,hiss(.29,450,3800),.26)
                for i in range(7): add(y,a+.41+i*.027,hit(rand(969,1225),.017),.46)
        else:
            y=noise(d,420,7600)*(.42+.11*drift(d,10))+spray(d,390,1760,10200,.009)*1.66
            if k=='weld': y+=.56*np.tanh(osc(120,d)*2)*np.clip(.6+drift(d,13),.03,1)
            else: y+=.36*noise(d,130,470)
        return roomed(cross(y,4),'cab',.13,True)
    if k in ('wrench_hit','plow_hit'):
        f=394 if k=='wrench_hit' else 95
        y=assemble(1.15,(0,hit(f*r,.215)),(.011,hit(f*2.25*r,.092),.53),(.005,thump(f*.52,.42)))
        if k=='plow_hit': add(y,.035,flex(.51,157*r),.45)
    elif k.endswith('pour'):
        d=2*r
        y=noise(d,330,2900)*.14+spray(d,430,690,6800)*.46
        for _ in range(77): add(y,rand(.06,d),drop(rand(470,1780)),rand(.07,.37))
        for a in np.arange(.04,d,.235 if k=='fuel_pour' else .17):
            add(y,a+rand(-.033,.035),drop(rand(94,246)),.69)
        y*=env(d,.112,.354)
    elif k in ('bandage','medkit'):
        y=zero(1.06)
        for a in (0,.17,.49,.71): add(y,a,hiss(rand(.16,.36),850,7900),rand(.38,.8))
        if k=='medkit':
            add(y,0,hit(601,.049))
            for a in np.arange(.08,.37,.014): add(y,a,hit(rand(1160,1850),.012,'wood'),.43)
        else: add(y,.76,spray(.25,64,880,10300),.92)
    elif k=='flare_ignite':
        y=assemble(1.27,(0,hiss(.118),.8),(.11,thump(132,.32)),(.135,hiss(1.09,300),.66),(.15,spray(.73,61,1200,10000),1.47))
    elif k in ('crate_open','crowbar_pry'):
        y=assemble(1.06,(0,flex(.76,163*r),.6),(.54,hit(154*r,.1,'wood')),(.62,hit(231*r,.055,'wood'),.73))
        if k=='crowbar_pry': add(y,.11,hit(501*r,.144),.92)
    else:
        f,gap={'attach':(218,.29),'fuse_insert':(742,.134),'flashlight_on':(1290,.038),'flashlight_off':(801,.052),'pickup':(381,.107)}[k]
        y=assemble(gap+.29,(0,hit(f*r,.032,'wood')),(gap,hit(f*1.47*r,.051),.86),(.01,hiss(gap,710),.17))
    return roomed(y,'cab',.18)


for species,extra in [('infected','Pounding on door|Distant scream|Horde howls'),('runner','Runner leaps'),('crawler','Claws skitter|Crawler hisses'),('stalker','Something stirs|Labored breathing|Low whisper|Stalker shrieks')]:
    labels(species,'|'.join(species.title()+' '+action for action in ['growls','cries out','attacks','recoils','dies','moves'])+'|'+extra)
labels('brute','Brute snarls|Heavy footfall|Brute roars|Brute charges|Brute slams down|Armor cracks|Brute recoils|Brute dies|Brute enrages')
labels('colossus','Colossus awakens|Ground shakes|Giant strides|Colossus roars|Colossus exhales|Claws grip the train|Colossus swipes|Colossus crashes down|Weak point ruptures|Colossus recoils|Scream echoes through tunnel|Colossus falls')

# Fundamental, vocal tract scale, air leakage, rate of irregular glottal closure.
THROATS={'infected':(121,.94,.25,21),'runner':(228,1.16,.28,36),'crawler':(83,1.34,.57,48),
         'stalker':(145,.76,.46,11),'brute':(64,.62,.22,18),'colossus':(41,.43,.18,13),'call':(187,1.,.086,19)}

def tract(d,g,shape,effort=1):
    f,scale,air,rate=THROATS[g]
    x=t(d)
    pitch=curve(x/d,*shape)*f*rand(.86,1.14)
    trem=drift(d,rate)
    p=phase(pitch*np.clip(1+.085*trem+.029*drift(d,120),.57,1.5))
    # A leaky glottal pulse and a detuned false fold drive two vowel configurations.
    throat=np.sin(TAU*p)+.62*np.sin(2*TAU*p+.1)+.34*np.sin(3*TAU*p+.24)
    fry=osc(pitch*.487*(1+.065*drift(d,23)))
    raw=np.tanh((throat+.62*fry+.12*noise(d,89,3300))*1.8*effort)
    raw=raw*(.8+.22*drift(d,32)) + air*noise(d,95,4200)
    tilt=unit(filt(raw,190,6700))
    open_v=ring(tilt,741*scale,6)+.8*ring(tilt,1240*scale,8)+.42*ring(tilt,2690*scale,11)
    closed=ring(raw,353*scale,4)+.61*ring(tilt,1760*scale,10)+.33*ring(tilt,2310*scale,9)
    jaw=np.clip(.66*(pitch/f-.58)+.18*drift(d,6),0,1)
    sound=closed*(1-jaw)+open_v*jaw+.52*raw+.25*air*noise(d,1050,7900)
    if g=='crawler': sound+=.68*noise(d,2600,8500)*np.maximum(0,osc(35+drift(d,12)*5))
    if g=='stalker': sound+=.52*ring(raw,1810,23)*(.7+.3*osc(6,d))
    if g in ('colossus','brute'): sound+=.55*fry+.5*ring(throat,86,2)
    return np.tanh(sound*.72)*np.clip(.81+.19*trem,.14,1.23)*env(d,min(.14,d*.19),d*.31)

def stride(g):
    f={'infected':109,'runner':144,'crawler':196,'stalker':86,'brute':64,'colossus':42}[g]*rand(.91,1.1)
    d=61/f
    y=assemble(d,(0,thump(f,d*.55)),(.031,hit(f*1.6,d*.082,'skin'),.6),
               (.013,spray(d*.56,26,440,5400,.023),.67),(.069,hiss(d*.42,138,1230),.23))
    if g in ('brute','colossus'):
        add(y,.062,noise(d*.81,35,119)*np.exp(-t(d*.81)*4/d),.77)
        add(y,.084,hit(f*3.8,d*.11),.43)
    if g=='stalker': add(y,.091,hit(533,.025,'wood'),.42)
    if g=='crawler': add(y,.157,hit(1117,.023,'wood'),.39)
    return y

def creature(g,k,j):
    massive=g in ('brute','colossus')
    room='valley' if g=='colossus' or k=='scream_distant' else 'depot' if g=='brute' else 'forest'
    if k=='tunnel_scream': room='tunnel'
    if k=='step': y=stride(g)
    elif k=='mimic':
        if j==0: y=assemble(.57,(0,hit(842,.024,'wood')),(.04,hit(371,.037,'wood')),(0,spray(.54,25,1400,7100),.67))
        elif j==1: y=assemble(.93,(0,hit(211,.085)),(.24,hit(214,.082),.84),(.365,hit(193,.086),.46))
        else: y=filt(tract(.83,'call',(0,.8,.21,1.22,.45,1.11,1,.72)),340,2700)
        return roomed(y,room,.83)*.68
    elif k=='door_bang':
        y=assemble(.91,(0,hit(163,.12)),(.024,thump(85,.34)),(.29,hit(138,.157),.81),(.31,thump(76,.39),.89))
    elif k in ('skitter','charge','run_loop'):
        spacing={'skitter':.074,'charge':.32,'run_loop':.54}[k]
        y=zero(spacing*11)
        for i in range(11):
            add(y,i*spacing+rand(.001,.019),stride(g),rand(.7,1.22))
        if k=='run_loop': return roomed(cross(y,spacing*8),room,.31,True)
        if k=='charge': add(y,0,tract(2.3,g,(0,.67,.48,1.21,1,1.7)))
    elif k in ('slam','fall','armor_break','weakpoint_hit','climb'):
        d={'slam':2.2,'fall':4.9,'armor_break':1.46,'weakpoint_hit':.78,'climb':2.69}[k]
        y=zero(d)
        for i in range(4 if k in ('climb','fall') else 1):
            a=i*d*.217
            add(y,a,thump(rand(37,62),d*.61),2.2)
            add(y,a+.012,hit(rand(65,118),d*.092,'skin'))
            add(y,a+.026,spray(d*.51,74,214,4100,.053),1.53)
            if k in ('armor_break','climb'): add(y,a,hit(rand(136,226),.183),1.16)
        if k=='weakpoint_hit': add(y,.029,tract(.43,g,(0,2,.36,2.6,1,1.3)),.78)
        if k=='fall': add(y,.14,tract(3.4,g,(0,1.7,.47,1.05,1,.5)),1.22)
    elif k in ('swipe','leap'):
        y=tract(.76,g,(0,.76,.21,1.36,.4,1.78,1,.69))
        add(y,.17,hiss(.55,65,1470),.84)
        add(y,.5,thump(72,.26))
    elif k in ('breath','hiss','presence'):
        d={'breath':2.4,'hiss':1.26,'presence':8.8}[k]* (1 if k=='presence' else rand(.8,1.15))
        x=t(d)
        y=(noise(d,134,3100)+.76*ring(noise(d),353 if massive else 1390,4)+.35*noise(d,3600,8900))
        y*=np.clip(.5+.52*osc(.54,d)+.073*drift(d,21),.04,1)*env(d,.08,.34)
        if massive: y+=.64*tract(d,g,(0,.56,.6,1,1,.74))
        if k=='presence':
            y+=.63*ring(noise(d),127,24)+.22*ring(noise(d),138,19)
            return roomed(cross(y,8),room,.65,True)
    elif k=='horde_loop':
        y=.26*noise(11,94,600)
        for _ in range(35):
            add(y,rand(0,10.7),tract(rand(.74,2.6),rng.choice(['infected','runner']),(0,.8,.38,1.52,1,.73)),rand(.23,.69))
        return roomed(cross(y,9),room,.44,True)
    else:
        d,shape={'idle':(1.41,(0,.78,.2,.91,.65,.68,1,.77)),'attack':(.51,(0,1.13,.16,1.67,1,.64)),
              'hurt':(.53,(0,1.94,.29,1.39,1,.86)),'alert':(.9,(0,.63,.25,1.06,.62,1.9,1,1.48)),
              'death':(1.83,(0,1.5,.22,1.23,.49,.82,.78,.71,1,.37)),'reveal':(1.34,(0,.6,.2,2.41,.54,2.03,1,.98)),
              'scream_distant':(2.5,(0,1,.15,2.4,.64,1.95,1,1.08)),'roar':(2.42,(0,.68,.19,1.84,.58,1.48,.79,1.62,1,.61)),
              'phase':(2.92,(0,.84,.24,1.62,.54,.7,.71,2,1,.86)),'awaken':(4.3,(0,.43,.4,.76,.54,1.82,1,1.11)),
              'tunnel_scream':(3.12,(0,1,.2,2.4,.78,1.84,1,.56))}[k]
        d*=rand(.86,1.16)*{'runner':.76,'brute':1.15,'colossus':1.58}.get(g,1)
        y=tract(d,g,shape,.63 if k=='idle' else 1.31)
        if k in ('death','idle'): y*=np.clip(.77+.34*drift(d,6),.08,1)
        if massive or k=='reveal':
            add(y,.068,tract(d*.87,'brute' if g=='colossus' else 'infected',shape),.48)
            add(y,.09,noise(d,35,125)*env(d,.23,d*.51),.44)
            if k in ('roar','awaken','tunnel_scream','phase'):
                add(y,d*.16,thump(41,1.6),1.2)
                add(y,d*.16,filt(tract(d*.68,'stalker',shape),390,4130),.54)
        if k=='scream_distant': y=filt(y,255,1910)
    return roomed(y,room,.72 if k in ('scream_distant','tunnel_scream') else .31)


labels('weapon','Pistol fires|Pistol reloads|Shotgun fires|Shotgun racks|Shell slides in|Rifle fires|Rifle reloads|Empty chamber clicks|Turret fires|Turret spins|Turret overheats|Weapon swings|Weapon strikes flesh|Weapon strikes metal|Bullet strikes flesh|Bullet strikes metal|Bullet strikes concrete|Bullet strikes wood|Bullet whizzes past|Casing bounces')
labels('player','Survivor collapses|Heart pounds|First aid in progress|Survivor revived|Ragged breathing')

def combat(g,k,j):
    r=rand(.94,1.07)
    if k.endswith('_fire') and k!='dry_fire':
        f,d,crack,body={'pistol_fire':(133,.56,1.42,.78),'rifle_fire':(103,.84,1.76,.92),
             'shotgun_fire':(73,1.09,1.16,1.46),'mounted_fire':(84,.51,1.28,1.15)}[k]
        x=t(d)
        # Shock front, expanding gas, chamber, bolt and late reflections.
        y=noise(d,1360,13700)*np.exp(-x*116)*crack
        y+=noise(d,154,2570)*np.exp(-x*23/d)*.91
        y+=noise(d,63,328)*np.exp(-x*10/d)*body
        add(y,.004,thump(f*r,.34*d),1.65)
        add(y,.056,hit(591*r,.032),.43)
        if k=='shotgun_fire':
            for a in (.006,.011,.018,.024): add(y,a,hiss(.034,360,7900),.62)
        y=np.tanh(y*1.58)
        for a in (.062,.136,.273): add(y,a*rand(.84,1.14),filt(y[:n(.2)],0,2510),.19)
        return roomed(y,'valley' if k in ('shotgun_fire','rifle_fire') else 'depot',.33)
    if k in ('pistol_reload','rifle_reload','shotgun_pump','shotgun_shell','dry_fire'):
        actions={'pistol_reload':[0,.108,.48,.57,.88,1.026],'rifle_reload':[0,.21,.327,.87,1.13,1.43,1.51],
            'shotgun_pump':[0,.073,.234,.292],'shotgun_shell':[0,.119,.165],'dry_fire':[0,.023]}[k]
        y=zero(actions[-1]+.35)
        for i,a in enumerate(actions):
            f=(690 if i%2==0 else 318)*r*(1.65 if k=='dry_fire' else 1)
            add(y,a,hit(f,.04,'iron' if i%2 else 'wood'),rand(.55,1))
            if i%2==0 and k!='dry_fire': add(y,a,hiss(.135,481,6300),.34)
        add(y,actions[-1],hit(1165,.036),.39)
    elif k=='mounted_spin':
        y=noise(3.4,97,1330)*(.4+.27*osc(31,3.4))+.25*osc(248+drift(3.4,9)*4)+.15*ring(noise(3.4),1022,7)
        return cross(y,3)
    elif k=='mounted_overheat':
        y=assemble(1.61,(0,flex(.51,340*r)),(.13,hiss(1.38),.72),(.17,hit(246*r,.12)))
    elif k in ('melee_swing','bullet_whiz'):
        d=(.22 if k=='bullet_whiz' else .42)*r
        x=t(d)
        f=(1960 if k=='bullet_whiz' else 322)*r
        y=(noise(d,f*.32,f*2.24)+.73*osc(f*(1.41-.93*x/d)))*np.exp(-((x/d-.47)*5)**2)
    elif k=='casing':
        y=zero(.87)
        for i,a in enumerate((0,.153,.269,.346,.39,.411)):
            add(y,a*r,hit(2146*r,.074,'bell'),.67**i)
    elif k.startswith(('melee_hit','bullet_')):
        mat=k.split('_')[-1]
        f,kind,tail={'flesh':(117,'skin',.046),'metal':(475,'iron',.156),'wood':(236,'wood',.062),'concrete':(389,'wood',.041)}[mat]
        f*=r*(.64 if k.startswith('melee') else 1)
        y=assemble(tail*4+.32,(0,hit(f,tail,kind)),(.007,thump(f*.51,tail*3.6)),(.014,spray(.21,38,430,4720,.017),1.17))
        if mat=='flesh':
            for a in range(8): add(y,rand(.01,.16),drop(rand(182,721)),.36)
        if mat=='metal': add(y,.008,osc(3240*np.exp(-t(.19)*6))*env(.19,.001,.18),.37)
        if mat=='concrete': add(y,.025,spray(.27,29,1850,10020),1.24)
    elif k in ('heartbeat_loop','revive_loop'):
        y=zero(4.6)
        for a in np.arange(0,4.6,.8):
            add(y,a,thump(58,.24))
            add(y,a+.167,thump(76,.15),.69)
            if k=='revive_loop': add(y,a+.25,hiss(.47,511,4260),.24)
        return cross(y,4)
    elif k=='downed':
        y=assemble(1.69,(0,thump(52,1.2)),(.046,noise(1.2,80,830)*env(1.2,.021,1.1),.58),(.116,osc(2780,1.46)*env(1.46,.12,1.23),.16))
    elif k=='revived':
        y=chime([50,57,64,66],.19,.81)
        add(y,.024,hiss(.49,362,1860),.67)
    elif k=='breath_hurt':
        y=assemble(1.78,(0,hiss(.47,280,2640)),(.54,hiss(.84,181,1890),.68),(.51,tract(.86,'call',(0,.67,1,.47)),.48))
    else: raise KeyError(k)
    return roomed(y,'cab',.17)


labels('ambient','Depot drafts|Rain patters|Heavy rain falls|Rain drums on roof|Wind blows|Wind rushes past|City rumbles|Fire crackles|Insects chirp|Forest falls quiet|Compound hums|Lab ventilation runs|Wind sweeps valley|Gas hisses|Distant siren fades|Tunnel echoes|Birds sing|Thunder crashes|Thunder rolls|Military alarm sounds|Containment alarm sounds|Electricity arcs|Transformer buzzes|Machinery runs|Debris scatters|Rubble falls|Structure collapses|Explosion|Distant explosion|Bridge strains|Bridge collapses|Blast door moves|Searchlight buzzes|Glass crunches|Water drips|Generator starts|Power returns|Switch motor runs|Tracks shift')
labels('radio','Radio static|Radio opens|Radio closes|Radio interference|Signal breaks up')

def bed(k):
    d=16.8
    x=t(d)
    space={'depot':'depot','wind_train':'cab','rain_roof':'cab','lab':'depot','tunnel':'tunnel',
           'forest_night':'forest','forest_dread':'forest','sunrise':'forest'}.get(k,'valley')
    core=noise(d,42,194)*(.54+.14*drift(d,1.34))
    def channel():
        gust=np.clip(.61+.18*drift(d,.67)+.089*drift(d,3),.14,1)
        y=.47*core+.46*noise(d,51,334)*gust
        if k.startswith('rain'):
            hard=k=='rain_heavy'
            roof=k=='rain_roof'
            y+=noise(d,416,11200 if hard else 5920)*(.56 if hard else .26)*gust
            y+=spray(d,2300 if hard else 1210,810,10540,.009)*.69
            for a in range(171 if roof else 66):
                v=hit(rand(315,1050),rand(.013,.047)) if roof else drop(rand(1110,2940))
                add(y,rand(0,d),v,rand(.14,.69))
        elif k in ('wind','wind_train','valley','tunnel'):
            f={'wind':555,'wind_train':901,'valley':337,'tunnel':166}[k]
            y+=gust*(noise(d,127,1210)+.4*ring(noise(d),f,16))
            if k=='wind_train': y+=noise(d,721,5700)*gust*.51+.35*ring(core,85,4)
            elif k=='tunnel':
                for _ in range(11): add(y,rand(0,d),drop(rand(416,952)),.9)
            elif k=='valley':
                for _ in range(3): add(y,rand(0,d),thump(47,2.2),.74)
        elif k in ('forest_night','forest_dread','sunrise'):
            y+=noise(d,720,5200)*gust*.15
            for _ in range(21 if k!='forest_dread' else 5):
                a=rand(0,d)
                f=rand(3140,5610)
                for j in range(int(rand(2,6))):
                    add(y,a+j*.089,osc(f+drift(.074,63)*93)*env(.074,.013,.037),rand(.04,.18))
            if k=='forest_dread':
                y+=.27*ring(noise(d),102,34)+.12*ring(noise(d),487,21)*gust
                add(y,8.13,flex(2.1,126),.14)
            if k=='sunrise':
                for _ in range(9):
                    at=rand(0,d)
                    base=rand(1440,2900)
                    for i in range(3):
                        z=t(.26)
                        add(y,at+i*.24,osc(base*(1+.24*np.sin(z*18+i)))*env(.26,.049,.17),rand(.07,.22))
        elif k in ('city_fire','toxic'):
            y+=noise(d,139 if k=='city_fire' else 820,5800)*gust*.52
            y+=spray(d,510,1060,9150,.025)*.78
            if k=='city_fire':
                y+=noise(d,37,146)*gust
                for _ in range(28): add(y,rand(0,d),hit(rand(336,890),.021,'wood'),.51)
            else:
                for _ in range(75): add(y,rand(0,d),drop(rand(163,722)),.32)
        elif k in ('depot','military','lab'):
            f={'depot':50,'military':83,'lab':121}[k]
            y+=.19*ring(noise(d),f*2,19)+.097*osc(f,d)+noise(d,315,2200)*gust*.15
            for _ in range(13):
                v={'depot':lambda:drop(rand(437,910)),'military':lambda:hit(rand(124,213),.14),
                   'lab':lambda:osc(rand(700,950),.11)*env(.11,.011,.079)}[k]()
                add(y,rand(0,d),v,rand(.13,.52))
        elif k in ('evac','city'):
            y+=noise(d,90,1730)*gust*.32
            y+=osc(435+osc(.27,d)*88)*np.exp(-((x-rand(4,10))/2.84)**2)*(.19 if k=='evac' else .067)
            for _ in range(6): add(y,rand(0,d),noise(1.52,42,130)*env(1.52,.071,1.21),rand(.24,.73))
        else: raise KeyError(k)
        return roomed(cross(y,15),space,.28,True)
    return np.column_stack([channel(),channel()])

def environment(g,k,j):
    if k in BEDS: return bed(k)
    r=rand(.88,1.12)
    d=6.65
    x=t(d)
    if g=='radio':
        d={'static_loop':6.65,'open':.24,'close':.34,'interference':1.49,'distorted':2.4}[k]
        y=noise(d,471,4670)*(.44+.12*drift(d,24))
        y+=.3*spray(d,int(46*d),1540,6930,.019)
        if k=='static_loop': return cross(y,6)
        if k in ('open','close'):
            add(y,0 if k=='open' else d-.12,hit(971*r,.027),1.07)
            add(y,.032,osc((954 if k=='open' else 697)*r,.109)*env(.109,.01,.047),.52)
        else:
            y+=.39*osc(732+drift(d,4)*327)
            if k=='distorted': y+=.54*tract(d,'call',(0,.79,.33,1,1,.74))
            y*=np.clip(.4+drift(d,19),.07,1)
        return y
    if 'ambient.'+k in LOOPS:
        if k.startswith('alarm'):
            f=471+145*osc(.5,d) if k.endswith('military') else np.where(x%1.5<.75,615.,832.)
            y=np.tanh(1.9*osc(f)+.51*osc(f*2))*(.67+.33*osc(2,d))
        else:
            f={'electric_hum':50,'machinery':76,'searchlight_hum':117}[k]
            y=.51*osc(f,d)+np.tanh(1.6*osc(f*2,d))+.27*ring(noise(d),f*6,17)+.32*noise(d,92,831)
            if k=='machinery':
                for a in np.arange(0,d,.5): add(y,a,hit(rand(142,174),.11),1.37)
        return roomed(cross(y,6),'depot',.31,True)
    space='valley'
    if k.startswith(('explosion','thunder')):
        near=k.endswith('near')
        thunder=k.startswith('thunder')
        d=(4.88 if thunder else 2.57)*r
        x=t(d)
        y=noise(d,31,136)*np.exp(-x*3/d)*(.59+.21*drift(d,7))
        for i in range(8 if thunder else 3):
            a=0 if i==0 else rand(0,d*.78)
            add(y,a,thump(rand(41,82),rand(.24,1.32)),1.47*(1-a/d))
            add(y,a,noise(.72,70,1220)*env(.72,.003,.7),.73*(1-a/d))
        add(y,0,hiss(.172,1310,8900),1.28)
        if not near: y=filt(y,0,347,3)*env(d,.146,.39)
    elif k in ('collapse','debris_small','debris_large','bridge_collapse','glass_crunch'):
        d={'collapse':3.62,'debris_small':.81,'debris_large':1.63,'bridge_collapse':6.58,'glass_crunch':.52}[k]*r
        y=zero(d)
        for _ in range(int(12*d+6)):
            a=rand(0,.88*d)
            f=rand(87,394) if d>1 else rand(318,1650)
            add(y,a,hit(f,rand(.023,.11),'wood'),rand(.28,1))
            add(y,a,spray(.16,15,531,8100),.75)
        if d>1: add(y,0,noise(d,33,193)*env(d,.12,d*.68),.85)
        if k=='glass_crunch': y+=glass(d,23)
        if k=='bridge_collapse':
            add(y,.033,flex(2.86,96),1.18)
            for a in (1.29,2.36,3.47): add(y,a,thump(42,1.67),3.2)
    elif k=='bridge_groan':
        y=flex(2.93*r,91*r)+.51*flex(2.93*r,228*r)
    elif k=='drip': y=drop(rand(613,1314))
    elif k=='electric_arc':
        y=spray(.52,83,610,11800,.026)*np.clip(drift(.52,41)+.62,.08,1)+.27*noise(.52,1400,8200)
    elif k=='generator_start': y=diesel(3.5,curve(t(3.5),0,9,.63,19,1.06,12,1.22,73,2.1,59))
    elif k=='power_restore':
        y=assemble(2.36,(0,hit(132,.121)),(.24,hit(321,.067)),(.41,osc(101,1.92)*env(1.92,.13,.77),.56),(.32,hiss(.54),.31))
    elif k in ('blast_door','switch_motor','rail_switch'):
        d={'blast_door':3.89,'switch_motor':1.57,'rail_switch':.88}[k]*r
        y=assemble(d,(0,hit(133*r,.108)),(.03,flex(d*.78,124*r),.42),(d*.71,hit(81*r,.18),1.49),
                    (d*.75,thump(62,d*.21),1.41))
        if k=='blast_door': add(y,.124,hiss(1.21,376,3800),.23)
        space='depot'
    else: raise KeyError(k)
    return roomed(y,space,.3)

BANKS={**dict.fromkeys(['train'],train),**dict.fromkeys(['upgrade','tool','ui'],utility),
       **dict.fromkeys(['infected','runner','crawler','stalker','brute','colossus'],creature),
       'weapon':combat,'player':combat,'ambient':environment,'radio':environment}
if __name__=='__main__':
    for group in sys.argv[1:] or BANKS:
        publish(group,BANKS[group],captions)

