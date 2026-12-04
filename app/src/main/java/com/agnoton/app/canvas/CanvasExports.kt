package com.agnoton.app.canvas

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException

internal class CanvasExports(
    private val context: Context,
    private val scope: CoroutineScope,
    private val status: (String) -> Unit,
) {
    private var capture: VideoFrames? = null
    private var job: Job? = null

    fun receive(event: JSONObject) {
        when (event.optString("type")) {
            "export" -> image(event)
            "videoStart" -> capture = VideoFrames.from(event)
            "videoFrame" -> frame(event)
            "videoEnd" -> endVideo(event.optInt("id"))
            "videoCancel" -> capture = null
        }
    }

    fun close() {
        capture = null
        job?.cancel()
    }

    private fun image(event: JSONObject) {
        val format = event.optString("format")
        val mime = MIME[format] ?: return
        val payload = event.optString("data").takeIf { it.length in 1..MAX_EXPORT_PAYLOAD } ?: return
        create(format.lowercase(), mime) { file ->
            val bytes = Base64.decode(payload, Base64.NO_WRAP)
            if (format == "PDF") writePdf(bytes, file) else file.writeBytes(bytes)
        }
    }

    private fun frame(event: JSONObject) {
        val video = capture?.takeIf { it.id == event.optInt("id") } ?: return
        val data = event.optString("data")
        if (data.length !in 1..MAX_FRAME_PAYLOAD || video.images.size >= video.count) {
            capture = null
            return
        }
        video.images += data
    }

    private fun endVideo(id: Int) {
        val video = capture
        capture = null
        if (video == null || video.id != id || video.images.size != video.count) {
            status("The video frames could not be captured.")
            return
        }
        create("mp4", "video/mp4") { file -> encodeClip(video, file) }
    }

    private fun create(
        extension: String,
        mime: String,
        write: suspend (File) -> Unit,
    ) {
        if (job?.isActive == true) {
            status("An export is already running.")
            return
        }
        job =
            scope.launch {
                try {
                    val file =
                        withContext(Dispatchers.IO) {
                            val output = File.createTempFile("agnoton-scene-", ".$extension", exportDirectory())
                            var saved = false
                            try {
                                write(output)
                                saved = true
                                output
                            } finally {
                                if (!saved) output.delete()
                            }
                        }
                    val uri = FileProvider.getUriForFile(context, context.packageName + ".canvas", file)
                    val send =
                        Intent(Intent.ACTION_SEND)
                            .setType(mime)
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(Intent.createChooser(send, "Share explainer"))
                    status("")
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: IOException) {
                    reportFailure(extension)
                } catch (_: IllegalArgumentException) {
                    reportFailure(extension)
                } catch (_: IllegalStateException) {
                    reportFailure(extension)
                } catch (_: ActivityNotFoundException) {
                    status("No share target is available.")
                }
            }
    }

    private fun exportDirectory(): File {
        val directory = File(context.cacheDir, "canvas-exports")
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Cannot create export directory")
        }
        return directory
    }

    private fun reportFailure(extension: String) {
        val message =
            if (extension == "mp4") {
                "This device could not encode MP4. Try GIF."
            } else {
                "The export could not be saved."
            }
        status(message)
    }
}

private fun writePdf(
    bytes: ByteArray,
    output: File,
) {
    val dimensions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, dimensions)
    require(dimensions.outWidth in 1..PDF_MAX_EDGE && dimensions.outHeight in 1..PDF_MAX_EDGE)
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("Invalid scene image")
    val pdf = PdfDocument()
    try {
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, 1).create())
        page.canvas.drawBitmap(bitmap, null, Rect(0, 0, bitmap.width, bitmap.height), null)
        pdf.finishPage(page)
        output.outputStream().use(pdf::writeTo)
    } finally {
        pdf.close()
        bitmap.recycle()
    }
}

internal data class VideoFrames(
    val id: Int,
    val width: Int,
    val height: Int,
    val fps: Int,
    val count: Int,
    val images: MutableList<String> = mutableListOf(),
) {
    companion object {
        fun from(event: JSONObject): VideoFrames? {
            val width = event.optInt("width")
            val height = event.optInt("height")
            val fps = event.optInt("fps")
            val count = event.optInt("count")
            val id = event.optInt("id")
            val correctSize = width == VIDEO_WIDTH && height == VIDEO_HEIGHT
            val correctAnimation = fps == VIDEO_FPS && count == VIDEO_FRAMES
            if (!correctSize || !correctAnimation || id < 1) return null
            return VideoFrames(id, width, height, fps, count)
        }
    }
}

private const val VIDEO_WIDTH = 480
private const val VIDEO_HEIGHT = 272
private const val VIDEO_FPS = 10
private const val VIDEO_FRAMES = 24
private const val PDF_MAX_EDGE = 2048
private const val MAX_EXPORT_PAYLOAD = 2_600_000
private const val MAX_FRAME_PAYLOAD = 245_000
private val MIME =
    mapOf(
        "PNG" to "image/png",
        "SVG" to "image/svg+xml",
        "PDF" to "application/pdf",
        "GIF" to "image/gif",
        "GLB" to "model/gltf-binary",
    )
