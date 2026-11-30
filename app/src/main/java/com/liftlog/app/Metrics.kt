package com.liftlog.app

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Share of a one-rep max (in percent) that 1 to 30 repetitions represent. See "1 rep max logic.md". */
private val PERCENT = intArrayOf(100,97,94,92,89,86,83,81,78,75,73,71,70,68,67,65,64,63,61,60,59,58,57,56,55,54,53,52,51,50)

/** Estimated one-rep max of a single set, or null when the set cannot produce an estimate. */
fun oneRepMax(weight: Double, reps: Int): Double? =
    if(!weight.isFinite() || weight<=0 || reps<=0) null
    else weight / (PERCENT[minOf(reps,PERCENT.size)-1] / 100.0)

fun dateOf(millis: Long): Long = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
fun startOf(day: Long): Long = LocalDate.ofEpochDay(day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

/**
 * Least-squares polynomial through the points, returned as a function of x. A straight line is
 * used for two or three distinct x values and a quadratic curve from four. Null below two.
 */
fun bestFit(xs: List<Double>, ys: List<Double>): ((Double) -> Double)? {
    val distinct = xs.distinct().size
    if(distinct<2) return null
    val terms = if(distinct<4) 2 else 3
    // Centre and scale x so the sums stay well conditioned with timestamps.
    val middle = xs.average()
    val scale = (xs.max()-xs.min())/2
    val u = xs.map { (it-middle)/scale }
    val a = Array(terms) { row -> DoubleArray(terms+1) { column ->
        if(column<terms) u.sumOf { Math.pow(it,(row+column).toDouble()) }
        else u.indices.sumOf { Math.pow(u[it],row.toDouble())*ys[it] }
    } }
    for(pivot in 0 until terms) {
        val best = (pivot until terms).maxBy { kotlin.math.abs(a[it][pivot]) }
        a[pivot] = a[best].also { a[best] = a[pivot] }
        for(row in 0 until terms) if(row!=pivot) {
            val factor = a[row][pivot]/a[pivot][pivot]
            for(column in pivot..terms) a[row][column] -= factor*a[pivot][column]
        }
    }
    val c = DoubleArray(terms) { a[it][terms]/a[it][it] }
    return { x -> val t = (x-middle)/scale; c.indices.sumOf { c[it]*Math.pow(t,it.toDouble()) } }
}

enum class Kind { BODY, CYCLE, ROUTINE, VOLUME, TOP, ORM, REPS }
enum class Range(val label: String, val months: Long?) {
    M3("3M",3), M6("6M",6), Y1("1Y",12), ALL("All",null), CUSTOM("Custom",null)
}

/** Everything needed to show one graph, in the app or on the home screen. [id] is a routine, cycle or exercise. */
data class GraphSpec(val kind: Kind, val id: Long = 0, val range: Range = Range.M3, val from: Long = 0, val to: Long = 0,
                     val join: Boolean = true, val fit: Boolean = false) {
    fun encode() = listOf(kind.name,id,range.name,from,to,join,fit).joinToString(";")
    /** First and last day shown; null for all time. */
    fun days(today: Long): LongRange? = when {
        range==Range.CUSTOM -> from..to
        range.months!=null -> LocalDate.ofEpochDay(today).minusMonths(range.months).toEpochDay()..today
        else -> null
    }
    companion object {
        fun decode(text: String): GraphSpec? = runCatching {
            val p = text.split(';')
            GraphSpec(Kind.valueOf(p[0]),p[1].toLong(),Range.valueOf(p[2]),p[3].toLong(),p[4].toLong(),p[5].toBoolean(),p[6].toBoolean())
        }.getOrNull()
    }
}

/** One dot on a graph. [value] is in kilograms for weights and volumes. */
data class Sample(val at: Long, val value: Double)
