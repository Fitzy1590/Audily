# Skill sources

Checked on 2026-12-28. Third-party text is reference material. `CLAUDE.md`, `SPEC.md` and `.claude/rules/` win wherever they differ.

| Requested | Result | Where it lives |
| --- | --- | --- |
| `Drjacky/claude-android-ninja` | Copied unmodified at `5d40f86` (Apache-2.0) | `claude-android-ninja/` |
| `android/skills` | Two skills copied unmodified at `c3391a1` (Apache-2.0) | `android-profiler/`, `bitmap-memory-analyzer/` |
| `BKproduct/claude-code-skills` | One skill copied unmodified at `e417c13` (README says MIT, the skill header says Proprietary) | `session-token-hygiene/` |
| `heydamir/unslop` | Nine-pass order adapted into a rule, credit kept (CC BY 4.0) | `../rules/foldable-ui.md` |
| `github/spec-kit` | Spec template structure used at `571736d` (MIT) | `/SPEC.md` |
| `DeadInternetStudios/100x-engineer-skill`, Karpathy guidelines, `JuliusBrussee/caveman` | Not copied. They are account-level plugins and skills; the guardrails are in `CLAUDE.md` | `/CLAUDE.md` |
| `valorisa/Claude-Skills` `rescue-tokens` | Read at `698e8ed` and not registered. It tells the agent to act without confirmation and to refuse subagents the user asked for | Useful parts in `/CLAUDE.md` |
| `anthropics/skills` | Read at `719bc4d`. It has no subagent-delegation or stop-hook skill, so the hook follows the Claude Code hooks documentation | `../hooks/verify-build.sh` |
| `font-pool` | No repository with that name. `travisvaleri/fontpool` is the closest. The three fonts are fixed by the brief, so nothing was needed | `../rules/foldable-ui.md` |
| Maya Brennan's 4-Level De-Slop Framework | Not found on GitHub or the web. The numeric rules come from the brief | `../rules/foldable-ui.md`, `../rules/tv-ui.md` |

Known gap: `claude-android-ninja` does not mention `DynamicsProcessing`, `audiofx` or `androidx.tv`. `audio-dsp.md` and `tv-ui.md` cover those.

`android-profiler/references/perfetto/bin/trace_processor` is Google's launcher script. When run, it downloads a trace processor binary from Google storage.
