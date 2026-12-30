package com.panoli707.aetherio.nativeapp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.view.TextureView
import android.widget.FrameLayout
import androidx.media3.ui.PlayerView

/** Extends the video's edges behind its centered, lightly cropped portrait frame. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class PlatformIntroFrame(context: Context, val playerView: PlayerView) : FrameLayout(context) {
    private val video = playerView.videoSurfaceView as TextureView
    private val sample = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888)
    private val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shadePaint = Paint()
    private val source = Rect()
    private val destination = Rect()
    private var hasSample = false

    init {
        addView(playerView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private val capture = object : Runnable {
        override fun run() {
            if (video.isAvailable && video.width > 0 && video.height > 0) {
                hasSample = video.getBitmap(sample) != null
                invalidate()
            }
            postDelayed(this, 66L)
        }
    }

    var extendEdges = false
        set(value) {
            if (field == value) return
            field = value
            removeCallbacks(capture)
            if (value && isAttachedToWindow) post(capture)
            invalidate()
        }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (extendEdges) post(capture)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(capture)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        shadePaint.shader = if (h > 0) LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(0x80000000.toInt(), Color.TRANSPARENT, Color.TRANSPARENT, 0x80000000.toInt()),
            floatArrayOf(0f, .30f, .70f, 1f), Shader.TileMode.CLAMP
        ) else null
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (extendEdges && hasSample) drawExtendedEdges(canvas)
        super.dispatchDraw(canvas)
    }

    private fun drawExtendedEdges(canvas: Canvas) {
        val videoWidth = video.width * playerView.scaleX
        val videoHeight = video.height * playerView.scaleY
        if (videoWidth < width - 1f || videoHeight >= height) return

        val crop = ((1f - width / videoWidth) * sample.width / 2).toInt().coerceAtLeast(0)
        val frameTop = ((height - videoHeight) / 2).toInt() + 1
        val frameBottom = height - frameTop
        source.set(crop, 0, sample.width - crop, 1)
        destination.set(0, 0, width, frameTop)
        canvas.drawBitmap(sample, source, destination, imagePaint)

        source.set(crop, sample.height - 1, sample.width - crop, sample.height)
        destination.set(0, frameBottom, width, height)
        canvas.drawBitmap(sample, source, destination, imagePaint)

        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shadePaint)
    }
}
