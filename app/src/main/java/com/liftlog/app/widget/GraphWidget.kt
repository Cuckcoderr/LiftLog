package com.liftlog.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import com.liftlog.app.*
import com.liftlog.app.widget.Widgets.tint

/** Any one of the app's graphs, with its own duration and tick boxes. */
class GraphWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, manager: AppWidgetManager, ids: IntArray) = refresh(c)
    override fun onAppWidgetOptionsChanged(c: Context, manager: AppWidgetManager, id: Int, options: Bundle) = refresh(c)
    override fun onDeleted(c: Context, ids: IntArray) {
        store(c).edit().apply { ids.forEach { remove(it.toString()) } }.apply()
    }
    override fun onReceive(c: Context, intent: Intent) {
        super.onReceive(c,intent)
        if(intent.action!=PINNED) return
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID)
        val spec = intent.getStringExtra(MainActivity.SPEC)?.let { GraphSpec.decode(it) }
        if(id!=AppWidgetManager.INVALID_APPWIDGET_ID && spec!=null) { save(c,id,spec); refresh(c) }
    }
    companion object {
        private const val PINNED = "com.liftlog.app.GRAPH_PINNED"
        private fun store(c: Context) = c.getSharedPreferences("graph_widgets",0)
        fun load(c: Context, id: Int) = store(c).getString(id.toString(),null)?.let { GraphSpec.decode(it) }
        fun save(c: Context, id: Int, spec: GraphSpec) = store(c).edit().putString(id.toString(),spec.encode()).apply()

        /** Asks the launcher to place a new widget showing [spec]. */
        fun pin(c: Context, spec: GraphSpec) {
            val pinned = Intent(c,GraphWidget::class.java).setAction(PINNED)
                .setData(Uri.parse("liftlog://pin/"+Uri.encode(spec.encode()))).putExtra(MainActivity.SPEC,spec.encode())
            // Mutable so the launcher can add the new widget's id.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if(android.os.Build.VERSION.SDK_INT>=31) PendingIntent.FLAG_MUTABLE else 0
            Widgets.pin(c,GraphWidget::class.java,PendingIntent.getBroadcast(c,0,pinned,flags))
        }

        fun refresh(c: Context) {
            val ids = Widgets.ids(c,GraphWidget::class.java)
            if(ids.isEmpty()) return
            Palette.load(c)
            val journal = Journal.get(c)
            ids.forEach { id ->
                val views = Widgets.picture(c)
                views.tint(R.id.widget_back,Palette.ground)
                views.setTextColor(R.id.widget_heading,Palette.accent)
                val spec = load(c,id)
                if(spec==null) {
                    views.setTextViewText(R.id.widget_heading,"LiftLog graph · open the app to add one from Progress")
                } else {
                    val (width,height,density) = Widgets.size(c,id,280,180)
                    val bitmap = Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
                    ChartPainter.draw(Canvas(bitmap),width.toFloat(),height.toFloat(),density,journal.plot(spec),-1)
                    views.setTextViewText(R.id.widget_heading,journal.graphTitle(spec)+" · "+spec.range.label)
                    views.setImageViewBitmap(R.id.widget_image,bitmap)
                    views.setOnClickPendingIntent(R.id.widget_root,Widgets.open(c,MainActivity.OPEN_GRAPH,"graph/$id",spec.encode()))
                }
                AppWidgetManager.getInstance(c).updateAppWidget(id,views)
            }
        }
    }
}
