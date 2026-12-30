---
paths:
  - "app/src/**/ui/**"
---
# Phone and foldable UI rules

- Spacing steps: 4, 8, 16, 24, 32 dp. Touch targets are 48 dp, never below 44 dp.
- Choose layouts from window size class and fold posture, never from the device model.
- Folded: one column. Unfolded: curve and controls side by side, with nothing interactive across the hinge.
- Preserve preset, volume and scroll position when folding.
- Theme: Contour, chosen by Luke on 2026-12-28. It replaces the colours in the brief. Canvas `#0E1013`, surface `#17191E`, line `#2B2F36`, text `#F2F2EF`, muted text `#A0A4AB`, gold `#E0BC5A` for the brand, selection and response curve, green `#35C48D` for active state only. No cyan. Corners are 24 dp.
- The main visual is one live response curve of what Audily is changing, with the speech peak marked in dB. Use the Contour previews in `VOTING_CARD.html` as the reference.
- Fonts: Space Grotesk for headings, Inter for controls, JetBrains Mono with tabular figures for Hz, ms and dB. Bundle them.
- Refine in this order, each across the whole screen: spacing, colour, icons, copy, type, layout, details, visuals, motion. Adapted from unslop by Damir Sokolovsky (@heydamir), CC BY 4.0.
- No glow, gradient text, emoji, all-caps labels or hype copy. Labels are sentence case.
- Never show a processing state or reading that the engine has not reported.
- Draw the curve in one `Canvas`; read its state in the draw phase so it does not recompose.
