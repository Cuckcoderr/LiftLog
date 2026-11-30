package com.liftlog.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import com.liftlog.app.*
import com.liftlog.app.widget.Widgets.tint

/** The current pass through the cycle as attendance circles. */
class PunctualityWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, manager: AppWidgetManager, ids: IntArray) = refresh(c)
    override fun onAppWidgetOptionsChanged(c: Context, manager: AppWidgetManager, id: Int, options: Bundle) = refresh(c)
    companion object {
        fun refresh(c: Context) {
            val ids = Widgets.ids(c,PunctualityWidget::class.java)
            if(ids.isEmpty()) return
            Palette.load(c)
            val journal = Journal.get(c)
            val today = journal.today()
            ids.forEach { id ->
                val (width,height,density) = Widgets.size(c,id,280,100)
                val views = Widgets.picture(c)
                views.tint(R.id.widget_back,Palette.ground)
                views.setTextViewText(R.id.widget_heading,journal.activeCycle()?.let { "Punctuality · "+it.name } ?: "Punctuality · no active cycle")
                views.setTextColor(R.id.widget_heading,Palette.accent)
                views.setImageViewBitmap(R.id.widget_image,Attendance.bitmap(width,height,density,journal.cyclePass(),today))
                views.setOnClickPendingIntent(R.id.widget_root,Widgets.open(c,MainActivity.OPEN_WORKOUT,"punctuality"))
                AppWidgetManager.getInstance(c).updateAppWidget(id,views)
            }
        }
    }
}
