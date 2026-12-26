# Tests and known issues, version 0.1.1

## What was tested

| Test | Version | Result |
|---|---|---|
| Four automated players, chapters 2 to 8 in one session | 0.1.0 | Finished without a crash and without skipping any of these chapters. 41 minutes for the whole session |
| The same session, chapter 1 | 0.1.0 | Not finished: the automated players got stuck shortly before its end and the chapter was skipped |
| Packaged client joins the packaged server, voice chat connects, the adventure starts | 0.1.1 | Passed with one player |
| Unit tests | 0.1.1 | 82 run: 78 passed, 2 skipped, 2 failed (both listed below) |

0.1.1 differs from 0.1.0 by two small repairs, to the roof gun and to the ammunition display. Neither repair has been tested on its own.

**Not tested:** five players at once, a person playing chapter 1 to its end on this version, and shader packs. The sound was checked by measurement
and not by ear.

## Known issues

| Severity | What |
|---|---|
| Medium | The Brute can stand at the low doorway of the generator room and hit through it while its target is behind the opening |
| Low | From metre 6614 to 6622 the track lies on a bare wall of ballast |
| Low | A very bright white box stands beside the track near metre 5000 |
| Low | `AnchorsTest` fails: 69 places of the finished map are not named in `docs/ANCHORS.md`. The game does not read that file |
| Low | `ChapterFilesTest` fails for chapter 8: its three waves may have 20 creatures together, and the test allows 16 |
| Not known | Two automated players found no way back aboard at the start of chapter 8 and were placed there. `/lasttrain restore` helps if it happens to you |

Under a shader pack the train is drawn more simply and the snow on it is missing.
