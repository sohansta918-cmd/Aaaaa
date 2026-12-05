package com.example.media

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.model.CallPacket
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/**
 * Cloud Relay Fallback Media Engine (16 kHz G.711 mu-law voice + hardware AEC/NS + compressed video).
 * Activates automatically whenever P2P WebRTC ICE is blocked by strict symmetric carrier NAT (CGNAT).
 */
class CallMediaEngine(
    private val context: Context,
    private val myUid: String,
    private val onSendAudioPacket: (seq: Long, payloadBase64: String) -> Unit,
    private val onSendVideoPacket: (seq: Long, payloadBase64: String) -> Unit
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL

    private val running = AtomicBoolean(false)
    private val micMuted = AtomicBoolean(false)
    private val audioSeq = AtomicLong(0L)
    private val videoSeq = AtomicLong(0L)
    private var lastPlayedSeq = 0L
    private var lastVideoSentMs = 0L

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var captureThread: Thread? = null
    private val playExecutor = Executors.newSingleThreadExecutor()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private val _receivingRemoteAudio = MutableStateFlow(false)
    val receivingRemoteAudio: StateFlow<Boolean> = _receivingRemoteAudio.asStateFlow()

    fun startAudio(speakerOn: Boolean) {
        if (running.getAndSet(true)) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            running.set(false)
            return
        }

        try {
            previousAudioMode = audioManager.mode
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
            if (curVol <= 0 && maxVol > 0) {
                audioManager.setStreamVolume(AudioManager.STREAM_VOICE_CALL, (maxVol * 0.65f).toInt().coerceAtLeast(1), 0)
            }
            setSpeakerphone(speakerOn)
        } catch (e: Exception) {
            Log.w("CallMediaEngine", "AudioManager setup warning: ${e.message}")
        }

        val minRecBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(FRAME_SAMPLES * 4)

        try {
            var rec = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minRecBuf
            )
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                rec = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minRecBuf
                )
            }
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                running.set(false)
                return
            }
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true }
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = true }
            }
            audioRecord = rec

            val minPlayBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAME_SAMPLES * 4)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minPlayBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                rec.release()
                running.set(false)
                return
            }
            track.play()
            audioTrack = track

            rec.startRecording()
            captureThread = Thread({
                val frame = ShortArray(FRAME_SAMPLES)
                while (running.get()) {
                    var offset = 0
                    while (offset < FRAME_SAMPLES && running.get()) {
                        val read = rec.read(frame, offset, FRAME_SAMPLES - offset)
                        if (read <= 0) break
                        offset += read
                    }
                    if (!running.get() || offset <= 0) break
                    if (micMuted.get()) {
                        _micLevel.value = 0f
                        continue
                    }

                    var sumAbs = 0L
                    for (i in 0 until offset) {
                        sumAbs += abs(frame[i].toInt())
                    }
                    val avgAmp = sumAbs / offset
                    _micLevel.value = (avgAmp / 2500f).coerceIn(0f, 1f)

                    // Transmit continuously when unmuted so even soft speech is never clipped
                    val encoded = encodeMuLaw(frame, offset)
                    val b64 = Base64.encodeToString(encoded, Base64.NO_WRAP)
                    val nextSeq = audioSeq.incrementAndGet()
                    onSendAudioPacket(nextSeq, b64)
                }
            }, "StaSohanRelayCapture").apply { start() }
        } catch (e: Exception) {
            Log.e("CallMediaEngine", "Failed starting relay voice stream", e)
            stop()
        }
    }

    fun setMicMuted(muted: Boolean) {
        micMuted.set(muted)
        if (muted) _micLevel.value = 0f
    }

    fun setSpeakerphone(enabled: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = audioManager.availableCommunicationDevices
                val target = if (enabled) {
                    devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                } else {
                    devices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                    } ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                        ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                }
                if (target != null) {
                    audioManager.setCommunicationDevice(target)
                }
            }
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = enabled
        } catch (e: Exception) {
            Log.w("CallMediaEngine", "Speaker toggle warning: ${e.message}")
        }
    }

    fun onIncomingPackets(packets: List<CallPacket>) {
        if (!running.get()) return
        val remoteAudio = packets
            .filter { it.senderId != myUid && it.kind == "AUDIO" && it.seq > lastPlayedSeq }
            .sortedBy { it.seq }
        if (remoteAudio.isEmpty()) return

        _receivingRemoteAudio.value = true
        // Keep latency low if a burst arrived from Firestore
        val toPlay = if (remoteAudio.size > 4) remoteAudio.takeLast(4) else remoteAudio
        toPlay.forEach { pkt ->
            if (pkt.seq > lastPlayedSeq) {
                lastPlayedSeq = pkt.seq
                val payload = pkt.payloadBase64
                playExecutor.execute {
                    val track = audioTrack ?: return@execute
                    if (!running.get()) return@execute
                    try {
                        val ulaw = Base64.decode(payload, Base64.DEFAULT)
                        val pcm = decodeMuLaw(ulaw)
                        track.write(pcm, 0, pcm.size)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    fun maybeSendCameraFrame(
        yBuffer: ByteBuffer,
        uBuffer: ByteBuffer,
        vBuffer: ByteBuffer,
        yStride: Int,
        uStride: Int,
        uPixelStride: Int,
        vStride: Int,
        vPixelStride: Int,
        width: Int,
        height: Int,
        rotationDegrees: Int
    ) {
        if (!running.get()) return
        val now = System.currentTimeMillis()
        if (now - lastVideoSentMs < 420L) return
        lastVideoSentMs = now

        try {
            val nv21 = yuv420ToNv21(
                yBuf = yBuffer,
                uBuf = uBuffer,
                vBuf = vBuffer,
                yStride = yStride,
                uStride = uStride,
                uPixelStride = uPixelStride,
                vStride = vStride,
                vPixelStride = vPixelStride,
                width = width,
                height = height
            )
            val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
            val rawOut = ByteArrayOutputStream()
            yuvImage.compressToJpeg(Rect(0, 0, width, height), 50, rawOut)
            val rawBytes = rawOut.toByteArray()
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return

            val scale = 220f / maxOf(bmp.width, bmp.height).coerceAtLeast(1)
            val matrix = Matrix().apply {
                postScale(scale, scale)
                if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
            }
            val scaled = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
            if (scaled !== bmp) bmp.recycle()

            val jpgOut = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 46, jpgOut)
            scaled.recycle()
            val b64 = Base64.encodeToString(jpgOut.toByteArray(), Base64.NO_WRAP)
            if (b64.length <= 42000) {
                onSendVideoPacket(videoSeq.incrementAndGet(), b64)
            }
        } catch (_: Exception) {
        }
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        _micLevel.value = 0f
        try { captureThread?.join(250) } catch (_: Exception) {}
        captureThread = null
        try { echoCanceler?.release() } catch (_: Exception) {}
        echoCanceler = null
        try { noiseSuppressor?.release() } catch (_: Exception) {}
        noiseSuppressor = null
        try { audioRecord?.stop() } catch (_: Exception) {}
        try { audioRecord?.release() } catch (_: Exception) {}
        audioRecord = null
        try { audioTrack?.stop() } catch (_: Exception) {}
        try { audioTrack?.release() } catch (_: Exception) {}
        audioTrack = null
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            }
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
            audioManager.mode = previousAudioMode
        } catch (_: Exception) {}
    }

    fun shutdownExecutor() {
        stop()
        playExecutor.shutdownNow()
    }

    private fun yuv420ToNv21(
        yBuf: ByteBuffer,
        uBuf: ByteBuffer,
        vBuf: ByteBuffer,
        yStride: Int,
        uStride: Int,
        uPixelStride: Int,
        vStride: Int,
        vPixelStride: Int,
        width: Int,
        height: Int
    ): ByteArray {
        val nv21 = ByteArray(width * height * 3 / 2)
        var pos = 0
        for (row in 0 until height) {
            yBuf.position(row * yStride)
            yBuf.get(nv21, pos, minOf(width, yBuf.remaining()))
            pos += width
        }
        val chromaHeight = height / 2
        val chromaWidth = width / 2
        val vLimit = vBuf.limit()
        val uLimit = uBuf.limit()
        for (row in 0 until chromaHeight) {
            for (col in 0 until chromaWidth) {
                val vIdx = row * vStride + col * vPixelStride
                val uIdx = row * uStride + col * uPixelStride
                nv21[pos++] = if (vIdx < vLimit) vBuf.get(vIdx) else 128.toByte()
                nv21[pos++] = if (uIdx < uLimit) uBuf.get(uIdx) else 128.toByte()
            }
        }
        return nv21
    }

    private fun encodeMuLaw(pcm: ShortArray, count: Int): ByteArray {
        val out = ByteArray(count)
        for (i in 0 until count) {
            out[i] = linearToMuLaw(pcm[i].toInt())
        }
        return out
    }

    private fun decodeMuLaw(ulaw: ByteArray): ShortArray {
        val out = ShortArray(ulaw.size)
        for (i in ulaw.indices) {
            out[i] = muLawToLinear(ulaw[i])
        }
        return out
    }

    private fun linearToMuLaw(sampleIn: Int): Byte {
        var sample = sampleIn
        val sign = if (sample < 0) {
            sample = -sample
            0x80
        } else {
            0
        }
        if (sample > 32635) sample = 32635
        sample += 0x84
        var exponent = 7
        var mask = 0x4000
        while (exponent > 0 && (sample and mask) == 0) {
            exponent--
            mask = mask shr 1
        }
        val mantissa = (sample shr (exponent + 3)) and 0x0F
        return ((sign or (exponent shl 4) or mantissa).inv() and 0xFF).toByte()
    }

    private fun muLawToLinear(ulawByte: Byte): Short {
        val ulaw = (ulawByte.toInt() and 0xFF).inv()
        val sign = ulaw and 0x80
        val exponent = (ulaw shr 4) and 0x07
        val mantissa = ulaw and 0x0F
        var sample = ((mantissa shl 3) + 0x84) shl exponent
        sample -= 0x84
        return (if (sign != 0) -sample else sample).toShort()
    }

    companion object {
        private const val SAMPLE_RATE = 16000
        private const val FRAME_SAMPLES = 4000 // 250 ms @ 16 kHz
    }
}
