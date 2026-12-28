---
paths:
  - "app/src/**/audio/dsp/**"
  - "app/src/**/audio/engine/**"
---
# Audio DSP rules

- Two engines. `DynamicsProcessor` controls `DynamicsProcessing` on session 0 and never sees samples. `StudioAudioDSPChain` processes float PCM from Audily's own player only.
- Studio chain order: rumble filter, warmth shelf, de-esser, speech FIR, compressor, volume, limiter.
- Rumble filter: 2nd-order Butterworth at 30 Hz. Never move the corner above 30 Hz; an 80 Hz corner costs 6.2 dB at 60 Hz.
- Speech FIR: linear phase, 255 taps at 48 kHz, centred on 2.5 kHz, 0 to +12 dB. Response below 250 Hz must stay within 0.1 dB of flat.
- De-esser acts on 5 to 8 kHz only and never boosts. No flanging, no static boost in 5 to 8 kHz beyond the FIR skirt (about 1 dB).
- System engine: volume is the post-EQ stage, after the compressor and before the limiter. Its limiter follows RMS, so never claim a peak ceiling there.
- Studio limiter is last. Ceiling -1 dBFS sample peak at every volume from 0% to 200% (200% is +6.02 dB).
- Added processing delay budget is 10 ms: FIR 2.65, de-esser lookahead 1.0, limiter lookahead 1.0, one 192-frame block 4.0. Report device output latency separately.
- Music preset: gentle bass, warmth and air, no compression or de-esser. Only turning Audily off leaves sound untouched.
- Audio thread: no allocation, locks, logging or I/O. Pass parameters by atomic swap and ramp gain changes over at least 20 ms.
- `DynamicsProcessing` calls can throw or lose control. Check `hasControl()`, release on stop, and show the real state in the UI.
- Every filter gets a JVM test that measures its response, delay and peak level.
