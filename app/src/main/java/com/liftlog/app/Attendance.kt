package com.liftlog.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Draws the attendance circles used by the Progress screen and the punctuality widget. */
object Attendance {
    fun circle(canvas: Canvas, cx: Float, cy: Float, r: Float, day: DayRecord) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = r*0.18f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val box = RectF(cx-r,cy-r,cx+r,cy+r)
        val ring = r-line.strokeWidth/2
        fun outline(color: Int) { line.color = color; canvas.drawCircle(cx,cy,ring,line) }
        fun disc(color: Int, radius: Float = r) { fill.color = color; canvas.drawCircle(cx,cy,radius,fill) }
        when(day.state) {
            DayState.NONE -> disc(Palette.raised, r*0.2f)
            DayState.PENDING -> outline(Palette.accent)
            DayState.REST -> disc(mix(Palette.ground,Palette.ink,0.25f))
            DayState.DONE -> disc(Palette.good)
            // Half filled: a completed day with an exercise dropped, or a rest day used to make up.
            DayState.REDUCED, DayState.MAKEUP -> { outline(Palette.warn); fill.color = Palette.warn; canvas.drawArc(box,0f,180f,false,fill) }
            // Filled clockwise by the share of the day's routines that were completed.
            DayState.PARTIAL -> {
                outline(Palette.warn); fill.color = Palette.warn
                canvas.drawArc(box,-90f,360f*day.done.size/day.routines.size,true,fill)
            }
            DayState.MISSED -> outline(Palette.bad)
            DayState.RECOVERED -> {
                outline(Palette.bad)
                // A U-turn arrow: up the right side, over, and down to the arrow head.
                val s = r*0.34f
                val turn = Path().apply {
                    moveTo(cx+s,cy+s*1.2f); lineTo(cx+s,cy-s*0.2f)
                    arcTo(RectF(cx-s,cy-s*1.2f,cx+s,cy+s*0.8f),0f,-180f)
                    lineTo(cx-s,cy+s*0.8f)
                    moveTo(cx-s*1.65f,cy+s*0.2f); lineTo(cx-s,cy+s*0.9f); lineTo(cx-s*0.35f,cy+s*0.2f)
                }
                canvas.drawPath(turn,line)
            }
        }
    }

    /** The first date shown by a grid of [weeks] weeks ending with the current one. */
    fun firstDate(today: Long, weeks: Int): Long =
        LocalDate.ofEpochDay(today).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(weeks-1L).toEpochDay()

    /** A calendar grid of whole weeks (Monday first) with the date under each circle; today is underlined. */
    fun grid(canvas: Canvas, width: Float, height: Float, density: Float, days: List<DayRecord>, today: Long) {
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = 10f*density; color = Palette.muted }
        val weeks = (days.size+6)/7
        val cell = width/7
        val header = 14f*density
        val row = (height-header)/weeks
        DayOfWeek.entries.forEachIndexed { i,d ->
            canvas.drawText(d.getDisplayName(TextStyle.NARROW,Locale.getDefault()), cell*i+cell/2, 10f*density, text)
        }
        val radius = minOf(cell*0.32f, (row-14f*density)/2)
        days.forEachIndexed { i,day ->
            val cx = cell*(i%7)+cell/2
            val top = header+row*(i/7)
            val cy = top+radius+1f*density
            // Dates still to come stay empty.
            if(day.date<=today) circle(canvas,cx,cy,radius,day)
            text.color = if(day.date==today) Palette.ink else Palette.muted
            text.isUnderlineText = day.date==today
            canvas.drawText(LocalDate.ofEpochDay(day.date).dayOfMonth.toString(), cx, cy+radius+11f*density, text)
        }
    }

    fun bitmap(width: Int, height: Int, density: Float, days: List<DayRecord>, today: Long): Bitmap =
        Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888).also { grid(Canvas(it),width.toFloat(),height.toFloat(),density,days,today) }

    fun describe(state: DayState) = when(state) {
        DayState.NONE -> "Not tracked"
        DayState.PENDING -> "Still to do"
        DayState.REST -> "Rest day"
        DayState.DONE -> "Completed"
        DayState.REDUCED -> "Completed with an exercise dropped"
        DayState.PARTIAL -> "Partly completed"
        DayState.MISSED -> "Missed"
        DayState.RECOVERED -> "Made up on a rest day"
        DayState.MAKEUP -> "Rest day used to make up a workout"
    }
}
