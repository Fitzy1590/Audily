# Audily

Android audio tuning app, `com.fitzy.audily`, for Galaxy Z Fold 6 and Nvidia Shield TV 2019.

Read `SPEC.md` for behaviour, `ARCHITECTURE.md` for structure and `FEATURE_PROGRESS.md` for status before editing. Domain rules load from `.claude/rules/`.

## Rules
- No application code until Luke picks an option on the voting card.
- Read a file before editing it. Keep each edit under 10 changed lines where the task allows; new files are exempt.
- Add no abstraction or feature that the spec does not ask for.
- Never claim that an effect works on other apps until it has been heard on the real device.
- Keep output short: `cmd > /tmp/log 2>&1; status=$?; head -50 /tmp/log`. A bare pipe to `head` hides failures.
- Compact at about 60% context, and keep the goal, decisions, failing tests and next steps.

## Commands (once the Gradle project exists)
- Build: `./gradlew assembleDebug --offline`
- Tests and lint: `./gradlew check --offline`

## Models
`opusplan` plans with Opus and writes code with Sonnet. Subagents default to Haiku; use them for searches and log parsing only.
