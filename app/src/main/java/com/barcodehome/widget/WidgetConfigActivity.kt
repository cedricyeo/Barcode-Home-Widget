package com.barcodehome.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.barcodehome.widget.data.BarcodeStore
import com.barcodehome.widget.databinding.ActivityWidgetConfigBinding
import com.barcodehome.widget.model.BarcodeItem
import com.barcodehome.widget.model.WidgetConfig
import com.barcodehome.widget.ui.applySystemBarInsets
import com.barcodehome.widget.ui.enableLightEdgeToEdge
import com.barcodehome.widget.widget.BarcodeWidgetProvider

/**
 * Configuration screen shown when a widget is added, and when the user reconfigures it.
 * The "Show content text under barcode" switch here applies only to this widget.
 */
class WidgetConfigActivity : AppCompatActivity(), BarcodeDialogFragment.Host {

    private lateinit var binding: ActivityWidgetConfigBinding
    private lateinit var store: BarcodeStore
    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var items: List<BarcodeItem> = emptyList()
    private var selectedBarcodeId: String? = null
    private var isExistingConfig = false
    private var showTextInitialized = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        // The launcher removes the new widget if the user backs out without saving.
        setResult(RESULT_CANCELED, resultIntent())

        enableLightEdgeToEdge()
        binding = ActivityWidgetConfigBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarInsets()

        store = BarcodeStore.getInstance(applicationContext)
        val existingConfig = store.getWidgetConfig(appWidgetId)
        isExistingConfig = existingConfig != null
        selectedBarcodeId = savedInstanceState?.getString(KEY_SELECTED_BARCODE)
            ?: existingConfig?.barcodeId

        if (savedInstanceState != null) {
            binding.switchShowText.isChecked = savedInstanceState.getBoolean(KEY_SHOW_TEXT, true)
            showTextInitialized = true
        } else if (existingConfig != null) {
            binding.switchShowText.isChecked = existingConfig.showContentText
            showTextInitialized = true
        }

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.saveButton.text = getString(
            if (isExistingConfig) R.string.update_widget else R.string.save_widget,
        )
        binding.emptyCreateButton.setOnClickListener { openCreateDialog() }
        binding.switchShowText.setOnCheckedChangeListener { _, _ -> updatePreview() }
        binding.barcodeDropdown.setOnItemClickListener { _, _, position, _ ->
            items.getOrNull(position)?.let { item ->
                selectedBarcodeId = item.id
                updatePreview()
            }
        }
        binding.saveButton.setOnClickListener { saveAndFinish() }

        loadBarcodes()
    }

    override fun onResume() {
        super.onResume()
        if (::store.isInitialized) loadBarcodes()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SELECTED_BARCODE, selectedBarcodeId)
        outState.putBoolean(KEY_SHOW_TEXT, binding.switchShowText.isChecked)
    }

    private fun loadBarcodes() {
        items = store.getAll()

        if (items.isEmpty()) {
            selectedBarcodeId = null
            binding.contentScroll.isVisible = false
            binding.emptyState.isVisible = true
            return
        }

        binding.emptyState.isVisible = false
        binding.contentScroll.isVisible = true

        if (selectedBarcodeId == null || items.none { it.id == selectedBarcodeId }) {
            selectedBarcodeId = items.first().id
        }
        val selected = items.first { it.id == selectedBarcodeId }
        val selectedIndex = items.indexOf(selected)

        if (!showTextInitialized) {
            showTextInitialized = true
            binding.switchShowText.isChecked = selected.showContentText
        }

        val labels = items.map { it.title }
        binding.barcodeDropdown.setAdapter(
            ArrayAdapter(this, android.R.layout.simple_list_item_1, labels),
        )
        binding.dropdownLayout.hint = getString(R.string.barcode_field_hint)
        if (selectedIndex >= 0) {
            binding.barcodeDropdown.setText(labels[selectedIndex], false)
        }
        updatePreview()
    }

    private fun updatePreview() {
        val selected = items.firstOrNull { it.id == selectedBarcodeId } ?: return
        binding.previewCard.bind(selected, binding.switchShowText.isChecked)
    }

    private fun saveAndFinish() {
        val selected = items.firstOrNull { it.id == selectedBarcodeId } ?: return
        store.saveWidgetConfig(
            WidgetConfig(
                appWidgetId = appWidgetId,
                barcodeId = selected.id,
                showContentText = binding.switchShowText.isChecked,
                blurred = false,
            ),
        )
        BarcodeWidgetProvider.updateWidget(applicationContext, appWidgetId)
        setResult(RESULT_OK, resultIntent())
        finish()
    }

    private fun openCreateDialog() {
        if (supportFragmentManager.findFragmentByTag(TAG_DIALOG) != null) return
        BarcodeDialogFragment.newInstance(null).show(supportFragmentManager, TAG_DIALOG)
    }

    private fun resultIntent(): Intent {
        return Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
    }

    override fun onBarcodeSaved(item: BarcodeItem, previous: BarcodeItem?) {
        selectedBarcodeId = item.id
        if (!showTextInitialized) {
            showTextInitialized = true
            binding.switchShowText.isChecked = item.showContentText
        }
        loadBarcodes()
    }

    companion object {
        private const val TAG_DIALOG = "barcode_dialog"
        private const val KEY_SELECTED_BARCODE = "selected_barcode"
        private const val KEY_SHOW_TEXT = "show_text"
    }
}
