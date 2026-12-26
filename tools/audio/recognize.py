"""Offline, greedy Zipformer transcript comparison. No script bias or prompts."""
from dsp import *
import re
import sherpa_onnx as sherpa
HERE=Path(__file__).resolve().parent
model=HERE/'.venv/sherpa-onnx-zipformer-small-en-2023-06-26'
def component(name):
    return str(next(model.glob(name+'*avg-1.onnx')))
asr=sherpa.OfflineRecognizer.from_transducer(
    encoder=component('encoder'),decoder=component('decoder'),joiner=component('joiner'),
    tokens=str(model/'tokens.txt'),num_threads=2,provider='cpu')

def words(text):
    return re.findall(r"[a-z0-9]+(?:'[a-z]+)?",text.lower().replace('’',"'"))

def distance(ref,hyp):
    row=list(range(len(hyp)+1))
    for i,a in enumerate(ref):
        prev,row=row,[i+1]
        for j,b in enumerate(hyp):
            row.append(min(row[-1]+1,prev[j+1]+1,prev[j]+(a!=b)))
    return row[-1]

def main():
    results={}
    for line in load(SCRIPT):
        key=line['id']
        y,sr=sf.read(SOUNDS/'radio/vo'/(key+'.ogg'),dtype='float32')
        stream=asr.create_stream()
        stream.accept_waveform(16000,sig.resample_poly(y,16000,sr))
        asr.decode_stream(stream)
        ref=words(line['text'])
        text=stream.result.text
        errors=distance(ref,words(text))
        results[key]=dict(words=len(ref),errors=errors,hypothesis=text)
        if errors: print(key,errors,'/',len(ref),text,flush=True)
    save(HERE/'recognition.json',results)
    errors=sum(v['errors'] for v in results.values())
    count=sum(v['words'] for v in results.values())
    print('Word error rate: %.2f%% (%d/%d)'%(100*errors/count,errors,count))
if __name__=='__main__': main()
