package com.liftlog.app


import android.content.Intent
import android.net.Uri
import com.liftlog.app.widget.WorkoutWidget
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class WorkoutTest {
    @Test fun latestLoggedSetsFollowExerciseAcrossRoutinesAndWidgetTapsTargetOneSet() {
        val app=RuntimeEnvironment.getApplication()
        val journal=Journal.get(app)
        assertTrue(journal.library().size>=700)
        val move=journal.library().first().id
        journal.saveRoutine(null,"Day A",listOf(move))
        val a=journal.routines().first()
        val first=journal.start(a.name,journal.plan(a.id))
        val initial=journal.rows(first)
        journal.update(initial[0].id,32.5,10,true)
        journal.update(initial[1].id,35.0,7,true)
        journal.finish(first)
        assertEquals(2,journal.rows(first).size)

        val second=journal.start("Day B",emptyList())
        journal.addMove(second,move)
        val recalled=journal.rows(second)
        assertEquals(listOf(10,7),recalled.map { it.reps })
        assertEquals(listOf(32.5,35.0),recalled.map { it.previousKg })
        assertTrue(recalled.none { it.done })
        journal.unit=UnitMode.LB
        fun tap(action:String) {
            WorkoutWidget().onReceive(app,Intent("com.liftlog.app.LOG_SET").setData(
                Uri.parse("liftlog://set/"+second+"/"+recalled.first().id+"/"+action)))
        }
        tap("heavier");tap("more");tap("log");tap("log")
        assertEquals(1,journal.rows(second).count { it.done })
        assertEquals(32.5+5/UnitMode.LB.factor,journal.rows(second).first().kg,0.000001)
        assertEquals(11,journal.rows(second).first().reps)
        journal.close()
        assertEquals(second,journal.active()!!.id)
        journal.finish(second)
        val repeated=journal.start(a.name,journal.plan(a.id))
        assertEquals(listOf(11),journal.rows(repeated).map { it.previousReps })
    }
}
