"""Last Train original score. One conductor bar = 4 beats at 64 or 8 at 128."""
from dsp import *
import sys

BEAT=60/64
# Original eight-bar call, interruption and answer. The final answer changes F to F#.
LINE=[
    [(0,62,1.38),(1.5,69,.81),(2.75,64,1.18)],
    [(.5,65,1.5),(2.25,60,1.25)],
    [(0,58,1.67),(1.75,62,.68),(2.5,69,1.36)],
    [(0,67,2.1),(2.75,64,.94)],
    [(0,62,.86),(1,69,.92),(2.25,76,1.5)],
    [(0,74,1.2),(1.5,72,.74),(2.5,69,1.42)],
    [(.25,67,.66),(1,65,.83),(2,64,1.64)],
    [(0,62,3.61)]]
# Bass and upper voicings kept independent to preserve common tones.
HARM={
 'd':(38,50,57,65,64),'b':(34,53,57,62,65),'f':(41,48,57,60,64),'c':(36,52,55,62,64),
 'g':(31,50,55,58,65),'a':(33,52,57,61,64),'x':(38,51,57,62,64),'e':(34,50,53,60,64),
 'u':(33,50,57,60,64),'z':(37,49,55,62,64),'m':(38,50,57,62,66),'s':(31,50,55,59,62),
 'h':(35,50,54,59,64),'l':(33,52,57,62,64)}
# Each row is a through-composed sequence of bass changes with dynamics per four bars.
CUES={
 'depot':('dddd bedu ddbb gxud',[.44,.62,.51,.77]),
 'explore':('dbfc gdbu dbec fgbc dgbf geau',[.61,.71,.79,.94,.8,.71]),
 'suspense':('duxd zdex dxxb gzzd dubx zaau',[.69,.77,.72,.94,.69,.89]),
 'forest':('gdxg bxgx ugdx egzx gduu bxzg',[.51,.76,.49,.86,.63,.77]),
 'combat':('ddbc dxau bdfc gdaa ddxc bgau',[.84,.94,.76,1,.86,.93]),
 'chase':('ddxf bgbc dduu bgxa ddfc gxau',[.83,.92,1,.81,.93,1]),
 'boss_1':('ddxx zzdu gdxb gzau ddxx gzxa',[.78,.94,.84,1,.91,.97]),
 'boss_2':('dxdz gdza bdxc gxau dxdz bgza',[.93,1,.88,.96,.91,1]),
 'ending':('dubu dgbc dbfc gblm mhsl shlm msll mmmm',[.42,.59,.69,.84,1,.89,.65,.39]),
 'credits':('mhsl shlm fgbc gblu mhsl shlm',[.56,.64,.87,.68,.8,.69])}
TITLES=['Cold Start','Trackside','No Reply','False Signal','Hold the Line','Moving Target','Mass','Outside the Glass','First Light','Four Seats','Breach','The Shape','Clear Track']
CAPTIONS={'music.'+k:'Music — '+title for k,title in zip([k.split('.')[1] for k in TAKES if k.startswith('music.')],TITLES,strict=True)}

def hz(note):
    return 440*2**((note-69)/12)

def felt(note,d):
    f=hz(note)
    x=t(d)
    y=zero(d)
    # Unison wire pairs with slightly different termination loss and stiffness.
    for i,amp in enumerate((1,.49,.22,.089,.055,.047,.021),1):
        partial=f*i*np.sqrt(1+.00015*i*i)
        y+=(osc(partial,d)+.51*osc(partial*1.0019,d))*amp*np.exp(-x*(.62+i*.33))
    return (y+.15*noise(d,420,3100)*np.exp(-x*68))*env(d,.006,min(d*.68,.71))

def bowed(note,d,hard=False):
    x=t(d)
    f=hz(note)
    p=phase(f*(1+.0029*drift(d,6)+.004*osc(rand(4.6,5.8),d)*np.minimum(x*2,1)))
    y=zero(d)
    for i in range(1,10):
        y+=np.sin(TAU*i*p+rand(-.45,.45))/(i**(1.07 if hard else 1.61))
    y+=.39*osc(f*(1.004+.002*drift(d,7)))+.063*noise(d,310,3480)
    y+=.19*ring(y,420,4)+.092*ring(y,1210,5)
    return y*np.clip(.75+.086*drift(d,4),.51,1)*env(d,min(.041 if hard else .92,d*.29),d*.39)

def pulse(note,d):
    x=t(d)
    p=phase(hz(note)*(1+.058*np.exp(-x*39)))
    bow=np.tanh(1.59*np.sin(TAU*p)+.63*np.sin(2*TAU*p)+.39*np.sin(3*TAU*p))
    return (bow+.13*noise(d,150,1800))*env(d,.017,d*.72)

def score(g,k,j):
    if k.startswith('stinger_'):
        tones={'stinger_scare':[38,51,73,74],'stinger_reveal':[26,38,45,51,64],'stinger_success':[50,57,64,66,74]}[k]
        d={'stinger_scare':2.21,'stinger_reveal':4.62,'stinger_success':3.72}[k]
        def sting():
            y=zero(d)
            for i,num in enumerate(tones):
                add(y,i*(.153 if k.endswith('success') else .031),felt(num,d) if k.endswith('success') else bowed(num,d*.68,True),.52)
            add(y,0,thump(49,1.52),1.57)
            add(y,0,hit(241,.36),.47)
            return roomed(y,'depot',.48)
        return np.column_stack([sting(),sting()])
    sequence,dynamics=CUES[k]
    seq=sequence.replace(' ','')
    loop=k!='ending'
    force={'combat':1,'chase':2,'boss_1':3,'boss_2':4}.get(k,0)
    tense=k in ('forest','suspense')
    bright=k in ('ending','credits')
    duration=4*len(seq)*BEAT
    y=np.zeros((n(duration),2),'f')
    def place(beat,sound,level,pan=0):
        i=n(beat*BEAT)
        buf=sound[:,None]*np.array([np.sqrt(1-pan),np.sqrt(1+pan)],'f')*level
        if loop:
            i%=len(y)
            m=min(len(y)-i,len(buf))
            y[i:i+m]+=buf[:m]
            if m<len(buf): y[:len(buf)-m]+=buf[m:]
        else:
            add(y,beat*BEAT,buf)
    for bar,code in enumerate(seq):
        bass,*chord=HARM[code]
        at=bar*4
        dyn=dynamics[bar//4]*(.96+.055*np.sin(bar*2.3))
        # Leave the last two bars to decay into the horizon.
        if not loop and bar>=len(seq)-2: continue
        for i,note in enumerate([bass,*chord]):
            if i>2 and k=='depot' and bar%4!=2: continue
            if i>1 and tense and bar%2==0: continue
            if i>2 and force and bar%4==1: continue
            pan=[0,-.54,.54,-.27,.31][i]
            dur=BEAT*(4.68 if i<2 else rand(3.45,5.26))
            place(at-.22+i*.071,bowed(note,dur,force>=3 and i<2),dyn*(.57 if i==0 else .23),pan)
        if bright or k=='explore':
            for i in range(8):
                if (bar+i)%5==0 or (k=='ending' and bar<8 and i%3): continue
                idx=(0,1,3,2,1,2,0,1)[(bar//4+i)%8]
                place(at+i*.5+rand(-.011,.011),felt(chord[idx]+(12 if i%4==2 else 0),1.34),dyn*rand(.081,.17),.43)
        if not force and not tense:
            # The depot never reaches the answer. Dawn finally exposes all eight bars.
            fragment=bar%8
            phrase=LINE[fragment]
            if k=='depot': phrase=LINE[0][:1+bar//6] if bar%4==0 else []
            if k=='explore' and (fragment>3 or bar<4): phrase=[]
            if k=='ending' and bar<8: phrase=LINE[0][:2] if bar in (1,5) else []
            if k=='credits' and fragment in (2,5): phrase=[]
            for offset,note,hold in phrase:
                if bright and code in 'mhsl' and note in (58,65,72): note+=1
                place(at+offset,felt(note,hold*BEAT+1.71),.67*dyn,-.18)
                if bright and 12<=bar<24:
                    place(at+offset+.044,bowed(note-12,hold*BEAT+.58),.41*dyn,.21)
        if tense or k=='depot':
            if bar%2==1:
                f=hz((74 if k=='forest' else 62)+[0,1,7,-5][bar//2%4])
                place(at+rand(.47,2.45),hit(f,.88,'bell')[::-1].copy(),dyn*.21,rand(-.68,.68))
            if k=='suspense' or (k=='forest' and bar%4==3):
                for i in (0,.36,2.49):
                    place(at+i,thump(55,.44),dyn*(.52 if not i else .32))
            if k=='forest':
                place(at,bowed(chord[2]+13,3.74),dyn*.108,.51)
        if force:
            # Locomotive rhythm, recut in 3+3+2 for pursuit. Persist at half-time for the first boss.
            stops=bar%8==7
            grid=16 if force in (2,4) else 8
            for i in range(grid):
                if (stops and i>=grid*.71) or (force==1 and i in (2,5)): continue
                accent=i%8 in (0,3,6)
                note=bass+[0,12,7,0,12,7,0,10][i%8]
                place(at+i*4/grid,pulse(note,BEAT*3.45/grid),dyn*(.68 if accent else .34),-.21 if i%2 else .19)
                if accent or force==4:
                    place(at+i*4/grid,hit(rand(616,697),.026,'wood'),dyn*(.28 if accent else .11),.48)
            pattern={1:[0,1.5,2.75],2:[0,.75,1.5,2,2.75,3.5],3:[0,.36,2.5],4:[0,.75,1,1.5,2,2.75,3.5]}[force]
            for off in pattern:
                if stops and off>2.5: continue
                place(at+off,thump(rand(46,55),.63),1.45*dyn)
                place(at+off,hit(rand(83,122),.119,'skin'),.84*dyn,.11)
            for off in (1.,3.):
                place(at+off,noise(.35,170,5600)*np.exp(-t(.35)*13)*env(.35,.003,.041),dyn*.43,-.23)
            if force>=3 or bar%4 in (0,3):
                for offset,note,hold in LINE[0 if bar%4==0 else 1][:3 if force!=3 else 1]:
                    place(at+offset,bowed(note-12,hold*BEAT,True),.68*dyn,-.29)
            if bar%4==3:
                place(at+2,noise(1.875,381,5210)*env(1.875,1.8,.03)**3,.34*dyn,.2)
    for side in (0,1):
        ir=impulse('depot',side)
        dry=y[:,side].copy()
        wet=sig.oaconvolve(dry,ir)
        if loop: wet[:len(ir)-1]+=wet[len(y):]
        y[:,side]+=filt(wet[:len(y)],137,6300)*(.31 if force else .48)
    if not loop: y*=env(duration,2.42,12.7)[:,None]
    return y

if __name__=='__main__':
    if len(sys.argv)>1:
        for key in list(TAKES):
            if key.split('.')[1] not in sys.argv[1:]: TAKES.pop(key)
    publish('music',score,CAPTIONS)

