"""Opt-in local Simple Voice Chat discovery test using the project's game-slot runner."""
import hashlib
from pathlib import Path
import shutil
import subprocess
import sys

ROOT=Path(__file__).resolve().parents[2]
HERE=Path(__file__).resolve().parent
name='voicechat-neoforge-1.21.1-2.6.28.jar'
jar=HERE/'.cache'/name
if not jar.exists():
    sys.exit('Place the official Modrinth Maven artifact maven.modrinth:simple-voice-chat:neoforge-1.21.1-2.6.28 at '+str(jar))
if hashlib.sha256(jar.read_bytes()).hexdigest()!='319791595a51cc2d2b228cf7990532e563b364aae6536d8252399538924057ba':
    sys.exit('Unexpected local voice chat artifact')
base=ROOT/'run/test/audio_voicechat'
copies=[]
try:
    for side in ('server','client1'):
        dest=base/side/'mods'/name
        dest.parent.mkdir(parents=True,exist_ok=True)
        # A run that was cut off leaves its copy behind. Anything else in that place is not ours.
        if dest.exists() and dest.read_bytes()!=jar.read_bytes(): raise FileExistsError(dest)
        shutil.copyfile(jar,dest)
        copies.append(dest)
        cfg=base/side/'config/voicechat'
        cfg.mkdir(parents=True,exist_ok=True)
        if side=='server':
            (cfg/'voicechat-server.properties').write_text('bind_address=127.0.0.1\nport=24597\nvoice_host=127.0.0.1:24597\n')
        else:
            (cfg/'voicechat-client.properties').write_text('microphone_muted=true\ndisabled=true\n')
    subprocess.run([sys.executable,'tools/play_test.py','audio_voicechat','--roles','audio','--keep-world',
                    '--timeout','125','--jvm=-Dlasttrain.scenario=audio','--jvm=-Dlasttrain.audio.cycles=1'],cwd=ROOT,check=True)
    subprocess.run([sys.executable,'-B','tools/audio/check_play.py','--voicechat'],cwd=ROOT,check=True)
finally:
    for dest in copies: dest.unlink(missing_ok=True)
