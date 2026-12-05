package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class EncodedMediaPayload(
    val base64: String,
    val displayName: String,
    val durationSec: Long = 0L,
    val isVideo: Boolean = false
)

object MediaUtils {
    fun createTempCameraUri(context: Context): Uri {
        val file = File(context.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun encodeImageToBase64(context: Context, uri: Uri, maxDim: Int = 860): Result<EncodedMediaPayload> =
        withContext(Dispatchers.IO) {
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure(IllegalArgumentException("Cannot open image"))
                val original = input.use { BitmapFactory.decodeStream(it) }
                    ?: return@withContext Result.failure(IllegalArgumentException("Invalid image format"))

                val scale = minOf(1f, maxDim.toFloat() / maxOf(original.width, original.height).coerceAtLeast(1))
                val targetW = (original.width * scale).toInt().coerceAtLeast(1)
                val targetH = (original.height * scale).toInt().coerceAtLeast(1)
                val scaled = if (scale < 1f) Bitmap.createScaledBitmap(original, targetW, targetH, true) else original

                var quality = 72
                var bytes: ByteArray
                do {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    bytes = out.toByteArray()
                    quality -= 12
                } while (bytes.size > 440_000 && quality >= 25)

                val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val name = resolveDisplayName(context, uri) ?: "photo_${System.currentTimeMillis()}.jpg"
                Result.success(EncodedMediaPayload(base64 = base64, displayName = name))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun encodeVideoPreview(context: Context, uri: Uri): Result<EncodedMediaPayload> =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                val frame = retriever.getFrameAtTime(0L)
                val thumbBase64 = if (frame != null) {
                    val scale = minOf(1f, 640f / maxOf(frame.width, frame.height).coerceAtLeast(1))
                    val scaled = Bitmap.createScaledBitmap(
                        frame,
                        (frame.width * scale).toInt().coerceAtLeast(1),
                        (frame.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 65, out)
                    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                } else {
                    ""
                }
                val name = resolveDisplayName(context, uri) ?: "video_${System.currentTimeMillis()}.mp4"
                Result.success(
                    EncodedMediaPayload(
                        base64 = thumbBase64,
                        displayName = name,
                        durationSec = (durationMs / 1000L).coerceAtLeast(1L),
                        isVideo = true
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
        }

    fun resolveDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64Bitmap(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun writeBase64ToCacheFile(context: Context, base64: String, fileName: String): File? {
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val file = File(context.cacheDir, fileName)
            FileOutputStream(file).use { it.write(bytes) }
            file
        } catch (_: Exception) {
            null
        }
    }

    fun writeChunksToCacheFile(context: Context, chunksBase64: List<String>, fileName: String): File? {
        return try {
            val file = File(context.cacheDir, fileName)
            FileOutputStream(file).use { out ->
                chunksBase64.forEach { chunkB64 ->
                    val decoded = Base64.decode(chunkB64, Base64.DEFAULT)
                    out.write(decoded)
                }
            }
            file
        } catch (_: Exception) {
            null
        }
    }

    data class EncodedStatusVideo(
        val thumbBase64: String,
        val chunksBase64: List<String>,
        val durationSec: Long,
        val displayName: String,
        val trimmed: Boolean = false
    )

    data class EncodedStatusAudio(
        val inlineBase64: String?,
        val chunksBase64: List<String>,
        val durationSec: Long,
        val displayName: String
    )

    private const val MAX_STATUS_BYTES = 3_400_000
    private const val CHUNK_RAW_BYTES = 360_000

    private fun splitToBase64Chunks(bytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        var offset = 0
        while (offset < bytes.size) {
            val end = minOf(offset + CHUNK_RAW_BYTES, bytes.size)
            val slice = bytes.copyOfRange(offset, end)
            result.add(Base64.encodeToString(slice, Base64.NO_WRAP))
            offset = end
        }
        return result
    }

    suspend fun encodeVideoForStatus(context: Context, uri: Uri): Result<EncodedStatusVideo> =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                val frame = retriever.getFrameAtTime(0L)
                val thumbBase64 = if (frame != null) {
                    val scale = minOf(1f, 640f / maxOf(frame.width, frame.height).coerceAtLeast(1))
                    val scaled = Bitmap.createScaledBitmap(
                        frame,
                        (frame.width * scale).toInt().coerceAtLeast(1),
                        (frame.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 68, out)
                    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                } else {
                    ""
                }
                val name = resolveDisplayName(context, uri) ?: "story_video_${System.currentTimeMillis()}.mp4"

                val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buf = ByteArrayOutputStream()
                    val temp = ByteArray(16384)
                    var total = 0
                    var read: Int
                    while (stream.read(temp).also { read = it } != -1) {
                        total += read
                        if (total > MAX_STATUS_BYTES) {
                            total = -1
                            break
                        }
                        buf.write(temp, 0, read)
                    }
                    if (total > 0) buf.toByteArray() else null
                }

                if (rawBytes != null) {
                    return@withContext Result.success(
                        EncodedStatusVideo(
                            thumbBase64 = thumbBase64,
                            chunksBase64 = splitToBase64Chunks(rawBytes),
                            durationSec = (durationMs / 1000L).coerceIn(1L, 30L),
                            displayName = name,
                            trimmed = false
                        )
                    )
                }

                // Larger phone video: trim cleanly from start up to ~15s or 3.3 MB using MediaMuxer
                val trimmedFile = File(context.cacheDir, "trim_story_${System.currentTimeMillis()}.mp4")
                var trimmedDurationSec = 0L
                try {
                    trimmedDurationSec = trimMp4ToMaxBytes(context, uri, trimmedFile, MAX_STATUS_BYTES, 15_000_000L)
                    if (trimmedFile.exists() && trimmedFile.length() in 1024L..MAX_STATUS_BYTES.toLong()) {
                        val bytes = trimmedFile.readBytes()
                        trimmedFile.delete()
                        return@withContext Result.success(
                            EncodedStatusVideo(
                                thumbBase64 = thumbBase64,
                                chunksBase64 = splitToBase64Chunks(bytes),
                                durationSec = trimmedDurationSec.coerceAtLeast(1L),
                                displayName = name,
                                trimmed = true
                            )
                        )
                    }
                } catch (_: Exception) {
                } finally {
                    trimmedFile.delete()
                }

                // Fallback: thumbnail-only video preview if codec couldn't be remuxed under 3.4MB
                Result.success(
                    EncodedStatusVideo(
                        thumbBase64 = thumbBase64,
                        chunksBase64 = emptyList(),
                        durationSec = (durationMs / 1000L).coerceAtLeast(1L),
                        displayName = name,
                        trimmed = false
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
        }

    private fun trimMp4ToMaxBytes(
        context: Context,
        uri: Uri,
        outputFile: File,
        maxBytes: Int,
        maxDurationUs: Long
    ): Long {
        val extractor = android.media.MediaExtractor()
        var muxer: android.media.MediaMuxer? = null
        return try {
            extractor.setDataSource(context, uri, null)
            muxer = android.media.MediaMuxer(outputFile.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val trackMap = mutableMapOf<Int, Int>()
            var maxBufferSize = 256 * 1024
            var hasVideoTrack = false
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    val dstIdx = muxer.addTrack(format)
                    trackMap[i] = dstIdx
                    if (mime.startsWith("video/")) hasVideoTrack = true
                    if (format.containsKey(android.media.MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        maxBufferSize = maxOf(maxBufferSize, format.getInteger(android.media.MediaFormat.KEY_MAX_INPUT_SIZE))
                    }
                }
            }
            if (trackMap.isEmpty()) return 0L
            muxer.start()
            val buffer = java.nio.ByteBuffer.allocate(maxBufferSize)
            val info = android.media.MediaCodec.BufferInfo()
            var writtenBytes = 0L
            var startTimeUs = -1L
            var lastTimeUs = 0L
            while (true) {
                info.offset = 0
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                val sampleTimeUs = extractor.sampleTime
                if (startTimeUs < 0L) startTimeUs = sampleTimeUs
                val relUs = (sampleTimeUs - startTimeUs).coerceAtLeast(0L)
                if (relUs > maxDurationUs) break
                if (writtenBytes + info.size > maxBytes - 48_000L && (!hasVideoTrack || relUs > 2_000_000L)) {
                    break
                }
                val trackIdx = extractor.sampleTrackIndex
                val dstIdx = trackMap[trackIdx]
                if (dstIdx != null) {
                    info.presentationTimeUs = sampleTimeUs
                    info.flags = if ((extractor.sampleFlags and android.media.MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    muxer.writeSampleData(dstIdx, buffer, info)
                    writtenBytes += info.size
                    lastTimeUs = relUs
                }
                extractor.advance()
            }
            (lastTimeUs / 1_000_000L).coerceAtLeast(1L)
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    suspend fun encodeAudioForStatus(context: Context, uri: Uri): Result<EncodedStatusAudio> =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                var durationMs = 0L
                runCatching {
                    retriever.setDataSource(context, uri)
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                }
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buf = ByteArrayOutputStream()
                    val temp = ByteArray(16384)
                    var total = 0
                    var read: Int
                    while (stream.read(temp).also { read = it } != -1) {
                        val remaining = MAX_STATUS_BYTES - total
                        if (remaining <= 0) break
                        val toWrite = minOf(read, remaining)
                        buf.write(temp, 0, toWrite)
                        total += toWrite
                    }
                    buf.toByteArray()
                } ?: return@withContext Result.failure(IllegalArgumentException("Cannot open audio file"))

                val name = resolveDisplayName(context, uri) ?: "audio_${System.currentTimeMillis()}.mp3"
                val sec = (durationMs / 1000L).coerceIn(1L, 600L)
                if (rawBytes.size <= CHUNK_RAW_BYTES) {
                    Result.success(
                        EncodedStatusAudio(
                            inlineBase64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP),
                            chunksBase64 = emptyList(),
                            durationSec = sec,
                            displayName = name
                        )
                    )
                } else {
                    Result.success(
                        EncodedStatusAudio(
                            inlineBase64 = null,
                            chunksBase64 = splitToBase64Chunks(rawBytes),
                            durationSec = sec,
                            displayName = name
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                runCatching { retriever.release() }
            }
        }
}
