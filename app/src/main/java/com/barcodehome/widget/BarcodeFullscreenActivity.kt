package com.barcodehome.widget

import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.barcodehome.widget.barcode.BarcodeRenderer
import com.barcodehome.widget.data.BarcodeStore
import com.barcodehome.widget.databinding.ActivityBarcodeFullscreenBinding
import com.barcodehome.widget.model.BarcodeFormat
import com.barcodehome.widget.model.BarcodeItem
import com.barcodehome.widget.ui.applySystemBarInsets
import com.barcodehome.widget.ui.enableLightEdgeToEdge
import kotlin.math.min

/**
 * Shows one barcode large, sharp and on a bright screen so it is easy to scan from a distance.
 * The screen is always sharp here, even if the matching widget is blurred.
 */
class BarcodeFullscreenActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBarcodeFullscreenBinding
    private var item: BarcodeItem? = null
    private var renderedKey: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLightEdgeToEdge()
        binding = ActivityBarcodeFullscreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarInsets()

        // Keep the screen on and at full brightness while the barcode is open.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = 1f }

        val store = BarcodeStore.getInstance(applicationContext)
        val current = intent.getStringExtra(EXTRA_BARCODE_ID)?.let { store.getById(it) }
        if (current == null) {
            finish()
            return
        }
        item = current

        binding.toolbar.title = current.title
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.titleBar.setBackgroundColor(current.titleColor)
        binding.titleText.text = current.title

        val showContent = intent.getBooleanExtra(EXTRA_SHOW_CONTENT, current.showContentText)
        binding.contentText.isVisible = showContent
        if (showContent) {
            binding.contentText.text = current.content
        }
        binding.barcode.contentDescription = getString(R.string.fullscreen_barcode_description, current.title)

        binding.barcode.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            val width = right - left
            val height = bottom - top
            if (width > 0 && height > 0) render(current, width, height)
        }
    }

    private fun render(current: BarcodeItem, width: Int, height: Int) {
        val key = "${current.format.name}|${current.content}|$width|$height"
        if (key == renderedKey) return
        renderedKey = key

        val padding = binding.barcode.paddingLeft + binding.barcode.paddingRight
        val paddingVertical = binding.barcode.paddingTop + binding.barcode.paddingBottom
        val availableWidth = (width - padding).coerceAtLeast(64)
        val availableHeight = (height - paddingVertical).coerceAtLeast(64)

        val bitmap: Bitmap? = runCatching {
            if (current.format == BarcodeFormat.QR_CODE) {
                BarcodeRenderer.qrBitmap(
                    content = current.content,
                    size = min(availableWidth, availableHeight),
                    margin = 4,
                )
            } else {
                val barcodeWidth = availableWidth.coerceAtMost(2000)
                val barcodeHeight = min(availableHeight, (barcodeWidth * 0.45f).toInt())
                    .coerceAtLeast(64)
                BarcodeRenderer.linearBitmap(
                    format = current.format,
                    content = current.content,
                    width = barcodeWidth,
                    height = barcodeHeight,
                    quietZonePx = (barcodeWidth / 32).coerceAtLeast(16),
                )
            }
        }.getOrNull()

        if (bitmap == null) {
            binding.barcode.setImageDrawable(null)
            binding.barcode.isVisible = false
            return
        }
        binding.barcode.isVisible = true
        binding.barcode.setImageBitmap(bitmap)
    }

    companion object {
        const val EXTRA_BARCODE_ID = "com.barcodehome.widget.extra.FULLSCREEN_BARCODE_ID"
        const val EXTRA_SHOW_CONTENT = "com.barcodehome.widget.extra.FULLSCREEN_SHOW_CONTENT"
    }
}
