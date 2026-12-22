package com.barcodehome.widget.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.barcodehome.widget.BarcodeFullscreenActivity
import com.barcodehome.widget.MainActivity
import com.barcodehome.widget.R
import com.barcodehome.widget.WidgetConfigActivity
import com.barcodehome.widget.barcode.BarcodeRenderer
import com.barcodehome.widget.data.BarcodeStore
import com.barcodehome.widget.model.BarcodeColors
import com.barcodehome.widget.model.BarcodeFormat
import com.barcodehome.widget.model.BarcodeItem
import com.barcodehome.widget.model.WidgetConfig
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.common.HybridBinarizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Runtime smoke tests without a phone. They inflate the real layouts and check the
 * "show content text" option in the generated RemoteViews.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetBehaviorTest {

    private lateinit var context: Application
    private lateinit var store: BarcodeStore

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("barcode_home_widget", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        store = BarcodeStore.getInstance(context)
        // Clear through the singleton too, because it can outlive a test's Application object.
        store.getAll().forEach { store.delete(it.id) }
        store.removeWidgetConfigs(store.getWidgetConfigs().map { it.appWidgetId })
        store.upsert(
            BarcodeItem(
                id = "barcode-1",
                title = "domain\\adid",
                content = "singhealth\\sceysj",
                format = BarcodeFormat.CODE_128,
                titleColor = BarcodeColors.DEFAULT,
                showContentText = true,
            ),
        )
    }

    @Test
    fun widget_hidesContentTextAndClearsTheTextView_whenOptionIsOff() {
        store.saveWidgetConfig(
            WidgetConfig(appWidgetId = 77, barcodeId = "barcode-1", showContentText = false),
        )

        val root = inflateWidget(77)
        val content = root.findViewById<TextView>(R.id.widget_content)

        assertEquals(View.GONE, content.visibility)
        assertTrue(content.text.isNullOrEmpty())
        assertEquals(
            "domain\\adid",
            root.findViewById<TextView>(R.id.widget_title).text.toString(),
        )
        assertNotNull(root.findViewById<ImageView>(R.id.widget_barcode).drawable)
        assertNotNull(root.findViewById<View>(R.id.widget_expand))
        assertEquals(BarcodeColors.DEFAULT, (root.findViewById<View>(R.id.widget_title_bar).background as android.graphics.drawable.ColorDrawable).color)
    }

    @Test
    fun retailBarcode_widgetBitmapCanBeDecoded() {
        val item = store.getById("barcode-1")!!.copy(
            format = BarcodeFormat.EAN_13,
            content = "4006381333931",
        )
        assertEquals(
            "4006381333931",
            decodeBitmap(BarcodeRenderer.widgetBitmap(item, showContentText = false)),
        )
    }

    @Test
    fun delete_showsUndoAndRestoresBarcodeAtItsOldPosition() {
        store.upsert(
            BarcodeItem(
                id = "barcode-2",
                title = "Second",
                content = "hello",
                format = BarcodeFormat.QR_CODE,
                titleColor = BarcodeColors.DEFAULT,
            ),
        )
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()

        val deleted = store.getById("barcode-1")!!
        store.delete("barcode-1")
        activity.onBarcodeDeleted(deleted, 0)
        shadowOf(Looper.getMainLooper()).idle()

        val undo = activity.findViewById<View>(com.google.android.material.R.id.snackbar_action)
        assertNotNull(undo)
        undo.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(listOf("barcode-1", "barcode-2"), store.getAll().map { it.id })
        controller.pause().stop().destroy()
    }

    @Test
    fun fullscreen_showsLargeBarcodeWithBrightScreenAndHonorsTextOption() {
        store.upsert(
            BarcodeItem(
                id = "ean",
                title = "Cola",
                content = "4006381333931",
                format = BarcodeFormat.EAN_13,
                titleColor = BarcodeColors.palette[1],
                showContentText = true,
            ),
        )
        val intent = Intent(context, BarcodeFullscreenActivity::class.java)
            .putExtra(BarcodeFullscreenActivity.EXTRA_BARCODE_ID, "ean")
            .putExtra(BarcodeFullscreenActivity.EXTRA_SHOW_CONTENT, false)
        val controller = Robolectric.buildActivity(BarcodeFullscreenActivity::class.java, intent).setup()
        val activity = controller.get()

        assertEquals("Cola", activity.findViewById<TextView>(R.id.titleText).text.toString())
        assertEquals(View.GONE, activity.findViewById<View>(R.id.contentText).visibility)
        assertEquals(1f, activity.window.attributes.screenBrightness)
        val activityInfo = context.packageManager.getActivityInfo(activity.componentName, 0)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, activityInfo.screenOrientation)
        controller.pause().stop().destroy()
    }

    @Test
    fun widget_showsContentText_whenOptionIsOn() {
        store.saveWidgetConfig(
            WidgetConfig(appWidgetId = 78, barcodeId = "barcode-1", showContentText = true),
        )

        val root = inflateWidget(78)
        val content = root.findViewById<TextView>(R.id.widget_content)

        assertEquals(View.VISIBLE, content.visibility)
        assertEquals("singhealth\\sceysj", content.text.toString())
    }

    @Test
    fun widget_showsMessageWithTapTarget_whenBarcodeWasDeleted() {
        store.saveWidgetConfig(
            WidgetConfig(appWidgetId = 79, barcodeId = "missing", showContentText = true),
        )

        val root = inflateWidget(79)

        assertEquals(
            context.getString(R.string.widget_missing_title),
            root.findViewById<TextView>(R.id.widget_message_title).text.toString(),
        )
    }

    @Test
    fun mainActivity_launchesWithSavedBarcodeAndEmptyStateWithoutIt() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()

        assertNotNull(activity.findViewById<RecyclerView>(R.id.recyclerList))
        assertEquals(View.GONE, activity.findViewById<View>(R.id.emptyState).visibility)
        assertEquals(
            context.getString(R.string.app_name),
            activity.findViewById<MaterialToolbar>(R.id.toolbar).title,
        )

        controller.pause().stop().destroy()

        store.delete("barcode-1")
        val emptyController = Robolectric.buildActivity(MainActivity::class.java).setup()
        val emptyActivity = emptyController.get()
        assertEquals(View.VISIBLE, emptyActivity.findViewById<View>(R.id.emptyState).visibility)
        emptyController.pause().stop().destroy()
    }

    @Test
    fun widgetConfig_showsPreviewAndCanHideTextBeforeSaving() {
        val intent = Intent(context, WidgetConfigActivity::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 5)
        }
        val controller = Robolectric.buildActivity(WidgetConfigActivity::class.java, intent).setup()
        val activity = controller.get()

        val switch = activity.findViewById<MaterialSwitch>(R.id.switchShowText)
        assertTrue(switch.isChecked)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.contentScroll).visibility)

        switch.isChecked = false
        // The preview stays bound without errors; saving is covered by the widget tests above.
        assertNotNull(activity.findViewById<View>(R.id.previewCard))
        controller.pause().stop().destroy()
    }

    @Test
    fun barcodeTap_togglesBlurStateAndContentDescription() {
        // Register a real widget id with the Robolectric shadow so updateAppWidget() can run.
        val widgetId = org.robolectric.Shadows.shadowOf(AppWidgetManager.getInstance(context))
            .createWidget(BarcodeWidgetProvider::class.java, R.layout.widget_barcode)
        store.saveWidgetConfig(
            WidgetConfig(appWidgetId = widgetId, barcodeId = "barcode-1", showContentText = false),
        )

        fun toggle() {
            val intent = Intent(context, BarcodeWidgetProvider::class.java).apply {
                action = BarcodeWidgetProvider.ACTION_TOGGLE_BLUR_PREFIX + widgetId
                putExtra(BarcodeWidgetProvider.EXTRA_TOGGLE_WIDGET_ID, widgetId)
            }
            BarcodeWidgetProvider().onReceive(context, intent)
        }

        toggle()
        assertTrue(store.getWidgetConfig(widgetId)!!.blurred)
        val blurred = BarcodeWidgetProvider.buildRemoteViews(context, widgetId)
            .apply(context, FrameLayout(context))
        assertEquals(
            context.getString(R.string.widget_barcode_blurred_description, "domain\\adid"),
            blurred.findViewById<ImageView>(R.id.widget_barcode).contentDescription,
        )

        toggle()
        assertTrue(!store.getWidgetConfig(widgetId)!!.blurred)
        val sharp = BarcodeWidgetProvider.buildRemoteViews(context, widgetId)
            .apply(context, FrameLayout(context))
        assertEquals(
            context.getString(R.string.widget_barcode_description, "domain\\adid"),
            sharp.findViewById<ImageView>(R.id.widget_barcode).contentDescription,
        )
    }

    @Test
    fun blurredBitmap_canNotBeDecoded_butSharpBitmapCan() {
        val codeItem = store.getById("barcode-1")!!
        val sharpCode = BarcodeRenderer.widgetBitmap(codeItem, showContentText = false, blurred = false)
        val blurredCode = BarcodeRenderer.widgetBitmap(codeItem, showContentText = false, blurred = true)
        assertEquals("singhealth\\sceysj", decodeBitmap(sharpCode))
        assertTrue(runCatching { decodeBitmap(blurredCode) }.isFailure)

        val qrItem = codeItem.copy(format = BarcodeFormat.QR_CODE, content = "https://example.com/order?id=42")
        val sharpQr = BarcodeRenderer.widgetBitmap(qrItem, showContentText = false, blurred = false)
        val blurredQr = BarcodeRenderer.widgetBitmap(qrItem, showContentText = false, blurred = true)
        assertEquals("https://example.com/order?id=42", decodeBitmap(sharpQr))
        assertTrue(runCatching { decodeBitmap(blurredQr) }.isFailure)
    }

    @Test
    fun exportImport_roundTripsBarcodesAndMergesById() {
        store.upsert(
            BarcodeItem(
                id = "barcode-2",
                title = "Second",
                content = "hello world",
                format = BarcodeFormat.QR_CODE,
                titleColor = BarcodeColors.palette[2],
                showContentText = false,
            ),
        )
        val backup = store.exportJson()

        store.delete("barcode-1")
        store.delete("barcode-2")
        val first = store.importJson(backup)
        assertEquals(2, first.added)
        assertEquals(0, first.updated)
        assertEquals(2, store.getAll().size)
        val restored = store.getById("barcode-2")!!
        assertEquals("Second", restored.title)
        assertEquals("hello world", restored.content)
        assertEquals(BarcodeFormat.QR_CODE, restored.format)
        assertEquals(BarcodeColors.palette[2], restored.titleColor)
        assertEquals(false, restored.showContentText)

        val changed = backup.replace("hello world", "changed")
        val second = store.importJson(changed)
        assertEquals(0, second.added)
        assertEquals(2, second.updated)
        assertEquals("changed", store.getById("barcode-2")!!.content)
    }

    @Test
    fun importJson_rejectsTextThatIsNotABackup() {
        assertTrue(runCatching { store.importJson("") }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { store.importJson("not json") }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { store.importJson("{}") }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { store.importJson("{\"version\":99,\"barcodes\":[]}") }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(1, store.getAll().size)
    }

    private fun decodeBitmap(bitmap: android.graphics.Bitmap): String {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val luminance = ByteArray(width * height) { i ->
            val p = pixels[i]
            val gray = (((p ushr 16) and 0xFF) * 77 + ((p ushr 8) and 0xFF) * 150 + (p and 0xFF) * 29) shr 8
            gray.toByte()
        }
        val source = object : LuminanceSource(width, height) {
            override fun getRow(y: Int, row: ByteArray): ByteArray {
                System.arraycopy(luminance, y * width, row, 0, width)
                return row
            }

            override fun getMatrix(): ByteArray = luminance
        }
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(
                com.google.zxing.BarcodeFormat.CODE_128,
                com.google.zxing.BarcodeFormat.CODE_39,
                com.google.zxing.BarcodeFormat.QR_CODE,
                com.google.zxing.BarcodeFormat.EAN_13,
                com.google.zxing.BarcodeFormat.EAN_8,
                com.google.zxing.BarcodeFormat.UPC_A,
            ),
        )
        return MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)), hints).text
    }

    private fun inflateWidget(appWidgetId: Int): View {
        val remoteViews = BarcodeWidgetProvider.buildRemoteViews(context, appWidgetId)
        return remoteViews.apply(context, FrameLayout(context))
    }
}
