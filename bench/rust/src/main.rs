use dspbench::*;
use std::alloc::{GlobalAlloc, Layout, System};
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering::Relaxed};
use std::time::Instant;

struct Counting;
static BYTES: AtomicU64 = AtomicU64::new(0);
unsafe impl GlobalAlloc for Counting {
    unsafe fn alloc(&self, l: Layout) -> *mut u8 { BYTES.fetch_add(l.size() as u64, Relaxed); System.alloc(l) }
    unsafe fn dealloc(&self, p: *mut u8, l: Layout) { System.dealloc(p, l) }
}
#[global_allocator]
static A: Counting = Counting;

const WARMUP: usize = 20_000;
const BLOCKS: usize = 100_000;

fn report(name: &str, ns: &mut [u64], extra: String) {
    ns.sort_unstable();
    let us = |p: f64| ns[((ns.len() - 1) as f64 * p) as usize] as f64 / 1e3;
    println!("{name:<22} p50 {:>7.1}  p99.9 {:>7.1}  max {:>8.1} us  {extra}", us(0.5), us(0.999), us(1.0));
}

fn noise() -> Vec<f32> {
    let mut s = 1u32;
    (0..FRAMES * 2 * 64).map(|_| { s ^= s << 13; s ^= s >> 17; s ^= s << 5; (s >> 8) as f32 / 16_777_216.0 - 0.5 }).collect()
}

fn main() {
    let input = noise();
    let mut ns = vec![0u64; BLOCKS];
    for (name, simd) in [("rust chain scalar", false), ("rust chain 8-lane", true)] {
        let mut chain = Chain::new(simd);
        let mut block = [0.0f32; FRAMES * 2];
        let mut check = 0.0f64;
        let mut before = 0;
        for i in 0..WARMUP + BLOCKS {
            if i == WARMUP { before = BYTES.load(Relaxed); }
            block.copy_from_slice(&input[(i % 64) * FRAMES * 2..][..FRAMES * 2]);
            let t = Instant::now();
            chain.process(std::hint::black_box(&mut block));
            if i >= WARMUP { ns[i - WARMUP] = t.elapsed().as_nanos() as u64; check += block[0].abs() as f64; }
        }
        let bytes = BYTES.load(Relaxed) - before;
        report(name, &mut ns, format!("alloc {bytes} B  check {check:.1}"));
    }
    // Allocation pressure elsewhere in the process, to match the Kotlin run.
    let stop = std::sync::Arc::new(AtomicBool::new(false));
    let flag = stop.clone();
    let churn = std::thread::spawn(move || while !flag.load(Relaxed) { std::hint::black_box(vec![0u8; 64 * 1024]); });
    let mut chain = Chain::new(true);
    let mut block = [0.0f32; FRAMES * 2];
    for i in 0..WARMUP + BLOCKS {
        block.copy_from_slice(&input[(i % 64) * FRAMES * 2..][..FRAMES * 2]);
        let t = Instant::now();
        chain.process(std::hint::black_box(&mut block));
        if i >= WARMUP { ns[i - WARMUP] = t.elapsed().as_nanos() as u64; }
    }
    stop.store(true, Relaxed);
    churn.join().unwrap();
    report("rust 8-lane + churn", &mut ns, String::new());

    let cos: Vec<f32> = (0..FFT / 2).map(|k| (2.0 * std::f32::consts::PI * k as f32 / FFT as f32).cos()).collect();
    let sin: Vec<f32> = (0..FFT / 2).map(|k| (2.0 * std::f32::consts::PI * k as f32 / FFT as f32).sin()).collect();
    let (mut re, mut im) = (vec![0.0f32; FFT], vec![0.0f32; FFT]);
    for i in 0..WARMUP + BLOCKS {
        re.copy_from_slice(&input[..FFT]);
        im.fill(0.0);
        let t = Instant::now();
        fft(std::hint::black_box(&mut re), &mut im, &cos, &sin);
        std::hint::black_box(&im);
        if i >= WARMUP { ns[i - WARMUP] = t.elapsed().as_nanos() as u64; }
    }
    report("rust fft 1024", &mut ns, String::new());
}
