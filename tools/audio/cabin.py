"""Alternate perspective on the same loop clock, with high frequencies absorbed by the walls."""
from dsp import *
from catalog import CABIN
def main():
    registry=load(ASSETS/'sounds.json')
    lang=load(LANG)
    for name in CABIN:
        key='train.cab_'+name
        base='train.'+name
        y,sr=sf.read(SOUNDS/('train/'+name+'.ogg'),dtype='float32')
        # Circular extension keeps both the IIR memory and the early reflections continuous.
        x=filt(np.r_[y[-SR:],y],39,740 if name!='horn_loop' else 1380,3)[SR:]
        x=roomed(x,'cab',.23,True)
        dest='train/cab_'+name
        encode(SOUNDS/(dest+'.ogg'),x,key)
        label='subtitles.lasttrain.'+key
        registry[key]=dict(subtitle=label,sounds=[dict(name='lasttrain:'+dest)])
        lang[label]=lang[registry[base]['subtitle']]
    save(ASSETS/'sounds.json',registry)
    save(LANG,lang)
if __name__=='__main__': main()
