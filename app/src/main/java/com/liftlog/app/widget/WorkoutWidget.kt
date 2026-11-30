package com.liftlog.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.liftlog.app.*

class WorkoutWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, manager: AppWidgetManager, ids: IntArray) = refresh(c)
    override fun onReceive(c: Context, intent: Intent) {
        super.onReceive(c,intent)
        if(intent.action != ACTION) return
        val parts=intent.data?.pathSegments ?: return
        if(parts.size != 3) return
        Journal.get(c).widgetAction(parts[0].toLongOrNull() ?: return,parts[1].toLongOrNull() ?: return,parts[2])
        refresh(c)
        c.sendBroadcast(Intent(CHANGED).setPackage(c.packageName))
    }
    companion object {
        const val CHANGED="com.liftlog.app.WORKOUT_CHANGED"
        private const val ACTION="com.liftlog.app.LOG_SET"
        fun refresh(c: Context) {
            val manager=AppWidgetManager.getInstance(c)
            val ids=manager.getAppWidgetIds(ComponentName(c,WorkoutWidget::class.java))
            if(ids.isEmpty()) return
            val db=Journal.get(c)
            val workout=db.active()
            val row=workout?.let { db.next(it.id) }
            val views=RemoteViews(c.packageName,R.layout.workout_widget)
            val open=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java).setAction("workout")
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_title,open)
            views.setOnClickPendingIntent(R.id.widget_exercise,open)
            views.setViewVisibility(R.id.widget_controls,if(row==null) View.GONE else View.VISIBLE)
            if(row!=null && workout!=null) {
                views.setTextViewText(R.id.widget_title,workout.name + "  /  SET " + row.number)
                views.setTextViewText(R.id.widget_exercise,row.name)
                views.setTextViewText(R.id.widget_previous,row.previousKg?.let { "Last time: " + db.unit.display(it) + " " + db.unit.label + " × " + row.previousReps } ?: "First time logging this set")
                views.setTextViewText(R.id.widget_weight,db.unit.display(row.kg)+" "+db.unit.label)
                views.setTextViewText(R.id.widget_reps,row.reps.toString()+" reps")
                views.setTextViewText(R.id.widget_complete,"Complete set")
                for((view,action) in listOf(R.id.weight_minus to "lighter", R.id.weight_plus to "heavier",R.id.reps_minus to "less",
                    R.id.reps_plus to "more",R.id.widget_complete to "log")) {
                    val tap=Intent(c,WorkoutWidget::class.java).setAction(ACTION)
                        .setData(Uri.parse("liftlog://set/"+workout.id+"/"+row.id+"/"+action))
                    views.setOnClickPendingIntent(view,PendingIntent.getBroadcast(c,0,tap,PendingIntent.FLAG_IMMUTABLE))
                }
            } else {
                views.setTextViewText(R.id.widget_exercise,workout?.name ?: "No active workout")
                views.setTextViewText(R.id.widget_previous,if(workout==null) "Choose a routine or start an empty workout." else "Open your workout to add exercises or finish.")
                views.setOnClickPendingIntent(R.id.widget_complete,open)
            }
            manager.updateAppWidget(ids,views)
        }
    }
}
