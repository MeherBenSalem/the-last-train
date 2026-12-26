"""Local actors and sentence direction. No network or text service calls."""
import re
from dsp import *
import sherpa_onnx as sherpa

HERE=Path(__file__).resolve().parent
MODEL=HERE/'.venv'/'kokoro-multi-lang-v1_0'
ROLES={'Dispatch':(3,'af_heart'), 'Yardmaster':(16,'am_michael'),
       'Flight recorder':(13,'am_eric'), 'Checkpoint':(5,'af_kore'), 'Guard':(16,'am_michael'), 'Operator':(3,'af_heart')}

@lru_cache(None)
def engine():
    def path(name): return str(MODEL/name)
    # The supplied dictionary omits some inflections. Extend it locally for this script.
    base=MODEL/'lexicon-us-en.txt'
    lex=base.read_text(encoding='utf-8')
    lookup=dict(row.split(maxsplit=1) for row in lex.splitlines() if len(row.split())>=2)
    extras={'headlamps':'h \u02C8 \u025B d l \u02CC \u00E6 m p s'}
    for word in "battery's breaker's cans car's door's floodlights fuel's gate's generator's gets kettle's lever's line's minutes name's nobody's one's pressure's repeats somebody's that's tower's track's wants what's wren's".split():
        stem=word[:-1].rstrip("'")
        suffix=' s' if lookup[stem].split()[-1] in ('p','t','k','f') else ' z'
        extras[word]=lookup[stem]+suffix
    extras['aborted']=lookup['abort']+' \u026A d'
    extras['restored']=lookup['restore']+' d'
    custom=MODEL/'script-lexicon.txt'
    custom.write_text(lex+'\n'+'\n'.join(k+' '+v for k,v in extras.items() if k not in lookup)+'\n',encoding='utf-8')
    config=sherpa.OfflineTtsKokoroModelConfig(
        model=path('model.onnx'), voices=path('voices.bin'), tokens=path('tokens.txt'),
        lexicon=str(custom),lang='en')
    return sherpa.OfflineTts(sherpa.OfflineTtsConfig(
        model=sherpa.OfflineTtsModelConfig(kokoro=config,num_threads=2,provider='cpu')))

def phrase(text,sid,speed):
    text=text.replace('favour','favor').replace('kerb','curb').replace('plough','plow')
    a=engine().generate(text,sid=sid,speed=speed)
    v=np.asarray(a.samples,dtype='f')
    voiced=np.flatnonzero(abs(v)>.005)
    if not len(voiced): raise RuntimeError('No speech for '+text)
    v=v[max(0,voiced[0]-1080):voiced[-1]+1540]
    return unit(sig.resample_poly(v,SR,a.sample_rate))

def direction(line):
    mood=line['mood']
    if re.search('panic|desperate',mood): speed,pause=1.18,.089
    elif re.search('urgent|command',mood): speed,pause=1.09,.147
    elif re.search('shaken|terrified|afraid|strained|nervous',mood): speed,pause=1.02,.31
    elif re.search('tired|quiet|exhausted|grim',mood): speed,pause=.93,.34
    else: speed,pause=1,.24
    if line['speaker']=='Yardmaster': speed*=.97
    return speed,pause

# Intentional hesitations after clauses and the repeated words of the mimic.
GAPS={'ch1_hello':[.22,.37,.28,.56,.39], 'ch2_secret':[.24,.46,.32,.46,.77],
      'ch5_walk':[.31,.43,.53,.82,.61], 'ch5_silence':[.38,.54,.71,.44],
      'ch6_truth':[.49,.75,.4,.68,.32], 'ch7_sunrise':[.48,.63,.64],
      'ch7_farewell':[.36,.6,.5,.36], 'ch3_mimic':[.68,.083,.68,.58],
      'ch7_tunnel':[.3,.6,.12,.43,.19]}

# Per-sentence retakes, preserving the script and cast.
RETAKES={
    ('ch4_checkpoint',2):(.84,'Lockdown, is in effect.'),
    ('any_resupply',1):(.84,'Try the locker in the living car.'),
    ('ch7_farewell',0):(.86,'This is, Wren. At Summit Relay.'),
    ('ch2_route_hint',0):(.81,'Your call at that console.'),
}

def perform(line):
    key=line['id']
    speaker=line['speaker']
    sid,voice=ROLES.get(speaker,ROLES['Dispatch'])
    speed,pause=direction(line)
    phrases=re.split(r'(?<=[.!?])\s+',line['text'].strip())
    parts=[]
    for i,text in enumerate(phrases):
        if i:
            gaps=GAPS.get(key,[])
            parts.append(zero(gaps[i-1] if i<=len(gaps) else (.32 if speaker=='Checkpoint' else pause*rand(.84,1.17))))
        pace=speed*rand(.98,1.025)
        if key=='ch3_mimic':
            pace=[.84,.985,.84,.985,.87][i]
        actor=16 if key=='ch7_tunnel' and i in (2,3,5) else sid
        if speaker=='Checkpoint': pace=.96
        pace,reading=RETAKES.get((key,i),(pace,text))
        x=phrase(reading,actor,pace)
        if speaker=='Checkpoint':
            # Stable PA cadence, short metal reflections and a faint 50 Hz modulation.
            x*=.94+.06*osc(50,len(x)/SR)
            add(x,.027,filt(x,420,2400),.14)
        if speaker=='Unknown':
            factor=[.93,1.03,.93,1.03,.87][i] if key=='ch3_mimic' else .97
            x=sig.resample_poly(x,1000,round(factor*1000))
            if key in ('ch5_horde','ch7_tunnel'):
                other=phrase(text,16 if actor==3 else 3,pace)
                other=sig.resample(other,len(x)).astype('f')
                length=len(x)+n(.18)
                crowd=zero(length/SR)
                add(crowd,0,x)
                for j in range(6 if key=='ch5_horde' else 2):
                    layer=sig.resample_poly(other if j%2==0 else x,100,round(rand(95,106)))
                    add(crowd,.026+j*.016,layer,.205 if j==0 else .09)
                x=crowd
                voice='af_heart + am_michael'
            else:
                add(x,.061,filt(x,1200,3600),.23)
        parts.append(x*env(len(x)/SR,.012,.029))
    return np.concatenate(parts),voice

