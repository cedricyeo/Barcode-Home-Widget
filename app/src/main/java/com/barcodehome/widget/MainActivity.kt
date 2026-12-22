package com.barcodehome.widget

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.barcodehome.widget.data.BarcodeStore
import com.barcodehome.widget.databinding.ActivityMainBinding
import com.barcodehome.widget.model.BarcodeItem
import com.barcodehome.widget.ui.BarcodeAdapter
import com.barcodehome.widget.ui.applySystemBarInsets
import com.barcodehome.widget.ui.enableLightEdgeToEdge
import com.barcodehome.widget.widget.BarcodeWidgetProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar

/** Main screen: the list of saved barcodes, plus edit and reorder mode. */
class MainActivity : AppCompatActivity(), BarcodeDialogFragment.Host {

    private lateinit var binding: ActivityMainBinding
    private lateinit var store: BarcodeStore
    private lateinit var adapter: BarcodeAdapter
    private lateinit var itemTouchHelper: ItemTouchHelper
    private var editMode = false
    private var pendingUndo: PendingUndo? = null

    private data class PendingUndo(val item: BarcodeItem, val index: Int)

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) writeExport(uri) }

    private val restoreLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) readRestore(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLightEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarInsets()

        store = BarcodeStore.getInstance(applicationContext)
        editMode = savedInstanceState?.getBoolean(KEY_EDIT_MODE) ?: false

        setupToolbar()
        setupList()
        binding.fab.setOnClickListener { openEditor(null) }
        binding.emptyAddButton.setOnClickListener { openEditor(null) }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (editMode) {
                        setEditMode(false)
                    } else {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            },
        )

        applyEditModeUi()
        loadBarcodes()
        if (savedInstanceState == null) {
            handleOpenBarcodeIntent(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        loadBarcodes()
        handleOpenBarcodeIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (::store.isInitialized) loadBarcodes()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_EDIT_MODE, editMode)
    }

    private fun setupToolbar() {
        binding.toolbar.inflateMenu(R.menu.menu_main)
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_edit -> {
                    setEditMode(!editMode)
                    true
                }
                R.id.action_export -> {
                    startExport()
                    true
                }
                R.id.action_restore -> {
                    startRestore()
                    true
                }
                R.id.action_help -> {
                    showHelp()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupList() {
        adapter = BarcodeAdapter(
            onClick = { item -> openEditor(item.id) },
            onFullscreen = { item -> openFullscreen(item) },
        )
        binding.recyclerList.layoutManager = LinearLayoutManager(this)
        binding.recyclerList.adapter = adapter
        binding.recyclerList.itemAnimator = null

        val callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN,
            0,
        ) {
            override fun isLongPressDragEnabled(): Boolean = editMode

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder,
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                return adapter.move(from, to)
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                if (editMode) {
                    store.reorder(adapter.currentItems().map { it.id })
                }
            }
        }
        itemTouchHelper = ItemTouchHelper(callback)
        itemTouchHelper.attachToRecyclerView(binding.recyclerList)
    }

    private fun setEditMode(enabled: Boolean) {
        if (editMode == enabled) return
        editMode = enabled
        applyEditModeUi()
    }

    private fun applyEditModeUi() {
        binding.toolbar.title = getString(
            if (editMode) R.string.edit_mode_title else R.string.app_name,
        )
        if (editMode) {
            binding.toolbar.setNavigationIcon(R.drawable.ic_arrow_back)
            binding.toolbar.setNavigationOnClickListener { setEditMode(false) }
        } else {
            binding.toolbar.navigationIcon = null
            binding.toolbar.setNavigationOnClickListener(null)
        }
        binding.reorderHint.isVisible = editMode
        updateMenu()
    }

    private fun updateMenu() {
        binding.toolbar.menu.findItem(R.id.action_edit)?.isVisible =
            !editMode && adapter.itemCount > 0
        binding.toolbar.menu.findItem(R.id.action_export)?.isVisible =
            !editMode && adapter.itemCount > 0
        binding.toolbar.menu.findItem(R.id.action_restore)?.isVisible = !editMode
        binding.toolbar.menu.findItem(R.id.action_help)?.isVisible = true
    }

    private fun loadBarcodes() {
        val items = store.getAll()
        adapter.submit(items)
        val empty = items.isEmpty()
        binding.emptyState.isVisible = empty
        binding.recyclerList.isVisible = !empty

        if (editMode && empty) {
            editMode = false
            applyEditModeUi()
        } else {
            updateMenu()
        }
    }

    private fun openEditor(barcodeId: String?) {
        if (supportFragmentManager.findFragmentByTag(TAG_DIALOG) != null) return
        BarcodeDialogFragment.newInstance(barcodeId).show(supportFragmentManager, TAG_DIALOG)
    }

    private fun startExport() {
        if (store.getAll().isEmpty()) {
            Snackbar.make(binding.root, R.string.export_empty, Snackbar.LENGTH_SHORT).show()
            return
        }
        exportLauncher.launch(getString(R.string.export_file_name))
    }

    private fun writeExport(uri: Uri) {
        val count = store.getAll().size
        val ok = runCatching {
            val json = store.exportJson()
            val stream = contentResolver.openOutputStream(uri, "wt") ?: error("No stream")
            stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        }.isSuccess
        Snackbar.make(
            binding.root,
            if (ok) getString(R.string.export_success, count) else getString(R.string.export_failed),
            Snackbar.LENGTH_LONG,
        ).show()
    }

    private fun startRestore() {
        restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }

    private fun readRestore(uri: Uri) {
        val result = runCatching {
            val text = contentResolver.openInputStream(uri)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                ?: error("No stream")
            store.importJson(text)
        }.getOrNull()
        if (result == null) {
            Snackbar.make(binding.root, R.string.restore_failed, Snackbar.LENGTH_LONG).show()
            return
        }
        loadBarcodes()
        BarcodeWidgetProvider.updateAll(this)
        Snackbar.make(
            binding.root,
            getString(R.string.restore_success, result.added, result.updated),
            Snackbar.LENGTH_LONG,
        ).show()
    }

    private fun handleOpenBarcodeIntent(intent: Intent?) {
        val barcodeId = intent?.getStringExtra(BarcodeWidgetProvider.EXTRA_OPEN_BARCODE_ID) ?: return
        intent.removeExtra(BarcodeWidgetProvider.EXTRA_OPEN_BARCODE_ID)
        if (store.getById(barcodeId) != null) {
            openEditor(barcodeId)
        }
    }

    private fun showHelp() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.help_title)
            .setMessage(R.string.help_body)
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    override fun onBarcodeSaved(item: BarcodeItem, previous: BarcodeItem?) {
        loadBarcodes()
        Snackbar.make(binding.root, R.string.barcode_saved, Snackbar.LENGTH_SHORT).show()
    }

    override fun onBarcodeDeleted(item: BarcodeItem, index: Int) {
        loadBarcodes()
        showUndoDelete(item, index)
    }

    private fun openFullscreen(item: BarcodeItem) {
        startActivity(
            Intent(this, BarcodeFullscreenActivity::class.java)
                .putExtra(BarcodeFullscreenActivity.EXTRA_BARCODE_ID, item.id)
                .putExtra(BarcodeFullscreenActivity.EXTRA_SHOW_CONTENT, item.showContentText),
        )
    }

    private fun showUndoDelete(item: BarcodeItem, index: Int) {
        pendingUndo = PendingUndo(item, index)
        Snackbar.make(binding.root, R.string.barcode_deleted, Snackbar.LENGTH_LONG)
            .setAction(R.string.undo) {
                val pending = pendingUndo
                pendingUndo = null
                if (pending != null) restoreDeleted(pending)
            }
            .addCallback(
                object : Snackbar.Callback() {
                    override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                        if (event != DISMISS_EVENT_ACTION) pendingUndo = null
                    }
                },
            )
            .show()
    }

    private fun restoreDeleted(pending: PendingUndo) {
        store.upsert(pending.item)
        // Put the barcode back at its old place in the list.
        val ids = store.getAll().map { it.id }.toMutableList()
        if (ids.remove(pending.item.id)) {
            ids.add(pending.index.coerceIn(0, ids.size), pending.item.id)
        }
        store.reorder(ids)
        BarcodeWidgetProvider.updateAll(this)
        loadBarcodes()
        Snackbar.make(binding.root, R.string.barcode_restored, Snackbar.LENGTH_SHORT).show()
    }

    companion object {
        private const val TAG_DIALOG = "barcode_dialog"
        private const val KEY_EDIT_MODE = "edit_mode"
    }
}
