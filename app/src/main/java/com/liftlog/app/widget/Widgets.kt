package com.liftlog.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import android.widget.Toast
import com.liftlog.app.MainActivity
import com.liftlog.app.R

/** Shared plumbing for the home screen widgets. */
object Widgets {
    /** Redraws every widget; call after anything that changes workouts, the schedule or the theme. */
    fun refresh(c: Context) { WorkoutWidget.refresh(c); PunctualityWidget.refresh(c); GraphWidget.refresh(c); WeightWidget.refresh(c) }
    /** Redraws only the logging widget, for frequent edits such as typing a weight. */
    fun logging(c: Context) = WorkoutWidget.refresh(c)

    fun ids(c: Context, provider: Class<out AppWidgetProvider>): IntArray =
        AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c,provider))

    fun pinLogging(c: Context) = pin(c,WorkoutWidget::class.java)
    fun pinPunctuality(c: Context) = pin(c,PunctualityWidget::class.java)
    fun pinWeight(c: Context) = pin(c,WeightWidget::class.java)
    fun pin(c: Context, provider: Class<out AppWidgetProvider>, success: PendingIntent? = null) {
        val manager = AppWidgetManager.getInstance(c)
        if(manager.isRequestPinAppWidgetSupported) manager.requestPinAppWidget(ComponentName(c,provider),null,success)
        else Toast.makeText(c,"Add LiftLog from your home screen’s widget picker",Toast.LENGTH_LONG).show()
    }

    /** Opens the app. [key] keeps pending intents for different places apart. */
    fun open(c: Context, action: String, key: String = action, spec: String? = null): PendingIntent =
        PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java).setAction(action)
            .setData(Uri.parse("liftlog://open/"+Uri.encode(key))).putExtra(MainActivity.SPEC,spec)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Tints the rounded white shape behind a widget or button with a theme colour. */
    fun RemoteViews.tint(view: Int, color: Int) = setInt(view,"setColorFilter",color)

    /** A widget showing a title above a drawing. */
    fun picture(c: Context): RemoteViews = RemoteViews(c.packageName,R.layout.widget_picture)

    /** The current size of a widget in pixels, with the density to draw at. Capped to keep bitmaps small. */
    fun size(c: Context, id: Int, fallbackWidth: Int, fallbackHeight: Int, around: Int = 44): Triple<Int,Int,Float> {
        val options = AppWidgetManager.getInstance(c).getAppWidgetOptions(id)
        val density = minOf(c.resources.displayMetrics.density,2.5f)
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it>0 } ?: fallbackWidth
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it>0 } ?: fallbackHeight
        // 20dp of padding at the sides; [around] is the height taken by padding, title and buttons.
        val w = (width-20).coerceIn(140,420); val h = (height-around).coerceIn(50,420)
        return Triple((w*density).toInt(),(h*density).toInt(),density)
    }
}
