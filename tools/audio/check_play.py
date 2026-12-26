"""Read the actual game test logs. Run from the private copy after tools/play_test.py audio --roles audio."""
from pathlib import Path
import re,sys
root=Path(__file__).resolve().parents[2]
base=root/'run/test'/('audio_voicechat' if '--voicechat' in sys.argv else 'audio')
server=(base/'server.out').read_text('utf8',errors='replace')
import statistics
def timing(log,name):
    ticks=[int(t)/1000 for t in re.findall(r'AUDIO tickUs=(\d+)',log)]
    assert ticks,name
    p95=statistics.quantiles(ticks,n=100)[94]
    print(f'{name} {len(ticks)} ticks, mean {statistics.mean(ticks):.2f} ms, p95 {p95:.2f} ms, peak {max(ticks):.2f} ms')
    assert statistics.mean(ticks)<50 and p95<50
def check(client):
    assert 'SCENARIO finished audio' in server
    for log in (client,server):
        problems=[line for line in log.splitlines() if re.search(r'Missing sound for event: lasttrain:|Missing sound:|Unable to play (unknown|empty) soundEvent|Failed to create new sound handle|Unable to play sound|Unable to load sound|lasttrain:.*does not exist',line,re.I)]
        assert not problems,problems[:12]
    assert re.search('AUDIO registry=[1-9][0-9]+ missing=0',client)
    rows=re.findall(r'AUDIO train=(\w+) layers=(\d+) shots=(\d+) score=(\w+) line=(\S+) Sounds: (\d+)/(\d+) \+ (\d+)/(\d+)',client)
    assert rows,'No OpenAL metrics'
    assert max(int(r[1]) for r in rows)>3
    assert all(int(a)<=18 and int(b)<=18 and int(c)<=int(d) and int(e)<=int(f) for _,a,b,_,_,c,d,e,f in rows)
    assert {'explore','combat','boss_1'}<={r[3] for r in rows}
    assert any(r[4]=='ch6_run' for r in rows)
    cycles=[]
    playing=False
    for row in rows:
        if row[0]=='true': playing=True
        elif playing and row[1]=='0' and row[2]=='0' and row[7]=='0':
            cycles.append((int(row[5]),int(row[7])))
            playing=False
    want=int(re.search('SCENARIO finished audio after (\\d+)',server).group(1))
    assert len(cycles)==want,(cycles,want)
    tracked=re.findall(r'AUDIO train=(\w+).*?activeMod=(\d+)',client)
    assert tracked and max(int(x) for _,x in tracked)>0, 'No real Last Train channels started'
    released=0
    playing=False
    for aboard,count in tracked:
        if aboard=='true': playing=True
        elif playing and count=='0':
            released+=1
            playing=False
    assert released==want, f'Last Train OpenAL cleanup failed: {released}/{want}'
    print('All Last Train sources released in',released,'cycles')
    print('PASS: registry, voice, three states, repeated teardown, channel limits')
    print('observations',len(rows),'peak layers',max(int(r[1]) for r in rows),'peak shots',max(int(r[2]) for r in rows))
    print('peak OpenAL static and streaming',max(int(r[5]) for r in rows),max(int(r[7]) for r in rows))
    print('OpenAL sources after train removal (includes vanilla):',cycles)
    assert 'AUDIO playing radio.vo.ch1_hello' not in client,'A partial transmission restarted'
    starts=[int(t) for t in re.findall(r'AUDIO playing radio.vo.ch6_run ms=(\d+)',client)]
    assert len(starts)==want,starts
    return starts

timing(server,'server')
sent=[int(t) for t in re.findall(r'AUDIO send ch6_run ms=(\d+)',server)]
starts=[]
for path in sorted(base.glob('client*.out')):
    client=path.read_text('utf8',errors='replace')
    timing(client,path.stem)
    starts.append(check(client))
    if '--voicechat' in sys.argv:
        assert all('Last Train registered Simple Voice Chat group radio filter' in log for log in [client,server])
assert starts
if '--four' in sys.argv: assert len(starts)==4
for i,times in enumerate(zip(*starts)):
    skew=max(times)-min(times)
    print('ride',i+1,'send to OpenAL (ms)',[t-sent[i] for t in times],'spread (ms)',skew)
    assert skew<=150,skew
