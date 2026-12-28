package io.github.alexanderop.papier.feature.home.platform

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.view.View
import android.widget.RemoteViews
import io.github.alexanderop.papier.MainActivity
import io.github.alexanderop.papier.R
import io.github.alexanderop.papier.app.elm.Msg
import io.github.alexanderop.papier.app.elm.WidgetContent
import io.github.alexanderop.papier.app.elm.widgetContent
import io.github.alexanderop.papier.app.runtime.Papier
import io.github.alexanderop.papier.core.coverKey
import java.io.File

/** The open book on the home screen. `update` sends new content when it changes; Android asks only for a placed widget. */
class ReadingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        // The app may have been started for this: wait for the library, not for an empty one.
        Papier.afterOpen {
            show(context, widgetContent(Papier.model))
            pending.finish()
        }
    }

    companion object {
        private const val COVER_WIDTH = 240

        fun show(context: Context, content: WidgetContent) {
            val manager = AppWidgetManager.getInstance(context)
            render(context, manager, ComponentName(context, ReadingWidget::class.java), content, false)
            render(context, manager, ComponentName(context, ReadingMissionWidget::class.java), content, true)
        }

        private fun render(context: Context, manager: AppWidgetManager, widget: ComponentName, content: WidgetContent, mission: Boolean) {
            if (manager.getAppWidgetIds(widget).isEmpty()) return
            val views = RemoteViews(context.packageName, R.layout.widget_reading)
            views.setTextViewText(R.id.widget_title, if (mission) content.mission.ifBlank { "Set a yearly goal" } else content.title)
            views.setTextViewText(R.id.widget_line, if (mission) content.title else content.line)
            views.setViewVisibility(R.id.widget_progress, if (mission || content.percent == null) View.GONE else View.VISIBLE)
            views.setProgressBar(R.id.widget_progress, 100, content.percent ?: 0, false)
            val cover = content.cover?.let { File(File(context.filesDir, "covers"), coverKey(it)) }?.takeIf { it.isFile }?.let { file ->
                val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(file.path, it) }
                BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = (size.outWidth / COVER_WIDTH).coerceAtLeast(1) })
            }
            views.setViewVisibility(R.id.widget_cover, if (cover == null) View.GONE else View.VISIBLE)
            if (cover != null) views.setImageViewBitmap(R.id.widget_cover, cover)
            val open = Intent(context, MainActivity::class.java).setAction(MainActivity.OPEN_BOOK).putExtra(MainActivity.BOOK, content.book).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            views.setOnClickPendingIntent(R.id.widget, PendingIntent.getActivity(context, if (mission) 2 else 1, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            manager.updateAppWidget(widget, views)
        }
    }
}

/** Separate optional widget; existing Reading now widgets keep their original content.
 * Periodic updates also refresh today's mission after midnight if Android has stopped the process. */
class ReadingMissionWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        Papier.afterOpen {
            Papier.dispatch(Msg.App.Tick)
            ReadingWidget.show(context, widgetContent(Papier.model))
            pending.finish()
        }
    }
}
