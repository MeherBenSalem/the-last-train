"""Offline 44.1 kHz synthesis, room models and Vorbis mastering."""
import os
for k in ('OPENBLAS_NUM_THREADS','MKL_NUM_THREADS','OMP_NUM_THREADS'):
    os.environ[k]='1'
import json, zlib, io, time
from functools import lru_cache
import numpy as np
import scipy.signal as sig
import soundfile as sf
from catalog import *

SR=44100
TAU=2*np.pi
rng=np.random.default_rng(0)
def seed(name):
    rng.bit_generator.state=np.random.default_rng(zlib.crc32(name.encode())).bit_generator.state

def rand(a=0,b=1):
    return rng.uniform(a,b)

def n(d):
    return round(d*SR)

def t(d):
    return np.arange(n(d),dtype=np.float32)/SR

def zero(d):
    return np.zeros(n(d),np.float32)

def unit(x):
    return x/(np.sqrt(np.mean(x*x))+1e-8)

def curve(x,*v):
    return np.interp(x,v[::2],v[1::2]).astype('f')

def drift(d,rate=5):
    c=max(3,round(d*rate))
    return np.interp(t(d),np.linspace(0,d,c),rng.standard_normal(c)).astype('f')

def env(d,a=.01,r=.08):
    x=t(d)
    return np.minimum(np.minimum(x/a,(d-x)/r),1).clip(0,1)

def phase(f,d=None):
    if np.isscalar(f):
        return t(d)*f
    return (np.cumsum(f,dtype='d')/SR%1).astype('f')

def osc(f,d=None):
    return np.sin(TAU*phase(f,d))

def filt(x,l=0,h=0,order=2):
    if l and h:
        pars=([l,h],'bandpass')
    elif l:
        pars=(l,'highpass')
    else:
        pars=(h,'lowpass')
    return sig.sosfilt(sig.butter(order,*pars,fs=SR,output='sos'),x,axis=0).astype('f')

def noise(d,l=0,h=0):
    x=rng.standard_normal(n(d),dtype='f')
    return unit(filt(x,l,h)) if l or h else x

def ring(x,f,q):
    return unit(sig.lfilter(*sig.iirpeak(f,q,fs=SR),x).astype('f'))

def add(x,at,y,g=1):
    i=n(at)
    if i<0:
        y=y[-i:]
        i=0
    m=min(len(y),len(x)-i)
    if m>0:
        x[i:i+m]+=y[:m]*g
    return x

def guide(excitation,f,feedback=.94,damping=.26):
    """Circulating delay with a lossy one-pole reflection at the termination."""
    delay=max(4,round(SR/f))
    # Block recursion by repeated reflections, reducing HF at each pass.
    x=excitation.copy()
    reflection=excitation.copy()
    for j in range(1,min(int(-5/np.log(feedback)),len(x)//delay+1)):
        reflection=reflection[:-delay]
        reflection=reflection*(1-damping)+np.roll(reflection,1)*damping
        x[j*delay:]+=reflection*feedback**j
    return unit(x)

def hit(f=200,decay=.11,material='iron',d=None):
    """Excite modes from a short contact burst. Decay is the first mode's time constant."""
    ratios={'iron':[1,1.48,2.35,3.89,5.46,7.98,10.3],'glass':[1,2.07,2.81,4.15,6.8],
            'wood':[1,1.91,3.31,4.96],'skin':[1,1.58,2.09,2.61],'bell':[1,1.19,1.51,2.02,2.73,4.17,5.44]}[material]
    d=d or min(4,decay*5+.03)
    x=t(d)
    y=zero(d)
    hard=material not in ('skin','wood')
    for j,m in enumerate(ratios):
        freq=f*m*rand(.989,1.011)
        if freq>15500: break
        y+=np.sin(TAU*freq*x+rand(-.4,.4))*np.exp(-x*(1+.31*j)/decay)/(1+j*.4)
    y+=noise(d,100,11000 if hard else 1600)*np.exp(-x/(.003 if hard else .012))*.65
    return y*env(d,.0004,.01)

def thump(f=65,d=.52):
    x=t(d)
    return (osc(f*(1+1.7*np.exp(-x*50)))+.43*noise(d,40,f*3))*np.exp(-x*6/d)*env(d,.002,.02)

def spray(d,count,l,h,length=.012):
    y=zero(d)
    for _ in range(count):
        dur=rand(.45,1.9)*length
        add(y,rand(0,d),np.exp(-t(dur)*5/dur)*noise(dur)*env(dur,.0004,.001),rand(.08,1))
    return filt(y,l,h)

SPACES={'tunnel':(2.9,4200,[.045,.099,.148,.215,.297]),'depot':(1.85,6100,[.023,.042,.061,.12]),
        'cab':(.46,8500,[.004,.009,.017,.028]),'forest':(1.18,3100,[.036,.077,.115,.169]),
        'valley':(3.4,3400,[.118,.237,.392,.61])}

@lru_cache(None)
def impulse(room,side=0):
    local=np.random.default_rng(zlib.crc32((room+str(side)).encode()))
    d,h,early=SPACES[room]
    x=t(d)
    tail=local.standard_normal(len(x),dtype='f')*np.exp(-x*7/d)*np.clip((x-early[0])/.05,0,1)
    tail=filt(tail,65,h)
    tail/=np.linalg.norm(tail)
    for j,e in enumerate(early):
        tail[n(e*local.uniform(.94,1.06))]+=(-1)**j*.81/(1+j*.4)
    return tail

def roomed(y,room='cab',wet=.22,loop=False):
    ir=impulse(room)
    m=len(y)
    if loop:
        prefix=np.resize(y[::-1],len(ir))[::-1]
        y=np.r_[prefix,y]
    else:
        y=np.pad(y,(0,min(len(ir),n(.52*m/SR+.14))))
    z=sig.oaconvolve(y,ir)[:len(y)]
    z=y+wet*z
    return z[-m:] if loop else z

def cross(y,d):
    """Fold an actual overrun from the renderer back over the head."""
    m=n(d)
    k=len(y)-m
    assert 0<k<m
    a=np.linspace(0,1,k,dtype='f')
    a=(a*a*(3-2*a)).reshape((-1,)+(1,)*(y.ndim-1))
    z=y[:m].copy()
    z[:k]=y[m:]*(1-a)+y[:k]*a
    return z

def loud(y):
    """RMS of 100 ms blocks gated to 20 dB below the most energetic block."""
    block=min(len(y),4410)
    v=y[:len(y)//block*block].reshape((len(y)//block,-1))
    power=np.mean(v*v,axis=1)
    return 10*np.log10(1e-12+np.mean(power[power>=power.max()*.01]))

def master(y,key):
    loop=key in LOOPS
    if loop:
        pre=min(22050,len(y))
        y=filt(np.concatenate((y[-pre:],y)),29,18500)[pre:]
    else:
        y=filt(y,29,18500)
        y*=env(len(y)/SR,.001,min(.11,len(y)/SR*.16)).reshape((-1,)+(1,)*(y.ndim-1))
    y=unit(y)
    power=np.mean(y*y,axis=1) if y.ndim==2 else y*y
    # Symmetric detector, with a common gain computer for the stereo pair.
    from scipy.ndimage import uniform_filter1d
    envelope=.56+uniform_filter1d(power,2205,mode='wrap' if loop else 'reflect').clip(0)
    y/=envelope.reshape((-1,)+(1,)*(y.ndim-1))**.21
    for _ in range(2):
        y*=10**((target(key)-loud(y))/20)
        y=.71*np.tanh(y/.71)
    if loop:
        # Ease the last few samples toward a shared value before transform coding.
        center=(y[0]+y[-1])/2
        a=np.linspace(0,1,45,dtype='f').reshape((-1,)+(1,)*(y.ndim-1))
        y[:45]=center*(1-a)+y[:45]*a
        y[-45:]=center*a+y[-45:]*(1-a)
    return y

def encode(path,y,key):
    path.parent.mkdir(exist_ok=True,parents=True)
    y=master(y,key)
    for _ in range(4):
        buf=io.BytesIO()
        with sf.SoundFile(buf,'w',SR,channels(key),format='OGG',subtype='VORBIS',compression_level=.60) as writer:
            for start in range(0,len(y),16384):
                writer.write(y[start:start+16384])
        buf.seek(0)
        decoded,_=sf.read(buf,dtype='float32')
        pk=float(np.max(np.abs(decoded)))
        if pk<.883:
            for attempt in range(5):
                try:
                    path.write_bytes(buf.getvalue())
                    return
                except PermissionError:
                    if attempt==4: raise
                    time.sleep(.15*(attempt+1))
        y*=.83/pk
    raise ValueError(path)

def load(path):
    return json.loads(path.read_text(encoding='utf-8-sig')) if path.exists() else {}

def save(path,obj):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(obj,ensure_ascii=False,indent=2,sort_keys=True)+'\n',encoding='utf8')

def publish(group,render,captions):
    registry=load(ASSETS/'sounds.json')
    lang=load(LANG)
    for key,count in TAKES.items():
        if not key.startswith(group+'.'): continue
        entry={'subtitle':'subtitles.lasttrain.'+key,'sounds':[]}
        name=key.split('.')[1]
        for j in range(count):
            rel=key.replace('.','/')+(f'_{j+1}' if count>1 else '')
            seed(rel)
            y=render(group,name,j)
            assert (1 if y.ndim==1 else y.shape[1])==channels(key)
            encode(SOUNDS/(rel+'.ogg'),y,key)
            sound={'name':'lasttrain:'+rel}
            if len(y)>8*SR:
                sound['stream']=True
            entry['sounds'].append(sound)
        lang[entry['subtitle']]=captions[key]
        registry[key]=entry
        print(key,count,flush=True)
    save(LANG,lang)
    save(ASSETS/'sounds.json',registry)

