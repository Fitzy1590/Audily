# Audily architecture

Describes Option A as revised in `SPEC.md`: one engine that controls Android's own effect. All steps of the build order exist.

## Audio paths

```mermaid
flowchart LR
  A[Other apps] --> M[Android mixer, session 0] --> D[Equalizer, then LoudnessEnhancer] --> O[Speakers or HDMI]
  M -. 8-bit mono .-> V[Visualizer]
  V --> N[ContentAudioAnalyzer]
  N --> R[Preset controller]
  U[Manual choice] --> R
  P[Playing app, from media sessions] --> R
  R --> D
```

## Layout

One Gradle module, `app`. Split it only when build time or reuse gives a reason.

```
app/src/main/java/com/fitzy/audily/
  audio/dsp/Preset.kt, EffectPlan.kt    preset table, and the values each setting produces
  audio/dsp/SoundEffects.kt             applies those values to Equalizer and LoudnessEnhancer
  audio/analyzer/ContentAudioAnalyzer.kt
  audio/engine/                         service, settings and night hours, restart receiver, sound check, playing app, tile, diagnostics
  SyncActivity.kt, ui/SyncScreen.kt     flash and beep test with the sound delay
  MeasureActivity.kt, ui/MeasureScreen.kt  the phone measures the sync test on a TV
  sync/                                 camera and microphone capture, and the arithmetic
  ui/QuickPanel.kt                      presets over the app that is playing
  ui/theme/                             colours, type, spacing
  ui/mobile/                            cover and unfolded layouts
  ui/tv/                                Shield layout and focus
```

## Decisions

| Decision | Reason | Cost |
| --- | --- | --- |
| Control Android's effect only | Android gives no access to other apps' samples, and Luke wants no player | No voice separation or wider stereo |
| Session 0 instead of playback capture | Capture copies audio and leaves the original playing; apps can refuse it | Session 0 is marked deprecated and varies by manufacturer |
| Notification access for the playing app | The only way an ordinary app may list media sessions | Luke must allow it, and some TVs have no screen for it |
| `Equalizer` and `LoudnessEnhancer` instead of `DynamicsProcessing` | They add no delay; it added 5 to 9 ms | Five wide bands, no compression per band, no real de-esser |
| `Visualizer` is created before the effects | Android runs these effects in creation order, and Audily must hear the original | Both effects are attached again when listening starts later |

The delay figures come from running Android's own code on a computer, see `SPEC.md`. Neither device has been measured.

## Threads

- Audio: runs in Android's audio service, not in Audily.
- Analyzer: runs on the service's main looper, ten short captures a second while sound plays and Auto is on, otherwise once a second. It is a few hundred operations per capture, so it needs no thread of its own.
- Interface: collects state. Curve values are read in the draw phase.

## Build order after the vote

1. **Device probe.** A tiny app with one switch and an obvious EQ change on session 0. Luke tests two streaming apps on each device. This decides whether Story 1 is possible.
2. System engine, service and honest status.
3. Fold and TV interface in the chosen theme.
4. Analyzer and automatic presets.
5. Playing app, a sound per app, and the quick panel. This replaced the studio engine and player, which Luke dropped.

If the probe fails on a device, the system engine is dropped there and the choice returns to Luke.
