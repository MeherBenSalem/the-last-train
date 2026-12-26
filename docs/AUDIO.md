# The Last Train audio

**The mix has been checked by measurement and spectrogram inspection, not by ear.** The live test uses a dedicated server and one real bot client. Four-player listening, optional voice chat and reconnect timing still need human testing.

The bank contains 344 registered names for 285 distinct events, 599 Vorbis files and 82 looping files across 78 loop families. Every file is 44.1 kHz. The 17 wide ambience beds and 13 score cues are stereo. Everything else is mono, including the roof rain and window wind used by moving emitters.

## Listening reel

Run `python -B tools/audio/reel.py` for seven clips, a combined 177-second reel and a timecoded CUES.md in `run/audio_reel`. It uses decoded game Vorbis files, default sliders, 20 Hz layer envelopes, pitch ramps, equal-power RPM and wheel blends, closed-cab variants, distance rolloff and dialogue ducking. The drive is scripted and the stereo projection approximates speaker playback. These mixes omit OpenAL, hardware processing and other mods. No per-scene normalization was applied.

The four dialogue excerpts measured 12.7 to 13.4 dB above the combined beds on active speech blocks. The 10th-percentile margins ranged from 6.6 to 8.9 dB. Running `tools/audio/.venv/Scripts/python.exe -B tools/audio/check_reel.py` on the encoded dispatch mix produced the same words as the isolated files for all four lines, including the same five recognition edits over 97 words. The full reel peaked at -5.13 dBFS after encoding. An additional collision of 14 attacks and four heavy effects initially exceeded full scale by 0.25 dB. The effects bus and train one-shots now apply a square-root reduction above five simultaneous managed one-shots. The final stress scene requested 14 attacks, admitted 12 alongside six other effects and peaked at -2.97 dBFS across the ducked and unducked versions. This test does not bound every possible combination of coincident sources.

## Rights and sources

- The sound effects, creature calls, original compositions, performances, impulse responses and music instruments were built for this project in [effects.py](../tools/audio/effects.py), [dsp.py](../tools/audio/dsp.py), [compat.py](../tools/audio/compat.py) and [score.py](../tools/audio/score.py). They use generated waveforms, seeded noise and physical models. No recordings, samples, third-party music, external generators or sound libraries were used as audio sources. These project assets are intended for the game and its monetized video.
- The final script was rendered offline using [Kokoro-82M v1.0](https://huggingface.co/hexgrad/Kokoro-82M) and [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx/blob/master/LICENSE) 2.0.4. Both the model card and the LICENSE shipped with the [converted v1.0 model](https://k2-fsa.github.io/sherpa/onnx/tts/pretrained_models/kokoro.html) identify Apache 2.0, as does the engine source. These licences permit commercial use. The [stock voice weights](https://huggingface.co/hexgrad/Kokoro-82M/tree/main/voices) are part of the same model release. No speaker recordings or custom clones were supplied. Only the rendered Oggs ship in game resources.
- Wren uses af_heart (3), the Yardmaster uses am_michael (16) and the flight recorder uses am_eric (13). The automated Checkpoint voice uses af_kore (5) with rigid pacing and a metallic PA reflection. It replaced the eSpeak NG en+f3 test after the recognizer missed a warning. The original development proof clips use [eSpeak NG 1.52.0](https://github.com/espeak-ng/espeak-ng/tree/1.52.0), GPL v3 or later. The v1.1 Kokoro package was evaluated locally and lacked a male English preset.
- [Sentence direction](../tools/audio/performance.py) combines mood-dependent pace with hand-set gaps around the yard secret, bridge, grief, mimic and dawn beats. The forest mimic repeats Wren with fixed unequal phrase lengths and pitch offsets. The horde uses seven staggered voices. The tunnel trades phrases between father and daughter, with the other voice bleeding through. RF filtering, compression and bursts of static intensify as reception fails. A 51% minimum speech gain during dropouts protects directions. [Performances](../tools/audio/performances.json) records voices and measured clip lengths.
- Python 3.13, NumPy, SciPy, Python SoundFile 0.14.0 and libsndfile 1.2.2 render and encode the assets. Pillow produces the analysis image. External services receive no dialogue or audio.

## Integration

The source of truth for event registration is [sounds.json](../src/main/resources/assets/lasttrain/sounds.json). English subtitle keys live in [audio.json](../src/main/lang/audio.json). All alternate names from the section 7 asset list have their own subtitle keys. Only one name per sound should play at a time. The suggested buses are train machinery, ambience, dialogue, music and effects.

- Use the four engine beds in order from idle to high. Crossfade adjacent beds over roughly 350 ms with equal-power gains. Overlay strain and damage when needed. Crossfade wheel beds independently. Play a rail joint only for a distinct track feature. The diesel uses a jittered firing train, block modes, valve noise, manifold pressure and shaft harmonics. The horn uses four detuned, lossy waveguides. Overlap its start and loop by about 60 ms and release into the end. The single horn blast serves short button presses.
- The forest, tunnel, depot, valley and cab have separate synthetic early reflections and diffuse tails. Wide weather beds play globally. The mono versions `amb.rain_roof` and `amb.wind_window` can be attached to carriage emitters. Avoid doubling the same weather at full gain. Positional one-shots and alarms use mono emitters.
- Six vocal tracts vary pitch, jaw movement, fold irregularity, air leakage and resonant scale. The Stalker uses three quiet false cues in order of take number, a twig snap, a knock and a distant vowel call. Its neutral subtitle preserves the misdirection. Weapon reports layer a shock front, gas turbulence, chamber resonance, mechanical action and room reflections. Trigger reloads and shell sounds separately.
- Trigger loops from the playback engine. Minecraft's resource manifest sets streaming independently of looping. Files longer than eight seconds stream. Most loops fold a rendered overrun into the head. Score notes and reverb tails wrap on the conductor grid. A very short shared endpoint ramp reduces decoder edge differences.
- Keep radio intelligible by ducking music, engine and ambience during speech. The rendered radio lines include opening and closing noise. Additional static is optional during gaps.

## Playback API

- The audio team registers only `set_music`. Pass a `state` of exploration, suspense, combat, chase, boss or ending. The action also accepts an optional `stinger` of scare, reveal or success. The server director calls `AudioDirector.music(level, name)`, `AudioDirector.current(level)` and `AudioDirector.stinger(level, name)`. The ten score cue names and off are also accepted. No audio conditions are registered.
- The world and checkpoint participant store the requested state. Login and dimension changes send that state to the player. The music phase restarts locally on reconnect. Suspense near the depot selects Cold Start. Exploration or suspense between 1170 and 2120 selects False Signal. Boss switches to its second cue at 5150. Final statistics request credits. The client starts transitions at 75-tick boundaries and cancels vanilla music while the train or mission is active.
- Missions owns `play_radio` and the shared transmission packet. Chapter references such as `radio.ch1_wake` are script lookups. The event actually played is `radio.vo.ch1_wake`. The client disables plain playback via `RadioClient.setVoice` and reads the timed `RadioClient.onLine` callback, derives duration from the Ogg granule count through `RadioLines.ticks`, cuts on a null line, and queues simultaneous lines by urgency with FIFO order inside each priority. A current line has one source, with at most 12 waiting. Clients follow server delivery. Reconnect skips the current line. Logout stops speech, clears the queue and resets ducking. A partial caption packet with fewer than the full number of ticks cannot start a voice. The server must omit a current line or send its remaining ticks. A full-duration duplicate has no timestamp and would be indistinguishable from a new transmission. UI listens through `RadioClient.onLine`. `AudioClient.caption()` provides the current line, elapsed ticks and duration for accurate progress even when locally queued.
- Audio reads all five `ClientSettings.volume(VolumeChannel)` gains live. Dialogue temporarily reduces music by 71%, ambience by 62%, machinery by 31% and effects by 19%. The mixer limits concurrent managed layers and one-shots to 18 each, with one additional dedicated speech source. Regular creatures can use up to 12 of the 18 one-shots, with at most four footfalls. This reserves space for weapons and feedback. Layers use client carriage poses and distance rolloff. Enclosed cars switch to ten low-pass variants. The roof and window emitters are short static loops, conserving stream slots during music and route transitions. FX owns thunder. Mechanical feedback owns boost ignition and release. A held horn replaces the overlapping volume-6 mechanical horn blast. The volume-3 scripted warning still plays.
- Simple Voice Chat discovers `VoiceChatBridge` through its Forge plugin annotation when installed. During the adventure, a receiver holding a handheld radio in either hand hears a 300 Hz to 3.6 kHz filter on incoming static group channels. Nearby player voice and microphone audio are unchanged. The API is a compile-only dependency. The optional discovery test uses a separate server and client directory under run/test/audio_voicechat. For a local test put the pinned [Simple Voice Chat NeoForge 1.21.1-2.6.28 Maven artifact](https://api.modrinth.com/maven/maven/modrinth/simple-voice-chat/neoforge-1.21.1-2.6.28/simple-voice-chat-neoforge-1.21.1-2.6.28.jar) in `tools/audio/.cache/voicechat-neoforge-1.21.1-2.6.28.jar`, then run `python -B tools/audio/voicechat_test.py`. It checks the SHA-256 digest, binds locally, disables voice input and removes the test copies afterward. The third-party jar is not part of this mod.

## Developer checks

Run `python -B tools/audio/unit.py` with JDK 21 for 20,002 equal-power blend points, fade endpoints, route and score selection, voice queue priority, capacity, and radio filter response. `python -B tools/audio/check.py` also resolves chapter references using the same prefixes as missions.

In the private audio copy run `./gradlew.bat classes createLaunchScripts --console=plain -q`, then `python tools/play_test.py audio --roles audio --timeout 115 --jvm=-Dlasttrain.audio.cycles=4` and `python -B tools/audio/check_play.py`. Only the opt-in test bot sets a near-zero nonzero master gain, because Minecraft skips channel allocation altogether at zero. The test creates a moving prototype train, varies RPM, brake, heat, horn and boost, plays a radio packet and stinger, changes score through the action registry, moves the listener to the roof and destroys the train. The probe tracks actual buffered and streaming source start events and checks release against the sound manager. Vanilla rain may leave unrelated static channels playing.

The four-player variant uses `python tools/play_test.py audio --roles audio,audio,audio,audio --timeout 170 --jvm=-Dlasttrain.audio.cycles=3` and `python -B tools/audio/check_play.py --four`. It waits for all players before starting and sends a shortened chapter-one snapshot before each full chapter-six call. The checker rejects replay of the partial line, missing or extra full plays, more than 150 ms spread between source starts and mean or 95th-percentile tick work of 50 ms or more. Event times are measured on one host immediately after OpenAL starts each source. Tick work measures the duration from NeoForge pre to post tick events. Neither number measures speaker latency, render frame rate or a remote network.

## Cross-team audit

Literal game and chapter calls are checked against the registry by `tools/audio/check.py`. Creature idle calls use 160 ticks, footsteps follow animation beats and door breakage defers to mechanical feedback when active. Mechanical damage sounds have a three-tick guard, repair hits have 14 or 16 ticks between them, and liquid pours only start on the first tick. Chapter six uses the scripted horn and chapter five has one horde onset. The audit found issues in [combat](requests/audio-combat.md), [trainsys](requests/audio-trainsys.md), [creatures](requests/audio-creatures.md), [FX](requests/audio-fx.md) and [UI](requests/audio-ui.md). The [missions note](requests/audio-missions.md) describes the reconnect packet contract. Boss and map code had no direct sound calls at review time. Check those again when published. This is a source review, not a live 14-mob playtest.

## Score

A conductor bar lasts 3.75 seconds, exactly 165,375 samples. Slow cues use four beats at 64 BPM. Action cues subdivide the same span into eight beats at 128 BPM. The opening reaches for D, A and E in fragments. The eight-bar answer first takes full shape at dawn, with the D minor color opening into D major. The instruments share a felt-wire attack, bowed ensemble, struck metal, skin drums and a pulse modeled on the rails.

| Cue | Title | Role |
|---|---|---|
| depot | Cold Start | Broken signal above a sustained D |
| explore | Trackside | Open fifths and an unfinished answer |
| suspense | No Reply | Irregular paired thuds and semitone tension |
| forest | False Signal | High bowed dissonance and reversed metal |
| combat | Hold the Line | Accented rail pulse and low drums |
| chase | Moving Target | Double subdivisions in groups of three, three and two |
| boss_1 | Mass | Heavy half-time strides |
| boss_2 | Outside the Glass | Faster low-string figures with the same bar length |
| ending | First Light | Two-minute one-shot with an extended release |
| credits | Four Seats | Returning major-key figure |
| stinger_scare / reveal / success | Breach / The Shape / Clear Track | One-shot punctuation |

## Broadcast status and rebuilding

The [final script](../src/main/resources/lasttrain/narrative/radio_lines.json) supplies all 59 broadcasts. All provisional lines have been replaced. The renderer writes radio.vo.<id>, the subtitle for the exact script text and [duration in milliseconds](../src/main/resources/lasttrain/audio/durations.json). Missions normalizes older chapter spellings before looking up a sound. The three separate development proofs never enter the registry.

The build-only environment is under tools/audio/.venv. For a fresh environment use Python 3.13 with NumPy, SciPy, Pillow, SoundFile 0.14.0, and sherpa-onnx 2.0.4. Place the extracted [Kokoro v1.0 model directory](https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-multi-lang-v1_0.tar.bz2) and [Zipformer Small English directory](https://k2-fsa.github.io/sherpa/onnx/pretrained_models/offline-transducer/zipformer-transducer-models.html) under .venv. The latter is only used to measure word error rate. All synthesis and recognition run on CPU, without audio devices or uploads.

Run `python -B tools/audio/voice.py` for all dialogue or append selected bare IDs for a retake. The voice renderer automatically uses the local environment. Run the recognition and catalogue commands again after retakes.

To rebuild all banks, run the following commands in sequence. The effects renderer accepts group names to rebuild selected banks. Run compat after changing a bank to refresh the additional names.

```powershell
python -B tools/audio/effects.py
python -B tools/audio/score.py
python -B tools/audio/compat.py
python -B tools/audio/cabin.py
python -B tools/audio/voice.py --proof
python -B tools/audio/voice.py
tools/audio/.venv/Scripts/python.exe -B tools/audio/recognize.py
python -B tools/audio/check.py
python -B tools/audio/spectra.py
python -B tools/audio/catalogue.py
```

## Measurements and listening pass

[Offline recognition results](../tools/audio/recognition.json) for all 59 decoded radio Oggs measured **5.50% word error rate** (68 edits over 1,237 reference words), down from 6.22% before four diction retakes. Zipformer Small English 2023-06-26 used greedy decoding with no prompt, followed by case folding, punctuation removal except internal apostrophes, and word-level Levenshtein distance. It counts homophones and alternate spellings. The mimic, horde and containment warning matched the script exactly. A human should confirm the Checkpoint lockdown phrase, door and brake instructions, the overlapping tunnel voices and the two leads' emotional delivery. Recognition alone cannot certify intelligibility.

The script and cast are unchanged. On the new takes the decoder heard "lockdown is in effect", "try the locker in the living car", "this is Wren" and "your call at that consol". Alternate orthography includes consol/console, head lamps/headlamps, check point/checkpoint, flood lights/floodlights, to day/today, despatch/dispatch, favor/favour and curb/kerb. Brake/break, gate/gait and two/too are homophones. Possessive apostrophes and contractions also count as edits. Some remaining substitutions could obscure directions. Prioritize rack/wreck, cans/kins, weld it/we?ll did, coolant in/cool into, winch/when, aborted/aboarded, switch/sweet and door/store plus boost/boast for listening. The machine transcript alone cannot distinguish poor articulation from a recognition error.


The checker reads every decoded sample sequentially and validates IDs, take counts, subtitle keys, alternate mappings, stream flags, channel counts, Vorbis format, silence, finite samples, peak, loop edges, score length and total bytes. Its loudness metric is 100 ms block RMS gated 20 dB below the most energetic block, with a ±3 dB tolerance per role. Targets include −27 dBFS for global beds, −24 for most loops, −22 for score and UI, −20 for ordinary effects, −18 for dialogue and −17 for weapons and the Colossus. These values are asset-level RMS, independent of runtime gains.

The 30.14 MB decoded bank measured a −2.70 dBFS maximum decoded sample peak and 0.018351 maximum absolute edge step. A second decoder confirmed sequential boundary samples on the horn, transformer, depot bed and depot score. The [spectrogram sheet](../tools/audio/spectra.png) covers 24 renders from roughly 43 Hz to 14 kHz. Inspection led to a shorter horn attack handoff, less regular damage knocks and a stronger upper voice on large roars.

Listen to these ten first, ideally over gameplay with four players.

1. `train.engine_idle` for a six-second pulse or click at the wrap.
2. `train.engine_high` for beating while crossing from mid RPM.
3. `train.horn_loop` for the handoff between attack, sustain and release.
4. `amb.rain_roof` for positional falloff against the stereo storm.
5. `stalker.mimic` for plausible distance across all three decoys.
6. `weapon.shotgun_fire` for transient fatigue and room tail in a carriage.
7. `brute.charge` for an audible warning before impact.
8. `colossus.roar` for low-frequency masking against the chase score.
9. `radio.vo.ch7_grapple` for intelligibility under maximum interference.
10. `music.ending` for the sunrise transition and the final decay.

<!-- BEGIN REGISTRY -->

## Complete event index

Durations are in seconds. Alternate names use the same takes and have their own subtitle keys. A stream flag on a family means at least one take streams.

| Event | Alternate name | Takes | Seconds | Channels | Playback |
|---|---|---:|---:|---|---|
| `amb.rain_roof` |  | 1 | 7.00 | mono | Loop |
| `amb.wind_window` |  | 1 | 7.00 | mono | Loop |
| `ambient.alarm_containment` |  | 1 | 6.00 | mono | Loop |
| `ambient.alarm_military` | `env.alarm_military` | 1 | 6.00 | mono | Loop |
| `ambient.blast_door` | `env.blast_door_slam` | 1 | 5.89 | mono | Once |
| `ambient.bridge_collapse` | `env.bridge_collapse` | 1 | 9.61 | mono | Once · stream |
| `ambient.bridge_groan` |  | 3 | 4.54–5.05 | mono | Once |
| `ambient.city` |  | 1 | 15.00 | stereo | Loop · stream |
| `ambient.city_fire` |  | 1 | 15.00 | stereo | Loop · stream |
| `ambient.collapse` |  | 3 | 5.29–6.00 | mono | Once |
| `ambient.debris_large` | `env.debris_crash` | 3 | 2.76–2.89 | mono | Once |
| `ambient.debris_small` |  | 5 | 1.23–1.48 | mono | Once |
| `ambient.depot` |  | 1 | 15.00 | stereo | Loop · stream |
| `ambient.drip` |  | 5 | 0.30 | mono | Once |
| `ambient.electric_arc` | `env.electric_spark` | 5 | 0.93 | mono | Once |
| `ambient.electric_hum` |  | 1 | 6.00 | mono | Loop |
| `ambient.evac` |  | 1 | 15.00 | stereo | Loop · stream |
| `ambient.explosion_far` | `env.explosion_distant` | 3 | 3.84–4.31 | mono | Once |
| `ambient.explosion_near` | `env.rockslide_blast` | 3 | 3.78–4.35 | mono | Once |
| `ambient.forest_dread` |  | 1 | 15.00 | stereo | Loop · stream |
| `ambient.forest_night` | `amb.forest_night` | 1 | 15.00 | stereo | Loop · stream |
| `ambient.generator_start` |  | 1 | 5.46 | mono | Once |
| `ambient.glass_crunch` |  | 5 | 0.89–1.02 | mono | Once |
| `ambient.lab` |  | 1 | 15.00 | stereo | Loop · stream |
| `ambient.machinery` |  | 1 | 6.00 | mono | Loop |
| `ambient.military` |  | 1 | 15.00 | stereo | Loop · stream |
| `ambient.power_restore` |  | 1 | 3.73 | mono | Once |
| `ambient.rail_switch` |  | 3 | 1.40–1.59 | mono | Once |
| `ambient.rain_heavy` |  | 1 | 15.00 | stereo | Loop · stream |
| `ambient.rain_light` |  | 1 | 15.00 | stereo | Loop · stream |
| `ambient.rain_roof` |  | 1 | 15.00 | stereo | Loop · stream |
| `ambient.searchlight_hum` |  | 1 | 6.00 | mono | Loop |
| `ambient.sunrise` | `amb.sunrise_meadow` | 1 | 15.00 | stereo | Loop · stream |
| `ambient.switch_motor` |  | 1 | 2.78 | mono | Once |
| `ambient.thunder_far` |  | 3 | 6.91–8.35 | mono | Once · stream |
| `ambient.thunder_near` | `env.thunder_crack` | 3 | 6.77–8.30 | mono | Once · stream |
| `ambient.toxic` |  | 1 | 15.00 | stereo | Loop · stream |
| `ambient.tunnel` | `amb.tunnel_rumble` | 1 | 15.00 | stereo | Loop · stream |
| `ambient.valley` | `amb.valley_industrial` | 1 | 15.00 | stereo | Loop · stream |
| `ambient.wind` |  | 1 | 15.00 | stereo | Loop · stream |
| `ambient.wind_train` |  | 1 | 15.00 | stereo | Loop · stream |
| `brute.armor_break` | `boss.brute_armor_break` | 3 | 2.36 | mono | Once |
| `brute.charge` | `boss.brute_charge` | 3 | 5.37 | mono | Once |
| `brute.death` |  | 1 | 2.90 | mono | Once |
| `brute.hurt` |  | 3 | 1.00–1.21 | mono | Once |
| `brute.idle` |  | 3 | 2.54–2.86 | mono | Once |
| `brute.phase` |  | 1 | 5.33 | mono | Once |
| `brute.roar` | `boss.brute_roar` | 3 | 4.10–4.92 | mono | Once |
| `brute.slam` |  | 3 | 3.48 | mono | Once |
| `brute.step` | `boss.brute_step` | 5 | 1.47–1.70 | mono | Once |
| `colossus.awaken` |  | 1 | 9.45 | mono | Once · stream |
| `colossus.breath` |  | 3 | 3.22–3.99 | mono | Once |
| `colossus.climb` |  | 3 | 4.23 | mono | Once |
| `colossus.fall` |  | 1 | 7.59 | mono | Once |
| `colossus.hurt` |  | 3 | 1.33–1.49 | mono | Once |
| `colossus.roar` | `boss.colossus_roar` | 3 | 5.49–6.67 | mono | Once |
| `colossus.run_loop` |  | 1 | 4.32 | mono | Loop |
| `colossus.slam` | `boss.colossus_slam` | 3 | 3.48 | mono | Once |
| `colossus.step` | `boss.colossus_step` | 5 | 2.23–2.53 | mono | Once |
| `colossus.swipe` |  | 3 | 1.30 | mono | Once |
| `colossus.tunnel_scream` | `boss.colossus_sever` | 1 | 8.44 | mono | Once · stream |
| `colossus.weakpoint_hit` | `boss.colossus_weakpoint` | 5 | 1.33 | mono | Once |
| `crawler.alert` |  | 3 | 1.43–1.53 | mono | Once |
| `crawler.attack` |  | 5 | 0.85–1.02 | mono | Once |
| `crawler.death` |  | 3 | 2.89–3.25 | mono | Once |
| `crawler.hiss` |  | 3 | 2.05–2.26 | mono | Once |
| `crawler.hurt` |  | 5 | 0.96–1.06 | mono | Once |
| `crawler.idle` |  | 3 | 2.37–2.50 | mono | Once |
| `crawler.skitter` |  | 3 | 1.38 | mono | Once |
| `crawler.step` |  | 5 | 0.60–0.65 | mono | Once |
| `env.gate_roll` |  | 1 | 11.05 | mono | Once · stream |
| `infected.alert` | `mob.infected_scream` | 3 | 1.56–1.63 | mono | Once |
| `infected.attack` | `mob.infected_attack` | 5 | 0.83–0.92 | mono | Once |
| `infected.death` |  | 3 | 2.80–3.25 | mono | Once |
| `infected.door_bang` |  | 5 | 1.52 | mono | Once |
| `infected.horde_loop` |  | 1 | 9.00 | mono | Loop · stream |
| `infected.hurt` |  | 5 | 0.84–0.98 | mono | Once |
| `infected.idle` | `mob.infected_groan` | 3 | 2.06–2.47 | mono | Once |
| `infected.scream_distant` | `amb.city_distant_screams` | 3 | 4.06–4.22 | mono | Once |
| `infected.step` |  | 5 | 0.92–1.06 | mono | Once |
| `mob.crawler_skitter` |  | 1 | 3.17 | mono | Loop |
| `music.boss_1` | `music.boss` | 1 | 90.00 | stereo | Loop · stream |
| `music.boss_2` |  | 1 | 90.00 | stereo | Loop · stream |
| `music.chase` |  | 1 | 90.00 | stereo | Loop · stream |
| `music.combat` |  | 1 | 90.00 | stereo | Loop · stream |
| `music.credits` |  | 1 | 90.00 | stereo | Loop · stream |
| `music.depot` |  | 1 | 60.00 | stereo | Loop · stream |
| `music.ending` |  | 1 | 120.00 | stereo | Once · stream |
| `music.explore` | `music.exploration` | 1 | 90.00 | stereo | Loop · stream |
| `music.forest` |  | 1 | 90.00 | stereo | Loop · stream |
| `music.stinger_reveal` |  | 1 | 6.47 | stereo | Once |
| `music.stinger_scare` |  | 1 | 3.50 | stereo | Once |
| `music.stinger_success` |  | 1 | 5.57 | stereo | Once |
| `music.suspense` |  | 1 | 90.00 | stereo | Loop · stream |
| `player.breath_hurt` |  | 3 | 2.24 | mono | Once |
| `player.downed` | `player.downed_thud` | 3 | 2.15 | mono | Once |
| `player.heartbeat_loop` |  | 1 | 4.00 | mono | Loop |
| `player.revive_loop` |  | 1 | 4.00 | mono | Loop |
| `player.revived` | `player.revive_complete` | 1 | 2.03 | mono | Once |
| `radio.close` |  | 3 | 0.34 | mono | Once |
| `radio.distorted` |  | 3 | 2.40 | mono | Once |
| `radio.interference` |  | 3 | 1.49 | mono | Once |
| `radio.open` | `radio.squelch` | 3 | 0.24 | mono | Once |
| `radio.static_loop` |  | 1 | 6.00 | mono | Loop |
| `radio.vo.any_downed` |  | 1 | 4.07 | mono | Once |
| `radio.vo.any_driver` |  | 1 | 5.57 | mono | Once |
| `radio.vo.any_quiet` |  | 1 | 4.43 | mono | Once |
| `radio.vo.any_restore` |  | 1 | 6.16 | mono | Once |
| `radio.vo.any_resupply` |  | 1 | 6.01 | mono | Once |
| `radio.vo.any_straggler` |  | 1 | 5.62 | mono | Once |
| `radio.vo.ch1_battery_hint` |  | 1 | 7.57 | mono | Once |
| `radio.vo.ch1_breach` |  | 1 | 5.01 | mono | Once |
| `radio.vo.ch1_depart` |  | 1 | 4.84 | mono | Once |
| `radio.vo.ch1_fuel_hint` |  | 1 | 6.97 | mono | Once |
| `radio.vo.ch1_gate_hint` |  | 1 | 5.12 | mono | Once |
| `radio.vo.ch1_hello` |  | 1 | 10.92 | mono | Once · stream |
| `radio.vo.ch1_ignite_hint` |  | 1 | 7.49 | mono | Once |
| `radio.vo.ch1_status` |  | 1 | 10.98 | mono | Once · stream |
| `radio.vo.ch1_wake` |  | 1 | 11.91 | mono | Once · stream |
| `radio.vo.ch2_breaker_hint` |  | 1 | 5.74 | mono | Once |
| `radio.vo.ch2_clear` |  | 1 | 7.55 | mono | Once |
| `radio.vo.ch2_fuse` |  | 1 | 5.95 | mono | Once |
| `radio.vo.ch2_overrun` |  | 1 | 4.96 | mono | Once |
| `radio.vo.ch2_route_hint` |  | 1 | 7.63 | mono | Once |
| `radio.vo.ch2_secret` |  | 1 | 12.34 | mono | Once · stream |
| `radio.vo.ch2_switch` |  | 1 | 8.65 | mono | Once · stream |
| `radio.vo.ch3_entry` |  | 1 | 6.95 | mono | Once |
| `radio.vo.ch3_fuel_hint` |  | 1 | 10.14 | mono | Once · stream |
| `radio.vo.ch3_leak` |  | 1 | 7.24 | mono | Once |
| `radio.vo.ch3_military` |  | 1 | 9.92 | mono | Once · stream |
| `radio.vo.ch3_mimic` |  | 1 | 7.33 | mono | Once |
| `radio.vo.ch3_mimic_warning` |  | 1 | 5.98 | mono | Once |
| `radio.vo.ch3_reserve` |  | 1 | 7.21 | mono | Once |
| `radio.vo.ch3_restart` |  | 1 | 6.77 | mono | Once |
| `radio.vo.ch3_stall` |  | 1 | 8.08 | mono | Once · stream |
| `radio.vo.ch4_brute_down` |  | 1 | 7.37 | mono | Once |
| `radio.vo.ch4_checkpoint` |  | 1 | 10.01 | mono | Once · stream |
| `radio.vo.ch4_containment` |  | 1 | 8.43 | mono | Once · stream |
| `radio.vo.ch4_evac_warning` |  | 1 | 9.99 | mono | Once · stream |
| `radio.vo.ch4_gate_hint` |  | 1 | 6.34 | mono | Once |
| `radio.vo.ch4_generator_hint` |  | 1 | 7.13 | mono | Once |
| `radio.vo.ch4_upgrades` |  | 1 | 9.85 | mono | Once · stream |
| `radio.vo.ch5_bridge` |  | 1 | 6.57 | mono | Once |
| `radio.vo.ch5_entry` |  | 1 | 8.63 | mono | Once · stream |
| `radio.vo.ch5_horde` |  | 1 | 6.47 | mono | Once |
| `radio.vo.ch5_overheat` |  | 1 | 6.40 | mono | Once |
| `radio.vo.ch5_rockslide` |  | 1 | 7.77 | mono | Once |
| `radio.vo.ch5_silence` |  | 1 | 8.55 | mono | Once · stream |
| `radio.vo.ch5_walk` |  | 1 | 14.14 | mono | Once · stream |
| `radio.vo.ch6_arrive` |  | 1 | 6.47 | mono | Once |
| `radio.vo.ch6_no_rescue` |  | 1 | 14.08 | mono | Once · stream |
| `radio.vo.ch6_run` |  | 1 | 2.46 | mono | Once |
| `radio.vo.ch6_system_one` |  | 1 | 3.98 | mono | Once |
| `radio.vo.ch6_system_two` |  | 1 | 5.80 | mono | Once |
| `radio.vo.ch6_truth` |  | 1 | 11.28 | mono | Once · stream |
| `radio.vo.ch7_door` |  | 1 | 4.61 | mono | Once |
| `radio.vo.ch7_farewell` |  | 1 | 9.33 | mono | Once · stream |
| `radio.vo.ch7_grapple` |  | 1 | 5.12 | mono | Once |
| `radio.vo.ch7_phase1` |  | 1 | 5.78 | mono | Once |
| `radio.vo.ch7_silence` |  | 1 | 6.22 | mono | Once |
| `radio.vo.ch7_sunrise` |  | 1 | 9.48 | mono | Once · stream |
| `radio.vo.ch7_tunnel` |  | 1 | 8.21 | mono | Once · stream |
| `radio.vo.ch7_viaduct` |  | 1 | 5.79 | mono | Once |
| `runner.alert` |  | 3 | 1.15–1.29 | mono | Once |
| `runner.attack` |  | 5 | 0.66–0.78 | mono | Once |
| `runner.death` |  | 3 | 2.08–2.39 | mono | Once |
| `runner.hurt` |  | 5 | 0.69–0.79 | mono | Once |
| `runner.idle` |  | 3 | 1.61–1.73 | mono | Once |
| `runner.leap` | `mob.runner_shriek` | 3 | 1.30 | mono | Once |
| `runner.step` |  | 5 | 0.73–0.83 | mono | Once |
| `stalker.alert` |  | 3 | 1.54–1.72 | mono | Once |
| `stalker.attack` | `mob.stalker_slash` | 5 | 0.81–0.96 | mono | Once |
| `stalker.breath` |  | 3 | 3.06–3.40 | mono | Once |
| `stalker.death` |  | 3 | 2.61–3.10 | mono | Once |
| `stalker.hurt` |  | 5 | 0.85–1.04 | mono | Once |
| `stalker.idle` |  | 3 | 2.10–2.22 | mono | Once |
| `stalker.mimic` | `mob.stalker_mimic` | 3 | 1.01–1.55 | mono | Once |
| `stalker.presence` |  | 1 | 8.00 | mono | Loop |
| `stalker.reveal` | `mob.stalker_stinger` | 3 | 1.92–2.10 | mono | Once |
| `stalker.step` |  | 5 | 1.23–1.32 | mono | Once |
| `tool.bandage` |  | 3 | 1.52 | mono | Once |
| `tool.coolant_pour` | `item.coolant_pour` | 3 | 2.30–2.60 | mono | Once |
| `tool.crate_open` |  | 3 | 1.52 | mono | Once |
| `tool.crowbar_pry` |  | 3 | 1.52 | mono | Once |
| `tool.flare_ignite` | `wpn.flare_ignite` | 3 | 1.73 | mono | Once |
| `tool.flare_loop` |  | 1 | 4.00 | mono | Loop |
| `tool.flashlight_off` |  | 3 | 0.66 | mono | Once |
| `tool.flashlight_on` | `item.flashlight_click` | 3 | 0.64 | mono | Once |
| `tool.fuel_pour` | `item.fuel_pour` | 3 | 2.43–2.59 | mono | Once |
| `tool.fuse_insert` |  | 3 | 0.78 | mono | Once |
| `tool.medkit` | `item.medkit_use` | 3 | 1.52 | mono | Once |
| `tool.pickup` |  | 3 | 0.74 | mono | Once |
| `tool.repair_done` |  | 1 | 1.42 | mono | Once |
| `tool.repair_loop` | `item.repair_wrench` | 1 | 4.00 | mono | Loop |
| `tool.wrench_hit` |  | 5 | 1.61 | mono | Once |
| `train.bell` |  | 3 | 4.90 | mono | Once |
| `train.boost_end` |  | 1 | 1.46 | mono | Once |
| `train.boost_ignite` |  | 1 | 1.46 | mono | Once |
| `train.boost_loop` |  | 1 | 6.00 | mono | Loop |
| `train.brake_release` |  | 3 | 1.26–1.33 | mono | Once |
| `train.brake_squeal` |  | 1 | 6.00 | mono | Loop |
| `train.cab_brake_squeal` |  | 1 | 6.00 | mono | Loop |
| `train.cab_engine_high` |  | 1 | 6.00 | mono | Loop |
| `train.cab_engine_idle` |  | 1 | 6.00 | mono | Loop |
| `train.cab_engine_low` |  | 1 | 6.00 | mono | Loop |
| `train.cab_engine_mid` |  | 1 | 6.00 | mono | Loop |
| `train.cab_horn_loop` |  | 1 | 6.00 | mono | Loop |
| `train.cab_turbo` |  | 1 | 6.00 | mono | Loop |
| `train.cab_wheels_fast` |  | 1 | 6.00 | mono | Loop |
| `train.cab_wheels_mid` |  | 1 | 6.00 | mono | Loop |
| `train.cab_wheels_slow` |  | 1 | 6.00 | mono | Loop |
| `train.carriage_creak` |  | 5 | 1.70–1.90 | mono | Once |
| `train.coupling_clank` |  | 3 | 1.77 | mono | Once |
| `train.curve_squeal` |  | 1 | 6.00 | mono | Loop |
| `train.derail_grind` |  | 1 | 6.00 | mono | Loop |
| `train.door_bang` | `train.door_bash` | 3 | 1.14 | mono | Once |
| `train.door_break` |  | 3 | 1.52 | mono | Once |
| `train.door_slide` |  | 3 | 1.71 | mono | Once |
| `train.emergency_brake` | `train.brake_screech` | 1 | 4.11 | mono | Once |
| `train.engine_damaged` |  | 1 | 6.00 | mono | Loop |
| `train.engine_high` |  | 1 | 6.00 | mono | Loop |
| `train.engine_idle` |  | 1 | 6.00 | mono | Loop |
| `train.engine_low` |  | 1 | 6.00 | mono | Loop |
| `train.engine_mid` | `train.engine_accel` | 1 | 6.00 | mono | Loop |
| `train.engine_start` |  | 1 | 6.35 | mono | Once |
| `train.engine_start_fail` |  | 3 | 4.17 | mono | Once |
| `train.engine_stop` | `train.engine_stall` | 1 | 5.00 | mono | Once |
| `train.engine_strain` |  | 1 | 6.00 | mono | Loop |
| `train.fan_loop` |  | 1 | 6.00 | mono | Loop |
| `train.fuel_leak` |  | 1 | 6.00 | mono | Loop |
| `train.fuel_leak_spray` |  | 1 | 4.00 | mono | Loop |
| `train.fuse_blow` |  | 3 | 0.98 | mono | Once |
| `train.gauge_tick` |  | 3 | 0.28 | mono | Once |
| `train.generator_loop` |  | 1 | 6.00 | mono | Loop |
| `train.horn_blast` |  | 1 | 4.17 | mono | Once |
| `train.horn_end` |  | 1 | 2.15 | mono | Once |
| `train.horn_loop` |  | 1 | 6.00 | mono | Loop |
| `train.horn_start` |  | 1 | 0.42 | mono | Once |
| `train.hull_hit_heavy` |  | 5 | 1.85 | mono | Once |
| `train.hull_hit_light` |  | 5 | 1.18 | mono | Once |
| `train.interior_hum` |  | 1 | 6.00 | mono | Loop |
| `train.lever` | `train.lever_clunk` | 3 | 0.87 | mono | Once |
| `train.metal_rattle` |  | 5 | 6.00 | mono | Loop |
| `train.overheat_alarm` |  | 1 | 6.00 | mono | Loop |
| `train.rail_joint` |  | 5 | 0.99 | mono | Once |
| `train.steam_hiss` |  | 1 | 4.00 | mono | Loop |
| `train.steam_vent` |  | 3 | 2.41–2.53 | mono | Once |
| `train.switch` |  | 3 | 0.41 | mono | Once |
| `train.turbo` |  | 1 | 6.00 | mono | Loop |
| `train.warning_beep` |  | 1 | 0.52 | mono | Once |
| `train.wheels_fast` |  | 1 | 6.00 | mono | Loop |
| `train.wheels_mid` | `train.wheel_clack` | 1 | 6.00 | mono | Loop |
| `train.wheels_slow` |  | 1 | 6.00 | mono | Loop |
| `train.window_break` |  | 3 | 1.66 | mono | Once |
| `ui.chapter_card` |  | 1 | 4.32 | mono | Once |
| `ui.checkpoint` |  | 1 | 1.58 | mono | Once |
| `ui.objective_done` |  | 1 | 1.58 | mono | Once |
| `ui.objective_new` | `ui.objective_update` | 1 | 1.42 | mono | Once |
| `ui.stats_tick` |  | 3 | 0.14 | mono | Once |
| `ui.warning` | `ui.warning_beep` | 1 | 1.42 | mono | Once |
| `upgrade.attach` | `train.upgrade_install` | 3 | 1.02 | mono | Once |
| `upgrade.complete` |  | 1 | 1.74 | mono | Once |
| `upgrade.drill` |  | 1 | 4.00 | mono | Loop |
| `upgrade.plow_hit` |  | 5 | 1.61 | mono | Once |
| `upgrade.weld` |  | 1 | 4.00 | mono | Loop |
| `weapon.bullet_concrete` |  | 5 | 0.88 | mono | Once |
| `weapon.bullet_flesh` |  | 5 | 0.91 | mono | Once |
| `weapon.bullet_metal` |  | 5 | 1.40 | mono | Once |
| `weapon.bullet_whiz` |  | 5 | 0.46–0.49 | mono | Once |
| `weapon.bullet_wood` |  | 5 | 1.00 | mono | Once |
| `weapon.casing` |  | 5 | 1.33 | mono | Once |
| `weapon.dry_fire` |  | 3 | 0.71 | mono | Once |
| `weapon.melee_hit_flesh` | `wpn.melee_hit` | 5 | 0.91 | mono | Once |
| `weapon.melee_hit_metal` |  | 5 | 1.40 | mono | Once |
| `weapon.melee_swing` | `wpn.melee_swing` | 5 | 0.75–0.82 | mono | Once |
| `weapon.mounted_fire` | `wpn.turret_fire` | 5 | 0.92 | mono | Once |
| `weapon.mounted_overheat` | `wpn.turret_overheat` | 3 | 2.07 | mono | Once |
| `weapon.mounted_spin` |  | 1 | 3.00 | mono | Loop |
| `weapon.pistol_fire` | `wpn.pistol_fire` | 5 | 0.99 | mono | Once |
| `weapon.pistol_reload` | `wpn.pistol_reload` | 3 | 1.84 | mono | Once |
| `weapon.rifle_fire` | `wpn.rifle_fire` | 5 | 1.42 | mono | Once |
| `weapon.rifle_reload` | `wpn.rifle_reload` | 3 | 2.32 | mono | Once |
| `weapon.shotgun_fire` | `wpn.shotgun_fire` | 5 | 1.80 | mono | Once |
| `weapon.shotgun_pump` | `wpn.shotgun_pump` | 3 | 1.10 | mono | Once |
| `weapon.shotgun_shell` |  | 3 | 0.92 | mono | Once |
