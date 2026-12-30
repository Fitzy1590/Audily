# Architecture: where Rust could and could not sit

See `SPEC.md` in this folder. The app's own `ARCHITECTURE.md` stays the record of what is built.

## Audily today (recommended: unchanged)

```mermaid
flowchart LR
  A[Other apps] --> M[Android mixer, session 0] --> E[Equalizer, LoudnessEnhancer: native, in Android] --> O[Speakers or HDMI]
  M -. 8-bit copy .-> V[Visualizer] --> K[Kotlin analyzer] -. parameters .-> E
```

No box in this path can be replaced by app code, in Kotlin or Rust.

## Torio, only if the device test calls for it

```mermaid
flowchart LR
  F[Audiobook file or stream] --> P[Media3 decoder] --> J[Kotlin AudioProcessor] -- direct ByteBuffer --> R[libtorio_dsp.so: stretch, denoise, gate] --> T[Media3 AudioTrack]
  U[Compose UI] -- setParams --> R
```

Layout: `rust/torio_dsp/` (crate, `cdylib`), `app/src/main/java/com/fitzy/torio/dsp/TorioDsp.kt`, one Gradle task that runs `cargo ndk -t arm64-v8a` into `jniLibs`.

## Order of work

1. Get Torio's code and audit it.
2. Ship Media3 with Sonic and run the device test.
3. Only if it fails: Rust crate with JVM and Rust tests, then the bridge, then repeat the test.
