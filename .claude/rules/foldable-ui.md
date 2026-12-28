---
paths:
  - "app/src/**/ui/**"
---
# Phone and foldable UI rules

- Spacing steps: 4, 8, 16, 24, 32 dp. Touch targets are 48 dp, never below 44 dp.
- Choose layouts from window size class and fold posture, never from the device model.
- Folded: one column. Unfolded: spectrum and controls side by side, with nothing interactive across the hinge.
- Preserve preset, volume and scroll position when folding.
- Colours: canvas `#0B0E14`, gold `#D3A625` for the brand and the one selected item, cyan `#00F2FE` for live meters only, emerald `#10B981` for active state only. The chosen voting-card theme may change these.
- Fonts: Space Grotesk for headings, Inter for controls, JetBrains Mono with tabular figures for Hz, ms and dB. Bundle them.
- Refine in this order, each across the whole screen: spacing, colour, icons, copy, type, layout, details, visuals, motion. Adapted from unslop by Damir Sokolovsky (@heydamir), CC BY 4.0.
- No glow, gradient text, emoji, all-caps labels or hype copy. Labels are sentence case.
- Never show a processing state or reading that the engine has not reported.
- Draw the spectrum in one `Canvas`; read its state in the draw phase so it does not recompose.
