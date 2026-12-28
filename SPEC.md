# Feature specification: Audily

**Package**: `com.fitzy.audily`
**Created**: 2026-12-28
**Status**: Draft, Luke chose option A and theme 3 Contour on 2026-12-28 and heard session 0 effects work on both devices the same day
**Targets**: Samsung Galaxy Z Fold 6, Nvidia Shield TV 2019

Evidence tags: [ESTABLISHED] confirmed in a source that was opened, or calculated here. [PLAUSIBLE] inferred. [UNCERTAIN] verify before acting.

## The finding that shapes the design

Android does not let an ordinary app run its own sample processing on another app's audio. Audily therefore sets Android's own effect and never processes samples itself. On 2026-12-28 Luke said no audio player is needed, which removed the planned second engine for files played inside Audily.

Evidence:

- `DynamicsProcessing` offers input gain, a multi-band EQ, a multi-band compressor, a second EQ and a limiter, each channel independent. [ESTABLISHED] [Source: [DynamicsProcessing](https://developer.android.com/reference/android/media/audiofx/DynamicsProcessing)]
- Attaching it to session 0, the global mix, logs a "deprecated" warning in the platform source. It is not documented as removed. [ESTABLISHED] [Source: [AOSP DynamicsProcessing.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/media/java/android/media/audiofx/DynamicsProcessing.java)]
- Playback capture gives an app a copy of another app's audio, after a consent prompt, and only if that app allows it. The documentation describes no way to replace the original, so processed audio would play on top of it. [ESTABLISHED] for the copy, [PLAUSIBLE] for the doubling. [Source: [Capture video and audio playback](https://developer.android.com/media/platform/av-capture)]
- Open-source projects report that Dolby passthrough and tunneled playback skip session 0 effects on TVs, and that one Android 11 TV box distorted. [UNCERTAIN] for Shield. [Source: [android-tv-volume-leveler](https://github.com/lukumaki/android-tv-volume-leveler)]
- Luke ran the device test app on the Fold 6 and the Shield and heard other apps' sound change on both. Which apps were tested was not recorded. [ESTABLISHED by ear]
- The limiter in `DynamicsProcessing` follows RMS level, not peaks, so it cannot guarantee a peak ceiling. Its threshold is -10 dBFS RMS up to 100% volume to leave room for peaks. [ESTABLISHED for AOSP, a manufacturer may differ] [Source: [AOSP DPFrequency.cpp](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/media/libeffects/dynamicsproc/dsp/DPFrequency.cpp)]

## Feature feasibility

| Feature | Other apps |
| --- | --- |
| Speech lift, 1-4 kHz | Yes, with EQ bands |
| Warmth, 120-250 Hz | Yes, with EQ bands |
| De-esser, 5-8 kHz | Approximate: a compressor band, no lookahead |
| Multi-band compression | Yes |
| 0-200% volume | Yes, limited, no zero-clipping guarantee |
| Automatic presets | Yes, from an 8-bit mono analysis feed |
| Vocal isolation for Sports | No. Channels cannot be combined |
| Spatial expansion for Movies | No |
| Added delay under 10 ms | Unknown, must be measured |

## Conflicts in the brief and how they are resolved

1. **80 Hz high-pass versus full 20-250 Hz bass.** A 2nd-order 80 Hz filter cuts 60 Hz by 6.2 dB and 50 Hz by 8.8 dB. The strict bass rule wins. There is no high-pass filter. [ESTABLISHED, calculated]
2. **Under 10 ms of delay, or "zero delay".** Android runs the effect, so Audily cannot set its delay. It must be measured.
3. **32-bit float chain and linear-phase filter.** Not possible on other apps' sound.
4. **Bit-perfect Music preset versus 48 kHz resampling and 200% volume.** Each of those changes the samples. Luke chose on 2026-12-28 to make music full and rich, so the Music preset adds gentle tone changes, without compression. Turning Audily off is the way to hear music untouched.
5. **+12 dB speech lift plus 200% volume.** Together they can add 18 dB. The limiter is always on, and the default lift is at most +4 dB.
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

### Story 3: Quick switching and a sound per app (P1)

1. **Given** something is playing, **when** Luke opens the quick panel from the Fold's quick settings, the notification or the Shield launcher, **then** it appears over that app and stays open while presets are compared.
2. **Given** Audily may see which app is playing, **when** Luke chooses "Always use", **then** Auto returns to that preset and tuning whenever that app plays.
3. **Given** Luke picks another preset by hand, **then** it stays until Auto is turned back on.

### Story 5: Hearing whether Audily is better or only louder (P1)

Luke pointed out on 2026-12-28 that louder sound can pass for better sound. In a simulation on seven recordings, version 0.6 made quiet sound (-27 dB) 5 to 7 dB louder with every preset but Music, and sound at -14 dB hardly louder.

1. **Given** sound has played for a few seconds, **when** Luke chooses "Compare at the same loudness", **then** Original and the enhanced sounds play about equally loud, by lowering the louder one.
2. **Given** a comparison is running, **then** Auto, volume and loudness matching change nothing.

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
- **FR-002**: Compression thresholds MUST follow the device's volume where that volume is applied before the effect, and MUST stop following it when the mix shows otherwise.
- **FR-003**: Speech lift MUST be adjustable from 0 to +12 dB around 2.5 kHz, with the default set by the preset.
- **FR-004**: With speech lift at +12 dB, the lift itself MUST NOT change anything below 120 Hz.
- **FR-005**: The analyzer MUST wait 3.5 s of uninterrupted lead before switching presets.
- **FR-006**: Volume MUST run from 0% to 200% (+6.02 dB) with the limiter always on. The limit rises from -10 to -6 dBFS RMS between 100% and 200%. When loud sound leaves little room for the boost, the screen MUST say so.
- **FR-007**: The interface MUST show which features are unavailable for the current source.
- **FR-008**: Audio MUST NOT be stored or sent. The app does not request the internet permission. Notification access is used only to find the playing app, and every notification type is switched off.
- **FR-009**: Diagnostic logging MUST be off by default. One tap exports a redacted `.txt` with system details, state and timestamped errors.
- **FR-010**: Background operation MUST use a foreground service with a visible notification and a stop action.
- **FR-011**: Loudness matching MUST change an app's level by -3 to +6 dB at most, no faster than 1 dB a second, and MUST stay off when the device volume is unknown and not full.

### Presets

| Preset | Speech lift | Warmth | Bass shelf | Air above 8 kHz | De-esser | Compression |
| --- | --- | --- | --- | --- | --- | --- |
| TV / News | +4 dB | +4.5 dB | +1.5 dB | +1 dB | Light | Light |
| Movies | +4 dB | +4.5 dB | +2.5 dB | +1 dB | Light | Light |
| Music | +1 dB | +1 dB | +2 dB | +1.5 dB | Off | Off |
| Sports | +4 dB | +4.5 dB | +1 dB | +1 dB | Light | Light |
| Gaming | +3 dB, 2-5 kHz | +2 dB | +2 dB | +1.5 dB | Off | Light |
| Night | +4 dB | +4.5 dB | -4 dB | 0 dB | Light | Medium |

Tuning history, all judged by Luke on 2026-12-28 at equal loudness. Version 0.7 made no real difference to voices. Version 0.8, with +9 dB of speech lift, sounded very thin, less bassy and less natural than the original. In the simulation it had dropped 400 to 630 Hz by 4 to 5 dB while raising 1.6 to 4 kHz by 3 to 4 dB. Version 0.9 spreads warmth up to 1 kHz, keeps the lift within 3 dB of the lower middle, and uses light compression. The comparison offers Warm (+2 dB lift), Balanced (+4 dB) and Clear (+6 dB) so that Luke can choose by ear.

Auto chooses between TV / News, Movies, Music and Gaming only. It uses how much the level moves between captures, the share of bass, and whether the app declares a film, speech or a game. It never chooses Sports, which sound alone cannot tell from other speech, or Night. With notification access, Android also names the playing app. Auto then uses the sound Luke kept for that app first, Movies for the main film apps, Gaming for games and TV / News for news apps. Only then does it go by the sound.

These are starting values to tune by ear. Night lowers bass on purpose, so it is the one exception to the bass rule.

## Success criteria

- **SC-004**: On both devices, Luke confirms by ear that the system engine changes sound in at least two streaming apps.
- **SC-005**: Presets change at most once per 3.5 s in a 30-minute mixed-content recording.
- **SC-006**: No touch target is below 44 dp, and the whole TV interface works by D-pad.

## Assumptions

- Minimum Android version is 9 (API 28), where `DynamicsProcessing` was added.
- Personal use first. A Play Store release would need a review of the foreground service type and microphone permission.
- The Shield feeds a Sonos Beam, generation unknown. Audily needs stereo sound there, because surround passthrough can skip it.
