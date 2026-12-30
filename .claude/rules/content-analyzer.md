---
paths:
  - "app/src/**/audio/analyzer/**"
  - "app/src/**/ContentAudioAnalyzer*.kt"
---
# Content analyzer rules

- Input is `Visualizer` on session 0 for other apps (8-bit mono, needs `RECORD_AUDIO`). Read the capture size, rate and sampling rate at runtime.
- `Visualizer` must be created before the sound effects, because AOSP runs them in creation order. Only then does it hear the original sound. Its peak and RMS readings cover about half a second, too slow to spot syllables. Use captures scaled as played.
- Speech and music are separated by how much the level moves between captures, plus the share below 120 Hz. Add the usage and content type that Android reports. The sound kept for the playing app, then its usual preset, win over the analyzer.
- Never pick Sports. While an app declares a film, never pick Music, because a score is part of the film.
- A new preset must win continuously for 3.5 s before it is applied. Restart the timer whenever the leading preset changes.
- Silence holds the current preset. A manual choice always wins until the user turns auto back on.
- Night Mode comes from the user or a schedule, never from the spectrum.
- Keep classification a pure function of its inputs, with an injected clock, so tests need no device.
- Audio is analysed in memory. Never store or send it.
