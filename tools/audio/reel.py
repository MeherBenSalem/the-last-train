"""Offline listening scenes. Inputs are the installed resource bank, never raw synth stems."""
from dsp import *
import math

OUT=ROOT/'run/audio_reel'
BANK=load(ASSETS/'sounds.json')
TIMES=load(ROOT/'src/main/resources/lasttrain/audio/durations.json')
LEVEL=dict(music=.75,train=.85,ambient=.8,radio=1,effects=1)
DUCK=dict(music=.71,train=.31,ambient=.62,radio=0,effects=.19)
TICK=SR//20

def db(x): return 20*math.log10(max(x,1e-9))
def rms(x): return np.sqrt(np.mean(x*x))
def peak(x): return db(abs(x).max())
def clip(x): return max(0,min(1,x))
def approach(a,b,s): return a+max(-s,min(s,b-a))
def weight(x,i): return math.cos(math.pi/2*clip(abs(x-i)))

def source(key,take=1):
    item=BANK[key]['sounds'][take-1]
    name=item['name'].split(':')[1]
    y,sr=sf.read(SOUNDS/(name+'.ogg'),dtype='float32',always_2d=True)
    assert sr==SR
    return y

def write(path,x):
    with sf.SoundFile(path,'w',SR,2,format='OGG',subtype='VORBIS',compression_level=.55) as f:
        for i in range(0,len(x),16384): f.write(x[i:i+16384])
    y,_=sf.read(path,dtype='float32')
    assert peak(y)<-1,(path,peak(y))
    return peak(y)

class Scene:
    def __init__(self,name,d,zone,music,velocity=0,rain=0,roof=999,lines=(),offset=0):
        self.name=name
        self.d=d
        self.notes=[]
        self.lines=lines
        self.stems={b:np.zeros((d*SR,2),'f') for b in LEVEL}
        self.duck=np.zeros(20*d)
        self.occupancy=np.zeros(20*d,dtype=int)
        self.creatures=np.zeros(20*d,dtype=int)
        self.pending=[]
        tracks={}
        active={}
        if offset:
            # The excerpt begins mid-cue, after the initial score fade.
            active['music.'+music]=(.66,.018,1,1)
            tracks['music.'+music]=[(0,[],[])]
        rpm=duck=0
        for tick in range(20*d):
            s=tick/20
            speaking=any(a<=s<a+math.ceil(TIMES[k]/50)/20 for a,k in lines)
            duck=approach(duck,int(speaking),.25 if speaking else .052)
            self.duck[tick]=duck
            covered=s<roof
            cab=covered and not (roof-2<=s)
            car=int(roof!=999)
            z=5 if not car else 0
            y=3 if covered else 5.9
            goals={}
            def layer(key,gain,step=.065,pitch=1,pos=None):
                if gain<=.002: return
                distance=1
                if pos:
                    h,f,r,engine=pos
                    distance=clip(1-max(0,math.hypot(y-h,z-f-17*car*engine)-3)/r)
                goals[key]=(gain,step,pitch,distance)
            if music: layer('music.'+music,.66,.018)
            layer('ambient.'+zone,.28 if cab else .62,.016)
            start=name.startswith('01')
            speed=13*clip((s-4)/14) if start else velocity
            running=s>=1 if start else velocity>0
            traction=clip((s-4)/6) if start else speed/14
            motion=clip(speed/2.2)
            if covered:
                layer('amb.rain_roof',.51*rain,.033,1,(4.3,0,14,0))
                layer('train.interior_hum',.17+.09*motion,.024,1,(0,0,16,0))
            else: layer('ambient.rain_heavy',.37*rain,.019)
            layer('amb.wind_window',clip(speed/13)*(.09 if cab else .44),.035,.77+speed*.024,(4.3,0,23,0))
            rpm=approach(rpm,.12+.83*traction if running else 0,.034)
            spin=clip((rpm-.11)/.89)
            load=clip(traction-speed/17+.18)
            body=(.38 if cab else .47 if covered else .63)*(1.23 if zone=='tunnel' else 1)
            prefix='train.cab_' if cab else 'train.'
            if running:
                for i,bed in enumerate(('idle','low','mid','high')):
                    layer(prefix+'engine_'+bed,body*weight(spin*3,i),.065,.96+.07*spin,(2.4,-2,76,1))
                layer(prefix+'turbo',.29*spin*load,.065,.78+.42*spin,(5.4,-1.7,48,1))
                layer('train.engine_strain',body*.46*load*spin,.065,1,(2.4,-2,48,1))
            for i,bed in enumerate(('slow','mid','fast')):
                layer(prefix+'wheels_'+bed,weight(clip((speed-1.5)/10)*2,i)*motion*body,.065,.83+speed*.028,(.18,4.8,32,0))
            if start and 15.3<=s<17: layer(prefix+'horn_loop',.64,.065,1,(4.6,6.7,135,1))
            for k in set(active)|set(goals):
                v,step,p,dist=active.get(k,goals.get(k))
                goal,step,rate,dist=goals.get(k,(0,step,p,dist))
                v=approach(v if k in active else min(goal,step),goal,step)
                p=approach(p,rate,.022)
                if v<=0:
                    active.pop(k,None)
                    continue
                if k not in active:
                    tracks.setdefault(k,[]).append((tick,[],[]))
                active[k]=(v,step,p,dist)
                tracks[k][-1][1].append(v*dist)
                tracks[k][-1][2].append(p)
        self.note(0,zone+' / '+(music or 'no score')+(' / moving train' if velocity else ''))
        for k,segments in sorted(tracks.items()):
            for a,g,p in segments:
                # Integrate the channel's pitch per tick and interpolate its cursor between ticks.
                cursor=np.r_[0,np.cumsum(p)]*TICK
                if k=='music.ending': cursor+=offset*SR
                self.mix(k,a/20,np.repeat(np.array(g,'f'),TICK),cursor=cursor)
        for a,k in lines: self.hit(a,'radio.vo.'+k,.97)

    def note(self,a,label): self.notes.append((a,label))

    def mix(self,k,a,g,pan=0,take=1,cursor=None):
        b=k.split('.')[0]
        if b=='amb': b='ambient'
        if b not in LEVEL: b='effects'
        x=source(k,take)
        start=n(a)
        if cursor is not None:
            pos=np.interp(np.arange(len(g)),np.arange(len(cursor))*TICK,cursor)
            i=pos.astype(np.int64)
            f=(pos-i).astype('f')[:,None]
            if k=='music.ending': assert i[-1]<len(x)
            x=x[i%len(x)]*(1-f)+x[(i+1)%len(x)]*f
        length=min(len(x),self.d*SR-start)
        ix=np.arange(start,start+length)//TICK
        gains=np.minimum(1,g*LEVEL[b]*(1-DUCK[b]*self.duck[ix]))
        if x.shape[1]==1: x=x*np.sqrt(np.array([1-pan,1+pan],'f')*.5)
        self.stems[b][start:start+length]+=x[:length]*gains[:,None]

    def hit(self,a,k,gain=1,pan=0,take=1):
        self.note(a,k+(' #'+str(take) if take!=1 else ''))
        self.pending.append((a,k,gain,pan,take))

    def render_shots(self):
        # ExternalSound and Layer one-shots share one pool. Vanilla keeps a
        # finished channel in the active map for at least 20 ticks.
        train_loops=self.stems['train'].copy()
        for a,k,gain,pan,take in sorted(self.pending):
            if not k.startswith("radio.vo."):
                start=int(a*20)
                mob=k.split('.')[0] in ('infected','runner','crawler','stalker')
                if self.occupancy[start]>=18 or mob and self.creatures[start]>=12: continue
                end=start+max(20,math.ceil(len(source(k,take))/TICK))
                self.occupancy[start:end]+=1
                if mob: self.creatures[start:end]+=1
            self.mix(k,a,gain,pan,take)
        self.pending.clear()
        factor=np.sqrt(5/np.maximum(5,self.occupancy))
        factor=np.repeat(factor,TICK)[:,None]
        self.stems['effects']*=factor
        self.stems['train'][:]=train_loops+(self.stems['train']-train_loops)*factor

    def finish(self,base,report):
        self.render_shots()
        bg=sum(x for k,x in self.stems.items() if k!='radio')
        vo=self.stems['radio']
        mix=vo+bg
        report.append(f'## {self.name} ({self.d} s)\n')
        for a,label in sorted(self.notes):
            report.append(f'- {base+a:06.2f} s overall / {a:05.2f} s local  {label}')
        for a,k in self.lines:
            sl=slice(n(a),n(a)+TIMES[k]//100*n(.1))
            def windows(x): return np.sqrt(np.mean(x[sl].reshape(-1,n(.1),2)**2,axis=(1,2)))
            speech=windows(vo)
            voiced=speech>speech.max()*.20
            mask=windows(bg)[voiced]
            ratio=db(rms(speech[voiced])/rms(mask))
            floor=np.percentile(20*np.log10(speech[voiced]/mask),10)
            report.append(f'\n{k} voiced margin {ratio:.1f} dB, 10th percentile {floor:.1f} dB.')
            assert ratio>=10 and floor>=6,(ratio,floor)
        x=mix*env(self.d,.055,.33)[:,None]
        decoded=write(OUT/(self.name+'.ogg'),x)
        report.append(f'\nSample peak {peak(mix):.2f} dBFS before fades, {decoded:.2f} dBFS decoded.\n')
        print(self.name,report[-1],flush=True)
        return x

def scenes():
    s=Scene('01_departure',22,'depot','depot')
    s.hit(.45,'train.switch',.9)
    s.hit(1,'train.engine_start',1.6)
    s.note(4,'throttle opens, engine and wheels accelerate')
    s.hit(15,'train.horn_start',.86)
    s.hit(17,'train.horn_end',.52)
    yield s
    s=Scene('02_roof',21,'city','explore',11,1,10)
    s.hit(5,'train.carriage_creak',.66,-.4)
    s.hit(8,'train.door_slide',.85,.35)
    s.note(10,'on roof, rain and wind replace the enclosed bed')
    s.hit(14,'ambient.thunder_far',.64)
    yield s
    yield Scene('03_dispatch',40,'valley','chase',13,.7,999,[(.7,'ch1_hello'),(12.25,'ch5_bridge'),(19.75,'ch5_silence'),(29.55,'ch7_sunrise')])
    s=Scene('04_forest',21,'forest_dread','forest',roof=0)
    for i,a in enumerate([2,6,10]): s.hit(a,'stalker.mimic',.76,[-.69,.62,-.28][i],i+1)
    s.hit(14,'stalker.breath',.7,.48)
    s.hit(17,'stalker.reveal',.91)
    yield s
    s=Scene('05_combat',21,'city_fire','combat',roof=0)
    for a,key,g,p,take in [(1,'infected.alert',.8,-.5,1),(2.7,'runner.leap',.9,.45,1),(3.4,'weapon.pistol_fire',1,0,1),
            (3.6,'infected.hurt',.6,.4,1),(4,'weapon.pistol_fire',1,0,2),(5,'runner.death',.8,.3,1),
            (6,'weapon.pistol_reload',.94,0,1),(8,'infected.door_bang',.8,-.5,1),(9.4,'infected.attack',.9,-.4,3),
            (10,'weapon.shotgun_fire',1,0,1),(10.6,'weapon.shotgun_pump',.92,0,1),(12,'infected.hurt',.78,-.3,4),
            (13,'weapon.shotgun_fire',1,0,2),(14,'infected.death',.87,-.42,1),(16,'weapon.shotgun_shell',1,0,1),
            (17,'weapon.shotgun_shell',1,0,2),(18.2,'infected.scream_distant',.65,.64,1)]:
        s.hit(a,key,g,p,take)
    yield s
    s=Scene('06_colossus',22,'tunnel','boss_2',14,roof=0)
    s.hit(1,'colossus.roar',1,-.25)
    for i in range(3): s.hit(5+i*1.1,'colossus.step',.88,-.57+i*.2,i+1)
    s.hit(9,'colossus.climb',.84,.46)
    s.hit(12,'colossus.swipe',.95,.4)
    s.hit(13,'colossus.slam',1)
    s.hit(13.13,'train.hull_hit_heavy',.9)
    s.hit(16,'colossus.tunnel_scream',.95,-.26)
    yield s
    s=Scene('07_sunrise',30,'sunrise','ending',roof=0,offset=90)
    s.note(0,'final 30 seconds of the ending')
    yield s

if __name__=='__main__':
    OUT.mkdir(exist_ok=True,parents=True)
    report=['# The Last Train | listening reel\n',
            'Seconds from the start of the full reel and of each clip. Default volume sliders. '
            'The train follows a scripted drive at 20 Hz. Stereo positioning approximates a pair of speakers. '
            'These are offline mixes without OpenAL, hardware limiting or a scene loudness normalizer. '
            'The speech margin compares 100 ms voiced blocks within 14 dB of the loudest block with all other buses summed.\n']
    parts=[]
    elapsed=0
    for scene in scenes():
        parts.append(scene.finish(elapsed,report))
        elapsed+=scene.d
    assert elapsed<=180
    overall=write(OUT/'00_last_train.ogg',np.concatenate(parts))
    # Saturate the one-shot pool during a loud roof ride. Vary takes and stagger
    # arrivals within one tick to model distance, preserving close simultaneous hits.
    stress=Scene('stress',5,'tunnel','boss_2',14,roof=0,lines=[(.1,'ch5_bridge')])
    for i in range(14):
        stress.hit(2+.003*i,'infected.attack',1-(i%7)/10,(-1)**i*.63,i%5+1)
    for i,k in enumerate(['weapon.shotgun_fire','colossus.slam','train.hull_hit_heavy','weapon.rifle_fire','train.door_bang','train.window_break']):
        stress.hit(2+.008*i,k,1)
    # All 18 effects have started after the first tick. Include the unducked case too.
    stress.render_shots()
    assert stress.occupancy.max()==18 and stress.creatures.max()==12
    maximum=max(peak(sum(stress.stems.values())),
                peak(sum(x/(1-DUCK[b]*np.repeat(stress.duck,TICK)[:,None])
                         for b,x in stress.stems.items() if b!='radio')))
    report.append(f'Additional 18-effect stress mix (14 creature attacks requested, 12 admitted, plus six other effects) with radio, roof train and boss score peaked at {maximum:.2f} dBFS.')
    assert maximum<=-1,maximum
    report.append(f'Full reel {elapsed} seconds, decoded peak {overall:.2f} dBFS.')
    (OUT/'CUES.md').write_text('\n'.join(report)+'\n',encoding='utf-8')
    print(report[-1])
