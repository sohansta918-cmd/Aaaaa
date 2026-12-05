package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

data class StoryMusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val mood: String,
    val bpm: Int,
    val accentHex: String,
    val rootsMidi: List<Int>,
    val scaleOffsets: List<Int>,
    val hasBeat: Boolean = true,
    val warmPad: Boolean = true
)

object StoryMusicLibrary {
    val tracks: List<StoryMusicTrack> = listOf(
        StoryMusicTrack(
            id = "moonlight_piano",
            title = "Moonlight Piano",
            artist = "STA Romantic",
            mood = "Romantic • Chill",
            bpm = 78,
            accentHex = "#6366F1",
            rootsMidi = listOf(57, 53, 48, 55), // Am F C G
            scaleOffsets = listOf(0, 4, 7, 12, 7, 4),
            hasBeat = false,
            warmPad = true
        ),
        StoryMusicTrack(
            id = "dhaka_lofi",
            title = "Dhaka Night Lo-Fi",
            artist = "Rooftop Vibes",
            mood = "Lo-Fi • Aesthetic",
            bpm = 84,
            accentHex = "#0EA5E9",
            rootsMidi = listOf(53, 55, 52, 57), // Fmaj7 G6 Em7 Am7
            scaleOffsets = listOf(0, 4, 7, 11, 7, 4),
            hasBeat = true,
            warmPad = true
        ),
        StoryMusicTrack(
            id = "eid_celebration",
            title = "Festive Beat Pop",
            artist = "SOHAN Studio",
            mood = "Celebration • Happy",
            bpm = 114,
            accentHex = "#10B981",
            rootsMidi = listOf(48, 55, 57, 53), // C G Am F
            scaleOffsets = listOf(0, 4, 7, 12, 16, 12),
            hasBeat = true,
            warmPad = true
        ),
        StoryMusicTrack(
            id = "sunset_guitar",
            title = "Acoustic Sunset",
            artist = "Golden Hour",
            mood = "Warm • Acoustic",
            bpm = 92,
            accentHex = "#F59E0B",
            rootsMidi = listOf(55, 50, 52, 48), // G D Em C
            scaleOffsets = listOf(0, 7, 12, 16, 12, 7),
            hasBeat = false,
            warmPad = false
        ),
        StoryMusicTrack(
            id = "neon_synthwave",
            title = "Neon Night Drive",
            artist = "Retro Pulse",
            mood = "Synthwave • Cool",
            bpm = 108,
            accentHex = "#EC4899",
            rootsMidi = listOf(45, 41, 48, 43), // Am F C G
            scaleOffsets = listOf(0, 3, 7, 12, 7, 3),
            hasBeat = true,
            warmPad = true
        ),
        StoryMusicTrack(
            id = "sufi_breeze",
            title = "Sufi Flute Ambient",
            artist = "Soulful Peace",
            mood = "Calm • Spiritual",
            bpm = 72,
            accentHex = "#14B8A6",
            rootsMidi = listOf(50, 48, 46, 45), // Dm C Bb A
            scaleOffsets = listOf(0, 3, 7, 10, 12, 10),
            hasBeat = false,
            warmPad = true
        ),
        StoryMusicTrack(
            id = "coxs_bazar_summer",
            title = "Cox's Bazar Summer",
            artist = "Beach Chill",
            mood = "Tropical • Fresh",
            bpm = 102,
            accentHex = "#06B6D4",
            rootsMidi = listOf(53, 57, 55, 50), // F Am G Dm
            scaleOffsets = listOf(0, 4, 7, 9, 12, 7),
            hasBeat = true,
            warmPad = false
        ),
        StoryMusicTrack(
            id = "hiphop_groove",
            title = "808 Street Groove",
            artist = "Urban Bass",
            mood = "Swag • Hip-Hop",
            bpm = 96,
            accentHex = "#EF4444",
            rootsMidi = listOf(40, 40, 43, 45), // E minor trap bounce
            scaleOffsets = listOf(0, 7, 10, 12, 15, 12),
            hasBeat = true,
            warmPad = false
        ),
        StoryMusicTrack(
            id = "morning_chai",
            title = "Morning Chai Jazz",
            artist = "Cafe Lounge",
            mood = "Jazz • Relaxed",
            bpm = 88,
            accentHex = "#D97706",
            rootsMidi = listOf(50, 55, 48, 57), // Dm9 G13 Cmaj7 A7
            scaleOffsets = listOf(0, 4, 7, 11, 14, 11),
            hasBeat = true,
            warmPad = true
        ),
        StoryMusicTrack(
            id = "baul_folk",
            title = "Baul Folk Pluck",
            artist = "Bangla Roots",
            mood = "Desi • Folk",
            bpm = 104,
            accentHex = "#8B5CF6",
            rootsMidi = listOf(52, 55, 57, 52), // E G A E
            scaleOffsets = listOf(0, 5, 7, 12, 7, 5),
            hasBeat = true,
            warmPad = false
        ),
        StoryMusicTrack(
            id = "starlight_dreams",
            title = "Starlight Dreams",
            artist = "Aurora Arp",
            mood = "Dreamy • Electronic",
            bpm = 112,
            accentHex = "#3B82F6",
            rootsMidi = listOf(57, 52, 53, 55), // Am Em F G
            scaleOffsets = listOf(0, 7, 12, 19, 12, 7),
            hasBeat = true,
            warmPad = true
        ),
        StoryMusicTrack(
            id = "party_sparkle",
            title = "Party Sparkle",
            artist = "Weekend Mix",
            mood = "Party • Dance",
            bpm = 120,
            accentHex = "#F43F5E",
            rootsMidi = listOf(48, 53, 55, 55), // C F G G
            scaleOffsets = listOf(0, 4, 7, 12, 16, 12),
            hasBeat = true,
            warmPad = true
        )
    )

    fun findById(id: String): StoryMusicTrack? = tracks.firstOrNull { it.id == id }

    suspend fun getOrGenerateWavFile(context: Context, trackId: String): File? = withContext(Dispatchers.IO) {
        val track = findById(trackId) ?: return@withContext null
        val outFile = File(context.cacheDir, "story_music_${track.id}_v1.wav")
        if (outFile.exists() && outFile.length() > 1024L) {
            return@withContext outFile
        }
        try {
            val sampleRate = 22050
            val durationSec = 8
            val totalSamples = sampleRate * durationSec
            val pcm = ShortArray(totalSamples)
            val beatDurSec = 60.0 / track.bpm.toDouble()
            val eighthDurSec = beatDurSec / 2.0

            val barCount = track.rootsMidi.size
            val samplesPerBar = totalSamples / barCount

            fun midiToFreq(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate.toDouble()
                val barIdx = (i / samplesPerBar).coerceIn(0, barCount - 1)
                val rootMidi = track.rootsMidi[barIdx]
                val barStartT = (barIdx * samplesPerBar).toDouble() / sampleRate.toDouble()
                val localBarT = (t - barStartT).coerceAtLeast(0.0)

                val eighthIndex = (t / eighthDurSec).toInt()
                val eighthLocalT = t - (eighthIndex * eighthDurSec)
                val arpOffset = track.scaleOffsets[eighthIndex % track.scaleOffsets.size]

                // Bass note on root
                val bassFreq = midiToFreq(rootMidi - 12)
                val bassEnv = exp(-localBarT * 1.4)
                val bassWave = sin(2.0 * PI * bassFreq * t) * 0.24 * bassEnv

                // Warm chord pad
                var padWave = 0.0
                if (track.warmPad) {
                    val f1 = midiToFreq(rootMidi)
                    val f2 = midiToFreq(rootMidi + 4)
                    val f3 = midiToFreq(rootMidi + 7)
                    val padEnv = sin(PI * (localBarT / (samplesPerBar.toDouble() / sampleRate)).coerceIn(0.0, 1.0))
                    padWave = (sin(2.0 * PI * f1 * t) + 0.7 * sin(2.0 * PI * f2 * t) + 0.6 * sin(2.0 * PI * f3 * t)) * 0.09 * padEnv
                }

                // Pluck / Melody note
                val melFreq = midiToFreq(rootMidi + 12 + arpOffset)
                val melEnv = exp(-eighthLocalT * 7.5)
                val melWave = (sin(2.0 * PI * melFreq * t) + 0.25 * sin(4.0 * PI * melFreq * t)) * 0.22 * melEnv

                // Optional gentle beat (kick + soft hat)
                var beatWave = 0.0
                if (track.hasBeat) {
                    val beatStep = (t / beatDurSec).toInt()
                    val beatLocal = t - (beatStep * beatDurSec)
                    if (beatStep % 2 == 0 && beatLocal < 0.14) {
                        val kickFreq = 110.0 * exp(-beatLocal * 22.0) + 42.0
                        beatWave += sin(2.0 * PI * kickFreq * beatLocal) * exp(-beatLocal * 18.0) * 0.30
                    } else if (beatLocal < 0.06) {
                        val clapEnv = exp(-beatLocal * 45.0)
                        beatWave += sin(2.0 * PI * 980.0 * beatLocal) * clapEnv * 0.06
                    }
                }

                val mix = (bassWave + padWave + melWave + beatWave).coerceIn(-0.92, 0.92)
                pcm[i] = (mix * Short.MAX_VALUE).toInt().toShort()
            }

            writeWav(outFile, pcm, sampleRate)
            outFile
        } catch (_: Exception) {
            null
        }
    }

    private fun writeWav(file: File, pcm: ShortArray, sampleRate: Int) {
        val dataSize = pcm.size * 2
        val byteRate = sampleRate * 2
        val out = ByteArrayOutputStream(44 + dataSize)
        fun writeIntLE(v: Int) {
            out.write(v and 0xff)
            out.write((v shr 8) and 0xff)
            out.write((v shr 16) and 0xff)
            out.write((v shr 24) and 0xff)
        }
        fun writeShortLE(v: Int) {
            out.write(v and 0xff)
            out.write((v shr 8) and 0xff)
        }
        out.write("RIFF".toByteArray())
        writeIntLE(36 + dataSize)
        out.write("WAVE".toByteArray())
        out.write("fmt ".toByteArray())
        writeIntLE(16)
        writeShortLE(1) // PCM
        writeShortLE(1) // Mono
        writeIntLE(sampleRate)
        writeIntLE(byteRate)
        writeShortLE(2) // Block align
        writeShortLE(16) // Bits per sample
        out.write("data".toByteArray())
        writeIntLE(dataSize)
        for (sample in pcm) {
            writeShortLE(sample.toInt())
        }
        FileOutputStream(file).use { it.write(out.toByteArray()) }
    }
}

class StoryAudioPlayer(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private var currentKey: String? = null

    fun playFile(key: String, file: File, looping: Boolean = true, muted: Boolean = false, onError: () -> Unit = {}) {
        if (currentKey == key && mediaPlayer != null) {
            setMuted(muted)
            if (mediaPlayer?.isPlaying == false) {
                runCatching { mediaPlayer?.start() }
            }
            return
        }
        stop()
        currentKey = key
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(file.absolutePath)
                isLooping = looping
                val vol = if (muted) 0f else 1f
                setVolume(vol, vol)
                setOnPreparedListener { it.start() }
                setOnErrorListener { _, _, _ ->
                    onError()
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (_: Exception) {
            stop()
            onError()
        }
    }

    fun setMuted(muted: Boolean) {
        val vol = if (muted) 0f else 1f
        runCatching { mediaPlayer?.setVolume(vol, vol) }
    }

    fun pause() {
        runCatching {
            if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause()
        }
    }

    fun resume() {
        runCatching {
            if (mediaPlayer != null && mediaPlayer?.isPlaying == false) mediaPlayer?.start()
        }
    }

    fun stop() {
        currentKey = null
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
    }
}
