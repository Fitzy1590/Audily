---
paths:
  - "app/src/**/audio/dsp/**"
  - "app/src/**/audio/engine/**"
---
# Audio DSP rules

- `SoundEffects` controls `Equalizer`, then `LoudnessEnhancer`, on session 0 and never sees samples. There is no player and no sample processing.
- Luke wants no added delay. `DynamicsProcessing` is only the opt-in "Delay sound", off by default. Never use it for tone, and never use `BassBoost` (cuts below 60 Hz).
- Softening S sounds only cuts the top band. No flanging, no strong boost in 5 to 8 kHz and no high-pass filter.
- `Equalizer` lowers everything to make room for boosts (`headroomDb`). `LoudnessEnhancer` puts that back and carries volume and matching, and holds peaks above about -8 dBFS.
- Music preset: deep bass, a little warmth and air. Sports also keeps deep bass. Only turning Audily off leaves sound untouched.
- Effect calls can throw or lose control. Check `hasControl()`, release on stop, and show the real state in the UI.
- Judge every preset at equal loudness with `loudnessChangeDb`. Louder is not better.
- Natural, full voices come before clarity. Keep the lift within 3 dB of 200 to 500 Hz; 0.8 broke this and sounded thin.
- Raise `TUNING` in `SettingsStore` when the preset table changes.
- Every change to the preset table or bands gets a JVM test of the resulting gain.
