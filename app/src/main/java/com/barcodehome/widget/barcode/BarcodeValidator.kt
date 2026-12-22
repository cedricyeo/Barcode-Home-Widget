package com.barcodehome.widget.barcode

import com.barcodehome.widget.model.BarcodeFormat

/** Checks user input before it is saved, so a broken barcode never reaches the home screen. */
object BarcodeValidator {

    const val MAX_TITLE_LENGTH = 60
    const val MAX_LINEAR_LENGTH = 80
    const val MAX_CONTENT_LENGTH = 1000

    private const val CODE39_BASIC_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 -.\$/+%"

    sealed interface ContentResult {
        data class Valid(val content: String) : ContentResult
        data class Invalid(val message: String) : ContentResult
    }

    /** Returns an error message, or null when the title is valid. */
    fun validateTitle(rawTitle: String): String? {
        val title = rawTitle.trim()
        return when {
            title.isEmpty() -> "Enter a title"
            title.length > MAX_TITLE_LENGTH -> "Title is too long (maximum $MAX_TITLE_LENGTH characters)"
            else -> null
        }
    }

    fun validateContent(format: BarcodeFormat, content: String): ContentResult {
        if (content.isEmpty()) {
            return ContentResult.Invalid("Enter content")
        }
        if (content.length > MAX_CONTENT_LENGTH) {
            return ContentResult.Invalid("Content is too long (maximum $MAX_CONTENT_LENGTH characters)")
        }

        return when (format) {
            BarcodeFormat.CODE_39 -> validateCode39(content)
            BarcodeFormat.CODE_128 -> validateCode128(content)
            BarcodeFormat.QR_CODE -> validateQr(content)
            BarcodeFormat.EAN_13 -> validateRetail(format, content, "EAN-13", 12, 13)
            BarcodeFormat.EAN_8 -> validateRetail(format, content, "EAN-8", 7, 8)
            BarcodeFormat.UPC_A -> validateRetail(format, content, "UPC-A", 11, 12)
        }
    }

    /**
     * Checks a retail code: digits only, [shortLength] digits (the app adds the check digit)
     * or [fullLength] digits with a correct check digit.
     */
    private fun validateRetail(
        format: BarcodeFormat,
        content: String,
        label: String,
        shortLength: Int,
        fullLength: Int,
    ): ContentResult {
        if (content.any { it !in '0'..'9' }) {
            return ContentResult.Invalid("$label must contain digits only.")
        }
        if (content.length != shortLength && content.length != fullLength) {
            return ContentResult.Invalid("$label must have $shortLength or $fullLength digits.")
        }
        if (content.length == fullLength && !hasValidCheckDigit(content)) {
            return ContentResult.Invalid(
                "The last digit is not a valid check digit. Enter $shortLength digits to let the app add it.",
            )
        }
        return try {
            BarcodeEncoder.encode(format, content, 300, 40)
            ContentResult.Valid(content)
        } catch (_: Exception) {
            ContentResult.Invalid("$label could not encode this number.")
        }
    }

    /** The rightmost data digit has weight 3, the next weight 1, and so on. */
    private fun hasValidCheckDigit(digits: String): Boolean {
        val data = digits.dropLast(1)
        var sum = 0
        var weight = 3
        for (i in data.indices.reversed()) {
            sum += (data[i] - '0') * weight
            weight = if (weight == 3) 1 else 3
        }
        val check = (10 - sum % 10) % 10
        return check == digits.last() - '0'
    }

    private fun validateCode39(content: String): ContentResult {
        if (content.length > MAX_LINEAR_LENGTH) {
            return ContentResult.Invalid(
                "Code39 content is too long (maximum $MAX_LINEAR_LENGTH characters)",
            )
        }
        // Code39 basic mode is uppercase only. Lowercase is rejected instead of changed,
        // because changing the content would change the data that a scan returns.
        if (content.any { CODE39_BASIC_CHARS.indexOf(it) < 0 }) {
            return ContentResult.Invalid(
                "Code39 supports A-Z (uppercase), 0-9, space and - . \$ / + %. Use Code128 for lowercase.",
            )
        }
        return ContentResult.Valid(content)
    }

    private fun validateCode128(content: String): ContentResult {
        if (content.length > MAX_LINEAR_LENGTH) {
            return ContentResult.Invalid(
                "Code128 content is too long (maximum $MAX_LINEAR_LENGTH characters)",
            )
        }
        if (content.any { it == '\n' || it == '\r' }) {
            return ContentResult.Invalid("Code128 cannot contain line breaks.")
        }
        return try {
            BarcodeEncoder.encode(BarcodeFormat.CODE_128, content, 300, 40)
            ContentResult.Valid(content)
        } catch (_: Exception) {
            ContentResult.Invalid(
                "Code128 cannot encode some of these characters. Use QrCode for accents, symbols or long text.",
            )
        }
    }

    private fun validateQr(content: String): ContentResult {
        return try {
            BarcodeEncoder.encode(BarcodeFormat.QR_CODE, content, 300, 300, margin = 4)
            ContentResult.Valid(content)
        } catch (_: Exception) {
            ContentResult.Invalid("This content is too long for a QR code.")
        }
    }
}
