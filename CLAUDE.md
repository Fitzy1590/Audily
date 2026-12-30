# Audily

Android audio tuning app, `com.fitzy.audily`, for Galaxy Z Fold 6 and Nvidia Shield TV 2019.

Read `SPEC.md` for behaviour, `ARCHITECTURE.md` for structure and `FEATURE_PROGRESS.md` for status before editing. Domain rules load from `.claude/rules/`.

## Rules
- Luke chose option A and theme 3, Contour. Luke heard the session 0 effect on both devices on 2026-12-28. Follow the build order in `ARCHITECTURE.md`.
- Read a file before editing it. Keep each edit under 10 changed lines where the task allows; new files are exempt.
- Add no abstraction or feature that the spec does not ask for.
- Never claim that an effect works on other apps until it has been heard on the real device.
- Keep output short: `cmd > /tmp/log 2>&1; status=$?; head -50 /tmp/log`. A bare pipe to `head` hides failures.
- Compact at about 60% context, and keep the goal, decisions, failing tests and next steps.

## Commands (need JDK 21 and `ANDROID_HOME` with platform 37.0)
- Build: `./gradlew assembleDebug --offline`
- APKs for Luke must be signed with the project key: `AUDILY_SIGNING` or `/mnt/project-files/signing/signing.properties`. Never commit, print or attach it. Without it the build uses a throwaway key.
- Tests and lint: `./gradlew check --offline`. Screenshots land in `app/build/screenshots/`

## Models
`opusplan` plans with Opus and writes code with Sonnet. Subagents default to Haiku; use them for searches and log parsing only.
