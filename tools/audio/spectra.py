"""Generate the local review contact sheet from shipped Oggs."""
from dsp import *
from PIL import Image,ImageDraw

ids="""train.engine_idle train.engine_low train.engine_mid train.engine_high train.engine_strain train.engine_damaged
train.horn_start train.horn_loop train.horn_end infected.alert runner.attack crawler.skitter crawler.hiss stalker.reveal
brute.roar colossus.roar colossus.step colossus.tunnel_scream weapon.pistol_fire weapon.shotgun_fire weapon.rifle_fire
weapon.mounted_fire weapon.bullet_whiz weapon.melee_hit_metal""".split()
sounds=load(ASSETS/'sounds.json')
page=Image.new('RGB',(1200,((len(ids)+3)//4)*182))
draw=ImageDraw.Draw(page)
for i,key in enumerate(ids):
    p=sounds[key]['sounds'][0]['name'].split(':')[1]
    y,sr=sf.read(SOUNDS/(p+'.ogg'),dtype='float32')
    f,x,a=sig.stft(y,sr,nperseg=2048,noverlap=1792)
    m=np.abs(a)
    rows=np.round(np.geomspace(655,2,155)).astype(int)
    b=np.clip(1+20*np.log10(m[rows]/m.max()+1e-6)/72,0,1)
    rgb=np.stack((b**1.1,np.maximum(0,b-.34)*1.4,b**.62),2)
    x,y0=(i%4)*300,(i//4)*182
    page.paste(Image.fromarray(np.uint8(rgb*255)).resize((294,155)),(x,y0+20))
    draw.text((x+4,y0+3),f'{key}  {len(y)/sr:.2f}s',fill='white')
page.save(Path(__file__).with_name('spectra.png'))

