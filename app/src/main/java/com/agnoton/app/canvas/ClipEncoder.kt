package com.agnoton.app.canvas

import android.graphics.BitmapFactory
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.SystemClock
import android.util.Base64
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext

internal suspend fun encodeClip(
    video: VideoFrames,
    file: File,
) {
    val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, video.width, video.height)
    format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
    format.setInteger(MediaFormat.KEY_BIT_RATE, BITRATE)
    format.setInteger(MediaFormat.KEY_FRAME_RATE, video.fps)
    format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    try {
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            mux(codec, muxer, video)
        } finally {
            muxer.release()
        }
    } finally {
        codec.release()
    }
}

private suspend fun mux(
    codec: MediaCodec,
    muxer: MediaMuxer,
    video: VideoFrames,
) {
    val info = MediaCodec.BufferInfo()
    val deadline = SystemClock.elapsedRealtime() + ENCODE_TIMEOUT
    var sent = 0
    var track = -1
    var finished = false
    while (!finished && SystemClock.elapsedRealtime() < deadline) {
        coroutineContext.ensureActive()
        if (sent <= video.count) {
            val input = codec.dequeueInputBuffer(WAIT_MICROS)
            if (input >= 0) {
                queue(codec, input, sent, video)
                sent++
            }
        }
        when (val output = codec.dequeueOutputBuffer(info, WAIT_MICROS)) {
            MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
            }
            MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
            else ->
                if (output >= 0) {
                    finished = drain(codec, muxer, output, track, info)
                }
        }
    }
    if (!finished || track < 0) throw IOException("Video encoding did not complete")
    muxer.stop()
}

private fun queue(
    codec: MediaCodec,
    input: Int,
    index: Int,
    video: VideoFrames,
) {
    val timestamp = index * MICROS_PER_SECOND / video.fps
    if (index == video.count) {
        codec.queueInputBuffer(input, 0, 0, timestamp, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        return
    }
    val samples = Base64.decode(video.images[index], Base64.NO_WRAP)
    val bitmap = BitmapFactory.decodeByteArray(samples, 0, samples.size) ?: throw IOException("Invalid video frame")
    try {
        require(bitmap.width == video.width && bitmap.height == video.height)
        val pixels = IntArray(video.width * video.height)
        bitmap.getPixels(pixels, 0, video.width, 0, 0, video.width, video.height)
        val image = codec.getInputImage(input) ?: throw IOException("Encoder does not expose YUV frames")
        fillYuv(image, pixels, video.width, video.height)
        val bytes = video.width * video.height * YUV_NUMERATOR / YUV_DENOMINATOR
        codec.queueInputBuffer(input, 0, bytes, timestamp, 0)
    } finally {
        bitmap.recycle()
    }
}

private fun drain(
    codec: MediaCodec,
    muxer: MediaMuxer,
    index: Int,
    track: Int,
    info: MediaCodec.BufferInfo,
): Boolean {
    try {
        if (track >= 0 && info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
            val output = codec.getOutputBuffer(index) ?: throw IOException("Encoder output unavailable")
            output.position(info.offset)
            output.limit(info.offset + info.size)
            muxer.writeSampleData(track, output, info)
        }
        return info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
    } finally {
        codec.releaseOutputBuffer(index, false)
    }
}

@Suppress("MagicNumber")
private fun fillYuv(
    image: Image,
    pixels: IntArray,
    width: Int,
    height: Int,
) {
    val planes = image.planes
    for (y in 0 until height) {
        for (x in 0 until width) {
            val argb = pixels[y * width + x]
            val r = argb ushr 16 and 255
            val g = argb ushr 8 and 255
            val b = argb and 255
            writeSample(planes[0], x, y, ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16)
            if (x % 2 == 0 && y % 2 == 0) {
                writeSample(planes[1], x / 2, y / 2, ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128)
                writeSample(planes[2], x / 2, y / 2, ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128)
            }
        }
    }
}

private fun writeSample(
    plane: Image.Plane,
    x: Int,
    y: Int,
    value: Int,
) {
    val buffer = plane.buffer
    buffer.put(buffer.position() + y * plane.rowStride + x * plane.pixelStride, value.toByte())
}

private const val BITRATE = 720_000
private const val WAIT_MICROS = 2_000L
private const val MICROS_PER_SECOND = 1_000_000L
private const val ENCODE_TIMEOUT = 14_000L
private const val YUV_NUMERATOR = 3
private const val YUV_DENOMINATOR = 2
