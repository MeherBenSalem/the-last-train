"""Read every decoded sample, check the public contract and summarize category levels."""
import preload
import time
start=time.perf_counter()
from collections import defaultdict
import re, sys
from dsp import *
from compat import ALIASES,SPECIAL

def verify():
    registry=load(ASSETS/'sounds.json')
    early=preload.files(registry)
    subtitles=load(LANG)
    expected=TAKES.copy()
    expected.update(dict.fromkeys(SPECIAL,1))
    expected.update(dict.fromkeys(('train.cab_'+name for name in CABIN),1))
    aliases=ALIASES.copy()
    if SCRIPT.is_file():
        for line in load(SCRIPT):
            expected['radio.vo.'+line['id']]=1
    errors=[]
    contract=ROOT/'docs/ASSETS.md'
    if contract.exists():
        section=contract.read_text(encoding='utf-8').split('## 7. Complete Audio')[-1].split('\n## ')[0]
        listed=set(re.findall(r'`((?:train|amb|env|mob|boss|wpn|item|player|ui|radio|music)\.[a-z0-9_.]+)`',section))
        for key in listed-registry.keys():
            if key.startswith('radio.ch') and 'radio.vo.'+key[6:] in registry: continue
            errors.append('missing ASSETS.md event '+key)
    for java in (ROOT/'src/main/java').rglob('*.java'):
        for key in re.findall(r'LTSounds\.get\(\s*"([a-z0-9_.]+)"\s*\)',java.read_text(encoding='utf-8')):
            if key not in registry: errors.append('missing Java event '+key)
    # Include literal sound arguments passed through per-team helpers and ternaries.
    # Suffixes built from species names are also covered by the catalog contract.
    packages=ROOT/'src/main/java/com/thelasttrain'
    literal=re.compile(r'"((?:train|upgrade|infected|tool|player|runner|stalker|crawler|brute|colossus|ambient|amb|env|weapon|wpn|mob|boss|item|ui|radio)\.[a-z0-9_]+)"')
    for group in ('combat','creatures','mechanical','upgrades','environment','worldgen','railway','interaction','ui'):
        for java in (packages/group).rglob('*.java'):
            for key in literal.findall(java.read_text(encoding='utf-8')):
                if key not in registry and not key.startswith('radio.ch'):
                    errors.append(f'unknown audio literal {key} in {java.name}')
    for key,base in aliases.items():
        if key not in registry or base not in registry or registry[key]['sounds']!=registry[base]['sounds']:
            errors.append('stale alternate name '+key)
    timings=load(ROOT/'src/main/resources/lasttrain/audio/durations.json')
    script={row['id']:row for row in load(SCRIPT)}
    def actions(obj):
        if isinstance(obj,list):
            for child in obj: actions(child)
        elif isinstance(obj,dict):
            kind=obj.get('action')
            if kind=='play_radio':
                line=re.sub(r'^radio\.(vo\.)?', '',obj.get('sound_id',''))
                if line not in script or 'radio.vo.'+line not in registry: errors.append('chapter line '+line)
            if kind=='set_music':
                state=obj.get('state','').removeprefix('music.')
                if 'music.'+state not in registry: errors.append('chapter score '+state)
            if kind=='play_sound' and obj.get('sound') not in registry: errors.append('chapter sound '+str(obj))
            for child in obj.values(): actions(child)
    for chapter in (ROOT/'src/main/resources/data/lasttrain/lasttrain/chapters').glob('*.json'):
        actions(load(chapter))
    for key in registry:
        if key.startswith('radio.ch') or (key.startswith('radio.vo.') and key[9:] not in script):
            errors.append('stale broadcast '+key)
    if set(timings)!=set(script): errors.append('radio duration index differs from script')
    levels=defaultdict(list)
    paths=set()
    total_time=0
    peak=seam=0
    for key in set(expected)-set(registry): errors.append('missing id '+key)
    for key,item in registry.items():
        if not re.fullmatch(r'[a-z][a-z0-9_]*(?:\.[a-z0-9_]+)+',key): errors.append('bad id '+key)
        label='subtitles.lasttrain.'+key
        if item.get('subtitle')!=label or not subtitles.get(label,'').strip(): errors.append('bad subtitle '+key)
        if key in aliases: continue
        takes=item.get('sounds',[])
        if len(takes)!=expected.get(key,1): errors.append('wrong take count '+key)
        for source in takes:
            path=source['name']
            if not re.fullmatch('lasttrain:[a-z0-9_/.-]+',path) or '..' in path:
                errors.append('bad path '+path)
                continue
            file=SOUNDS/(path[10:]+'.ogg')
            if file in paths: errors.append('reused '+path)
            paths.add(file)
            if not file.is_file():
                errors.append('missing '+path)
                continue
            try:
                with sf.SoundFile(file) as f:
                    if (f.format,f.subtype,f.samplerate,f.channels)!=('OGG','VORBIS',SR,channels(key)):
                        errors.append('format or channels '+path)
                    y=f.read(dtype='float32',always_2d=True)
            except Exception as e:
                errors.append(str(e))
                continue
            d=len(y)/SR
            total_time+=d
            if key.startswith('radio.vo.'):
                row=script.get(key[9:])
                if row and subtitles.get(label)!=row['speaker']+': '+row['text']: errors.append('stale text '+key)
                if abs(timings.get(key[9:],0)-1000*d)>1: errors.append('stale duration '+key)
            if d>8 and source.get('stream') is not True: errors.append('needs streaming '+path)
            if (source['name'] in early)!=(source.get('preload') is True): errors.append('run preload.py: '+key)
            if key.startswith('music.') and key in LOOPS and not 60<=d<=150: errors.append('loop duration '+path)
            if key=='music.ending' and d<90: errors.append('ending duration '+path)
            if d<.025 or not np.isfinite(y).all() or np.any(np.max(np.abs(y),axis=0)<.001):
                errors.append('silent, nonfinite or truncated '+path)
                continue
            pk=float(np.abs(y).max())
            peak=max(peak,pk)
            if pk>10**(-1/20): errors.append(f'peak {pk:.4f} {path}')
            level=loud(y)
            levels[key.split('.')[0] if not key.startswith('radio.vo.') else 'radio.vo'].append(level)
            if abs(level-target(key))>3.: errors.append(f'level {level:.1f} vs {target(key)} {path}')
            if key in LOOPS:
                jump=np.max(np.abs(y[0]-y[-1]))
                seam=max(seam,jump)
                edge=np.concatenate([y[:4410],y[-4410:]])
                typical=np.sqrt(np.mean(np.diff(edge,axis=0)**2))
                if jump>min(.035,.002+3*typical): errors.append(f'seam {jump:.5f} {path}')
                if np.max(np.abs(edge))<.0001: errors.append('silent seam '+path)
                if key.startswith('music.') or channels(key)==2:
                    blocks=y[:len(y)//SR*SR].reshape(len(y)//SR,-1)
                    if np.any(np.max(np.abs(blocks),axis=1)<.001): errors.append('silent second '+path)
    actual=set(SOUNDS.rglob('*.ogg'))
    for extra in actual-paths: errors.append('unregistered '+str(extra))
    size=sum(p.stat().st_size for p in actual)
    if size>=90_000_000: errors.append('over budget')
    for group,values in sorted(levels.items()):
        print(f'{group:12} {len(values):3} files   gated RMS {min(values):5.1f} to {max(values):5.1f} dBFS')
    print(f'{len(registry)} events ({len(aliases)} alternate names), {len(actual)} files, {len(LOOPS)} loop families, {total_time:.2f} s, {size/1e6:.2f} MB')
    print(f'Peak {20*np.log10(max(peak,1e-12)):.2f} dBFS, largest loop edge {seam:.6f}')
    print(*errors,sep='\n')
    print(f"{'FAIL' if errors else 'PASS'} / {len(errors)} errors / {time.perf_counter()-start:.2f} seconds")
    return int(bool(errors))

if __name__=='__main__': sys.exit(verify())

