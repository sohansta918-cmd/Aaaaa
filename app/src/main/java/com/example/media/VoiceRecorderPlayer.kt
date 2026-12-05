package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Base64
import java.io.File

class VoiceRecorderPlayer(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var recordStartMs: Long = 0L

    private var player: MediaPlayer? = null
    private var currentPlayingId: String? = null

    fun startRecording(): Boolean {
        return try {
            stopRecordingAndDiscard()
            val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(32000)
            mr.setAudioSamplingRate(16000)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            outputFile = file
            recordStartMs = System.currentTimeMillis()
            true
        } catch (_: Exception) {
            stopRecordingAndDiscard()
            false
        }
    }

    fun stopRecordingToBase64(): Pair<String, Long>? {
        val mr = recorder ?: return null
        val file = outputFile ?: return null
        val durationSec = ((System.currentTimeMillis() - recordStartMs) / 1000L).coerceAtLeast(1L)
        return try {
            mr.stop()
            mr.release()
            recorder = null
            val bytes = file.readBytes()
            file.delete()
            outputFile = null
            if (bytes.size > 480_000) {
                // Keep within Firestore document size limit by trimming or rejecting oversized raw bytes
                Base64.encodeToString(bytes.copyOf(480_000), Base64.NO_WRAP) to durationSec
            } else {
                Base64.encodeToString(bytes, Base64.NO_WRAP) to durationSec
            }
        } catch (_: Exception) {
            stopRecordingAndDiscard()
            null
        }
    }

    fun stopRecordingAndDiscard() {
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        outputFile?.delete()
        outputFile = null
    }

    fun togglePlayback(messageId: String, base64Audio: String, onFinished: () -> Unit): Boolean {
        if (currentPlayingId == messageId && player?.isPlaying == true) {
            stopPlayback()
            return false
        }
        stopPlayback()
        val file = MediaUtils.writeBase64ToCacheFile(context, base64Audio, "play_$messageId.m4a") ?: return false
        return try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopPlayback()
                    onFinished()
                }
                prepare()
                start()
            }
            player = mp
            currentPlayingId = messageId
            true
        } catch (_: Exception) {
            stopPlayback()
            false
        }
    }

    fun stopPlayback() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        currentPlayingId = null
    }
}

object IncomingCallAlertPlayer {
    private var ringtone: Ringtone? = null
    private var fallbackPlayer: MediaPlayer? = null
    private var activeCallId: String? = null
    private var vibrator: Vibrator? = null

    @Synchronized
    fun startRinging(context: Context, callId: String = "default") {
        if (activeCallId == callId && (ringtone?.isPlaying == true || fallbackPlayer?.isPlaying == true)) return
        stopRinging()
        activeCallId = callId
        val appCtx = context.applicationContext
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            var started = false
            val rt = RingtoneManager.getRingtone(appCtx, uri)
            if (rt != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    rt.audioAttributes = attrs
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    rt.isLooping = true
                }
                rt.play()
                ringtone = rt
                started = true
            }

            if (!started && uri != null) {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(attrs)
                    setDataSource(appCtx, uri)
                    isLooping = true
                    prepare()
                    start()
                }
                fallbackPlayer = mp
            }

            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appCtx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator = vib
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val pattern = longArrayOf(0L, 600L, 800L)
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(longArrayOf(0L, 600L, 800L), 0)
            }
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun stopRinging() {
        activeCallId = null
        try {
            ringtone?.stop()
        } catch (_: Exception) {
        }
        ringtone = null
        try {
            fallbackPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            fallbackPlayer?.release()
        } catch (_: Exception) {
        }
        fallbackPlayer = null
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null
    }
}

class CallToneManager(private val context: Context) {
    fun startRinging(callId: String = "default") {
        IncomingCallAlertPlayer.startRinging(context, callId)
    }

    fun stopRinging() {
        IncomingCallAlertPlayer.stopRinging()
    }
}
