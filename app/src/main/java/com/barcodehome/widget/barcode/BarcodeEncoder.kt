package com.barcodehome.widget.barcode

import com.barcodehome.widget.model.BarcodeFormat
import com.google.zxing.BarcodeFormat as ZxingFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Pure encoding logic. It has no Android dependencies, so unit tests can check the output
 * with a ZXing decoder on the desktop JVM.
 */
object BarcodeEncoder {

    /**
     * Encodes [content] as a black-and-white matrix.
     * For linear formats, [margin] is the ZXing side margin in modules (0 lets the caller add a quiet zone).
     * For QR codes, [margin] is the quiet zone in modules.
     */
    fun encode(
        format: BarcodeFormat,
        content: String,
        width: Int,
        height: Int,
        margin: Int = 0,
    ): BitMatrix {
        require(width > 0 && height > 0) { "Width and height must be positive." }

        val zxingFormat = when (format) {
            BarcodeFormat.CODE_39 -> ZxingFormat.CODE_39
            BarcodeFormat.CODE_128 -> ZxingFormat.CODE_128
            BarcodeFormat.QR_CODE -> ZxingFormat.QR_CODE
            BarcodeFormat.EAN_13 -> ZxingFormat.EAN_13
            BarcodeFormat.EAN_8 -> ZxingFormat.EAN_8
            BarcodeFormat.UPC_A -> ZxingFormat.UPC_A
        }

        val hints = mutableMapOf<EncodeHintType, Any>(EncodeHintType.MARGIN to margin)
        if (format == BarcodeFormat.QR_CODE) {
            hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
            hints[EncodeHintType.ERROR_CORRECTION] = ErrorCorrectionLevel.H
        }

        return MultiFormatWriter().encode(content, zxingFormat, width, height, hints)
    }
}
