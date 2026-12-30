//! Benchmark-only DSP chain, the same arithmetic as `Bench.kt`. Not production code.
pub const FRAMES: usize = 192;
pub const TAPS: usize = 255;
pub const FFT: usize = 1024;

#[derive(Clone, Copy, Default)]
struct Biquad { b0: f32, b1: f32, b2: f32, a1: f32, a2: f32, z1: f32, z2: f32 }

impl Biquad {
    /// RBJ peaking filter at 48 kHz.
    fn peak(hz: f32, db: f32) -> Self {
        let a = 10f32.powf(db / 40.0);
        let w = 2.0 * std::f32::consts::PI * hz / 48_000.0;
        let alpha = w.sin() / 2.0;
        let a0 = 1.0 + alpha / a;
        let mid = -2.0 * w.cos() / a0;
        Biquad { b0: (1.0 + alpha * a) / a0, b1: mid, b2: (1.0 - alpha * a) / a0, a1: mid, a2: (1.0 - alpha / a) / a0, ..Default::default() }
    }
    #[inline]
    fn run(&mut self, x: f32) -> f32 {
        let y = self.b0 * x + self.z1;
        self.z1 = self.b1 * x - self.a1 * y + self.z2;
        self.z2 = self.b2 * x - self.a2 * y;
        y
    }
}

struct Channel {
    eq: [Biquad; 5],
    /// Stored twice so the newest TAPS samples are always one straight run.
    history: [f32; 2 * TAPS],
    pos: usize,
    envelope: f32,
}

pub struct Chain { channels: [Channel; 2], taps: [f32; TAPS], simd: bool }

fn dot_scalar(a: &[f32], b: &[f32]) -> f32 {
    let mut sum = 0.0;
    for i in 0..a.len() { sum += a[i] * b[i]; }
    sum
}

/// Eight independent sums, which the compiler turns into two NEON or SSE registers.
fn dot_lanes(a: &[f32], b: &[f32]) -> f32 {
    let mut sum = [0.0f32; 8];
    let (ca, cb) = (a.chunks_exact(8), b.chunks_exact(8));
    let tail: f32 = ca.remainder().iter().zip(cb.remainder()).map(|(x, y)| x * y).sum();
    for (x, y) in ca.zip(cb) {
        for i in 0..8 { sum[i] += x[i] * y[i]; }
    }
    sum.iter().sum::<f32>() + tail
}

impl Chain {
    pub fn new(simd: bool) -> Self {
        let eq = [(60.0, 3.0), (230.0, 4.0), (910.0, 2.0), (3_600.0, 4.0), (14_000.0, 2.0)].map(|(hz, db)| Biquad::peak(hz, db));
        let channel = || Channel { eq, history: [0.0; 2 * TAPS], pos: 0, envelope: 0.0 };
        let mut taps = [0.0f32; TAPS];
        for (i, t) in taps.iter_mut().enumerate() {
            let x = i as f32 - (TAPS / 2) as f32;
            let sinc = if x == 0.0 { 0.25 } else { (std::f32::consts::PI * 0.25 * x).sin() / (std::f32::consts::PI * x) };
            *t = sinc * (0.54 - 0.46 * (2.0 * std::f32::consts::PI * i as f32 / (TAPS - 1) as f32).cos());
        }
        Chain { channels: [channel(), channel()], taps, simd }
    }

    /// Interleaved stereo, in place. Never allocates.
    pub fn process(&mut self, block: &mut [f32]) {
        for frame in block.chunks_exact_mut(2) {
            for (sample, c) in frame.iter_mut().zip(self.channels.iter_mut()) {
                let mut x = *sample;
                for f in c.eq.iter_mut() { x = f.run(x); }
                c.history[c.pos] = x;
                c.history[c.pos + TAPS] = x;
                c.pos = (c.pos + 1) % TAPS;
                let window = &c.history[c.pos..c.pos + TAPS];
                let y = if self.simd { dot_lanes(window, &self.taps) } else { dot_scalar(window, &self.taps) };
                let level = y.abs();
                let k = if level > c.envelope { 0.02 } else { 0.0005 };
                c.envelope += k * (level - c.envelope);
                let gain = if c.envelope > 0.25 { (0.25 / c.envelope).sqrt() } else { 1.0 };
                *sample = y * gain;
            }
        }
    }
}

/// In-place radix-2 FFT of a power-of-two length, with precomputed twiddles.
pub fn fft(re: &mut [f32], im: &mut [f32], cos: &[f32], sin: &[f32]) {
    let n = re.len();
    let mut j = 0;
    for i in 1..n {
        let mut bit = n >> 1;
        while j & bit != 0 { j ^= bit; bit >>= 1; }
        j |= bit;
        if i < j { re.swap(i, j); im.swap(i, j); }
    }
    let mut len = 2;
    while len <= n {
        let step = n / len;
        for start in (0..n).step_by(len) {
            for k in 0..len / 2 {
                let (wr, wi) = (cos[k * step], -sin[k * step]);
                let (a, b) = (start + k, start + k + len / 2);
                let (tr, ti) = (re[b] * wr - im[b] * wi, re[b] * wi + im[b] * wr);
                re[b] = re[a] - tr; im[b] = im[a] - ti;
                re[a] += tr; im[a] += ti;
            }
        }
        len <<= 1;
    }
}
