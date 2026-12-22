package com.barcodehome.widget.barcode

import android.graphics.Bitmap
import com.barcodehome.widget.model.BarcodeFormat
import com.barcodehome.widget.model.BarcodeItem

/**
 * Draws barcodes into RGB_565 bitmaps.
 *
 * The widget keeps bitmaps small on purpose: Android sends RemoteViews through Binder, which
 * has a transaction limit near 1 MB. A 1000 x 270 RGB_565 bitmap uses 540 KB, which leaves
 * room for the rest of the widget.
 */
object BarcodeRenderer {

    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    const val WIDGET_LINEAR_WIDTH = 1000
    const val WIDGET_LINEAR_HEIGHT_WITH_TEXT = 210
    const val WIDGET_LINEAR_HEIGHT_NO_TEXT = 270
    const val WIDGET_QR_SIZE_WITH_TEXT = 470
    const val WIDGET_QR_SIZE_NO_TEXT = 540
    private const val WIDGET_LINEAR_QUIET_ZONE = 28

    /**
     * Bitmap for the home-screen widget. The bitmap is larger when the text is hidden.
     * Set [blurred] to true to smear the code so a scanner can not read it.
     */
    fun widgetBitmap(item: BarcodeItem, showContentText: Boolean, blurred: Boolean = false): Bitmap {
        val bitmap = if (item.format == BarcodeFormat.QR_CODE) {
            val size = if (showContentText) WIDGET_QR_SIZE_WITH_TEXT else WIDGET_QR_SIZE_NO_TEXT
            qrBitmap(item.content, size, margin = 4)
        } else {
            val height = if (showContentText) {
                WIDGET_LINEAR_HEIGHT_WITH_TEXT
            } else {
                WIDGET_LINEAR_HEIGHT_NO_TEXT
            }
            linearBitmap(
                format = item.format,
                content = item.content,
                width = WIDGET_LINEAR_WIDTH,
                height = height,
                quietZonePx = WIDGET_LINEAR_QUIET_ZONE,
            )
        }
        return if (blurred) blur(bitmap) else bitmap
    }

    /**
     * Smears the whole bitmap with a strong box blur. The blur radius is large compared to the
     * bars, so no sharp edges remain that a scanner could decode.
     * The result stays RGB_565 to keep the widget below the Binder size limit.
     */
    fun blur(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= 1 || height <= 1) return source
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val radius = maxOf(10, minOf(width, height) / 10)
        // Two passes smooth the edges and remove any visible bar pattern.
        repeat(2) { boxBlur(pixels, width, height, radius) }
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        result.setPixels(pixels, 0, width, 0, 0, width, height)
        return result
    }

    private fun boxBlur(pixels: IntArray, width: Int, height: Int, radius: Int) {
        val temp = IntArray(pixels.size)
        val window = 2 * radius + 1
        val r = minOf(radius, maxOf(width, height) - 1)
        if (r <= 0) return

        // Horizontal pass: pixels -> temp.
        for (y in 0 until height) {
            val row = y * width
            var sumR = 0
            var sumG = 0
            var sumB = 0
            for (k in -r..r) {
                val p = pixels[row + k.coerceIn(0, width - 1)]
                sumR += (p ushr 16) and 0xFF
                sumG += (p ushr 8) and 0xFF
                sumB += p and 0xFF
            }
            for (x in 0 until width) {
                temp[row + x] = rgb(sumR / window, sumG / window, sumB / window)
                val add = pixels[row + (x + r + 1).coerceIn(0, width - 1)]
                val remove = pixels[row + (x - r).coerceIn(0, width - 1)]
                sumR += ((add ushr 16) and 0xFF) - ((remove ushr 16) and 0xFF)
                sumG += ((add ushr 8) and 0xFF) - ((remove ushr 8) and 0xFF)
                sumB += (add and 0xFF) - (remove and 0xFF)
            }
        }

        // Vertical pass: temp -> pixels.
        for (x in 0 until width) {
            var sumR = 0
            var sumG = 0
            var sumB = 0
            for (k in -r..r) {
                val p = temp[k.coerceIn(0, height - 1) * width + x]
                sumR += (p ushr 16) and 0xFF
                sumG += (p ushr 8) and 0xFF
                sumB += p and 0xFF
            }
            for (y in 0 until height) {
                pixels[y * width + x] = rgb(sumR / window, sumG / window, sumB / window)
                val add = temp[(y + r + 1).coerceIn(0, height - 1) * width + x]
                val remove = temp[(y - r).coerceIn(0, height - 1) * width + x]
                sumR += ((add ushr 16) and 0xFF) - ((remove ushr 16) and 0xFF)
                sumG += ((add ushr 8) and 0xFF) - ((remove ushr 8) and 0xFF)
                sumB += (add and 0xFF) - (remove and 0xFF)
            }
        }
    }

    private fun rgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    /**
     * Renders a Code39 or Code128 barcode with white space on the left and right.
     * If the data is so dense that ZXing needs more pixels than requested, the result is wider
     * than [width]. The caller must fit it into the target area without cropping.
     */
    fun linearBitmap(
        format: BarcodeFormat,
        content: String,
        width: Int,
        height: Int,
        quietZonePx: Int,
    ): Bitmap {
        require(format != BarcodeFormat.QR_CODE) { "Use qrBitmap for QR codes." }
        val safeWidth = width.coerceAtLeast(64)
        val safeHeight = height.coerceAtLeast(32)
        val quiet = quietZonePx.coerceIn(0, safeWidth / 4)
        val encodedWidth = (safeWidth - 2 * quiet).coerceAtLeast(1)

        val matrix = BarcodeEncoder.encode(format, content, encodedWidth, safeHeight, margin = 0)
        val contentWidth = maxOf(encodedWidth, matrix.width)
        val totalWidth = contentWidth + 2 * quiet

        val bitmap = Bitmap.createBitmap(totalWidth, safeHeight, Bitmap.Config.RGB_565)
        bitmap.eraseColor(WHITE)
        val x = quiet + (contentWidth - matrix.width) / 2
        val y = ((safeHeight - matrix.height) / 2).coerceAtLeast(0)
        blit(bitmap, matrix, x, y)
        return bitmap
    }

    /** Renders a QR code with a white quiet zone of [margin] modules. */
    fun qrBitmap(content: String, size: Int, margin: Int = 4): Bitmap {
        val safeSize = size.coerceAtLeast(64)
        val matrix = BarcodeEncoder.encode(
            format = BarcodeFormat.QR_CODE,
            content = content,
            width = safeSize,
            height = safeSize,
            margin = margin,
        )
        val bitmap = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.RGB_565)
        bitmap.eraseColor(WHITE)
        val x = ((safeSize - matrix.width) / 2).coerceAtLeast(0)
        val y = ((safeSize - matrix.height) / 2).coerceAtLeast(0)
        blit(bitmap, matrix, x, y)
        return bitmap
    }

    private fun blit(bitmap: Bitmap, matrix: com.google.zxing.common.BitMatrix, x0: Int, y0: Int) {
        val safeWidth = minOf(matrix.width, bitmap.width - x0)
        val safeHeight = minOf(matrix.height, bitmap.height - y0)
        if (safeWidth <= 0 || safeHeight <= 0) return

        val row = IntArray(safeWidth)
        for (y in 0 until safeHeight) {
            for (x in 0 until safeWidth) {
                row[x] = if (matrix.get(x, y)) BLACK else WHITE
            }
            bitmap.setPixels(row, 0, safeWidth, x0, y0 + y, safeWidth, 1)
        }
    }
}
