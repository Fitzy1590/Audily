// Benchmark only: the same arithmetic as rust/src/lib.rs, on the JVM. Not production code.
import java.lang.management.ManagementFactory
import kotlin.math.*

const val FRAMES = 192
const val TAPS = 255
const val FFT_SIZE = 1024
const val WARMUP = 20_000
const val BLOCKS = 100_000

class Biquad(hz: Float, db: Float) {
    private val b0: Float; private val b1: Float; private val b2: Float; private val a2: Float
    private var z1 = 0f; private var z2 = 0f
    init {
        val a = 10f.pow(db / 40f)
        val w = 2f * PI.toFloat() * hz / 48_000f
        val alpha = sin(w) / 2f
        val a0 = 1f + alpha / a
        b1 = -2f * cos(w) / a0
        b0 = (1f + alpha * a) / a0
        b2 = (1f - alpha * a) / a0
        a2 = (1f - alpha / a) / a0
    }
    fun run(x: Float): Float {
        val y = b0 * x + z1
        z1 = b1 * x - b1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }
}

class Channel {
    val eq = arrayOf(Biquad(60f, 3f), Biquad(230f, 4f), Biquad(910f, 2f), Biquad(3_600f, 4f), Biquad(14_000f, 2f))
    val history = FloatArray(2 * TAPS)
    var pos = 0
    var envelope = 0f
}

class Chain(private val lanes: Boolean) {
    private val channels = arrayOf(Channel(), Channel())
    private val taps = FloatArray(TAPS) { i ->
        val x = i - (TAPS / 2).toFloat()
        val sinc = if (x == 0f) 0.25f else sin(PI.toFloat() * 0.25f * x) / (PI.toFloat() * x)
        sinc * (0.54f - 0.46f * cos(2f * PI.toFloat() * i / (TAPS - 1)))
    }

    private fun dotScalar(a: FloatArray, from: Int): Float {
        var sum = 0f
        for (i in 0 until TAPS) sum += a[from + i] * taps[i]
        return sum
    }

    private fun dotLanes(a: FloatArray, from: Int): Float {
        var s0 = 0f; var s1 = 0f; var s2 = 0f; var s3 = 0f
        var i = 0
        while (i + 4 <= TAPS) {
            s0 += a[from + i] * taps[i]
            s1 += a[from + i + 1] * taps[i + 1]
            s2 += a[from + i + 2] * taps[i + 2]
            s3 += a[from + i + 3] * taps[i + 3]
            i += 4
        }
        while (i < TAPS) { s0 += a[from + i] * taps[i]; i++ }
        return s0 + s1 + s2 + s3
    }

    fun process(block: FloatArray) {
        var n = 0
        while (n < block.size) {
            val c = channels[n and 1]
            var x = block[n]
            for (f in c.eq) x = f.run(x)
            c.history[c.pos] = x
            c.history[c.pos + TAPS] = x
            c.pos = (c.pos + 1) % TAPS
            val y = if (lanes) dotLanes(c.history, c.pos) else dotScalar(c.history, c.pos)
            val level = abs(y)
            val k = if (level > c.envelope) 0.02f else 0.0005f
            c.envelope += k * (level - c.envelope)
            val gain = if (c.envelope > 0.25f) sqrt(0.25f / c.envelope) else 1f
            block[n] = y * gain
            n++
        }
    }
}

fun fft(re: FloatArray, im: FloatArray, cos: FloatArray, sin: FloatArray) {
    val n = re.size
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
        j = j or bit
        if (i < j) {
            var t = re[i]; re[i] = re[j]; re[j] = t
            t = im[i]; im[i] = im[j]; im[j] = t
        }
    }
    var len = 2
    while (len <= n) {
        val step = n / len
        var start = 0
        while (start < n) {
            for (k in 0 until len / 2) {
                val wr = cos[k * step]; val wi = -sin[k * step]
                val a = start + k; val b = a + len / 2
                val tr = re[b] * wr - im[b] * wi; val ti = re[b] * wi + im[b] * wr
                re[b] = re[a] - tr; im[b] = im[a] - ti
                re[a] += tr; im[a] += ti
            }
            start += len
        }
        len = len shl 1
    }
}

fun report(name: String, ns: LongArray, extra: String = "") {
    ns.sort()
    fun us(p: Double) = ns[((ns.size - 1) * p).toInt()] / 1e3
    println("%-22s p50 %7.1f  p99.9 %7.1f  max %8.1f us  %s".format(name, us(0.5), us(0.999), us(1.0), extra))
}

val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
fun allocated() = threads.getThreadAllocatedBytes(Thread.currentThread().id)
fun gcs() = ManagementFactory.getGarbageCollectorMXBeans().sumOf { it.collectionCount }

@Volatile var stop = false
@Volatile var sink: ByteArray? = null

fun run(name: String, lanes: Boolean, input: FloatArray, ns: LongArray) {
    val chain = Chain(lanes)
    val block = FloatArray(FRAMES * 2)
    var check = 0.0
    var bytes = 0L
    var collections = 0L
    for (i in 0 until WARMUP + BLOCKS) {
        if (i == WARMUP) { collections = gcs(); bytes = allocated() }
        input.copyInto(block, 0, (i % 64) * FRAMES * 2, (i % 64 + 1) * FRAMES * 2)
        val t = System.nanoTime()
        chain.process(block)
        if (i >= WARMUP) { ns[i - WARMUP] = System.nanoTime() - t; check += abs(block[0]) }
    }
    bytes = allocated() - bytes
    report(name, ns, "alloc $bytes B  gcs ${gcs() - collections}  check ${"%.1f".format(check)}")
}

fun main() {
    var s = 1
    val input = FloatArray(FRAMES * 2 * 64) { s = s xor (s shl 13); s = s xor (s ushr 17); s = s xor (s shl 5); (s ushr 8) / 16_777_216f - 0.5f }
    val ns = LongArray(BLOCKS)
    run("jvm chain scalar", false, input, ns)
    run("jvm chain 4-lane", true, input, ns)

    // Another thread allocates and keeps some of it, so the collector has real work to do.
    val churn = Thread {
        val keep = arrayOfNulls<ByteArray>(2_000)
        var i = 0
        while (!stop) { val a = ByteArray(64 * 1024); sink = a; keep[i++ % keep.size] = a }
    }.apply { isDaemon = true; start() }
    run("jvm 4-lane + churn", true, input, ns)
    stop = true
    churn.join()

    val cos = FloatArray(FFT_SIZE / 2) { cos(2f * PI.toFloat() * it / FFT_SIZE) }
    val sin = FloatArray(FFT_SIZE / 2) { sin(2f * PI.toFloat() * it / FFT_SIZE) }
    val re = FloatArray(FFT_SIZE); val im = FloatArray(FFT_SIZE)
    for (i in 0 until WARMUP + BLOCKS) {
        input.copyInto(re, 0, 0, FFT_SIZE)
        im.fill(0f)
        val t = System.nanoTime()
        fft(re, im, cos, sin)
        if (i >= WARMUP) ns[i - WARMUP] = System.nanoTime() - t
    }
    report("jvm fft 1024", ns)
}
