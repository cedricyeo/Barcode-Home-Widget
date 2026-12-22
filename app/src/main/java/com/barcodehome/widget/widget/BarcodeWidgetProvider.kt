package com.barcodehome.widget.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.barcodehome.widget.BarcodeFullscreenActivity
import com.barcodehome.widget.MainActivity
import com.barcodehome.widget.R
import com.barcodehome.widget.WidgetConfigActivity
import com.barcodehome.widget.barcode.BarcodeRenderer
import com.barcodehome.widget.data.BarcodeStore
import com.barcodehome.widget.model.WidgetConfig

/**
 * One widget shows one barcode. Each widget has its own "show content text" option,
 * so the text under the barcode can be hidden on the home screen while it stays visible
 * in the app.
 */
class BarcodeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { updateWidget(context, it) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        updateWidget(context, appWidgetId)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        BarcodeStore.getInstance(context).removeWidgetConfigs(appWidgetIds.toList())
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != null && action.startsWith(ACTION_TOGGLE_BLUR_PREFIX)) {
            val appWidgetId = intent.getIntExtra(
                EXTRA_TOGGLE_WIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID,
            )
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                BarcodeStore.getInstance(context).toggleWidgetBlur(appWidgetId)
                updateWidget(context, appWidgetId)
            }
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val EXTRA_OPEN_BARCODE_ID = "com.barcodehome.widget.extra.OPEN_BARCODE_ID"

        private const val ACTION_OPEN_BARCODE = "com.barcodehome.widget.action.OPEN_BARCODE_"
        private const val ACTION_CONFIG = "com.barcodehome.widget.action.OPEN_CONFIG_"
        private const val ACTION_OPEN_APP = "com.barcodehome.widget.action.OPEN_APP_"
        private const val REQUEST_CONFIG_OFFSET = 100_000
        private const val REQUEST_APP_OFFSET = 200_000
        private const val REQUEST_TOGGLE_OFFSET = 300_000
        private const val ACTION_FULLSCREEN = "com.barcodehome.widget.action.FULLSCREEN_"
        private const val REQUEST_FULLSCREEN_OFFSET = 400_000

        internal const val ACTION_TOGGLE_BLUR_PREFIX =
            "com.barcodehome.widget.action.TOGGLE_BLUR_"
        internal const val EXTRA_TOGGLE_WIDGET_ID = "com.barcodehome.widget.extra.TOGGLE_WIDGET_ID"

        /** Updates every widget on the home screen. Call this after barcodes change. */
        @JvmStatic
        fun updateAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(
                ComponentName(appContext, BarcodeWidgetProvider::class.java),
            )
            ids.forEach { updateWidget(appContext, it) }
        }

        @JvmStatic
        fun updateWidget(context: Context, appWidgetId: Int) {
            if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            manager.updateAppWidget(appWidgetId, buildRemoteViews(appContext, appWidgetId))
        }

        internal fun buildRemoteViews(context: Context, appWidgetId: Int): RemoteViews {
            val store = BarcodeStore.getInstance(context)
            var config = store.getWidgetConfig(appWidgetId)

            // If a launcher skips the optional configuration screen, use the first barcode.
            if (config == null) {
                val first = store.getAll().firstOrNull()
                    ?: return messageViews(
                        context = context,
                        appWidgetId = appWidgetId,
                        titleRes = R.string.widget_no_barcode_title,
                        bodyRes = R.string.widget_no_barcode_body,
                        pendingIntent = openAppIntent(context, appWidgetId),
                    )
                config = WidgetConfig(
                    appWidgetId = appWidgetId,
                    barcodeId = first.id,
                    showContentText = first.showContentText,
                )
                store.saveWidgetConfig(config)
            }

            val activeConfig = config
            val item = store.getById(activeConfig.barcodeId)
                ?: return messageViews(
                    context = context,
                    appWidgetId = appWidgetId,
                    titleRes = R.string.widget_missing_title,
                    bodyRes = R.string.widget_missing_body,
                    pendingIntent = openConfigIntent(context, appWidgetId),
                )

            val blurred = activeConfig.blurred
            val bitmap = try {
                BarcodeRenderer.widgetBitmap(item, activeConfig.showContentText, blurred)
            } catch (_: Exception) {
                null
            } ?: return messageViews(
                context = context,
                appWidgetId = appWidgetId,
                titleRes = R.string.widget_missing_title,
                bodyRes = R.string.widget_missing_body,
                pendingIntent = openConfigIntent(context, appWidgetId),
            )

            val views = RemoteViews(context.packageName, R.layout.widget_barcode)
            views.setTextViewText(R.id.widget_title, item.title)
            views.setInt(R.id.widget_title_bar, "setBackgroundColor", item.titleColor)
            views.setImageViewBitmap(R.id.widget_barcode, bitmap)
            views.setContentDescription(
                R.id.widget_barcode,
                context.getString(
                    if (blurred) {
                        R.string.widget_barcode_blurred_description
                    } else {
                        R.string.widget_barcode_description
                    },
                    item.title,
                ),
            )

            if (activeConfig.showContentText) {
                views.setViewVisibility(R.id.widget_content, View.VISIBLE)
                views.setTextViewText(R.id.widget_content, item.content)
            } else {
                // Do not put the content into the TextView at all when the text is hidden.
                views.setViewVisibility(R.id.widget_content, View.GONE)
            }

            // One tap on the barcode blurs it so nearby scanners skip it. The next tap shows it again.
            val toggleIntent = toggleBlurIntent(context, appWidgetId)
            views.setOnClickPendingIntent(R.id.widget_barcode, toggleIntent)
            views.setOnClickPendingIntent(R.id.widget_content, toggleIntent)
            // The small button in the title bar opens the barcode in full screen for scanning.
            views.setOnClickPendingIntent(
                R.id.widget_expand,
                fullscreenIntent(context, appWidgetId, item.id, activeConfig.showContentText),
            )
            // Tap the title bar or the card edge to open the editor.
            val editIntent = openBarcodeIntent(context, appWidgetId, item.id)
            views.setOnClickPendingIntent(R.id.widget_title_bar, editIntent)
            views.setOnClickPendingIntent(R.id.widget_root, editIntent)
            return views
        }

        private fun messageViews(
            context: Context,
            appWidgetId: Int,
            titleRes: Int,
            bodyRes: Int,
            pendingIntent: PendingIntent,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_missing)
            views.setTextViewText(R.id.widget_message_title, context.getString(titleRes))
            views.setTextViewText(R.id.widget_message_body, context.getString(bodyRes))
            views.setOnClickPendingIntent(R.id.widget_message_root, pendingIntent)
            return views
        }

        private fun openBarcodeIntent(context: Context, appWidgetId: Int, barcodeId: String): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_BARCODE + appWidgetId
                putExtra(EXTRA_OPEN_BARCODE_ID, barcodeId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            return PendingIntent.getActivity(
                context,
                appWidgetId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun openConfigIntent(context: Context, appWidgetId: Int): PendingIntent {
            val intent = Intent(context, WidgetConfigActivity::class.java).apply {
                action = ACTION_CONFIG + appWidgetId
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            return PendingIntent.getActivity(
                context,
                appWidgetId + REQUEST_CONFIG_OFFSET,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun toggleBlurIntent(context: Context, appWidgetId: Int): PendingIntent {
            val intent = Intent(context, BarcodeWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_BLUR_PREFIX + appWidgetId
                putExtra(EXTRA_TOGGLE_WIDGET_ID, appWidgetId)
            }
            return PendingIntent.getBroadcast(
                context,
                appWidgetId + REQUEST_TOGGLE_OFFSET,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun fullscreenIntent(
            context: Context,
            appWidgetId: Int,
            barcodeId: String,
            showContentText: Boolean,
        ): PendingIntent {
            val intent = Intent(context, BarcodeFullscreenActivity::class.java).apply {
                action = ACTION_FULLSCREEN + appWidgetId
                putExtra(BarcodeFullscreenActivity.EXTRA_BARCODE_ID, barcodeId)
                putExtra(BarcodeFullscreenActivity.EXTRA_SHOW_CONTENT, showContentText)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return PendingIntent.getActivity(
                context,
                appWidgetId + REQUEST_FULLSCREEN_OFFSET,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun openAppIntent(context: Context, appWidgetId: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_APP + appWidgetId
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            return PendingIntent.getActivity(
                context,
                appWidgetId + REQUEST_APP_OFFSET,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
