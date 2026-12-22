package com.barcodehome.widget.barcode

import com.barcodehome.widget.model.BarcodeFormat
import com.google.zxing.BarcodeFormat as ZxingFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round-trip tests: our encoder draws the barcode matrix, then a ZXing decoder reads it back.
 * This checks the generated data for all three formats without an Android device.
 */
class BarcodeTest {

    @Test
    fun code39_roundTrip() {
        assertRoundTrip(BarcodeFormat.CODE_39, "DOMAIN-ADID 123")
    }

    @Test
    fun code128_roundTrip_withMixedCaseAndBackslash() {
        assertRoundTrip(BarcodeFormat.CODE_128, "singhealth\\sceysj")
        assertRoundTrip(BarcodeFormat.CODE_128, "CaiuSg00db0y")
    }

    @Test
    fun qr_roundTrip_withUrlAndUnicode() {
        assertRoundTrip(BarcodeFormat.QR_CODE, "https://example.com/order?id=42&name=cafe")
        assertRoundTrip(BarcodeFormat.QR_CODE, "Café 密码 123")
    }

    @Test
    fun ean13_roundTrip_withAndWithoutCheckDigit() {
        assertRoundTrip(BarcodeFormat.EAN_13, "4006381333931")
        assertRoundTrip(BarcodeFormat.EAN_13, "400638133393", "4006381333931")
    }

    @Test
    fun ean8_roundTrip_withAndWithoutCheckDigit() {
        assertRoundTrip(BarcodeFormat.EAN_8, "96385074")
        assertRoundTrip(BarcodeFormat.EAN_8, "9638507", "96385074")
    }

    @Test
    fun upca_roundTrip_withAndWithoutCheckDigit() {
        assertRoundTrip(BarcodeFormat.UPC_A, "036000291452")
        assertRoundTrip(BarcodeFormat.UPC_A, "03600029145", "036000291452")
    }

    @Test
    fun validator_acceptsRetailCodesAndRejectsBadOnes() {
        assertEquals(
            BarcodeValidator.ContentResult.Valid("4006381333931"),
            BarcodeValidator.validateContent(BarcodeFormat.EAN_13, "4006381333931"),
        )
        assertEquals(
            BarcodeValidator.ContentResult.Valid("400638133393"),
            BarcodeValidator.validateContent(BarcodeFormat.EAN_13, "400638133393"),
        )
        assertTrue(BarcodeValidator.validateContent(BarcodeFormat.EAN_8, "96385074") is BarcodeValidator.ContentResult.Valid)
        assertTrue(BarcodeValidator.validateContent(BarcodeFormat.UPC_A, "036000291452") is BarcodeValidator.ContentResult.Valid)
        // Wrong check digit, letters and wrong length must fail.
        assertTrue(BarcodeValidator.validateContent(BarcodeFormat.EAN_13, "4006381333932") is BarcodeValidator.ContentResult.Invalid)
        assertTrue(BarcodeValidator.validateContent(BarcodeFormat.EAN_13, "40063813339A") is BarcodeValidator.ContentResult.Invalid)
        assertTrue(BarcodeValidator.validateContent(BarcodeFormat.EAN_13, "40063813339") is BarcodeValidator.ContentResult.Invalid)
        assertTrue(BarcodeValidator.validateContent(BarcodeFormat.EAN_8, "96385075") is BarcodeValidator.ContentResult.Invalid)
        assertTrue(BarcodeValidator.validateContent(BarcodeFormat.UPC_A, "036000291453") is BarcodeValidator.ContentResult.Invalid)
    }

    @Test
    fun validator_acceptsValidInput() {
        assertEquals(
            BarcodeValidator.ContentResult.Valid("PASSWORD-123"),
            BarcodeValidator.validateContent(BarcodeFormat.CODE_39, "PASSWORD-123"),
        )
        assertEquals(
            BarcodeValidator.ContentResult.Valid("CaiuSg00db0y"),
            BarcodeValidator.validateContent(BarcodeFormat.CODE_128, "CaiuSg00db0y"),
        )
        assertTrue(
            BarcodeValidator.validateContent(BarcodeFormat.QR_CODE, "hello world") is
                BarcodeValidator.ContentResult.Valid,
        )
    }

    @Test
    fun validator_code39RejectsLowercaseInsteadOfChangingIt() {
        val result = BarcodeValidator.validateContent(BarcodeFormat.CODE_39, "CaiuSg00db0y")
        assertTrue(result is BarcodeValidator.ContentResult.Invalid)
    }

    @Test
    fun validator_code39RejectsCharactersOutsideBasicSet() {
        val result = BarcodeValidator.validateContent(BarcodeFormat.CODE_39, "DOMAIN\\ADID")
        assertTrue(result is BarcodeValidator.ContentResult.Invalid)
    }

    @Test
    fun validator_rejectsEmptyContentAndBadTitles() {
        assertTrue(
            BarcodeValidator.validateContent(BarcodeFormat.CODE_128, "") is
                BarcodeValidator.ContentResult.Invalid,
        )
        assertEquals("Enter a title", BarcodeValidator.validateTitle("   "))
        assertEquals(null, BarcodeValidator.validateTitle("  domain\\adid  "))
    }

    @Test
    fun validator_code128RejectsLineBreaks() {
        val result = BarcodeValidator.validateContent(BarcodeFormat.CODE_128, "line1\nline2")
        assertTrue(result is BarcodeValidator.ContentResult.Invalid)
    }

    @Test
    fun validator_rejectsOverlongLinearContent() {
        val long = "A".repeat(BarcodeValidator.MAX_LINEAR_LENGTH + 1)
        assertTrue(
            BarcodeValidator.validateContent(BarcodeFormat.CODE_39, long) is
                BarcodeValidator.ContentResult.Invalid,
        )
        assertTrue(
            BarcodeValidator.validateContent(BarcodeFormat.CODE_128, long) is
                BarcodeValidator.ContentResult.Invalid,
        )
    }

    private fun assertRoundTrip(format: BarcodeFormat, content: String, expected: String = content) {
        val matrix = if (format == BarcodeFormat.QR_CODE) {
            BarcodeEncoder.encode(format, content, 600, 600, margin = 4)
        } else {
            BarcodeEncoder.encode(format, content, 900, 180, margin = 0)
        }

        val scale = if (format == BarcodeFormat.QR_CODE) 2 else 1
        val source = MatrixLuminanceSource(matrix, scale = scale, margin = 28)
        val binary = BinaryBitmap(HybridBinarizer(source))
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.CHARACTER_SET to "UTF-8",
            DecodeHintType.POSSIBLE_FORMATS to listOf(zxingFormat(format)),
        )

        val decoded = MultiFormatReader().decode(binary, hints)
        assertEquals(expected, decoded.text)
        assertEquals(zxingFormat(format), decoded.barcodeFormat)
    }

    private fun zxingFormat(format: BarcodeFormat): ZxingFormat = when (format) {
        BarcodeFormat.CODE_39 -> ZxingFormat.CODE_39
        BarcodeFormat.CODE_128 -> ZxingFormat.CODE_128
        BarcodeFormat.QR_CODE -> ZxingFormat.QR_CODE
        BarcodeFormat.EAN_13 -> ZxingFormat.EAN_13
        BarcodeFormat.EAN_8 -> ZxingFormat.EAN_8
        BarcodeFormat.UPC_A -> ZxingFormat.UPC_A
    }

    /** Turns a BitMatrix into luminance pixels (0 = black, 255 = white) with a white quiet zone. */
    private class MatrixLuminanceSource(
        private val matrix: BitMatrix,
        scale: Int,
        margin: Int,
    ) : LuminanceSource(matrix.width * scale + 2 * margin, matrix.height * scale + 2 * margin) {

        private val pixels = ByteArray(width * height) { WHITE }

        init {
            for (my in 0 until matrix.height) {
                for (mx in 0 until matrix.width) {
                    if (!matrix.get(mx, my)) continue
                    for (dy in 0 until scale) {
                        val y = margin + my * scale + dy
                        for (dx in 0 until scale) {
                            val x = margin + mx * scale + dx
                            pixels[y * width + x] = BLACK
                        }
                    }
                }
            }
        }

        override fun getRow(y: Int, row: ByteArray): ByteArray {
            System.arraycopy(pixels, y * width, row, 0, width)
            return row
        }

        override fun getMatrix(): ByteArray = pixels

        companion object {
            private const val BLACK: Byte = 0
            private const val WHITE: Byte = 0xFF.toByte()
        }
    }
}
