# Feature specification: Audily

**Package**: `com.fitzy.audily`
**Created**: 2026-12-28
**Status**: Draft, Luke chose option A and theme 3 Contour on 2026-12-28 and heard session 0 effects work on both devices the same day
**Targets**: Samsung Galaxy Z Fold 6, Nvidia Shield TV 2019

Evidence tags: [ESTABLISHED] confirmed in a source that was opened, or calculated here. [PLAUSIBLE] inferred. [UNCERTAIN] verify before acting.

## The finding that shapes the design

Android does not let an ordinary app run its own sample processing on another app's audio. Audily therefore sets Android's own effect and never processes samples itself. On 2026-12-28 Luke said no audio player is needed, which removed the planned second engine for files played inside Audily.

Evidence:

- `Equalizer` and `LoudnessEnhancer` are the two effects that Android's compatibility rules require. [ESTABLISHED] [Source: [Android 14 CDD](https://source.android.com/docs/compatibility/14/android-14-cdd)]
- Audily was measured by compiling Android's own effect code and passing noise through it at 48 kHz, with buffers of 192, 960 and 1024 frames. `DynamicsProcessing`, used up to version 0.10, came out 256 to 448 samples late (5.3 to 9.3 ms). `Equalizer` followed by `LoudnessEnhancer` came out 0 samples late. [ESTABLISHED for AOSP code, not measured on either device, where a manufacturer may differ] [Source: [EffectBundle.cpp](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/media/libeffects/lvm/wrapper/Bundle/EffectBundle.cpp), [EffectLoudnessEnhancer.cpp](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/media/libeffects/loudness/EffectLoudnessEnhancer.cpp)]
- `BassBoost` also adds no delay, but it lowered 45 Hz by about 10 dB against the rest, so it is not used. [ESTABLISHED for AOSP code]
- Attaching effects to session 0, the global mix, is marked deprecated in the platform source. It is not documented as removed. [ESTABLISHED] [Source: [AOSP DynamicsProcessing.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/media/java/android/media/audiofx/DynamicsProcessing.java)]
- Playback capture gives an app a copy of another app's audio, after a consent prompt, and only if that app allows it. The documentation describes no way to replace the original, so processed audio would play on top of it. [ESTABLISHED] for the copy, [PLAUSIBLE] for the doubling. [Source: [Capture video and audio playback](https://developer.android.com/media/platform/av-capture)]
- Open-source projects report that Dolby passthrough and tunneled playback skip session 0 effects on TVs, and that one Android 11 TV box distorted. [UNCERTAIN] for Shield. [Source: [android-tv-volume-leveler](https://github.com/lukumaki/android-tv-volume-leveler)]
- Luke ran the device test app on the Fold 6 and the Shield and heard other apps' sound change on both. Which apps were tested was not recorded. [ESTABLISHED by ear]
- `LoudnessEnhancer` holds back peaks above about -8 dBFS, reacting in 1 ms and letting go in 15 ms. With recordings already at full scale and volume at 200%, brief peaks still reached 0 dBFS, so there is no guarantee against clipping there. The cost on very loud deep bass is some distortion: 4 to 6% on a full-scale 50 Hz tone, none at -12 dBFS. [ESTABLISHED for AOSP code]

## Feature feasibility

| Feature | Other apps |
| --- | --- |
| Speech lift, 1-4 kHz | Yes, with EQ bands |
| Warmth, 120-250 Hz | Yes, with EQ bands |
| De-esser | Only a fixed cut of the top end. Reacting to single S sounds needs the engine that adds delay |
| Compression | Peaks only, all frequencies together |
| 0-200% volume | Yes, limited, no zero-clipping guarantee |
| Automatic presets | Yes, from an 8-bit mono analysis feed |
| Vocal isolation for Sports | No. Channels cannot be combined |
| Spatial expansion for Movies | No |
| No added delay | 0 samples in Android's own code. Not measured on the devices |

## Conflicts in the brief and how they are resolved

1. **80 Hz high-pass versus full 20-250 Hz bass.** A 2nd-order 80 Hz filter cuts 60 Hz by 6.2 dB and 50 Hz by 8.8 dB. The strict bass rule wins. There is no high-pass filter. [ESTABLISHED, calculated]
2. **Under 10 ms of delay, or "zero delay".** Android runs the effects, so Audily can only choose which. Since 0.11 it uses the two that add none in Android's own code. Delay from streaming apps, HDMI, the TV and the soundbar is outside Audily.
3. **32-bit float chain and linear-phase filter.** Not possible on other apps' sound.
4. **Bit-perfect Music preset versus 48 kHz resampling and 200% volume.** Each of those changes the samples. Luke chose on 2026-12-28 to make music full and rich, so the Music preset adds gentle tone changes and deeper bass. Turning Audily off is the way to hear music untouched.
5. **+12 dB speech lift plus 200% volume.** Together they can add 18 dB. Peaks are always held back, and the default lift is at most +4 dB.
6. **Compose TV 1.0.0.** `tv-material` 1.1.0 is the current stable release, so the spec uses it. [ESTABLISHED] [Source: [Compose for TV releases](https://developer.android.com/jetpack/androidx/releases/tv)]
7. **44 dp touch targets.** Kept as the floor; 48 dp is the design size.

## User scenarios and testing

### Story 1: Clearer speech in other apps (P1)

Luke turns Audily on, opens a video app and hears dialogue more clearly.

- **Independent test**: play the same clip with the effect off and on, on each device.
1. **Given** Audily is on, **when** another app plays through the normal mixer, **then** speech lift and warmth are audible and the screen says "Processing".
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

### Story 6: Sound and picture arrive together (P1)

Luke heard voices slightly out of sync on the Shield with 0.10, and sound possibly slightly early with 0.11. No offset has been measured there.

1. **Given** the sync test is open, **when** the bars meet, **then** a flash and a beep that start together in the file show any offset, with Audily on or off.
2. **Given** sound arrives early, **when** Luke raises "Delay sound", **then** all sound is held back by about 4, 10, 20, 40 or 85 ms. In Android's own code nothing else changes. With buffers of 1024 frames the delay is 1 to 21 ms shorter.
3. **Given** sound arrives late, **then** the screen says to keep the delay off and use the TV device's own setting, because Audily cannot make sound earlier.

### Story 7: Night by the clock (P2)

1. **Given** "Use Night from 22:00 to 07:00" is on and Audily is on, **when** 22:00 passes, **then** Night is applied. At 07:00 the earlier sound returns.
2. **Given** Luke picks another preset during the night, **then** it stays.

### Story 8: Back after a restart (P2)

1. **Given** Audily was on, **when** the device restarts or the app is updated, **then** Audily turns itself on again. If Luke had turned it off, it stays off.

### Story 9: Keyboard (P3)

1. **Given** the main screen or quick panel and a keyboard, **then** 1 to 6 pick a preset in the order of the preset table, A switches Auto and P switches Audily.

### Story 7: The phone measures the TV's sync (P1)

On 2026-12-30 Luke asked for a test that finds the delay, shows it, and lets them set it. The Shield has no camera or usable microphone, so the phone measures and Luke sets the result on the TV. Sending it over the network would need the internet permission, which FR-008 rules out.

1. **Given** the sync test runs on the TV, **when** Luke starts the measurement on the phone, **then** after 25 seconds the phone shows how early or late the sound is, a margin, and the delay to set.
2. **Given** a flash or a beep is missing, or they do not line up, **then** the phone says which and shows no number.
3. **Given** sound is late, **then** the phone advises the TV device's own setting, because Audily cannot make sound earlier.

Android stamps camera frames and microphone samples on one clock on phones that report a `REALTIME` camera clock. The margin adds an estimated 10 ms for the camera and microphone paths, or 40 ms without that clock. [UNCERTAIN: neither figure has been measured on the Fold 6]

### Edge cases

- A phone call, Bluetooth change, HDMI change or audio server restart: reattach once, then report the real state.
- Another equalizer app takes control: say so. Do not fight over priority.
- Microphone permission denied: auto presets and meters are off; manual presets still work.
- Folding while a slider is held: keep the last value.

## Requirements

- **FR-001**: The system engine MUST attach to session 0 and report one of: processing, not processing with a reason, or unsupported.
- **FR-002**: Audily's effects MUST add 0 samples of delay in Android's own code, unless the user turns on "Delay sound". It is off by default.
- **FR-003**: Speech lift MUST be adjustable from 0 to +12 dB around 3.6 kHz, with the default set by the preset.
- **FR-004**: With speech lift at +12 dB, the lift itself MUST NOT change 60 Hz by more than 0.5 dB.
- **FR-005**: The analyzer MUST wait 3.5 s of uninterrupted lead before switching presets.
- **FR-006**: Volume MUST run from 0% to 200% (+6.02 dB) with peaks held back at all times. When loud sound leaves little room for the boost, the screen MUST say so.
- **FR-007**: The interface MUST show which features are unavailable for the current source.
- **FR-008**: Audio and camera pictures MUST NOT be stored or sent. The camera and the microphone run only on the measuring screen. The app does not request the internet permission. Notification access is used only to find the playing app, and every notification type is switched off.
- **FR-009**: Diagnostic logging MUST be off by default. One tap exports a redacted `.txt` with system details, state and timestamped errors.
- **FR-010**: Background operation MUST use a foreground service with a visible notification and a stop action.
- **FR-011**: Loudness matching MUST change an app's level by -3 to +6 dB at most, no faster than 1 dB a second, and MUST stay off when the device volume is unknown and not full.

### Presets

| Preset | Speech lift | Warmth | Deep bass | Top end | Soften S sounds | Raise quiet sound |
| --- | --- | --- | --- | --- | --- | --- |
| TV / News | +4 dB | +4 dB | +3 dB | +2 dB | Off | +2 dB |
| Movies | +4 dB | +3.5 dB | +4 dB | +2.5 dB | Off | +2 dB |
| Music | +2 dB | +1 dB | +5 dB | +3 dB | Off | +2 dB |
| Sports | +4 dB | +3 dB | +5 dB | +2 dB | Off | +2 dB |
| Gaming | +4 dB, upper voice only | +2 dB | +4 dB | +2 dB | Off | +2 dB |
| Night | +4 dB | +4.5 dB | -5 dB | +1 dB | Light | +5 dB |

The equalizer has five wide bands: 60, 230, 910, 3600 and 14000 Hz. `EffectPlan.kt` turns the table into their gains. Every preset is set to make typical quiet sound about 2 dB louder (Night 5 dB), and loud sound a little quieter.

Version 0.11 was tuned by running recordings through Android's code for both engines. At equal loudness and -22 dB, Sports has 0.9 to 1.8 dB more energy at 25 to 120 Hz than 0.10 had, Music 1.0 to 1.8 dB, except that Sports speech below 60 Hz is 0.2 dB lower. 1 to 4 kHz in TV / News speech is within 0.2 dB of 0.10. Not yet judged by ear.

Tuning history, all judged by Luke on 2026-12-28 at equal loudness. Version 0.7 made no real difference to voices. Version 0.8, with +9 dB of speech lift, sounded very thin, less bassy and less natural than the original. In the simulation it had dropped 400 to 630 Hz by 4 to 5 dB while raising 1.6 to 4 kHz by 3 to 4 dB. Version 0.9 spreads warmth up to 1 kHz, keeps the lift within 3 dB of the lower middle, and uses light compression. The comparison offers Warm (+2 dB lift), Balanced (+4 dB) and Clear (+6 dB) so that Luke can choose by ear.

Auto chooses between TV / News, Movies, Music and Gaming only. It uses how much the level moves between captures, the share of bass, and whether the app declares a film, speech or a game. It never chooses Sports, which sound alone cannot tell from other speech, or Night. With notification access, Android also names the playing app. Auto then uses the sound Luke kept for that app first, Movies for the main film apps, Gaming for games and TV / News for news apps. Only then does it go by the sound.

These are starting values to tune by ear. Night lowers bass on purpose, so it is the one exception to the bass rule.

## Success criteria

- **SC-004**: On both devices, Luke confirms by ear that the system engine changes sound in at least two streaming apps.
- **SC-005**: Presets change at most once per 3.5 s in a 30-minute mixed-content recording.
- **SC-006**: No touch target is below 44 dp, and the whole TV interface works by D-pad.

## Assumptions

- Minimum Android version is 9 (API 28), chosen when the engine used `DynamicsProcessing`.
- Personal use first. A Play Store release would need a review of the foreground service type and microphone permission.
- The Shield feeds a Sonos Beam, generation unknown. Audily needs stereo sound there, because surround passthrough can skip it.
