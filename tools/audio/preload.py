"""Marks the sounds whose first use must not wait for loading: voices, weapons and the player's own sounds. Run after a change to sounds.json.

The game decodes a sound when it is first needed. In the four-player test one player heard the first radio line 0.5 s after the others for that
reason. Streamed files (over 8 s) cannot be loaded in advance.
"""
import json
from pathlib import Path

FILE=Path(__file__).resolve().parents[2]/'src/main/resources/assets/lasttrain/sounds.json'
FAMILIES=('radio.vo.','weapon.','wpn.','player.')

def files(data):
    """The files to load in advance. Several ids can share a file, so this goes by file."""
    return {source['name'] for key,entry in data.items() if key.startswith(FAMILIES) for source in entry['sounds'] if not source.get('stream')}

if __name__=='__main__':
    data=json.loads(FILE.read_text('utf8'))
    due=files(data)
    for entry in data.values():
        for source in entry['sounds']:
            source.pop('preload',None)
            if source['name'] in due: source['preload']=True
    FILE.write_text(json.dumps(data,indent=2,ensure_ascii=False)+'\n','utf8',newline='\n')
    print(len(due),'files are loaded in advance')
