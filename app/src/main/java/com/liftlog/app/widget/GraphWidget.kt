package com.liftlog.app.widget

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import com.liftlog.app.*
import com.liftlog.app.widget.Widgets.tint

/** A stack of the app's graphs, each with its own duration and tick boxes, shown one at a time. */
class GraphWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, manager: AppWidgetManager, ids: IntArray) = refresh(c)
    override fun onAppWidgetOptionsChanged(c: Context, manager: AppWidgetManager, id: Int, options: Bundle) = refresh(c)
    override fun onDeleted(c: Context, ids: IntArray) {
        store(c).edit().apply { ids.forEach { remove(it.toString()); remove("$it.page") } }.apply()
    }
    override fun onReceive(c: Context, intent: Intent) {
        super.onReceive(c,intent)
        val invalid = AppWidgetManager.INVALID_APPWIDGET_ID
        when(intent.action) {
            PINNED -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,invalid)
                val spec = intent.getStringExtra(MainActivity.SPEC)?.let { GraphSpec.decode(it) }
                if(id!=invalid && spec!=null) { save(c,id,listOf(spec)); refresh(c) }
            }
            TURN -> {
                // liftlog://graph/<widget>/<-1 or 1>
                val parts = intent.data?.pathSegments ?: return
                val id = parts.getOrNull(0)?.toIntOrNull() ?: return
                val step = parts.getOrNull(1)?.toIntOrNull() ?: return
                val specs = load(c,id)
                if(specs.isEmpty()) return
                save(c,id,specs,Math.floorMod(page(c,id)+step,specs.size))
                refresh(c)
            }
        }
    }
    companion object {
        private const val PINNED = "com.liftlog.app.GRAPH_PINNED"
        internal const val TURN = "com.liftlog.app.GRAPH_TURN"
        private fun store(c: Context) = c.getSharedPreferences("graph_widgets",0)
        /** The widget's graphs in order; empty until it is set up. Widgets from earlier versions hold one. */
        fun load(c: Context, id: Int): List<GraphSpec> =
            store(c).getString(id.toString(),null)?.split('\n')?.mapNotNull { GraphSpec.decode(it) }.orEmpty()
        fun page(c: Context, id: Int) = store(c).getInt("$id.page",0).coerceIn(0,maxOf(load(c,id).lastIndex,0))
        fun save(c: Context, id: Int, specs: List<GraphSpec>, page: Int = 0) = store(c).edit()
            .putString(id.toString(),specs.joinToString("\n") { it.encode() }).putInt("$id.page",page).apply()
        /** Puts [spec] on a widget's stack and shows it. */
        fun add(c: Context, id: Int, spec: GraphSpec) {
            val specs = load(c,id).let { if(spec in it) it else it+spec }
            save(c,id,specs,specs.indexOf(spec))
            refresh(c)
        }

        /** Adds [spec] to a widget already on the home screen, or places a new one. */
        fun offer(activity: Activity, spec: GraphSpec) {
            val ids = Widgets.ids(activity,GraphWidget::class.java).filter { load(activity,it).isNotEmpty() }
            if(ids.isEmpty()) { pin(activity,spec); return }
            val journal = Journal.get(activity)
            val choices = ids.mapIndexed { i,id ->
                val specs = load(activity,id)
                "Add to widget ${i+1}: ${journal.graphTitle(specs.first())}" + if(specs.size>1) " + ${specs.size-1} more" else ""
            } + "New widget"
            AlertDialog.Builder(activity).setTitle("Graph widget").setItems(choices.toTypedArray()) { _,i ->
                if(i==ids.size) pin(activity,spec)
                else { add(activity,ids[i],spec); Toast.makeText(activity,"Added to the widget",Toast.LENGTH_SHORT).show() }
            }.show()
        }

        /** Asks the launcher to place a new widget showing [spec]. */
        fun pin(c: Context, spec: GraphSpec) {
            val pinned = Intent(c,GraphWidget::class.java).setAction(PINNED)
                .setData(Uri.parse("liftlog://pin/"+Uri.encode(spec.encode()))).putExtra(MainActivity.SPEC,spec.encode())
            // Mutable so the launcher can add the new widget's id.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if(android.os.Build.VERSION.SDK_INT>=31) PendingIntent.FLAG_MUTABLE else 0
            Widgets.pin(c,GraphWidget::class.java,PendingIntent.getBroadcast(c,0,pinned,flags))
        }

        private fun turn(c: Context, id: Int, step: Int) = PendingIntent.getBroadcast(c,0,
            Intent(c,GraphWidget::class.java).setAction(TURN).setData(Uri.parse("liftlog://graph/$id/$step")),PendingIntent.FLAG_IMMUTABLE)
        private fun edit(c: Context, id: Int) = PendingIntent.getActivity(c,0,
            Intent(c,GraphConfigActivity::class.java).setData(Uri.parse("liftlog://edit/$id"))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        internal fun build(c: Context, id: Int): RemoteViews {
            Palette.load(c)
            val journal = Journal.get(c)
            val views = RemoteViews(c.packageName,R.layout.widget_graph)
            views.tint(R.id.widget_back,Palette.ground)
            views.setTextColor(R.id.widget_heading,Palette.accent)
            views.setTextColor(R.id.widget_position,Palette.muted)
            views.setTextColor(R.id.widget_edit,Palette.accent)
            listOf(R.id.widget_prev,R.id.widget_next).forEach { views.tint(it,Palette.accent) }
            views.setOnClickPendingIntent(R.id.widget_edit,edit(c,id))
            val specs = load(c,id)
            val many = if(specs.size>1) View.VISIBLE else View.GONE
            listOf(R.id.widget_prev,R.id.widget_next,R.id.widget_position).forEach { views.setViewVisibility(it,many) }
            if(specs.isEmpty()) {
                views.setTextViewText(R.id.widget_heading,"Tap Edit to choose a graph")
                return views
            }
            val page = page(c,id)
            val spec = specs[page]
            val (width,height,density) = Widgets.size(c,id,280,180,76)
            val bitmap = Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
            ChartPainter.draw(Canvas(bitmap),width.toFloat(),height.toFloat(),density,journal.plot(spec),-1)
            views.setTextViewText(R.id.widget_heading,journal.graphTitle(spec)+" · "+spec.range.label)
            views.setImageViewBitmap(R.id.widget_image,bitmap)
            views.setTextViewText(R.id.widget_position,"${page+1}/${specs.size}")
            views.setOnClickPendingIntent(R.id.widget_prev,turn(c,id,-1))
            views.setOnClickPendingIntent(R.id.widget_next,turn(c,id,1))
            views.setOnClickPendingIntent(R.id.widget_image,Widgets.open(c,MainActivity.OPEN_GRAPH,"graph/$id",spec.encode()))
            return views
        }

        fun refresh(c: Context) {
            Widgets.ids(c,GraphWidget::class.java).forEach { AppWidgetManager.getInstance(c).updateAppWidget(it,build(c,it)) }
        }
    }
}
