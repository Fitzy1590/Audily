# Audit: a hybrid Rust and Kotlin engine for Audily and Torio

Date: 2026-12-30. Phase 1 only: no app code changed. Code read: `claude/project-thread-4imgh4` at `4ad1dd5` (version 0.12).
Tags: [ESTABLISHED] source opened or measured here. [PLAUSIBLE] inferred. [UNCERTAIN] verify before acting. [UNKNOWN] not available.

## Verdict

- **Audily: do not add Rust now.** The app processes no samples. It sets parameters on Android's `Equalizer` and `LoudnessEnhancer` on session 0. There is nothing for Rust to speed up. [ESTABLISHED, `SoundEffects.kt`]
- **Torio: undecided.** Its code is not in this repository and was not read. [UNKNOWN] A Rust core can make sense there, because a player owns its samples, but Media3 already time-stretches.

## Claims in the brief

| Claim | Finding |
| --- | --- |
| Rust can run Audily's DSP chain | Not for other apps. Android offers no way to replace another app's samples. Playback capture gives a copy, needs consent, and apps can refuse it. [ESTABLISHED for the copy, PLAUSIBLE that processed audio would double the original] [1] |
| Under 5 ms rendering | Rust computes a 4 ms block in well under 0.1 ms on a server core. Compute time is not latency. Output latency depends on the device; Android's low-latency flag promises only 45 ms or less. [ESTABLISHED] [2] |
| Lower latency than today | No. The current effects add 0 samples in AOSP's code (measured by compiling it, not on a device). Own playback would add an output path. [ESTABLISHED for AOSP, UNCERTAIN on Samsung and Shield] |
| Zero GC stutter | The current audio path runs in Android's native audio service, so the app's GC does not touch it. [PLAUSIBLE: effects run outside the app process] For own playback, native callbacks avoid GC pauses but not scheduling or CPU limits. |
| 4x faster SIMD | Not measured. On x86, explicit lanes gave 3x over plain Rust and about 3x over Kotlin, see below. ARM64 is [UNKNOWN]. |
| Zero pitch distortion at 3.5x | Cannot be guaranteed. Time stretching keeps pitch but adds artefacts that grow with speed. [PLAUSIBLE, not tested] |
| `cxx` for Kotlin bindings | `cxx` joins Rust and C++, not Kotlin. It does not apply to this bridge. [PLAUSIBLE: its stated purpose] |

## Benchmark

`bench/run.sh`. One 192-frame stereo block (4000 us of audio): 5 biquads, 255-tap FIR and a compressor per channel. Xeon 2.1 GHz, 4 cores, rustc 1.100.1, Kotlin 2.2.20, OpenJDK 21 HotSpot with G1 and a 256 MB heap. Three runs, 100 000 blocks each. Both languages produce the same output checksum. [ESTABLISHED on this machine only]

| Case | p50 us | p99.9 us | max us |
| --- | --- | --- | --- |
| Rust, plain | 53 to 55 | 80 to 84 | 311 to 619 |
| Rust, 8 lanes | 16 to 17 | 31 to 34 | 101 to 106 |
| Rust, 8 lanes, allocating thread beside it | 16 to 17 | 36 to 40 | 102 to 261 |
| Kotlin, plain | 77 to 93 | 126 to 129 | 364 to 919 |
| Kotlin, 4 lanes | 51 to 54 | 77 to 101 | 226 to 404 |
| Kotlin, 4 lanes, allocating thread beside it | 54 | 13 900 to 14 700 | 16 600 to 18 100 |
| FFT 1024, Rust / Kotlin | 11 / 15 | 26 / 34 to 41 | 103 to 265 / 95 to 144 |

What it shows:

- Without memory pressure, Kotlin uses about 1.3% of the block time and Rust about 0.4%. Both are far inside the deadline.
- The hot loop allocated nothing in either language (504 B total in plain Kotlin).
- With another thread allocating heavily (over 5000 collections), more than 0.1% of Kotlin blocks missed 4 ms. Rust did not. This is an extreme load, and it is the one real argument for native audio.

Limits: HotSpot is not Android's ART, x86 is not ARM64, there is no real audio thread priority, and no device was measured. Rust compiles to `.4s` NEON instructions for `aarch64-linux-android` (compile check only, never run).

## If a native engine is built (Torio)

**Scope.** `libtorio_dsp.so`: time stretch, noise suppression, gate. Media3 keeps decoding, audio focus and background playback; Rust runs inside a Media3 `AudioProcessor`. No Oboe stream is needed, so Media3's sync and focus handling stay.

**Time stretch.** Start with Media3's built-in Sonic [3]. Write WSOLA only if a listening test at 2x to 3.5x shows Sonic is not good enough.

**Noise suppression.** Spectral subtraction can add warbling artefacts, so test by ear before shipping. [PLAUSIBLE]

**Bindings.**

| Option | Audio buffers | Verdict |
| --- | --- | --- |
| `jni` 0.22 by hand | Direct `ByteBuffer`, no copy [4] | Recommended: five functions, no generator |
| UniFFI 0.33 | `&[u8]` borrows a direct `ByteBuffer` without copy since 0.32; records are serialised [5] | Good for a larger control API |
| `cxx` | Not a Kotlin bridge | No |

**Bridge.**

```kotlin
internal object TorioDsp {
    init { System.loadLibrary("torio_dsp") }
    external fun create(sampleRate: Int, channels: Int, maxFrames: Int): Long   // 0 = failed
    external fun setParams(handle: Long, speed: Float, gateDb: Float, denoise: Float): Int
    external fun process(handle: Long, input: ByteBuffer, inFrames: Int, output: ByteBuffer): Int // frames written, < 0 = error
    external fun flush(handle: Long): Int
    external fun destroy(handle: Long)
}
```

```rust
#[no_mangle]
pub extern "system" fn Java_com_fitzy_torio_dsp_TorioDsp_process(
    env: JNIEnv, _: JObject, handle: jlong, input: JByteBuffer, in_frames: jint, output: JByteBuffer,
) -> jint { /* direct addresses, bounds check, catch_unwind */ }
```

Memory: both buffers are allocated once with `allocateDirect` in native byte order and sized for the slowest speed (output up to 2x the input frames at 0.5x). Kotlin owns them; Rust only borrows them during the call. `setParams` writes atomics that the next block reads. One thread calls `process` and `flush`; `destroy` runs after the last block. The signatures are a design and have not been compiled.

`libaudily_dsp.so` has no design, because Audily has no samples to give it. It would only return if Audily got its own player, which you dropped on 2026-12-28.

**Spectrum to the UI.** `rtrb` 0.4 ring buffer from the audio thread to a reader thread. Only needed for an engine that owns samples. Audily's current analyzer reads `Visualizer` and stays as it is.

**Crates.** `oboe` 0.6.1 was last published in March 2024 [6]; if a direct stream is ever needed, check its upkeep first. `rubato` 5.2 and `realfft` 3.5 are current. No resampling to 48 kHz is needed inside a Media3 chain.

**Cost.** A second toolchain (`rustup`, `cargo-ndk` 4.1, NDK), a Gradle task, keep rules, native crash symbols, 16 KB page alignment (NDK r28 or later does it by default) [7], and two debuggers.

## Device test that would settle Torio

On the Fold 6, release builds, screen off, 1 hour at 3x: count underruns (`AudioTrack.getUnderrunCount`) and battery use for Media3 alone, then with the Rust processor. Build native code only if Media3 alone underruns or sounds worse.

## Sources

1. https://developer.android.com/media/platform/av-capture
2. https://developer.android.com/ndk/guides/audio/audio-latency
3. https://developer.android.com/reference/androidx/media3/common/audio/SonicAudioProcessor
4. https://developer.android.com/training/articles/perf-jni
5. https://github.com/mozilla/uniffi-rs/blob/main/docs/manual/src/types/bytes.md and CHANGELOG.md
6. https://crates.io/crates/oboe
7. https://developer.android.com/guide/practices/page-sizes

## Basis

- Evidence: the app's source, three benchmark runs, the pages above.
- Evidence quality: strong for Audily's verdict, weak for Torio.
- Biggest limit: no ARM64 or device measurement, and no Torio code.
- Verify yourself: that Audily 0.12 sounds in sync on the Shield, since that is the open problem Rust would not change.
