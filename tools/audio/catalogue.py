"""Refresh the event catalogue in docs/AUDIO.md from the shipped Vorbis headers."""
from dsp import *
from compat import *
from collections import defaultdict

def main():
    path=ROOT/'docs/AUDIO.md'
    header=path.read_text(encoding='utf-8').split('<!-- BEGIN REGISTRY -->')[0].rstrip()
    r=load(ASSETS/'sounds.json')
    alias=defaultdict(list)
    for name,base in ALIASES.items():
        alias[base].append(name)
    names={name for group in alias.values() for name in group}
    rows=[]
    for key,entry in r.items():
        if key in names: continue
        files=[sf.info(SOUNDS/(s['name'][10:]+'.ogg')) for s in entry['sounds']]
        times=[f.duration for f in files]
        length=f'{min(times):.2f}' if min(times)==max(times) else f'{min(times):.2f}–{max(times):.2f}'
        kind='Loop' if key in LOOPS else 'Once'
        if any(s.get('stream') for s in entry['sounds']): kind+=' · stream'
        speaker='stereo' if files[0].channels==2 else 'mono'
        others=', '.join(chr(96)+v+chr(96) for v in alias.get(key,[]))
        rows.append(f'| {chr(96)}{key}{chr(96)} | {others} | {len(files)} | {length} | {speaker} | {kind} |')
    table=['<!-- BEGIN REGISTRY -->','', '## Complete event index','',
        'Durations are in seconds. Alternate names use the same takes and have their own subtitle keys. A stream flag on a family means at least one take streams.','',
        '| Event | Alternate name | Takes | Seconds | Channels | Playback |','|---|---|---:|---:|---|---|',*rows]
    path.write_text(header+'\n\n'+'\n'.join(table)+'\n',encoding='utf-8')

if __name__=='__main__': main()

