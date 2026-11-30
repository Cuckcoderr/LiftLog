package com.liftlog.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.time.LocalDate

/**
 * The days of the active cycle's current pass, from its day 1 to its last day. Days still to come
 * carry their planned routines. Before the cycle's start date this is its first pass.
 */
fun Journal.cyclePass(): List<DayRecord> {
    val cycle = activeCycle() ?: return emptyList()
    val now = today()
    val date = maxOf(now,cycle.start)
    val first = date-cycle.dayIndex(date)
    return days(first,first+cycle.days.size-1).map { day ->
        if(day.date>now) DayRecord(day.date,DayState.NONE,cycle.days[cycle.dayIndex(day.date)]) else day
    }
}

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

    /** The cell layout that gives [count] circles the largest size in the space. */
    class Grid(val columns: Int, val rows: Int, val radius: Float)

    fun layout(count: Int, width: Float, height: Float, density: Float): Grid {
        var best = Grid(1,count,0f)
        for(columns in 1..count) {
            val rows = (count+columns-1)/columns
            // 28dp of each row holds the day number above a circle and the date below it.
            val radius = minOf(width/columns*0.38f, (height/rows-28f*density)/2, 22f*density)
            if(radius>=best.radius) best = Grid(columns,rows,radius)
        }
        return best
    }

    /** One circle per cycle day, labelled with its day number and date; today is underlined. */
    fun grid(canvas: Canvas, width: Float, height: Float, density: Float, days: List<DayRecord>, today: Long) {
        if(days.isEmpty()) return
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = 10f*density }
        val grid = layout(days.size,width,height,density)
        val cell = width/grid.columns
        val row = height/grid.rows
        val radius = grid.radius.coerceAtLeast(2f*density)
        days.forEachIndexed { i,day ->
            val cx = cell*(i%grid.columns)+cell/2
            val top = row*(i/grid.columns)+(row-radius*2-28f*density)/2
            val cy = top+14f*density+radius
            if(day.date>today) upcoming(canvas,cx,cy,radius,day) else circle(canvas,cx,cy,radius,day)
            text.color = if(day.date==today) Palette.ink else Palette.muted
            text.isUnderlineText = false
            canvas.drawText("D${i+1}", cx, top+10f*density, text)
            text.isUnderlineText = day.date==today
            canvas.drawText(LocalDate.ofEpochDay(day.date).dayOfMonth.toString(), cx, cy+radius+12f*density, text)
        }
    }

    /** A day still to come: a faint ring for training, a faint disc for rest. */
    private fun upcoming(canvas: Canvas, cx: Float, cy: Float, r: Float, day: DayRecord) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if(day.routines.isEmpty()) paint.color = mix(Palette.ground,Palette.ink,0.12f)
        else { paint.color = mix(Palette.ground,Palette.ink,0.3f); paint.style = Paint.Style.STROKE; paint.strokeWidth = r*0.12f }
        canvas.drawCircle(cx,cy,r-paint.strokeWidth/2,paint)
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
