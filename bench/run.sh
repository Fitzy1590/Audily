#!/usr/bin/env bash
# Compares the same DSP chain in Kotlin and Rust on this computer. Needs cargo, java and kotlinc.
# Set KOTLINC to a kotlinc command if it is not on PATH. One 192-frame block at 48 kHz lasts 4000 us.
set -euo pipefail
cd "$(dirname "$0")"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
${KOTLINC:-kotlinc} Bench.kt -include-runtime -d "$out/bench.jar"
CARGO_TARGET_DIR="$out/target" cargo build --release --quiet --manifest-path rust/Cargo.toml
"$out/target/release/dspbench"
java -Xms256m -Xmx256m -XX:+UseG1GC -jar "$out/bench.jar"
