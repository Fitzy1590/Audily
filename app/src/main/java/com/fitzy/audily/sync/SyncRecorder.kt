package com.fitzy.audily.sync

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.Image
import android.media.ImageReader
import android.media.MediaRecorder
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import android.view.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Watches with the back camera and listens with the microphone. Android stamps both with the time they
 * were captured. Pictures are reduced to brightness at once, and nothing is stored or sent.
 */
@SuppressLint("MissingPermission") // The screen asks for both permissions first.
class SyncRecorder(private val context: Context, private val onLost: () -> Unit) {

    private val manager = context.getSystemService(CameraManager::class.java)
    private val id = manager.cameraIdList.find {
        manager.getCameraCharacteristics(it)[CameraCharacteristics.LENS_FACING] == CameraMetadata.LENS_FACING_BACK
    }
    private val camera = id?.let(manager::getCameraCharacteristics)

    /** The smallest wide picture that still shows a screen across a room. */
    val size: Size = camera?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        ?.getOutputSizes(ImageFormat.YUV_420_888)?.filter { it.width >= 960 && it.width * 9 == it.height * 16 }
        ?.minByOrNull { it.width } ?: Size(1280, 720)

    /** Camera and microphone times can be compared only when the camera uses Android's own clock. */
    val sharedClock = camera?.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE) ==
        CameraMetadata.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME

    private val thread = HandlerThread("sync").apply { start() }
    private val handler = Handler(thread.looper)
    private val reader = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 4)
    private val frames = mutableListOf<LightFrame>()
    private val shots = ConcurrentHashMap<Long, Pair<Long, Long>>()
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var preview: Surface? = null
    @Volatile private var closed = false
    private var opened = false
    @Volatile private var recording = false

    init {
        reader.setOnImageAvailableListener({ source ->
            source.acquireLatestImage()?.use { if (recording) frames += LightFrame(it.timestamp, 0, 0, cells(it)) }
        }, handler)
    }

    fun open(surface: Surface) {
        if (opened) return
        opened = true
        preview = surface
        if (id == null) return onLost()
        try {
            manager.openCamera(id, context.mainExecutor, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    if (closed) return camera.close()
                    device = camera
                    start(camera, surface)
                }

                override fun onDisconnected(camera: CameraDevice) = lost(camera)
                override fun onError(camera: CameraDevice, error: Int) = lost(camera)
            })
        } catch (_: CameraAccessException) {
            onLost()
        }
    }

    private fun lost(camera: CameraDevice) {
        camera.close()
        device = null
        session = null
        if (!closed) onLost()
    }

    private fun start(camera: CameraDevice, surface: Surface) = camera.createCaptureSession(
        SessionConfiguration(
            SessionConfiguration.SESSION_REGULAR,
            listOf(OutputConfiguration(surface), OutputConfiguration(reader.surface)),
            context.mainExecutor,
            object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    if (closed || device == null) return
                    this@SyncRecorder.session = session
                    watch(steady = false)
                }

                override fun onConfigureFailed(session: CameraCaptureSession) = onLost()
            },
        ),
    )

    /** [steady] holds the exposure, so the camera does not adapt to the flashes. */
    private fun watch(steady: Boolean) {
        val session = session ?: return
        val surface = preview ?: return
        val request = session.device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
            addTarget(surface)
            addTarget(reader.surface)
            set(CaptureRequest.CONTROL_AE_LOCK, steady)
            set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF)
            camera?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                ?.filter { it.upper <= 30 }?.maxByOrNull { it.lower }
                ?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
        }
        session.setRepeatingRequest(request.build(), object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                if (!recording) return
                val time = result[CaptureResult.SENSOR_TIMESTAMP] ?: return
                shots[time] = (result[CaptureResult.SENSOR_EXPOSURE_TIME] ?: 0) to
                    (result[CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW] ?: 0)
            }
        }, handler)
    }

    /** Runs for [SECONDS]. [onProgress] gets 0 to 1. */
    suspend fun measure(onProgress: (Float) -> Unit): SyncResult {
        if (session == null) return SyncResult.Failed.NO_CAMERA
        watch(steady = true)
        handler.post {
            frames.clear()
            shots.clear()
            recording = true
        }
        return try {
            withContext(Dispatchers.Default) {
                val sound = listen { ensureActive(); onProgress(it) } ?: return@withContext SyncResult.Failed.NO_BEEP
                // The last frames are still on their way when the sound ends.
                delay(200)
                recording = false
                val seen = withContext(handler.asCoroutineDispatcher()) { frames.toList() }
                measureSync(
                    seen.map { frame ->
                        val (exposure, skew) = shots[frame.startNs] ?: (0L to 0L)
                        LightFrame(frame.startNs, exposure, skew, frame.cells)
                    },
                    sound,
                )
            }
        } finally {
            recording = false
            if (!closed) watch(steady = false)
        }
    }

    private fun listen(onProgress: (Float) -> Unit): Recording? {
        val plain = context.getSystemService(AudioManager::class.java)
            .getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        val record = AudioRecord.Builder()
            // Other sources may suppress a steady tone as if it were noise.
            .setAudioSource(if (plain) MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.VOICE_RECOGNITION)
            .setAudioFormat(
                AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO).build(),
            )
            .setBufferSizeInBytes(RATE * Float.SIZE_BYTES)
            .build()
        try {
            val samples = FloatArray(RATE * SECONDS)
            val clock = AudioTimestamp()
            val base = if (sharedClock) AudioTimestamp.TIMEBASE_BOOTTIME else AudioTimestamp.TIMEBASE_MONOTONIC
            var startNs: Long? = null
            var read = 0
            record.startRecording()
            while (read < samples.size) {
                val count = record.read(samples, read, minOf(RATE / 10, samples.size - read), AudioRecord.READ_BLOCKING)
                if (count <= 0) return null
                read += count
                if (record.getTimestamp(clock, base) == AudioRecord.SUCCESS) {
                    startNs = clock.nanoTime - clock.framePosition * 1_000_000_000L / RATE
                }
                onProgress(read / samples.size.toFloat())
            }
            return startNs?.let { Recording(samples, RATE, it) }
        } finally {
            record.release()
        }
    }

    private fun cells(image: Image): FloatArray {
        val plane = image.planes[0]
        val height = image.height / ROWS
        val width = image.width / COLUMNS
        return FloatArray(ROWS * COLUMNS) { cell ->
            var sum = 0
            var count = 0
            for (y in cell / COLUMNS * height until (cell / COLUMNS + 1) * height step 8) {
                for (x in cell % COLUMNS * width until (cell % COLUMNS + 1) * width step 8) {
                    sum += plane.buffer[y * plane.rowStride + x * plane.pixelStride].toInt() and 0xFF
                    count++
                }
            }
            sum / count.toFloat()
        }
    }

    fun close() {
        closed = true
        recording = false
        session = null
        device?.close()
        handler.post { reader.close() }
        thread.quitSafely()
    }

    companion object {
        const val SECONDS = 25
        private const val RATE = 48_000
    }
}
