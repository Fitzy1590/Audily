---
paths:
  - "app/src/main/AndroidManifest.xml"
  - "app/src/**/audio/engine/**"
---
# Security and privacy rules

- No internet permission. Audio is analysed in memory and never stored or sent.
- The diagnostics file names no app, account or sound. Logging is off until the user turns it on.
- A component is exported only when Android needs it to be, and then behind a system permission.
- Notification access is only for the playing app. Keep every notification type filtered off.
