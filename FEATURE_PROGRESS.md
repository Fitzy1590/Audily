# Feature progress

Updated 2026-12-28.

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
- [ ] Tune the preset values by ear
- [x] Content analyzer and automatic presets. Not yet tried on a device
- [ ] Studio engine and player

## Open risks

- The analyzer limits come from three speech and five music recordings, so expect wrong picks. Drum and bass sounds like speech to the level measure and is caught only by its bass.
- Session 0 effects are deprecated, so a system update could remove them.
- The system limiter follows RMS, so loud peaks can still clip at 200% volume.
- The hum notch switch in SPEC.md is not built.
- Shield passthrough audio may skip Audily entirely.
- The cloud environment has no Android SDK by default. Each new session must install it, or a setup script should.
- Debug builds are signed with a key made per machine, so a build from another session needs the old app uninstalled first.
- The test app targets API 36. API 37 tightens background audio, so check that before raising it.
