---
paths:
  - "app/src/**/audio/analyzer/**"
  - "app/src/**/ContentAudioAnalyzer*.kt"
---
# Content analyzer rules

- Input is `Visualizer` on session 0 for other apps (8-bit mono, needs `RECORD_AUDIO`), or the float PCM tap for Audily's own player. Read the capture size, rate and sampling rate at runtime.
- Bands: 20-120, 120-250, 250-1000, 1000-4000, 4000-16000 Hz.
- Spectrum alone cannot separate Sports, Gaming and Movies reliably. Combine it with the playback usage and content type that Android reports, and let the user pin a preset per app.
- A new preset must win continuously for 3.5 s before it is applied. Restart the timer whenever the leading preset changes.
- Silence holds the current preset. A manual choice always wins until the user turns auto back on.
- Night Mode comes from the user or a schedule, never from the spectrum.
- Keep classification a pure function of its inputs, with an injected clock, so tests need no device.
- Audio is analysed in memory. Never store or send it.
