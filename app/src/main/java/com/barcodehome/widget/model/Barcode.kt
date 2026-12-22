package com.barcodehome.widget.model

/** The barcode formats this app can draw. */
enum class BarcodeFormat(val displayName: String) {
    CODE_39("Code39"),
    CODE_128("Code128"),
    QR_CODE("QrCode"),
    EAN_13("EAN-13"),
    EAN_8("EAN-8"),
    UPC_A("UPC-A");

    companion object {
        fun fromName(name: String?): BarcodeFormat =
            entries.firstOrNull { it.name == name } ?: CODE_128
    }
}

/** One saved barcode. [showContentText] is the default used when a new widget is added. */
data class BarcodeItem(
    val id: String,
    val title: String,
    val content: String,
    val format: BarcodeFormat,
    val titleColor: Int,
    val showContentText: Boolean = true,
)

/** Options for one widget on the home screen. */
data class WidgetConfig(
    val appWidgetId: Int,
    val barcodeId: String,
    val showContentText: Boolean,
    /** True while the user has tapped the barcode to blur it and stop nearby scanners. */
    val blurred: Boolean = false,
)

/** Title bar colors offered in the editor. */
object BarcodeColors {
    const val DEFAULT: Int = 0xFFF7941D.toInt()

    val palette: List<Int> = listOf(
        DEFAULT,
        0xFF5F7D8C.toInt(),
        0xFF00897B.toInt(),
        0xFF3949AB.toInt(),
        0xFFD84315.toInt(),
        0xFF2E7D32.toInt(),
        0xFF7B1FA2.toInt(),
        0xFF455A64.toInt(),
    )

    val names: List<String> = listOf(
        "Orange", "Slate", "Teal", "Blue", "Red", "Green", "Purple", "Charcoal",
    )

    fun indexOf(color: Int): Int = palette.indexOf(color).let { if (it >= 0) it else 0 }

    fun colorAt(index: Int): Int = palette.getOrElse(index) { DEFAULT }

    fun knownColor(color: Int): Int = if (palette.contains(color)) color else DEFAULT
}
