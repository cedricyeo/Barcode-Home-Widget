package com.barcodehome.widget.data

import android.content.Context
import com.barcodehome.widget.model.BarcodeColors
import com.barcodehome.widget.model.BarcodeFormat
import com.barcodehome.widget.model.BarcodeItem
import com.barcodehome.widget.model.WidgetConfig
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local storage for barcodes and widget options.
 *
 * The data lives in the app's private SharedPreferences, so it never leaves the device.
 * All methods are small and synchronous because the lists are tiny.
 */
class BarcodeStore private constructor(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun getAll(): List<BarcodeItem> = decodeBarcodes(prefs.getString(KEY_BARCODES, null))

    @Synchronized
    fun getById(id: String): BarcodeItem? = getAll().firstOrNull { it.id == id }

    @Synchronized
    fun upsert(item: BarcodeItem) {
        val list = getAll().toMutableList()
        val index = list.indexOfFirst { it.id == item.id }
        if (index >= 0) {
            list[index] = item
        } else {
            list.add(item)
        }
        saveBarcodes(list)
    }

    @Synchronized
    fun delete(id: String) {
        saveBarcodes(getAll().filterNot { it.id == id })
    }

    /** Saves a new order. Unknown ids are ignored and missing ids keep their old place at the end. */
    @Synchronized
    fun reorder(idsInOrder: List<String>) {
        val current = getAll()
        val byId = current.associateBy { it.id }
        val ordered = idsInOrder.mapNotNull { byId[it] }.toMutableList()
        val seen = ordered.map { it.id }.toSet()
        current.filterNot { it.id in seen }.forEach { ordered.add(it) }
        if (ordered.size == current.size) {
            saveBarcodes(ordered)
        }
    }

    @Synchronized
    fun getWidgetConfigs(): List<WidgetConfig> = decodeWidgetConfigs(prefs.getString(KEY_WIDGETS, null))

    @Synchronized
    fun getWidgetConfig(appWidgetId: Int): WidgetConfig? =
        getWidgetConfigs().firstOrNull { it.appWidgetId == appWidgetId }

    @Synchronized
    fun saveWidgetConfig(config: WidgetConfig) {
        val configs = getWidgetConfigs().toMutableList()
        val index = configs.indexOfFirst { it.appWidgetId == config.appWidgetId }
        if (index >= 0) {
            configs[index] = config
        } else {
            configs.add(config)
        }
        saveWidgetConfigs(configs)
    }

    /** Flips the blurred state of one widget and returns the new state, or null if it has no config. */
    @Synchronized
    fun toggleWidgetBlur(appWidgetId: Int): Boolean? {
        val configs = getWidgetConfigs().toMutableList()
        val index = configs.indexOfFirst { it.appWidgetId == appWidgetId }
        if (index < 0) return null
        val updated = configs[index].copy(blurred = !configs[index].blurred)
        configs[index] = updated
        saveWidgetConfigs(configs)
        return updated.blurred
    }

    @Synchronized
    fun removeWidgetConfigs(appWidgetIds: Collection<Int>) {
        val ids = appWidgetIds.toSet()
        saveWidgetConfigs(getWidgetConfigs().filterNot { it.appWidgetId in ids })
    }

    /**
     * Updates the "show content text" option for every widget that shows [barcodeId].
     * This is used when the switch in the barcode editor is changed.
     */
    @Synchronized
    fun setShowContentForBarcode(barcodeId: String, showContentText: Boolean) {
        val updated = getWidgetConfigs().map { config ->
            if (config.barcodeId == barcodeId) config.copy(showContentText = showContentText) else config
        }
        saveWidgetConfigs(updated)
    }

    /** Returns all barcodes as JSON text for a backup file. */
    @Synchronized
    fun exportJson(): String {
        val root = JSONObject()
            .put("app", EXPORT_APP_NAME)
            .put("version", EXPORT_VERSION)
            .put("barcodes", encodeBarcodes(getAll()))
        return root.toString(2)
    }

    /**
     * Adds barcodes from a backup file. A barcode with the same id is replaced.
     * Other saved barcodes stay.
     *
     * @throws IllegalArgumentException if the text is not a valid backup.
     */
    @Synchronized
    fun importJson(json: String): RestoreResult {
        val incoming = decodeExport(json)
        if (incoming.isEmpty()) {
            throw IllegalArgumentException("No barcodes in the file")
        }
        val merged = getAll().toMutableList()
        var added = 0
        var updated = 0
        incoming.forEach { item ->
            val index = merged.indexOfFirst { it.id == item.id }
            if (index >= 0) {
                merged[index] = item
                updated++
            } else {
                merged.add(item)
                added++
            }
        }
        saveBarcodes(merged)
        return RestoreResult(added = added, updated = updated)
    }

    private fun encodeBarcodes(list: List<BarcodeItem>): JSONArray {
        val array = JSONArray()
        list.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("content", item.content)
                    .put("format", item.format.name)
                    .put("titleColor", item.titleColor)
                    .put("showContentText", item.showContentText),
            )
        }
        return array
    }

    private fun decodeExport(json: String): List<BarcodeItem> {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("Empty file")
        }
        if (trimmed.startsWith("[")) {
            val array = try {
                JSONArray(trimmed)
            } catch (e: Exception) {
                throw IllegalArgumentException("Not a barcode backup file", e)
            }
            return decodeBarcodes(array.toString())
        }
        val root = try {
            JSONObject(trimmed)
        } catch (e: Exception) {
            throw IllegalArgumentException("Not a barcode backup file", e)
        }
        val version = root.optInt("version", EXPORT_VERSION)
        if (version > EXPORT_VERSION) {
            throw IllegalArgumentException("Backup was made by a newer app version")
        }
        val array = root.optJSONArray("barcodes")
            ?: throw IllegalArgumentException("No barcodes in the file")
        return decodeBarcodes(array.toString())
    }

    private fun saveBarcodes(list: List<BarcodeItem>) {
        prefs.edit().putString(KEY_BARCODES, encodeBarcodes(list).toString()).apply()
    }

    private fun saveWidgetConfigs(configs: List<WidgetConfig>) {
        val array = JSONArray()
        configs.forEach { config ->
            array.put(
                JSONObject()
                    .put("appWidgetId", config.appWidgetId)
                    .put("barcodeId", config.barcodeId)
                    .put("showContentText", config.showContentText)
                    .put("blurred", config.blurred),
            )
        }
        prefs.edit().putString(KEY_WIDGETS, array.toString()).apply()
    }

    private fun decodeBarcodes(json: String?): MutableList<BarcodeItem> {
        val result = mutableListOf<BarcodeItem>()
        if (json.isNullOrBlank()) return result
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                if (id.isBlank()) continue
                result.add(
                    BarcodeItem(
                        id = id,
                        title = obj.optString("title"),
                        content = obj.optString("content"),
                        format = BarcodeFormat.fromName(obj.optString("format")),
                        titleColor = BarcodeColors.knownColor(obj.optInt("titleColor", BarcodeColors.DEFAULT)),
                        showContentText = obj.optBoolean("showContentText", true),
                    ),
                )
            }
        } catch (_: Exception) {
            // Ignore unreadable data and start with an empty list.
        }
        return result
    }

    private fun decodeWidgetConfigs(json: String?): MutableList<WidgetConfig> {
        val result = mutableListOf<WidgetConfig>()
        if (json.isNullOrBlank()) return result
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val widgetId = obj.optInt("appWidgetId", -1)
                val barcodeId = obj.optString("barcodeId")
                if (widgetId < 0 || barcodeId.isBlank()) continue
                result.add(
                    WidgetConfig(
                        appWidgetId = widgetId,
                        barcodeId = barcodeId,
                        showContentText = obj.optBoolean("showContentText", true),
                        blurred = obj.optBoolean("blurred", false),
                    ),
                )
            }
        } catch (_: Exception) {
            // Ignore unreadable data. The widget provider can ask for a new selection.
        }
        return result
    }

    /** Result of a restore: how many barcodes were new and how many were replaced. */
    data class RestoreResult(val added: Int, val updated: Int)

    companion object {
        private const val PREFS_NAME = "barcode_home_widget"
        private const val KEY_BARCODES = "barcodes_v1"
        private const val KEY_WIDGETS = "widget_configs_v1"
        private const val EXPORT_APP_NAME = "Barcode Home Widget"
        private const val EXPORT_VERSION = 1

        @Volatile
        private var instance: BarcodeStore? = null

        fun getInstance(context: Context): BarcodeStore =
            instance ?: synchronized(this) {
                instance ?: BarcodeStore(context).also { instance = it }
            }
    }
}
