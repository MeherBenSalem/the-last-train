"""Offline Kokoro cast, channel simulation, registration and subtitles."""
from pathlib import Path
import sys, os, re
HERE=Path(__file__).resolve().parent
local=HERE/'.venv'/('Scripts/python.exe' if os.name=='nt' else 'bin/python')
if local.exists() and Path(sys.prefix).resolve()!=local.parents[1].resolve():
    import subprocess
    sys.exit(subprocess.call([str(local),'-B',__file__,*sys.argv[1:]]))
from performance import perform
from dsp import *
from scipy.ndimage import uniform_filter1d

PROOF=[
    dict(id='test_depot',speaker='Dispatch',text='Depot crew. Bring the battery to the engine room.',mood='calm',degradation=.04),
    dict(id='test_perimeter',speaker='Guard',text='Hold the gate! Something just crossed the tracks.',mood='urgent',degradation=.5),
    dict(id='test_valley',speaker='Operator',text='I can still see your lights. Keep moving.',mood='afraid',degradation=.93)]
def render(line):
    seed('vo/'+line['id'])
    y,voice=perform(line)
    deg=float(line['degradation'])
    if not 0<=deg<=1: raise ValueError('degradation: '+line['id'])
    y=np.pad(y,(n(.103),n(.153))).astype('f')
    d=len(y)/SR
    y=unit(filt(y,213+deg*88,4900-1130*deg,4))
    detector=np.sqrt(np.maximum(0,uniform_filter1d(y*y,1764)))
    y=np.tanh(y/(.53+.53*detector)*(.82+.43*deg))
    y+=np.roll(y,n(.018))*(.026+.051*deg)
    # Short, partial RF losses. Keep a floor under the speech for gameplay instructions.
    mask=np.ones(len(y),'f')
    for _ in range(round(d*deg*2.3)):
        at=rand(.1,d-.12)
        dur=rand(.014,.035+.078*deg)
        add(mask,at,env(dur,.006,.008),-rand(.21,.84)*deg)
    carrier=noise(d,670,5140)*(.009+.028*deg)*(.87+.11*drift(d,24))
    carrier+=spray(d,round(9*d*(deg+.1)),1010,7500,.009)*(.043+deg*.17)
    for a in (0,d-.094):
        add(carrier,a,noise(.083,570,4710)*env(.083,.004,.062),.15)
    z=filt(y*mask.clip(.51,1)+carrier,222,4820,3)
    if line['id']=='ch5_bridge' and line['speaker']=='Yardmaster':
        z=z[:n(d-.177)]
        z[-n(.046):]+=noise(.046,443,5800)*.42
    return z,voice

def main(proof):
    lines=PROOF if proof else load(SCRIPT)
    if not isinstance(lines,list) or not lines: raise ValueError('Expected a nonempty array')
    ids=set()
    for line in lines:
        key=line['id']
        if not re.fullmatch('[a-z0-9_]+(?:[.][a-z0-9_]+)*',key) or key in ids: raise ValueError(key)
        ids.add(key)
        for field in ('speaker','mood','text'):
            if not line[field].strip(): raise ValueError(key+' '+field)
    dest=HERE/'proof' if proof else SOUNDS/'radio/vo'
    registry={} if proof else load(ASSETS/'sounds.json')
    lang={} if proof else load(LANG)
    results=[]
    previous=load(HERE/'performances.json')
    selected=set(sys.argv[1:]) if not proof else set()
    for line in lines:
        key='radio.vo.'+line['id']
        subtitle='subtitles.lasttrain.'+key
        rel=line['id'].replace('.','/')
        file=dest/(rel+'.ogg')
        if selected and line['id'] not in selected:
            voice=previous[line['id']]['voice']
            z,_=sf.read(file,dtype='float32')
        else:
            z,voice=render(line)
            encode(file,z,key)
        entry={'name':'lasttrain:radio/vo/'+rel}
        if len(z)>SR*8: entry['stream']=True
        registry[key]={'subtitle':subtitle,'sounds':[entry]}
        lang[subtitle]=line['speaker']+': '+line['text']
        decoded,sr=sf.read(file,dtype='float32')
        assert sr==SR and decoded.ndim==1 and np.max(abs(decoded))<.8913 and abs(loud(decoded)-target(key))<3
        results.append(dict(**line,voice=voice,duration=round(len(decoded)/sr,3),peak_db=round(float(20*np.log10(np.max(abs(decoded)))),2)))
        print(key,voice,results[-1]['duration'],'s',flush=True)
    if proof:
        save(dest/'results.json',results)
    else:
        stale=[k for k in registry if k.startswith('radio.vo.') and k[9:] not in ids]
        for key in stale:
            registry.pop(key)
            lang.pop('subtitles.lasttrain.'+key,None)
            if re.fullmatch('[a-z0-9_.]+',key[9:]):
                file=dest/(key[9:].replace('.','/')+'.ogg')
                if file.resolve().is_relative_to(dest.resolve()): file.unlink(missing_ok=True)
        # All former chapter-specific names are normalized by play_radio.
        for alias in list(registry):
            if alias.startswith('radio.ch'):
                registry.pop(alias)
                lang.pop('subtitles.lasttrain.'+alias,None)
        save(ROOT/'src/main/resources/lasttrain/audio/durations.json',
             {v['id']:round(v['duration']*1000) for v in results})
        save(LANG,lang)
        save(ASSETS/'sounds.json',registry)
        save(HERE/'voice_cast.json',{v['speaker']:v['voice'] for v in results})
        save(HERE/'performances.json',{v['id']:{k:v[k] for k in ('duration','voice','peak_db')} for v in results})

if __name__=='__main__':
    main('--proof' in sys.argv)

