---
paths:
  - "app/src/**/audio/dsp/**"
  - "app/src/**/audio/engine/**"
---
# Audio DSP rules

- `DynamicsProcessor` controls `DynamicsProcessing` on session 0 and never sees samples. There is no player and no sample processing.
- De-esser acts on 5 to 8 kHz only and never boosts. No flanging, no static boost in 5 to 8 kHz and no high-pass filter.
- Volume is the post-EQ stage, after the compressor and before the limiter. Its limiter follows RMS, so never claim a peak ceiling there.
- Music preset: gentle bass, warmth and air, no compression or de-esser. Only turning Audily off leaves sound untouched.
- `DynamicsProcessing` calls can throw or lose control. Check `hasControl()`, release on stop, and show the real state in the UI.
- Compressor thresholds follow the device volume through `MixVolume`. Keep its check that the mix really is lowered.
- Judge every preset at equal loudness with `loudnessChangeDb`. Louder is not better.
- Natural, full voices come before clarity. Keep the lift within 3 dB of the 250 to 630 Hz bands; 0.8 broke this and sounded thin.
- Raise `TUNING` in `SettingsStore` when the preset table changes.
- Every change to the preset table or bands gets a JVM test of the resulting gain.
