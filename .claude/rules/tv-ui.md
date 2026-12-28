---
paths:
  - "app/src/**/ui/tv/**"
---
# TV UI rules

- Use `androidx.tv:tv-material` 1.1.0 (stable since 6 May 2026), not 1.0.0. Do not mix in phone Material 3 components. The device test app uses Compose Foundation only, for both devices.
- Focused item: 1.05x scale and a 3 dp gold border. Focus and selection must look different without relying on colour alone.
- Every control is reachable with the D-pad. Give each screen an initial focus, restore focus on return, and make Back leave one level.
- Left and Right adjust a focused slider; Up and Down leave it.
- Keep content 48 dp from the sides and 27 dp from the top and bottom. Body text is at least 18 sp.
- Shield can send Dolby or DTS straight to a receiver, which skips Audily. Show "Not processing" with the reason instead of an active state.
