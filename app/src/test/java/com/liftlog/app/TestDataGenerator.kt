package com.liftlog.app

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Writes made-up databases covering about a month, ending today, to app/build/testdata.
 * `testdata/load.ps1` runs this and puts one on a device. It logs through [Journal] itself,
 * so the data follows the same rules as the app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class TestDataGenerator {
    private val app get() = RuntimeEnvironment.getApplication()
    private val journal get() = Journal.get(app)
    private val realToday = LocalDate.now().toEpochDay()
    private var now = realToday

    /** Starting weight in kg and the gain per pass through the cycle. Zero means bodyweight. */
    private val loads = mapOf(
        "Barbell Bench Press - Medium Grip" to (60.0 to 2.5),
        "Dumbbell Shoulder Press" to (18.0 to 1.0),
        "Side Lateral Raise" to (8.0 to 0.5),
        "Triceps Pushdown" to (25.0 to 1.25),
        "Pullups" to (0.0 to 0.0),
        "Bent Over Barbell Row" to (50.0 to 2.5),
        "Wide-Grip Lat Pulldown" to (45.0 to 2.5),
        "Barbell Curl" to (25.0 to 1.25),
        "Hanging Leg Raise" to (0.0 to 0.0),
        "Crunches" to (0.0 to 0.0),
        "Cable Crunch" to (30.0 to 2.5),
        "Barbell Squat" to (80.0 to 5.0),
        "Romanian Deadlift" to (70.0 to 2.5),
        "Leg Press" to (120.0 to 7.5),
        "Standing Calf Raises" to (60.0 to 2.5),
        "Hammer Curls" to (12.0 to 1.0),
        "Landmine Press" to (20.0 to 2.5),
    )
    private val ids = mutableMapOf<String,Long>()
    private fun move(name: String) = ids.getOrPut(name) {
        journal.library().find { it.name==name }?.id ?: journal.custom(name)
    }
    private fun routine(name: String, vararg exercises: Pair<String,List<Int>>) =
        journal.saveRoutine(null,name,exercises.map { PlanItem(move(it.first),it.second) })
    private fun sets(count: Int, reps: Int) = List(count) { reps }
    private fun millis(date: Long, hour: Int, minute: Int = 0) = LocalDate.ofEpochDay(date)
        .atTime(LocalTime.of(hour,minute)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Ticks every set of the running workout, finishes it and moves it to its date. */
    private fun log(session: Long, day: Int, hour: Int = 17) {
        val pass = day/4
        journal.rows(session).forEach { set ->
            val (base,gain) = loads.getValue(set.name)
            // The fifth pass is a lighter week, so graphs are not a straight line.
            val kg = if(base==0.0) 0.0 else base + gain*(if(pass==4) pass-2 else pass)
            val wobble = (day + set.number*3 + set.move.toInt()) % 5
            val extra = if(base==0.0) pass/2 else 0
            val reps = set.reps + extra + when(wobble) { 0 -> -1; 1 -> 1; else -> 0 }
            journal.update(set.id,kg,reps.coerceAtLeast(1),true)
        }
        journal.finish(session)
        journal.writableDatabase.execSQL("UPDATE session SET started=?,finished=? WHERE id=?",
            arrayOf(millis(now,hour),millis(now,hour+1,5),session))
    }

    /**
     * Builds history from day 0 up to, not including, today, which is day [todayIndex].
     * Day 0 is Push, then Pull + Core, Legs and rest, repeating.
     */
    private fun build(todayIndex: Int) {
        val first = realToday-todayIndex
        now = first
        journal.today = { now }
        val push = routine("Push",
            "Barbell Bench Press - Medium Grip" to listOf(8,8,8,6), "Dumbbell Shoulder Press" to sets(3,10),
            "Side Lateral Raise" to sets(3,15), "Triceps Pushdown" to sets(3,12))
        val pull = routine("Pull",
            "Pullups" to sets(3,6), "Bent Over Barbell Row" to sets(4,8),
            "Wide-Grip Lat Pulldown" to sets(3,10), "Barbell Curl" to sets(3,12))
        val core = routine("Core",
            "Hanging Leg Raise" to sets(3,10), "Crunches" to sets(3,20), "Cable Crunch" to sets(3,12))
        val legs = routine("Legs",
            "Barbell Squat" to listOf(8,6,5,5), "Romanian Deadlift" to sets(3,8),
            "Leg Press" to sets(3,12), "Standing Calf Raises" to sets(4,15))
        val arms = routine("Arms",
            "Barbell Curl" to sets(3,10), "Hammer Curls" to sets(3,12),
            "Triceps Pushdown" to sets(3,12), "Landmine Press" to sets(3,10))
        val plan = listOf(listOf(push), listOf(pull,core), listOf(legs), emptyList())
        journal.saveCycle(null,"Push Pull Legs",first,plan)
        // A second, inactive cycle to try switching between.
        journal.saveCycle(null,"Upper Lower",first,listOf(listOf(push),listOf(legs),emptyList(),listOf(pull,arms),emptyList()))

        for(day in 0 until todayIndex) {
            now = first+day
            journal.sync()
            if(day%2==0) journal.logBodyWeight(82.4 - day*0.07 + listOf(0.0,0.4,-0.3,0.2,-0.1)[day/2%5], millis(now,7))
            val due = plan[day%4]
            when(day) {
                5 -> log(journal.startRoutine(pull),day)                       // Partial: Core skipped
                8 -> {}                                                        // Missed, made up on day 11
                10 -> {                                                        // An exercise dropped
                    val id = journal.startRoutine(legs)
                    journal.removeMove(id,move("Leg Press"))
                    log(id,day)
                }
                11 -> log(journal.startRoutine(push,first+8),day)              // Make-up on a rest day
                14 -> {}                                                       // Missed, too old to make up
                17 -> due.forEachIndexed { i,r ->                              // An exercise added
                    val id = journal.startRoutine(r)
                    if(r==pull) journal.addMove(id,move("Hammer Curls"))
                    log(id,day,15+i*2)
                }
                19 -> log(journal.start("Freestyle",listOf(move("Barbell Squat"),move("Landmine Press"))),day) // Empty workout
                22 -> {}                                                       // Missed, can be made up
                25 -> log(journal.startRoutine(pull),day)                      // Partial, Core can be made up
                // Arms is in no day of this cycle, so on a rest day it leaves the circle grey.
                else -> if(due.isEmpty()) log(journal.startRoutine(arms),day,11)
                    else due.forEachIndexed { i,r -> log(journal.startRoutine(r),day,15+i*2) }
            }
        }
        now = realToday
        journal.sync()
    }

    private fun save(name: String) {
        assertNull(journal.active())
        val source = app.getDatabasePath("journal.db")
        journal.close()
        val target = File("build/testdata/$name.db")
        target.parentFile!!.mkdirs()
        source.copyTo(target,overwrite=true)
    }

    private fun checkGraphs() {
        assertTrue(journal.samples(Kind.BODY,0).size>=10)
        assertTrue(journal.samples(Kind.CYCLE,journal.activeCycle()!!.id).size>=7)
        journal.routines().forEach { assertTrue(it.name,journal.samples(Kind.ROUTINE,it.id).size>=4) }
        journal.routineMoves().forEach { assertTrue("move $it",journal.samples(Kind.VOLUME,it).size>=4) }
    }

    /** Today has two routines waiting. */
    @Test fun trainingDay() {
        build(29)
        val days = journal.days(realToday-29,realToday)
        assertEquals(DayState.entries.toSet()-DayState.NONE, days.map { it.state }.toSet())
        assertEquals(DayState.PENDING,days.last().state)
        assertEquals(2,days.last().routines.size)
        checkGraphs()
        save("training-day")
    }

    /** Today is a rest day with missed workouts that can still be made up. */
    @Test fun restDay() {
        build(31)
        assertEquals(DayState.REST,journal.todayRecord().state)
        assertTrue(journal.owed().size>=2)
        checkGraphs()
        save("rest-day")
    }

    /** The journal is a process-wide singleton, so drop it between tests. */
    @After fun reset() {
        val field = Journal::class.java.getDeclaredField("instance").apply { isAccessible = true }
        (field.get(null) as Journal?)?.close()
        field.set(null,null)
    }
}
