package com.liftlog.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.liftlog.app.*
import com.liftlog.app.widget.Widgets.tint
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

/** Logs a new body weight from the home screen, starting from the last reading. */
class WeightWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, manager: AppWidgetManager, ids: IntArray) = refresh(c)
    override fun onReceive(c: Context, intent: Intent) {
        super.onReceive(c,intent)
        if(intent.action!=ACTION) return
        val parts = intent.data?.pathSegments ?: return
        Palette.load(c)
        val journal = Journal.get(c)
        val state = state(c)
        val last = journal.bodyWeights().lastOrNull()
        when(parts.getOrNull(0)) {
            // The step is in tenths of the displayed unit.
            "step" -> {
                val tenths = parts.getOrNull(1)?.toIntOrNull() ?: return
                val factor = journal.unit.factor
                val shown = (value(c,journal)*factor*10).roundToLong()+tenths
                val kg = (shown/10.0/factor).coerceIn(0.1,MAX_KG)
                state.edit().putString("pending",kg.toString()).putLong("base",last?.id ?: 0).apply()
                refresh(c)
                return
            }
            "log" -> {
                // A second tap on the same reading must not log it twice.
                if(justLogged(c,journal)) return
                journal.logBodyWeight(value(c,journal))
                state.edit().remove("pending").putLong("logged",journal.bodyWeights().last().id).apply()
            }
            "undo" -> {
                val id = parts.getOrNull(1)?.toLongOrNull() ?: return
                if(state.getLong("logged",-1)!=id) return
                journal.deleteBodyWeight(id)
                state.edit().remove("logged").apply()
            }
            else -> return
        }
        Widgets.refresh(c)
        c.sendBroadcast(Intent(WorkoutWidget.CHANGED).setPackage(c.packageName))
    }

    companion object {
        internal const val ACTION = "com.liftlog.app.WEIGHT"
        /** Where the controls start before there is any reading. */
        private const val FIRST_KG = 70.0
        private fun state(c: Context) = c.getSharedPreferences("weight_widget",0)

        /** The reading on show in kg: the one being adjusted, else the latest logged. */
        fun value(c: Context, journal: Journal): Double {
            val last = journal.bodyWeights().lastOrNull()
            val state = state(c)
            // An adjustment is dropped once a newer reading exists, such as one entered in the app.
            val pending = state.getString("pending",null)?.toDoubleOrNull()?.takeIf { state.getLong("base",-1)==(last?.id ?: 0) }
            return pending ?: last?.kg ?: FIRST_KG
        }
        /** True while the latest reading is one this widget logged today and nothing has been adjusted since. */
        private fun justLogged(c: Context, journal: Journal): Boolean {
            val last = journal.bodyWeights().lastOrNull() ?: return false
            return state(c).getLong("logged",-1)==last.id && dateOf(last.at)==journal.today() && value(c,journal)==last.kg
        }

        private fun send(c: Context, path: String): PendingIntent = PendingIntent.getBroadcast(c,0,
            Intent(c,WeightWidget::class.java).setAction(ACTION).setData(Uri.parse("liftlog://weight/$path")),PendingIntent.FLAG_IMMUTABLE)

        internal fun build(c: Context): RemoteViews {
            Palette.load(c)
            val journal = Journal.get(c)
            val unit = journal.unit
            val views = RemoteViews(c.packageName,R.layout.widget_weight)
            views.tint(R.id.widget_back,Palette.ground)
            val logged = justLogged(c,journal)
            views.tint(R.id.widget_primary_back,if(logged) Palette.raised else Palette.accent)
            views.setTextColor(R.id.widget_complete,if(logged) Palette.ink else Palette.ground)
            views.setTextColor(R.id.widget_title,Palette.accent)
            views.setTextColor(R.id.widget_previous,Palette.muted)
            views.setTextColor(R.id.widget_weight,Palette.ink)
            listOf(R.id.widget_minus_big to -10, R.id.weight_minus to -1, R.id.weight_plus to 1, R.id.widget_plus_big to 10)
                .forEach { (view,tenths) ->
                    views.setTextColor(view,Palette.accent)
                    views.setOnClickPendingIntent(view,send(c,"step/$tenths"))
                }
            val last = journal.bodyWeights().lastOrNull()
            views.setTextViewText(R.id.widget_previous,if(last==null) "No readings yet" else
                "Last ${unit.display(last.kg)} · ${LocalDate.ofEpochDay(dateOf(last.at)).format(DateTimeFormatter.ofPattern("d MMM"))}")
            views.setTextViewText(R.id.widget_weight,unit.display(value(c,journal))+" "+unit.label)
            // Tapping the number opens the app, where it can be typed.
            views.setOnClickPendingIntent(R.id.widget_weight,Widgets.open(c,MainActivity.LOG_WEIGHT))
            views.setOnClickPendingIntent(R.id.widget_title,Widgets.open(c,MainActivity.OPEN_GRAPH,"weight",GraphSpec(Kind.BODY).encode()))
            views.setTextViewText(R.id.widget_complete,if(logged) "✓ Logged" else "Log weight")
            views.setOnClickPendingIntent(R.id.widget_complete,send(c,"log"))
            views.setViewVisibility(R.id.widget_undo,if(logged) View.VISIBLE else View.GONE)
            if(logged) {
                views.setTextColor(R.id.widget_undo,Palette.accent)
                views.setOnClickPendingIntent(R.id.widget_undo,send(c,"undo/${last!!.id}"))
            }
            return views
        }

        fun refresh(c: Context) {
            val ids = Widgets.ids(c,WeightWidget::class.java)
            if(ids.isNotEmpty()) AppWidgetManager.getInstance(c).updateAppWidget(ids,build(c))
        }
    }
}
