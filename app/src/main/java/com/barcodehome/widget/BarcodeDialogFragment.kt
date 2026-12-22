package com.barcodehome.widget

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.DialogFragment
import com.barcodehome.widget.barcode.BarcodeValidator
import com.barcodehome.widget.data.BarcodeStore
import com.barcodehome.widget.databinding.DialogBarcodeBinding
import com.barcodehome.widget.model.BarcodeColors
import com.barcodehome.widget.model.BarcodeFormat
import com.barcodehome.widget.model.BarcodeItem
import com.barcodehome.widget.widget.BarcodeWidgetProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Create/edit dialog for a barcode. It also holds the "Show content text under barcode"
 * switch that controls what new widgets show, and updates existing widgets for this barcode.
 */
class BarcodeDialogFragment : DialogFragment() {

    interface Host {
        fun onBarcodeSaved(item: BarcodeItem, previous: BarcodeItem?)
        fun onBarcodeDeleted(item: BarcodeItem, index: Int) {}
    }

    private var _binding: DialogBarcodeBinding? = null
    private val binding: DialogBarcodeBinding get() = requireNotNull(_binding)

    private lateinit var store: BarcodeStore
    private var existingId: String? = null
    private var selectedColor: Int = BarcodeColors.DEFAULT
    private var selectedFormat: BarcodeFormat = BarcodeFormat.CODE_128
    private var swatchButtons: List<ImageButton> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = BarcodeStore.getInstance(requireContext())
        existingId = savedInstanceState?.getString(KEY_EXISTING_ID)
            ?: arguments?.getString(ARG_BARCODE_ID)
        selectedColor = savedInstanceState?.getInt(KEY_SELECTED_COLOR, BarcodeColors.DEFAULT)
            ?: BarcodeColors.DEFAULT
        selectedFormat = BarcodeFormat.fromName(savedInstanceState?.getString(KEY_SELECTED_FORMAT))
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val b = DialogBarcodeBinding.inflate(layoutInflater)
        _binding = b

        val existing = existingId?.let { store.getById(it) }
        if (existing == null) existingId = null

        if (savedInstanceState == null) {
            selectedColor = existing?.titleColor?.let { BarcodeColors.knownColor(it) }
                ?: BarcodeColors.DEFAULT
            selectedFormat = existing?.format ?: BarcodeFormat.CODE_128
            b.titleInput.setText(existing?.title.orEmpty())
            b.contentInput.setText(existing?.content.orEmpty())
            b.switchShowText.isChecked = existing?.showContentText ?: true
        }

        buildColorRow(b)
        b.formatGroup.check(chipForFormat(selectedFormat))
        updateFormatHint(b, selectedFormat)

        b.titleInput.doAfterTextChanged { b.titleLayout.error = null }
        b.contentInput.doAfterTextChanged { b.contentLayout.error = null }
        b.formatGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener
            b.contentLayout.error = null
            updateFormatHint(b, formatForChip(checkedId))
        }

        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle(
                if (existing != null) R.string.dialog_edit_title else R.string.dialog_create_title,
            )
            .setView(b.root)
            .setPositiveButton(R.string.ok, null)
            .setNegativeButton(R.string.cancel, null)

        if (existing != null) {
            builder.setNeutralButton(R.string.delete, null)
        }

        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { saveBarcode() }
            if (existing != null) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.let { deleteButton ->
                    deleteButton.setTextColor(ContextCompat.getColor(requireContext(), R.color.error))
                    deleteButton.setOnClickListener {
                        existingId?.let { confirmDelete(it) }
                    }
                }
            }
        }
        return dialog
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_EXISTING_ID, existingId)
        outState.putInt(KEY_SELECTED_COLOR, selectedColor)
        outState.putString(KEY_SELECTED_FORMAT, selectedFormat.name)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun buildColorRow(b: DialogBarcodeBinding) {
        val context = requireContext()
        val size = (42f * resources.displayMetrics.density).roundToInt()
        val margin = (3f * resources.displayMetrics.density).roundToInt()
        val buttons = mutableListOf<ImageButton>()

        b.colorRow.removeAllViews()
        for (rowIndex in 0 until 2) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                )
            }
            for (columnIndex in 0 until 4) {
                val index = rowIndex * 4 + columnIndex
                val button = ImageButton(context).apply {
                    layoutParams = LinearLayout.LayoutParams(size, size).apply {
                        setMargins(margin, margin, margin, margin)
                    }
                    scaleType = ImageView.ScaleType.CENTER_INSIDE
                    setImageResource(R.drawable.ic_check)
                    setPadding(0, 0, 0, 0)
                    setOnClickListener {
                        selectedColor = BarcodeColors.palette[index]
                        updateSwatches()
                    }
                }
                buttons.add(button)
                row.addView(button)
            }
            b.colorRow.addView(row)
        }
        swatchButtons = buttons
        updateSwatches()
    }

    private fun updateSwatches() {
        val strokeWidth = (2f * resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
        swatchButtons.forEachIndexed { index, button ->
            val color = BarcodeColors.palette[index]
            val selected = color == selectedColor
            button.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
                if (selected) {
                    setStroke(strokeWidth, Color.rgb(46, 42, 39))
                }
            }
            button.imageTintList = ColorStateList.valueOf(
                if (selected) Color.WHITE else Color.TRANSPARENT,
            )
            button.contentDescription = BarcodeColors.names[index] + " title color" +
                if (selected) ", selected" else ""
            button.isSelected = selected
        }
    }

    private fun chipForFormat(format: BarcodeFormat): Int = when (format) {
        BarcodeFormat.CODE_39 -> R.id.formatCode39
        BarcodeFormat.CODE_128 -> R.id.formatCode128
        BarcodeFormat.QR_CODE -> R.id.formatQr
        BarcodeFormat.EAN_13 -> R.id.formatEan13
        BarcodeFormat.EAN_8 -> R.id.formatEan8
        BarcodeFormat.UPC_A -> R.id.formatUpcA
    }

    private fun formatForChip(chipId: Int): BarcodeFormat = when (chipId) {
        R.id.formatCode39 -> BarcodeFormat.CODE_39
        R.id.formatQr -> BarcodeFormat.QR_CODE
        R.id.formatEan13 -> BarcodeFormat.EAN_13
        R.id.formatEan8 -> BarcodeFormat.EAN_8
        R.id.formatUpcA -> BarcodeFormat.UPC_A
        else -> BarcodeFormat.CODE_128
    }

    private fun updateFormatHint(b: DialogBarcodeBinding, format: BarcodeFormat) {
        b.formatHint.setText(
            when (format) {
                BarcodeFormat.CODE_39 -> R.string.format_hint_code39
                BarcodeFormat.CODE_128 -> R.string.format_hint_code128
                BarcodeFormat.QR_CODE -> R.string.format_hint_qr
                BarcodeFormat.EAN_13 -> R.string.format_hint_ean13
                BarcodeFormat.EAN_8 -> R.string.format_hint_ean8
                BarcodeFormat.UPC_A -> R.string.format_hint_upca
            },
        )
    }

    private fun saveBarcode() {
        val b = _binding ?: return
        b.titleLayout.error = null
        b.contentLayout.error = null

        val title = b.titleInput.text?.toString().orEmpty().trim()
        val rawContent = b.contentInput.text?.toString().orEmpty()

        val titleError = BarcodeValidator.validateTitle(title)
        if (titleError != null) {
            b.titleLayout.error = titleError
        }

        val format = formatForChip(b.formatGroup.checkedChipId)
        val contentResult = BarcodeValidator.validateContent(format, rawContent)
        if (contentResult is BarcodeValidator.ContentResult.Invalid) {
            b.contentLayout.error = contentResult.message
        }

        if (titleError != null || contentResult !is BarcodeValidator.ContentResult.Valid) {
            return
        }

        val previous = existingId?.let { store.getById(it) }
        val item = BarcodeItem(
            id = previous?.id ?: UUID.randomUUID().toString(),
            title = title,
            content = contentResult.content,
            format = format,
            titleColor = selectedColor,
            showContentText = b.switchShowText.isChecked,
        )

        store.upsert(item)

        // The switch in the editor is the default for new widgets and also updates all
        // existing widgets that show this barcode. Each widget can still override it later.
        if (previous == null || previous.showContentText != item.showContentText) {
            store.setShowContentForBarcode(item.id, item.showContentText)
        }

        val host = activity as? Host
        BarcodeWidgetProvider.updateAll(requireContext().applicationContext)
        dismiss()
        host?.onBarcodeSaved(item, previous)
    }

    private fun confirmDelete(id: String) {
        val context = requireContext()
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.delete_barcode_title)
            .setMessage(R.string.delete_barcode_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                val host = activity as? Host
                val item = store.getById(id)
                val index = store.getAll().indexOfFirst { it.id == id }
                store.delete(id)
                BarcodeWidgetProvider.updateAll(context.applicationContext)
                dismiss()
                if (item != null) {
                    host?.onBarcodeDeleted(item, index.coerceAtLeast(0))
                }
            }
            .show()
    }

    companion object {
        private const val ARG_BARCODE_ID = "barcode_id"
        private const val KEY_EXISTING_ID = "existing_id"
        private const val KEY_SELECTED_COLOR = "selected_color"
        private const val KEY_SELECTED_FORMAT = "selected_format"

        /** Pass null to create a new barcode, or an id to edit one. */
        fun newInstance(barcodeId: String? = null): BarcodeDialogFragment {
            return BarcodeDialogFragment().apply {
                arguments = Bundle().apply {
                    if (barcodeId != null) putString(ARG_BARCODE_ID, barcodeId)
                }
            }
        }
    }
}
