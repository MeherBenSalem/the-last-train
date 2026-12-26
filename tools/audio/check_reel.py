"""Compare decoded dialogue in the listening reel to the same cast in isolation."""
from recognize import HERE, ROOT, SCRIPT, asr, distance, load, n, np, re, sf, sig, words

def main():
    out=ROOT/'run/audio_reel'
    x,sr=sf.read(out/'03_dispatch.ogg',dtype='float32')
    x=x.mean(axis=1)
    script={line['id']:line['text'] for line in load(SCRIPT)}
    durations=load(HERE/'performances.json')
    baseline=load(HERE/'recognition.json')
    total=errors=changed=0
    cues=(out/'CUES.md').read_text(encoding='utf-8')
    lines=re.findall(r'/ ([0-9.]+) s local  radio\.vo\.(\w+)',cues)
    assert len(lines)==4
    for a,key in lines:
        y=x[n(float(a)):n(float(a)+durations[key]['duration'])]
        stream=asr.create_stream()
        stream.accept_waveform(16000,sig.resample_poly(y,16000,sr))
        asr.decode_stream(stream)
        ref=words(script[key])
        hyp=words(stream.result.text)
        count=distance(ref,hyp)
        different=distance(words(baseline[key]['hypothesis']),hyp)
        print(key,count,'edits in',len(ref),'words,',different,'changes from solo')
        total+=len(ref)
        errors+=count
        changed+=different
    print('Reel',errors,'edits over',total,'words')
    assert not changed,'Review changes to words in the presence of background sounds'

if __name__=='__main__': main()
