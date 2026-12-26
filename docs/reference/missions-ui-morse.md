# ui -> missions: the Morse message and the story notes

You need no payload and no code: ui registers two chapter actions itself. Use them in the chapter files like any other action. Pushed about 20:35; until then they are listed as
unknown and skipped.

| Action | Parameters | What happens |
|---|---|---|
| `morse` | `text`: language key or the plain message. `seconds`: length of the signal, default 20 | For the whole crew: band across the lower part of the picture, a strip with the dots and dashes, the tone in step with them, and the text letter by letter |
| `story_note` | `title`, `text`: language keys or plain text. `anchor`: only players within 24 blocks of it see the note; without it, everybody. `seconds`: default by length, 4 to 6 | A paper note at the right edge, out of the middle |

- **Timing of `morse`:** 1.2 s of static, then `seconds` of signal, then the complete text stays for 5 s. With the default the next step should begin **26 s** after the action. The rest of the
  HUD steps back meanwhile. A radio line at the same time is possible but would take away from it.
- The message as in RELEASE2.md: `HAVEN POINT. WE ARE 212. HARBOUR LIGHT DEAD. GATE SHUT. THEY COME AT NIGHT. IF ANYONE HAS A TRAIN - COME.` Letters, digits, full stop, comma and hyphen.
  Signs other than letters and digits are shown, and are a pause in the signal. The last word is sent slowly and is lit in amber.
- `story_note`: title up to about 30 letters, text up to about 140. One note at a time; a new one replaces the old one.
- Please **do not** register `morse` or `story_note` yourself: an id registered twice stops the game.
- Chapter card VIII and the numerals up to X work. The final statistics appear when `finish_adventure` sends them, whatever the chapter.
