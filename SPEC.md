# Feature specification: Audily

**Package**: `com.fitzy.audily`
**Created**: 2026-12-28
**Status**: Draft, Luke chose option A and theme 3 Contour on 2026-12-28. He heard session 0 effects work on both devices the same day
**Targets**: Samsung Galaxy Z Fold 6, Nvidia Shield TV 2019

Evidence tags: [ESTABLISHED] confirmed in a source that was opened, or calculated here. [PLAUSIBLE] inferred. [UNCERTAIN] verify before acting.

## The finding that shapes the design

Android does not let an ordinary app run its own sample processing on another app's audio. The brief describes one engine; two are needed.

| | System engine | Studio engine |
| --- | --- | --- |
| Works on | Other apps that play through Android's normal mixer | Files played inside Audily |
| Built with | `DynamicsProcessing` and `Visualizer` on session 0 | Audily's own 32-bit float chain |
| Sees the samples | No. Android runs the effect | Yes |

Evidence:

- `DynamicsProcessing` offers input gain, a multi-band EQ, a multi-band compressor, a second EQ and a limiter, each channel independent. [ESTABLISHED] [Source: [DynamicsProcessing](https://developer.android.com/reference/android/media/audiofx/DynamicsProcessing)]
- Attaching it to session 0, the global mix, logs a "deprecated" warning in the platform source. It is not documented as removed. [ESTABLISHED] [Source: [AOSP DynamicsProcessing.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/media/java/android/media/audiofx/DynamicsProcessing.java)]
- Playback capture gives an app a copy of another app's audio, after a consent prompt, and only if that app allows it. The documentation describes no way to replace the original, so processed audio would play on top of it. [ESTABLISHED] for the copy, [PLAUSIBLE] for the doubling. [Source: [Capture video and audio playback](https://developer.android.com/media/platform/av-capture)]
- Open-source projects report that Dolby passthrough and tunneled playback skip session 0 effects on TVs, and that one Android 11 TV box distorted. [UNCERTAIN] for Shield. [Source: [android-tv-volume-leveler](https://github.com/lukumaki/android-tv-volume-leveler)]
- Luke ran the device test app on the Fold 6 and the Shield and heard other apps' sound change on both. Which apps were tested was not recorded. [ESTABLISHED by ear]
- The limiter in `DynamicsProcessing` follows RMS level, not peaks, so it cannot guarantee a peak ceiling. Its threshold is set to -10 dBFS RMS to leave room for peaks. [ESTABLISHED for AOSP, a manufacturer may differ] [Source: [AOSP DPFrequency.cpp](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/media/libeffects/dynamicsproc/dsp/DPFrequency.cpp)]

## Feature feasibility

| Feature | Other apps | Audily's player |
| --- | --- | --- |
| Speech lift, 1-4 kHz | Yes, with EQ bands | Yes, linear-phase FIR |
| Warmth, 120-250 Hz | Yes, with EQ bands | Yes, low shelf |
| De-esser, 5-8 kHz | Approximate: a compressor band, no lookahead | Yes, with lookahead |
| Multi-band compression | Yes | Yes |
| 0-200% volume | Yes, limited, no zero-clipping guarantee | Yes, peak ceiling guaranteed by the limiter |
| 32-bit float chain | No | Yes |
| Automatic presets | Yes, from an 8-bit mono analysis feed | Yes, from the full signal |
| Vocal isolation for Sports | No. Channels cannot be combined | Partly: mid/side lift on stereo |
| Spatial expansion for Movies | No | Yes, mid/side width |
| Added delay under 10 ms | Unknown, must be measured | Yes by design: 8.65 ms |

## Conflicts in the brief and how they are resolved

1. **80 Hz high-pass versus full 20-250 Hz bass.** A 2nd-order 80 Hz filter cuts 60 Hz by 6.2 dB and 50 Hz by 8.8 dB. The strict bass rule wins. The rumble filter sits at 30 Hz, where 50 Hz loses 0.5 dB and 60 Hz loses 0.3 dB. A narrow 50/60 Hz hum notch is an optional switch, off by default. [ESTABLISHED, calculated]
2. **Linear-phase FIR and lookahead versus 10 ms.** They fit if the FIR is 255 taps: 2.65 ms FIR + 1.0 ms de-esser + 1.0 ms limiter + 4.0 ms block = 8.65 ms at 48 kHz. That is delay added by Audily, not total delay. Android's low-latency feature flag itself only promises 45 ms or less for output. [ESTABLISHED, calculated] [Source: [Audio latency](https://developer.android.com/ndk/guides/audio/audio-latency)]
3. **"Zero delay".** Not possible with any lookahead. The spec uses "under 10 ms added". Audily's own player also delays video to match reported audio time.
4. **Bit-perfect Music preset versus 48 kHz resampling and 200% volume.** Each of those changes the samples. Luke chose on 2026-12-28 to make music full and rich, so the Music preset adds gentle tone changes, without compression. Turning Audily off is the way to hear music untouched.
5. **+12 dB speech lift plus 200% volume.** Together they can add 18 dB. The limiter is always on, and the default lift is at most +4.5 dB.
6. **Compose TV 1.0.0.** `tv-material` 1.1.0 is the current stable release, so the spec uses it. [ESTABLISHED] [Source: [Compose for TV releases](https://developer.android.com/jetpack/androidx/releases/tv)]
7. **44 dp touch targets.** Kept as the floor; 48 dp is the design size.

## User scenarios and testing

### Story 1: Clearer speech in other apps (P1)

Luke turns Audily on, opens a video app and hears dialogue more clearly.

- **Independent test**: play the same clip with the effect off and on, on each device.
1. **Given** Audily is on, **when** another app plays through the normal mixer, **then** speech lift, warmth and compression are audible and the screen says "Processing".
2. **Given** the sound skips Android's mixer, or the effect loses control, **when** Luke opens Audily, **then** it says "Not processing" and gives the reason.
3. **Given** Audily is turned off, **when** audio continues, **then** the sound returns to normal without a click or a restart.

### Story 2: Presets that follow the content (P2)

- **Independent test**: feed recorded band energies to the analyzer with a fake clock.
1. **Given** TV / News is active, **when** the app is not playing a film and Music leads for 3.5 s without a break, **then** Music is applied.
2. **Given** Music has led for 3.4 s, **when** speech returns, **then** the preset does not change.
3. **Given** Luke chose a preset, **when** the content changes, **then** the choice stays until auto is turned back on.

### Story 3: Full-quality playback in Audily (P3)

- **Independent test**: run test tones through the chain in JVM tests, then play a local file.
1. **Given** a full-scale file at 200% volume, **when** any preset plays, **then** no output sample exceeds -1 dBFS.
2. **Given** a video file, **when** the chain is on, **then** picture and sound stay within 20 ms of their offset with the chain off.

### Story 4: Shield remote (P2)

1. **Given** the home screen, **when** Luke uses only the D-pad, **then** every control can be reached and changed.
2. **Given** any focused item, **then** it shows 1.05x scale and a 3 dp gold border.

### Edge cases

- A phone call, Bluetooth change, HDMI change or audio server restart: reattach once, then report the real state.
- Another equalizer app takes control: say so. Do not fight over priority.
- Microphone permission denied: auto presets and meters are off; manual presets still work.
- Folding while a slider is held: keep the last value.

## Requirements

- **FR-001**: The system engine MUST attach to session 0 and report one of: processing, not processing with a reason, or unsupported.
- **FR-002**: The studio engine MUST run in the order rumble filter, warmth shelf, de-esser, speech FIR, compressor, volume, limiter.
- **FR-003**: Speech lift MUST be adjustable from 0 to +12 dB around 2.5 kHz, with the default set by the preset.
- **FR-004**: With speech lift at +12 dB, the FIR MUST change 20-250 Hz by no more than 0.1 dB.
- **FR-005**: The analyzer MUST wait 3.5 s of uninterrupted lead before switching presets.
- **FR-006**: Volume MUST run from 0% to 200% (+6.02 dB) with the limiter always on.
- **FR-007**: The interface MUST show which features are unavailable for the current source.
- **FR-008**: Audio MUST NOT be stored or sent. The app does not request the internet permission.
- **FR-009**: Diagnostic logging MUST be off by default. One tap exports a redacted `.txt` with system details, state and timestamped errors.
- **FR-010**: Background operation MUST use a foreground service with a visible notification and a stop action.

### Presets

| Preset | Speech lift | Warmth | Bass shelf | Air above 8 kHz | De-esser | Compression | Studio engine only |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TV / News | +4 dB | +3 dB | +1.5 dB | +1.5 dB | Light | Light | |
| Movies | +3 dB | +2 dB | +3 dB | +1.5 dB | Light | Medium | Wider stereo |
| Music | +1 dB | +1 dB | +2 dB | +1.5 dB | Off | Off | |
| Sports | +4 dB | +2.5 dB | +1 dB | +1 dB | Light | Medium | Mid-channel lift |
| Gaming | +3 dB, 2-5 kHz | +1.5 dB | +2 dB | +2 dB | Off | Light | |
| Night | +4.5 dB | +2 dB | -3 dB | 0 dB | Light | Heavy | |

Retuned for version 0.3 after Luke said on 2026-12-28 that speech lift was barely better than off and that voices must not be thinned out; the goal is full and rich. Every speech lift is now balanced by warmth, and compressor make-up keeps processed sound at least as loud as the original.

Auto chooses between TV / News, Movies, Music and Gaming only. It uses how much the level moves between captures, the share of bass, and whether the app declares a film, speech or a game. It never chooses Sports, which sound alone cannot tell from other speech, or Night. Android hides which app is playing, so presets cannot be pinned per app.

These are starting values to tune by ear. Night lowers bass on purpose, so it is the one exception to the bass rule.

## Success criteria

- **SC-001**: JVM tests measure FIR gain at 2.5 kHz within 0.5 dB of the setting, and delay of exactly 127 samples.
- **SC-002**: No limiter output sample exceeds -1 dBFS across noise, sweep and full-scale square inputs at 200%.
- **SC-003**: Processing one 192-frame block takes under 1 ms at the 99th percentile on each device.
- **SC-004**: On both devices, Luke confirms by ear that the system engine changes sound in at least two streaming apps.
- **SC-005**: Presets change at most once per 3.5 s in a 30-minute mixed-content recording.
- **SC-006**: No touch target is below 44 dp, and the whole TV interface works by D-pad.

## Assumptions

- Minimum Android version is 9 (API 28), where `DynamicsProcessing` was added.
- Personal use first. A Play Store release would need a review of the foreground service type and microphone permission.
- Option B, if chosen, keeps Story 1 with manual EQ, Story 4, and FR-001, 006 to 010. It drops the analyzer, de-esser and studio engine.
