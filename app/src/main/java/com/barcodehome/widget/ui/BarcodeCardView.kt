package com.barcodehome.widget.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import com.barcodehome.widget.barcode.BarcodeRenderer
import com.barcodehome.widget.model.BarcodeFormat
import com.barcodehome.widget.model.BarcodeItem
import kotlin.math.min

/**
 * Draws the same card that the home-screen widget shows: a colored title bar,
 * the barcode, and (when enabled) the content text below it.
 */
class BarcodeCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val scaledDensity = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        1f,
        resources.displayMetrics,
    )
    private val cornerRadius = 14f * density
    private val titleHeight = 30f * density
    private val contentHeight = 24f * density

    private var item: BarcodeItem? = null
    private var showContentText = true
    private var barcodeBitmap: Bitmap? = null
    private var barcodeKey: String? = null

    private val titleStripPath = Path()
    private val barcodeArea = RectF()
    private val barcodeSrc = Rect()
    private val barcodeDst = RectF()

    private val backgroundDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = this@BarcodeCardView.cornerRadius
        setColor(Color.WHITE)
    }

    private val titleStripPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = 15.5f * scaledDensity
    }

    private val contentPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(58, 53, 50)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        textSize = 13f * scaledDensity
    }

    private val fallbackPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(130, 120, 113)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        textSize = 13f * scaledDensity
    }

    private val barcodePaint = Paint(Paint.FILTER_BITMAP_FLAG)

    init {
        background = backgroundDrawable
        elevation = 4f * density
        setWillNotDraw(false)
    }

    /** Shows [item]. Set [showContentText] to false to preview the widget without the text below the barcode. */
    fun bind(item: BarcodeItem, showContentText: Boolean = true) {
        if (this.item == item && this.showContentText == showContentText) return
        this.item = item
        this.showContentText = showContentText
        barcodeBitmap = null
        barcodeKey = null
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val current = item ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val titleH = min(titleHeight, h * 0.35f)

        // Colored title strip with rounded top corners and a straight bottom edge.
        titleStripPaint.color = current.titleColor
        titleStripPath.reset()
        titleStripPath.moveTo(0f, titleH)
        titleStripPath.lineTo(0f, cornerRadius)
        titleStripPath.quadTo(0f, 0f, cornerRadius, 0f)
        titleStripPath.lineTo(w - cornerRadius, 0f)
        titleStripPath.quadTo(w, 0f, w, cornerRadius)
        titleStripPath.lineTo(w, titleH)
        titleStripPath.close()
        canvas.drawPath(titleStripPath, titleStripPaint)

        val titleText = TextUtils.ellipsize(
            current.title,
            titlePaint,
            (w - 96f * density).coerceAtLeast(1f),
            TextUtils.TruncateAt.END,
        ).toString()
        val titleBaseline = titleH / 2f - (titlePaint.ascent() + titlePaint.descent()) / 2f
        canvas.drawText(titleText, w / 2f, titleBaseline, titlePaint)

        val contentH = if (showContentText) contentHeight else 0f
        val barcodeTop = titleH + 2f * density
        val barcodeBottom = h - contentH - 2f * density
        val barcodeLeft = 10f * density
        val barcodeWidth = (w - 2f * barcodeLeft).coerceAtLeast(1f)
        val barcodeHeight = (barcodeBottom - barcodeTop).coerceAtLeast(1f)
        barcodeArea.set(barcodeLeft, barcodeTop, barcodeLeft + barcodeWidth, barcodeTop + barcodeHeight)

        ensureBitmap(current, barcodeWidth.toInt(), barcodeHeight.toInt())
        val bitmap = barcodeBitmap
        if (bitmap == null) {
            val message = "Cannot draw barcode"
            val base = barcodeArea.centerY() - (fallbackPaint.ascent() + fallbackPaint.descent()) / 2f
            canvas.drawText(message, w / 2f, base, fallbackPaint)
        } else if (current.format == BarcodeFormat.QR_CODE) {
            val side = min(barcodeArea.width(), barcodeArea.height())
            val left = barcodeArea.centerX() - side / 2f
            val top = barcodeArea.centerY() - side / 2f
            barcodeSrc.set(0, 0, bitmap.width, bitmap.height)
            barcodeDst.set(left, top, left + side, top + side)
            canvas.drawBitmap(bitmap, barcodeSrc, barcodeDst, barcodePaint)
        } else {
            // Fit without cropping. Dense linear codes can be wider than the area.
            val scale = min(
                barcodeArea.width() / bitmap.width,
                barcodeArea.height() / bitmap.height,
            )
            val drawW = bitmap.width * scale
            val drawH = bitmap.height * scale
            val left = barcodeArea.centerX() - drawW / 2f
            val top = barcodeArea.centerY() - drawH / 2f
            barcodeSrc.set(0, 0, bitmap.width, bitmap.height)
            barcodeDst.set(left, top, left + drawW, top + drawH)
            canvas.drawBitmap(bitmap, barcodeSrc, barcodeDst, barcodePaint)
        }

        if (showContentText) {
            val contentText = TextUtils.ellipsize(
                current.content,
                contentPaint,
                (w - 20f * density).coerceAtLeast(1f),
                TextUtils.TruncateAt.END,
            )
            val baseline = h - 8f * density
            canvas.drawText(contentText, 0, contentText.length, w / 2f, baseline, contentPaint)
        }
    }

    private fun ensureBitmap(current: BarcodeItem, widthPx: Int, heightPx: Int) {
        if (widthPx <= 0 || heightPx <= 0) {
            barcodeBitmap = null
            barcodeKey = null
            return
        }
        val key = "${current.format.name}|${current.content}|$widthPx|$heightPx"
        if (key == barcodeKey && barcodeBitmap != null) return

        barcodeKey = key
        barcodeBitmap = runCatching {
            if (current.format == BarcodeFormat.QR_CODE) {
                BarcodeRenderer.qrBitmap(
                    content = current.content,
                    size = min(widthPx, heightPx).coerceAtLeast(64),
                    margin = 4,
                )
            } else {
                val safeWidth = widthPx.coerceAtMost(1800)
                val safeHeight = heightPx.coerceAtMost(520)
                BarcodeRenderer.linearBitmap(
                    format = current.format,
                    content = current.content,
                    width = safeWidth,
                    height = safeHeight,
                    quietZonePx = (safeWidth / 38).coerceAtLeast(20),
                )
            }
        }.getOrNull()
    }
}
