---
paths:
  - "rust/**"
  - "app/src/**/nativebridge/**"
---
# Native (Rust) audio rules

These apply only if native code is added. See `docs/hybrid-rust/SPEC.md`.

- Rust can only process samples an app owns. It cannot touch other apps' sound, so never route `SoundEffects` work through it.
- The audio callback does not allocate, lock, log, call into the JVM or panic. Test allocation with a counting allocator.
- No panic crosses the C ABI: wrap every export in `catch_unwind` and return a status code.
- Handles are opaque `jlong` values. One owner destroys them, after the stream has stopped.
- Audio stays native. Kotlin reads meters and spectrum through a direct `ByteBuffer`, never through a `ByteArray` per block.
- Build `arm64-v8a` with NDK r28 or later, so libraries are aligned for 16 KB pages.
- Quote timing only from a release build measured on the target device.
