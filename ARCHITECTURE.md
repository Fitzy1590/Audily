# Audily architecture

Describes Option A as revised in `SPEC.md`: two engines behind one interface. Steps 1 to 4 of the build order exist.

## Audio paths

```mermaid
flowchart LR
  subgraph System engine
    A[Other apps] --> M[Android mixer, session 0] --> D[DynamicsProcessing: EQ, compressor, EQ, limiter] --> O[Speakers or HDMI]
    M -. 8-bit mono .-> V[Visualizer]
  end
  subgraph Studio engine
    F[Local file] --> P[Media3 player] --> C[StudioAudioDSPChain, float PCM] --> T[AudioTrack] --> O
    C -. float tap .-> N
  end
  V --> N[ContentAudioAnalyzer]
  N --> R[Preset controller]
  U[Manual choice] --> R
  R --> D
  R --> C
```

When Audily's own player is active, the system engine is disabled so audio is never processed twice.

## Layout

One Gradle module, `app`. Split it only when build time or reuse gives a reason.

```
app/src/main/java/com/fitzy/audily/
  audio/dsp/StudioAudioDSPChain.kt      float chain for Audily's player
  audio/dsp/Preset.kt, EffectPlan.kt    preset table, and the values each setting produces
  audio/dsp/DynamicsProcessor.kt        applies those values to DynamicsProcessing
  audio/analyzer/ContentAudioAnalyzer.kt
  audio/engine/                         service, settings, sound check, diagnostics
  ui/theme/                             colours, type, spacing
  ui/mobile/                            cover and unfolded layouts
  ui/tv/                                Shield layout and focus
```

## Decisions

| Decision | Reason | Cost |
| --- | --- | --- |
| Two engines | Android gives no access to other apps' samples | Some features differ by source, and the UI must say so |
| Session 0 instead of playback capture | Capture copies audio and leaves the original playing; apps can refuse it | Session 0 is marked deprecated and varies by manufacturer |
| Studio chain in Kotlin first | Testable on the JVM. A 255-tap stereo FIR is about 24.5 million multiply-adds a second | Move the FIR to C++ only if SC-003 fails |
| Studio chain as a Media3 `AudioProcessor` | Media3 owns decoding, audio focus and video sync | Block size follows the player, so measure delay |
| 255-tap FIR | 2.65 ms delay, under 0.1 dB change below 250 Hz | Skirt adds about 1 dB at 6.5 kHz at full lift |

## Delay budget, studio engine at 48 kHz

| Stage | Delay |
| --- | --- |
| Speech FIR, (255 - 1) / 2 samples | 2.65 ms |
| De-esser lookahead, 48 samples | 1.00 ms |
| Limiter lookahead, 48 samples | 1.00 ms |
| One 192-frame block | 4.00 ms |
| **Total added** | **8.65 ms** |

The device's own output delay is extra. The system engine's delay is not documented; its source asks for 10 ms frames by default, so assume it may exceed 10 ms until measured.

## Threads

- Audio thread: chain only. No allocation, locks or logging.
- Analyzer: runs on the service's main looper, ten short captures a second while sound plays and Auto is on, otherwise once a second. It is a few hundred operations per capture, so it needs no thread of its own.
- Interface: collects state. Curve values are read in the draw phase.

## Build order after the vote

1. **Device probe.** A tiny app with one switch and an obvious EQ change on session 0. Luke tests two streaming apps on each device. This decides whether Story 1 is possible.
2. System engine, service and honest status.
3. Fold and TV interface in the chosen theme.
4. Analyzer and automatic presets.
5. Studio engine and player.

If the probe fails on a device, the system engine is dropped there and the choice returns to Luke.
