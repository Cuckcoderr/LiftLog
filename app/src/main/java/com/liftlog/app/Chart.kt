package com.liftlog.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow

/** A graph ready to draw: values already converted to the user's unit, with the x span in epoch millis. */
class Plot(val samples: List<Sample>, val start: Long, val end: Long, val unit: String,
           val join: Boolean, val fit: Boolean)

fun formatValue(value: Double): String = String.format(java.util.Locale.US, "%,.2f", value).trimEnd('0').trimEnd('.')

/** Reads a graph's data and applies its duration. */
fun Journal.plot(spec: GraphSpec): Plot {
    val weight = spec.kind!=Kind.REPS
    val factor = if(weight) unit.factor else 1.0
    val span = spec.days(today())
    val samples = samples(spec.kind,spec.id)
        .filter { span==null || dateOf(it.at) in span }
        .map { Sample(it.at,it.value*factor) }
    var start = span?.let { startOf(it.first) } ?: samples.firstOrNull()?.at ?: startOf(today())
    var end = span?.let { startOf(it.last+1) } ?: samples.lastOrNull()?.at ?: start
    // A single dot sits in the middle of a two-day span.
    if(end-start < 86_400_000L) { start -= 86_400_000L; end += 86_400_000L }
    return Plot(samples,start,end,if(weight) unit.label else "reps",spec.join,spec.fit)
}

/** An x–y scatter plot: dates across, one measure up, with optional joining segments and best fit curve. */
object ChartPainter {
    /** Where each sample was drawn, for touch selection. */
    class Layout(val points: List<Pair<Float,Float>>)

    fun draw(canvas: Canvas, width: Float, height: Float, density: Float, plot: Plot, selected: Int): Layout {
        fun px(value: Float) = value*density
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = px(11f); color = Palette.muted }
        if(plot.samples.isEmpty()) {
            text.textAlign = Paint.Align.CENTER; text.textSize = px(13f)
            canvas.drawText("No entries in this period", width/2, height/2, text)
            return Layout(emptyList())
        }
        val xs = plot.samples.map { it.at.toDouble() }
        val ys = plot.samples.map { it.value }
        val curve = if(plot.fit) bestFit(xs,ys) else null
        // The curve is only drawn between the first and last dot, never extrapolated.
        val curvePoints = curve?.let { f -> (0..60).map { val x = xs.first()+(xs.last()-xs.first())*it/60; x to f(x) } }.orEmpty()
        var low = minOf(ys.min(), curvePoints.minOfOrNull { it.second } ?: ys.min())
        var high = maxOf(ys.max(), curvePoints.maxOfOrNull { it.second } ?: ys.max())
        if(high-low < 1e-9) { low -= 1; high += 1 }
        val step = niceStep((high-low)/3)
        val bottomValue = floor(low/step)*step
        val topValue = ceil(high/step)*step
        val ticks = generateSequence(bottomValue) { it+step }.takeWhile { it<=topValue+step/2 }.toList()
        val left = ticks.maxOf { text.measureText(formatValue(it)) }+px(8f)
        val right = width-px(8f)
        val top = px(22f)
        val bottom = height-px(20f)
        fun x(at: Double) = (left+px(6f)+(right-left-px(6f))*((at-plot.start)/(plot.end-plot.start))).toFloat()
        fun y(value: Double) = (bottom-(bottom-top)*((value-bottomValue)/(topValue-bottomValue))).toFloat()

        text.textAlign = Paint.Align.LEFT
        canvas.drawText(plot.unit, 0f, px(11f), text)
        paint.color = Palette.raised; paint.strokeWidth = px(1f)
        text.textAlign = Paint.Align.RIGHT
        ticks.forEach { tick ->
            canvas.drawLine(left, y(tick), right, y(tick), paint)
            canvas.drawText(formatValue(tick), left-px(6f), y(tick)+px(4f), text)
        }
        val pattern = DateTimeFormatter.ofPattern(if(plot.end-plot.start > 300L*86_400_000L) "MMM yy" else "d MMM")
        listOf(0.0 to Paint.Align.LEFT, 0.5 to Paint.Align.CENTER, 1.0 to Paint.Align.RIGHT).forEach { (share,align) ->
            val at = plot.start+((plot.end-1-plot.start)*share).toLong()
            text.textAlign = align
            canvas.drawText(LocalDate.ofEpochDay(dateOf(at)).format(pattern), left+(right-left)*share.toFloat(), height-px(4f), text)
        }

        val points = plot.samples.map { x(it.at.toDouble()) to y(it.value) }
        paint.style = Paint.Style.STROKE; paint.strokeJoin = Paint.Join.ROUND
        // With a curve on top, the data behind it steps back.
        val faded = curvePoints.isNotEmpty()
        if(plot.join && points.size>1) {
            paint.color = mix(Palette.ground,Palette.accent,if(faded) 0.3f else 0.6f); paint.strokeWidth = px(1.5f)
            canvas.drawPath(path(points), paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = if(faded) mix(Palette.ground,Palette.accent,0.55f) else Palette.accent
        val radius = px(if(points.size>60) 2.5f else 4f)
        points.forEach { canvas.drawCircle(it.first,it.second,radius,paint) }
        if(faded) {
            // Dashed and in the text colour, so it cannot be mistaken for the joining segments.
            paint.style = Paint.Style.STROKE; paint.color = Palette.ink; paint.strokeWidth = px(2.5f)
            paint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(px(6f),px(4f)),0f)
            canvas.drawPath(path(curvePoints.map { x(it.first) to y(it.second) }), paint)
            paint.pathEffect = null
        }
        points.getOrNull(selected)?.let { (cx,cy) ->
            paint.style = Paint.Style.STROKE; paint.strokeWidth = px(2f); paint.color = Palette.ink
            canvas.drawCircle(cx,cy,px(7f),paint)
        }
        return Layout(points)
    }

    private fun path(points: List<Pair<Float,Float>>) = Path().apply {
        points.forEachIndexed { i,(x,y) -> if(i==0) moveTo(x,y) else lineTo(x,y) }
    }

    /** The nearest "round" gridline spacing: 1, 2, 2.5 or 5 times a power of ten. */
    private fun niceStep(raw: Double): Double {
        val power = 10.0.pow(floor(log10(raw)))
        return listOf(1.0,2.0,2.5,5.0,10.0).first { it*power>=raw-1e-12 }*power
    }
}

/** The graph in the app. Touch or drag to read a dot; [onSelect] reports which. */
@SuppressLint("ViewConstructor")
class ChartView(context: Context, private val plot: Plot, private val onSelect: (Sample) -> Unit) : View(context) {
    private var selected = plot.samples.lastIndex
    private var layout = ChartPainter.Layout(emptyList())

    init { contentDescription = "Graph of ${plot.samples.size} entries" }

    override fun onDraw(canvas: Canvas) {
        layout = ChartPainter.draw(canvas,width.toFloat(),height.toFloat(),resources.displayMetrics.density,plot,selected)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if(layout.points.isNotEmpty() && (event.action==MotionEvent.ACTION_DOWN || event.action==MotionEvent.ACTION_MOVE)) {
            parent.requestDisallowInterceptTouchEvent(true)
            selected = layout.points.indices.minBy { hypot(layout.points[it].first-event.x, (layout.points[it].second-event.y)/3) }
            onSelect(plot.samples[selected])
            invalidate()
        }
        return true
    }
}

fun LinearLayout.chart(plot: Plot, onSelect: (Sample) -> Unit) {
    addView(ChartView(context,plot,onSelect), LinearLayout.LayoutParams(-1,context.dp(230)))
}
