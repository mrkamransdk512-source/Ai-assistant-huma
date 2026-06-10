package com.example.video

import android.content.Context
import android.graphics.*
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Environment
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

object VideoGenerator {

    private const val TAG = "VideoGenerator"
    private const val MIME_TYPE = "video/avc" // H.264 AVC video
    private const val WIDTH = 640
    private const val HEIGHT = 640
    private const val BITRATE = 1500000 // 1.5 Mbps
    private const val FRAME_RATE = 30
    private const val IFRAME_INTERVAL = 5 // 5 seconds between I-frames
    private const val DURATION_SECONDS = 5

    /**
     * Programmatically generates a 5-second cinematic MP4 video on-device
     * using Canvas drawings based on user's text prompt and style.
     */
    suspend fun generatePromptVideo(
        context: Context,
        prompt: String,
        style: String,
        onProgress: (Float) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        val outputDir = context.cacheDir
        val outputFile = File(outputDir, "huma_video_${System.currentTimeMillis()}.mp4")

        val totalFrames = DURATION_SECONDS * FRAME_RATE
        val format = MediaFormat.createVideoFormat(MIME_TYPE, WIDTH, HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, BITRATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, FRAME_RATE)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, IFRAME_INTERVAL)
        }

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null

        try {
            encoder = MediaCodec.createEncoderByType(MIME_TYPE)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false

            val bufferInfo = MediaCodec.BufferInfo()

            // Paint and rendering objects
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 32f
                typeface = Typeface.create(Typeface.DEFAULT_BOLD, Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
            }

            // Loop to render frames
            for (frameIndex in 0 until totalFrames) {
                // Determine animation progression: 0.0 to 1.0
                val progress = frameIndex.toFloat() / totalFrames
                onProgress(progress)

                // 1. Lock Canvas from Surface
                val canvas = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                    inputSurface.lockHardwareCanvas()
                } else {
                    inputSurface.lockCanvas(null)
                }

                if (canvas != null) {
                    try {
                        // Render generative cinematic scene based on chosen style
                        drawCinematicFrame(canvas, prompt, style, frameIndex, totalFrames, paint, textPaint)
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }
                }

                // 2. Poll output formats & feed muxer
                var encoderDone = false
                while (!encoderDone) {
                    val status = encoder.dequeueOutputBuffer(bufferInfo, 1000)
                    if (status == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        encoderDone = true
                    } else if (status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (muxerStarted) {
                            throw RuntimeException("Format changed twice")
                        }
                        val newFormat = encoder.outputFormat
                        trackIndex = muxer.addTrack(newFormat)
                        muxer.start()
                        muxerStarted = true
                    } else if (status >= 0) {
                        val encodedData = encoder.getOutputBuffer(status) ?: continue

                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                            bufferInfo.size = 0
                        }

                        if (bufferInfo.size != 0) {
                            if (!muxerStarted) {
                                throw RuntimeException("Muxer not started")
                            }
                            // Adjust presentation timestamp (PTS)
                            bufferInfo.presentationTimeUs = (frameIndex * 1000000L / FRAME_RATE)
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }

                        encoder.releaseOutputBuffer(status, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            break
                        }
                        encoderDone = true // processed this frame's encoded block
                    }
                }
            }

            // Signal end of stream
            encoder.signalEndOfInputStream()
            Log.d(TAG, "Video file compiled: ${outputFile.length()} bytes")
            outputFile
        } catch (e: Exception) {
            Log.e(TAG, "Error generating local text-to-video file", e)
            null
        } finally {
            try {
                encoder?.stop()
                encoder?.release()
                inputSurface?.release()
                muxer?.stop()
                muxer?.release()
            } catch (e: Exception) {
                Log.e(TAG, "Error cleanup video resources", e)
            }
        }
    }

    private fun drawCinematicFrame(
        canvas: Canvas,
        prompt: String,
        style: String,
        frameIndex: Int,
        totalFrames: Int,
        paint: Paint,
        textPaint: Paint
    ) {
        val p = frameIndex.toFloat() / totalFrames
        val width = WIDTH.toFloat()
        val height = HEIGHT.toFloat()

        when (style.lowercase(Locale.getDefault())) {
            "cosmic", "space" -> {
                // Deep navy to cosmic violet gradient
                val grad = RadialGradient(
                    width / 2 + sin(p * Math.PI.toFloat() * 2) * 100,
                    height / 2 + cos(p * Math.PI.toFloat() * 2) * 100,
                    width * 0.8f,
                    Color.parseColor("#0F0C1B"),
                    Color.parseColor("#05020A"),
                    Shader.TileMode.CLAMP
                )
                paint.shader = grad
                canvas.drawRect(0f, 0f, width, height, paint)
                paint.shader = null

                // Twinkling stars
                paint.color = Color.WHITE
                for (i in 0..60) {
                    val starX = (sin(i.toDouble() * 3241.43) * 0.5 + 0.5) * width
                    val starY = (cos(i.toDouble() * 9534.12) * 0.5 + 0.5) * height
                    val size = (sin(p * Math.PI.toFloat() * 4 + i) * 0.5f + 0.5f) * 4f + 1f
                    canvas.drawCircle(starX.toFloat(), starY.toFloat(), size, paint)
                }

                // Nebula ring
                paint.color = Color.parseColor("#E06A00F4")
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3f
                canvas.drawCircle(width / 2, height / 2, 120f + sin(p * Math.PI.toFloat() * 2) * 30f, paint)

                paint.color = Color.parseColor("#E0FF007F")
                canvas.drawCircle(width / 2, height / 2, 80f - cos(p * Math.PI.toFloat() * 2) * 20f, paint)
                paint.style = Paint.Style.FILL
            }

            "cyberpunk", "cyber" -> {
                // Dark grid pattern background
                canvas.drawColor(Color.parseColor("#090A0F"))
                paint.color = Color.parseColor("#1A00FF66")
                paint.strokeWidth = 2f

                // Animated grid lines
                val gridGap = 40f
                val offset = (p * gridGap)
                var x = offset
                while (x < width) {
                    canvas.drawLine(x, 0f, x, height, paint)
                    x += gridGap
                }
                var y = offset
                while (y < height) {
                    canvas.drawLine(0f, y, width, y, paint)
                    y += gridGap
                }

                // Digital Neon Glowing Core
                val radialGrad = RadialGradient(
                    width / 2, height / 2, 180f,
                    Color.parseColor("#7F00FFFF"),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
                paint.shader = radialGrad
                canvas.drawCircle(width / 2, height / 2, 180f, paint)
                paint.shader = null

                // Binary matrix rain bits
                paint.color = Color.parseColor("#D000FF66")
                paint.textSize = 20f
                for (i in 0..15) {
                    val dropX = i * (width / 15)
                    val dropY = ((p * height * 1.5f + i * 50f) % height)
                    canvas.drawText((if (i % 2 == 0) "1" else "0"), dropX, dropY, paint)
                }
            }

            "sunset", "lake" -> {
                // Sunset Gradient
                val sunsetGrad = LinearGradient(
                    0f, 0f, 0f, height,
                    intArrayOf(
                        Color.parseColor("#FF512F"),
                        Color.parseColor("#F09819"),
                        Color.parseColor("#700F2B")
                    ),
                    null, Shader.TileMode.CLAMP
                )
                paint.shader = sunsetGrad
                canvas.drawRect(0f, 0f, width, height, paint)
                paint.shader = null

                // Big Golden Setting Sun
                val sunY = height / 2 + (p * 50f)
                paint.color = Color.parseColor("#FFFDCB")
                canvas.drawCircle(width / 2, sunY, 110f, paint)

                // Sun reflection
                val reflectionGrad = LinearGradient(
                    0f, height / 2, 0f, height,
                    Color.parseColor("#70FFFDCB"),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
                paint.shader = reflectionGrad
                canvas.drawRect(width / 2 - 120f, height / 2, width / 2 + 120f, height, paint)
                paint.shader = null

                // Animated ocean ripples
                paint.color = Color.parseColor("#4A101C")
                paint.strokeWidth = 4f
                for (wave in 0..10) {
                    val waveY = height / 2 + wave * 25
                    val waveOffset = sin(p * Math.PI.toFloat() * 2 + wave) * 20f
                    canvas.drawLine(0f, waveY, width, waveY + waveOffset, paint)
                }
            }

            else -> {
                // Abstract Fluid Dreamy mode
                canvas.drawColor(Color.parseColor("#121212"))

                // Fluid Blobs
                val blobGrad1 = RadialGradient(
                    width * 0.3f + sin(p * Math.PI.toFloat() * 2) * 120f,
                    height * 0.4f + cos(p * Math.PI.toFloat() * 2) * 80f,
                    150f,
                    Color.parseColor("#80FF007F"),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
                paint.shader = blobGrad1
                canvas.drawCircle(width / 2, height / 2, 250f, paint)

                val blobGrad2 = RadialGradient(
                    width * 0.7f + cos(p * Math.PI.toFloat() * 2) * 100f,
                    height * 0.6f + sin(p * Math.PI.toFloat() * 2) * 120f,
                    160f,
                    Color.parseColor("#807B2CBF"),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
                paint.shader = blobGrad2
                canvas.drawCircle(width / 2, height / 2, 250f, paint)
                paint.shader = null
            }
        }

        // Draw HUD video overlay layout
        paint.color = Color.parseColor("#80000000")
        canvas.drawRect(15f, height - 120f, width - 15f, height - 15f, paint)

        // Draw cinematic text labels
        textPaint.color = Color.WHITE
        textPaint.textSize = 22f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(prompt, width / 2, height - 75f, textPaint)

        textPaint.color = Color.parseColor("#FFCC00")
        textPaint.textSize = 15f
        canvas.drawText("HUMA FREE AI ENGINE • PROMPTED VIDEO GENERATION • ${style.uppercase()}", width / 2, height - 35f, textPaint)

        // Time indicator ticker
        paint.color = Color.parseColor("#D0FF007F")
        canvas.drawRect(20f, height - 123f, 20f + (width - 40f) * p, height - 119f, paint)

        // REC text
        textPaint.color = Color.RED
        textPaint.textSize = 18f
        textPaint.textAlign = Paint.Align.LEFT
        val recPulse = if (frameIndex % 20 < 10) "● REC" else "  REC"
        canvas.drawText(recPulse, 40f, 50f, textPaint)

        textPaint.color = Color.GRAY
        textPaint.textSize = 16f
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("00:0${frameIndex / 30}:${String.format("%02d", (frameIndex % 30) * 100 / 30)}", width - 40f, 50f, textPaint)
    }
}
