# Feature progress

Updated 2026-12-30.

## Phase 1: architecture

- [x] Repository audit: only `README.md` existed. No `CLAUDE.md`, `SPEC.md`, code or build
- [x] Skill review and ingestion, results in `.claude/skills/SOURCES.md`
- [x] Path-scoped rules, settings and build stop hook
- [x] `SPEC.md` and `ARCHITECTURE.md`
- [x] `VOTING_CARD.html` with four themes
- [x] Theme vote: 3. Contour
- [x] Option vote: A, full suite

## Phase 2: code

- [x] Gradle project and session 0 device test app
- [x] Probe result on Galaxy Z Fold 6: other apps' sound changed
- [x] Probe result on Nvidia Shield TV 2019: other apps' sound changed
- [x] System engine, service and status. Not yet heard on a device
- [x] Fold and TV interface. Not yet seen on a device
- [ ] Tune the preset values by ear. Version 0.7 made no real difference at equal loudness; 0.8 sounded thin and unnatural; 0.9 offers three voice sounds to choose from; on 2026-12-29 Luke called the sound much clearer; 0.11 adds deep bass to Sports and Music
- [x] Content analyzer and automatic presets. Not yet tried on a device
- [x] Playing app, a sound per app, and the quick panel. Not yet tried on a device
- [x] Engine with no added delay (0.11): 0 samples in Android's own code, against 5 to 9 ms before. Not yet heard or measured on a device
- [x] Loudness matching between apps. Not yet heard on a device
- [x] Comparison with the original at equal loudness. Not yet heard on a device
- [x] Sync test and sound delay (0.12). Not yet tried on a device
- [x] Night by the clock, back after restart, keyboard shortcuts (0.13). Unit tested, not tried on a device
- [x] Audit fixes (0.13): app name kept out of diagnostics, sync video restarts on return, notification rebuilt only on a preset change, app name loaded once, Auto permission survives a fold
- [x] Colours from 2026-12-30 (0.13). Seen in rendered screenshots, not on a device
- [x] Sync measurement with the phone (0.15). Proven on made-up signals only, not yet tried on a device
- Dropped by Luke: studio engine and player

## Open risks

- After a restart, Android may not let Audily hear the mix until it is opened once, which would pause Auto and loudness matching. Untested.

- Equal loudness is estimated, usually within 1.4 dB and at most 2.2 dB out against Android's own code. Judge presets by tone, not by a small level difference.
- The analyzer limits come from three speech and five music recordings, so expect wrong picks. Drum and bass sounds like speech to the level measure and is caught only by its bass.
- Session 0 effects are deprecated, so a system update could remove them.
- On sound that is already loud, 200% adds 1 to 2 dB, not 6, and deep bass can distort slightly.
- Luke heard voices slightly out of sync on the Shield with 0.10. Its 5 to 9 ms may not be the whole cause.
- A manufacturer may replace Android's effects, so delay and tone on each device are unproven. Diagnostics name the effects in use.
- Luke's Shield has no screen for notification access, so a computer with adb is needed.
- Some video apps may pause when the quick panel opens over them.
- Shield passthrough audio may skip Audily entirely.
- The cloud environment has no Android SDK by default. Each new session must install it, or a setup script should.
- Debug builds are signed with a key made per machine, so a build from another session needs the old app uninstalled first.
- The test app targets API 36. API 37 tightens background audio, so check that before raising it.
