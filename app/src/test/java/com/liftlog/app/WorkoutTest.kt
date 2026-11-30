package com.liftlog.app


import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.graphics.Color
import android.net.Uri
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.liftlog.app.widget.GraphWidget
import com.liftlog.app.widget.WeightWidget
import com.liftlog.app.widget.WorkoutWidget
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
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
    private val app get() = RuntimeEnvironment.getApplication()
    private val journal get() = Journal.get(app)
    /** The date the journal believes it is, so tests can move through the calendar. */
    private var now = 20000L

    @Before fun clock() { journal.today = { now } }

    /** The journal is a process-wide singleton, so drop it between tests. */
    @After fun reset() {
        val field = Journal::class.java.getDeclaredField("instance").apply { isAccessible = true }
        (field.get(null) as Journal?)?.close()
        field.set(null,null)
    }

    private fun moves(count: Int) = journal.library().take(count).map { it.id }
    private fun routine(name: String, vararg moves: Long) =
        journal.saveRoutine(null,name,moves.map { PlanItem(it,listOf(10)) })
    /** Logs the first set of every exercise in the running workout and finishes it. */
    private fun logAndFinish(id: Long, kg: Double = 50.0) {
        journal.rows(id).distinctBy { it.move }.forEach { journal.update(it.id,kg,10,true) }
        journal.finish(id)
    }
    private fun complete(routine: Long, makeUpFor: Long? = null) = logAndFinish(journal.startRoutine(routine,makeUpFor))
    private fun state(date: Long) = journal.days(date,date).single().state
    private fun tap(path: String) = WorkoutWidget().onReceive(app,Intent("com.liftlog.app.LOG_SET").setData(Uri.parse("liftlog://$path")))

    @Test fun latestLoggedSetsFollowExerciseAcrossRoutinesAndWidgetTapsTargetOneSet() {
        assertTrue(journal.library().size>=700)
        val move=moves(1).first()
        val day=journal.saveRoutine(null,"Day A",listOf(PlanItem(move,listOf(10,10,10))))
        val first=journal.startRoutine(day)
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
        fun press(action:String) = tap("set/"+second+"/"+recalled.first().id+"/"+action)
        press("heavier");press("more");press("log");press("log")
        assertEquals(1,journal.rows(second).count { it.done })
        assertEquals(32.5+5/UnitMode.LB.factor,journal.rows(second).first().kg,0.000001)
        assertEquals(11,journal.rows(second).first().reps)
        journal.close()
        assertEquals(second,journal.active()!!.id)
        journal.finish(second)
        val repeated=journal.start("Again",listOf(move))
        assertEquals(listOf(11),journal.rows(repeated).map { it.previousReps })
    }

    @Test fun defaultsPrefillFreestyleAndRoutineTargetsOverrideHistory() {
        val move=moves(1).first()
        val first=journal.start("Freestyle",listOf(move))
        assertEquals(listOf(10,10,10),journal.rows(first).map { it.reps })
        journal.discard(first)
        journal.defaultSets=4; journal.defaultReps=6
        val second=journal.start("Freestyle",listOf(move))
        assertEquals(listOf(6,6,6,6),journal.rows(second).map { it.reps })
        journal.update(journal.rows(second)[0].id,50.0,5,true)
        journal.finish(second)

        val routine=journal.saveRoutine(null,"Pyramid",listOf(PlanItem(move,listOf(12,10,8))))
        assertEquals(listOf(12,10,8),journal.plan(routine).single().reps)
        val third=journal.startRoutine(routine)
        val rows=journal.rows(third)
        assertEquals(listOf(12,10,8),rows.map { it.reps })
        assertEquals(listOf(50.0,50.0,50.0),rows.map { it.kg })
        assertEquals(listOf(5,null,null),rows.map { it.previousReps })
    }

    @Test fun weightCarriesDownAndLockedSetsDoNotChange() {
        val move=moves(1).first()
        val id=journal.start("Freestyle",listOf(move))
        fun sets()=journal.rows(id)
        val first=sets()[0].id
        journal.setWeight(first,40.0,journal.followers(first))
        assertEquals(listOf(40.0,40.0,40.0),sets().map { it.kg })
        journal.setDone(first,true)
        journal.setWeight(first,99.0); journal.setReps(first,1)
        assertEquals(40.0,sets()[0].kg,0.0); assertEquals(10,sets()[0].reps)
        val second=sets()[1].id
        journal.setWeight(second,45.0,journal.followers(second))
        assertEquals(listOf(40.0,45.0,45.0),sets().map { it.kg })
        journal.setDone(first,false); journal.setReps(first,8)
        assertEquals(8,sets()[0].reps)
    }

    @Test fun setsAndExercisesCanBeRemovedForOneWorkout() {
        val move=moves(1).first()
        val plan=routine("Day",move)
        journal.discard(journal.startRoutine(plan))
        val id=journal.start("Freestyle",listOf(move))
        journal.setDone(journal.rows(id)[2].id,true)
        assertTrue(journal.removeSet(id,move))
        assertEquals(listOf(1,2),journal.rows(id).map { it.number })
        assertTrue(journal.rows(id).last().done)
        assertTrue(journal.removeSet(id,move))
        assertFalse(journal.removeSet(id,move))
        journal.removeMove(id,move)
        assertTrue(journal.rows(id).isEmpty())
        assertEquals(listOf(move),journal.plan(plan).map { it.move })
    }

    @Test fun aCycleFollowsTheCalendarAndRecordsEachDay() {
        val (a,b)=moves(2)
        val push=routine("Push",a); val pull=routine("Pull",b)
        journal.saveCycle(null,"Split",now,listOf(listOf(push,pull),listOf(),listOf(pull)))
        val start=now
        assertEquals(DayState.PENDING,state(start))
        complete(push)
        assertEquals(DayState.PARTIAL,state(start))
        assertEquals(listOf(push),journal.days(start,start).single().done)
        complete(pull)
        assertEquals(DayState.DONE,state(start))
        now++
        assertEquals(DayState.REST,state(now))
        now++
        assertEquals(DayState.PENDING,state(now))
        now+=3
        // Day 3 passed untouched, and the days the app was closed are filled in.
        assertEquals(listOf(DayState.DONE,DayState.REST,DayState.MISSED,DayState.MISSED,DayState.REST,DayState.PENDING),
            journal.days(start,now).map { it.state })
    }

    @Test fun droppingAnExerciseHalvesTheDayButAddingOneDoesNot() {
        val (a,b,extra)=moves(3)
        val push=routine("Push",a,b)
        journal.saveCycle(null,"Daily",now,listOf(listOf(push)))
        val dropped=journal.startRoutine(push)
        journal.removeMove(dropped,b); journal.addMove(dropped,extra); logAndFinish(dropped)
        assertEquals(DayState.REDUCED,state(now))
        now++
        val added=journal.startRoutine(push)
        journal.addMove(added,extra); logAndFinish(added)
        assertEquals(DayState.DONE,state(now))
        now++
        // Leaving a planned exercise unlogged counts the same as removing it.
        val skipped=journal.startRoutine(push)
        journal.setDone(journal.rows(skipped).first().id,true); journal.finish(skipped)
        assertEquals(DayState.REDUCED,state(now))
    }

    @Test fun aRestDayCanMakeUpAMissedWorkout() {
        val push=routine("Push",moves(1).first())
        journal.saveCycle(null,"Alternate",now,listOf(listOf(push),listOf()))
        val missed=now
        journal.sync()
        assertTrue(journal.owed().isEmpty())
        now++
        assertEquals(listOf(Owed(missed,push)),journal.owed())
        complete(push,missed)
        assertEquals(DayState.RECOVERED,state(missed))
        assertEquals(DayState.MAKEUP,state(now))
        assertTrue(journal.owed().isEmpty())
    }

    @Test fun changingTheScheduleKeepsThePast() {
        val (a,b)=moves(2)
        val push=routine("Push",a); val pull=routine("Pull",b)
        val first=journal.saveCycle(null,"One",now,listOf(listOf(push)))
        val start=now
        now+=2
        val other=journal.saveCycle(null,"Two",now,listOf(listOf(pull),listOf()))
        journal.useCycle(other)
        assertEquals(listOf(listOf(push),listOf(push),listOf(pull)),journal.days(start,now).map { it.routines })
        journal.deleteCycle(other)
        assertEquals(first,journal.activeCycle()!!.id)
        assertEquals(listOf(push),journal.todayRecord().routines)
        journal.saveCycle(first,"One",now+5,listOf(listOf(push)))
        assertEquals(DayState.NONE,journal.todayRecord().state)
        now+=5
        assertEquals(DayState.PENDING,journal.todayRecord().state)
    }

    @Test fun oneRepMaxUsesTheTable() {
        listOf(Triple(75.0,10,100.00),Triple(100.0,5,112.36),Triple(60.0,8,74.07),Triple(40.0,20,66.67),
            Triple(40.0,30,80.00),Triple(40.0,40,80.00)).forEach { (kg,reps,expected) ->
            assertEquals(expected,oneRepMax(kg,reps)!!,0.005)
        }
        assertNull(oneRepMax(0.0,5)); assertNull(oneRepMax(40.0,0)); assertNull(oneRepMax(-1.0,5))
        val move=moves(1).first()
        val id=journal.start("Freestyle",listOf(move))
        journal.addSet(id,move)
        listOf(40.0 to 12,50.0 to 8,55.0 to 5,60.0 to 3).forEachIndexed { i,(kg,reps) -> journal.update(journal.rows(id)[i].id,kg,reps,true) }
        journal.finish(id)
        assertEquals(63.83,journal.samples(Kind.ORM,move).single().value,0.005)
    }

    @Test fun graphsCoverExercisesRoutinesCyclesAndBodyWeight() {
        val (a,b)=moves(2)
        val push=routine("Push",a)
        val cycle=journal.saveCycle(null,"Two days",now,listOf(listOf(push),listOf(push)))
        listOf(50.0,55.0,60.0).forEach { kg -> logAndFinish(journal.startRoutine(push),kg); now++ }
        // A freestyle workout counts for the exercise but not for the routine or cycle.
        logAndFinish(journal.start("Freestyle",listOf(a,b)),100.0)
        assertEquals(listOf(50.0,55.0,60.0,100.0),journal.samples(Kind.TOP,a).map { it.value })
        assertEquals(listOf(500.0,550.0,600.0),journal.samples(Kind.ROUTINE,push).map { it.value })
        assertEquals(listOf(1050.0,600.0),journal.samples(Kind.CYCLE,cycle).map { it.value })
        assertEquals(listOf(a),journal.routineMoves())
        journal.logBodyWeight(80.0,startOf(now-200)); journal.logBodyWeight(79.5,startOf(now))
        assertEquals(1,journal.plot(GraphSpec(Kind.BODY,range=Range.M3)).samples.size)
        assertEquals(2,journal.plot(GraphSpec(Kind.BODY,range=Range.ALL)).samples.size)
        assertEquals(listOf(80.0),journal.plot(GraphSpec(Kind.BODY,range=Range.CUSTOM,from=now-201,to=now-199)).samples.map { it.value })
        val spec=GraphSpec(Kind.ORM,a,Range.Y1,join=false,fit=true)
        assertEquals(spec,GraphSpec.decode(spec.encode()))
        journal.deleteBodyWeight(journal.bodyWeights().first().id)
        assertEquals(listOf(79.5),journal.bodyWeights().map { it.value() })
        assertThrows(IllegalArgumentException::class.java) { journal.logBodyWeight(0.0) }
    }
    private fun BodyWeight.value() = kg

    @Test fun bestFitIsALineThenACurve() {
        assertNull(bestFit(listOf(1.0),listOf(2.0)))
        val line=bestFit(listOf(0.0,1.0,2.0),listOf(1.0,3.0,5.0))!!
        assertEquals(7.0,line(3.0),1e-9)
        val xs=listOf(1.7e12,1.7001e12,1.7002e12,1.7003e12,1.7004e12)
        val ys=listOf(4.0,1.0,0.0,1.0,4.0)
        val curve=bestFit(xs,ys)!!
        xs.indices.forEach { assertEquals(ys[it],curve(xs[it]),1e-6) }
    }

    @Test fun everyThemeIsReadable() {
        assertTrue(Theme.entries.size>=10)
        Theme.entries.forEach { theme ->
            val a=Color.luminance(theme.ground)+0.05f; val b=Color.luminance(theme.accent)+0.05f
            assertTrue(theme.label,maxOf(a,b)/minOf(a,b)>=4.5f)
        }
    }

    private fun shown(): Map<String,String> {
        val view=WorkoutWidget.build(app).apply(app,FrameLayout(app))
        return listOf("exercise" to R.id.widget_exercise,"detail" to R.id.widget_previous,"primary" to R.id.widget_complete,
            "position" to R.id.widget_position,"option" to R.id.widget_option1,"remove" to R.id.widget_remove,
            "logged" to R.id.widget_logged).associate { (name,id) ->
            val text=view.findViewById<TextView>(id)
            name to if(text.visibility==View.VISIBLE) text.text.toString() else ""
        }
    }

    @Test fun theLoggingWidgetStartsMovesAndRemoves() {
        val (a,b)=moves(2)
        val push=journal.saveRoutine(null,"Push",listOf(PlanItem(a,listOf(10)),PlanItem(b,listOf(8,8))))
        journal.saveCycle(null,"Daily",now,listOf(listOf(push)))
        assertEquals("Start Push",shown()["option"])
        tap("do/start/$push")
        val id=journal.active()!!.id
        assertEquals("1/2",shown()["position"])
        tap("do/next/$id")
        assertEquals("2/2",shown()["position"])
        tap("do/prev/$id")
        // Logging the only set stays on the exercise and lists what was logged.
        assertEquals("Logged sets appear here",shown()["logged"])
        tap("set/$id/${journal.rows(id).first().id}/log")
        assertEquals("1/2",shown()["position"])
        assertEquals("✓ 1:  0 kg × 10",shown()["logged"])
        assertEquals("Next exercise ›",shown()["primary"])
        tap("do/next/$id")
        assertEquals("2/2",shown()["position"])
        assertEquals("Set 1 of 2",shown()["detail"])
        tap("do/remove/$id/$b")
        assertEquals("Confirm",shown()["remove"])
        assertEquals(3,journal.rows(id).size)
        tap("do/remove/$id/$b")
        assertEquals(1,journal.rows(id).size)
        tap("do/finish/$id")
        assertNotNull(journal.active())
        tap("do/finish/$id")
        assertNull(journal.active())
        assertEquals(DayState.REDUCED,state(now))
        assertEquals("Done for today",shown()["exercise"])
    }

    private fun createVersion1(db: SQLiteDatabase) {
        listOf("CREATE TABLE movement(id INTEGER PRIMARY KEY,name TEXT NOT NULL UNIQUE COLLATE NOCASE,muscle TEXT,gear TEXT)",
            "CREATE TABLE routine(id INTEGER PRIMARY KEY,name TEXT NOT NULL)",
            "CREATE TABLE plan(routine INTEGER REFERENCES routine ON DELETE CASCADE,move INTEGER REFERENCES movement,position INTEGER,PRIMARY KEY(routine,move))",
            "CREATE TABLE session(id INTEGER PRIMARY KEY,name TEXT,started INTEGER,finished INTEGER)",
            "CREATE UNIQUE INDEX one_live ON session((1)) WHERE finished IS NULL",
            "CREATE TABLE sets(id INTEGER PRIMARY KEY AUTOINCREMENT,session INTEGER REFERENCES session ON DELETE CASCADE,move INTEGER REFERENCES movement,number INTEGER,kg REAL,reps INTEGER,done INTEGER DEFAULT 0,prevKg REAL,prevReps INTEGER,UNIQUE(session,move,number))",
            "INSERT INTO movement VALUES(1,'Squat','quadriceps','barbell')",
            "INSERT INTO routine VALUES(1,'Legs')",
            "INSERT INTO plan VALUES(1,1,0)",
            "INSERT INTO session VALUES(1,'Legs',1,2)",
            "INSERT INTO sets(session,move,number,kg,reps,done) VALUES(1,1,1,100,5,1)").forEach(db::execSQL)
    }
    /** Replaces the journal with a database written by an earlier version. */
    private fun upgradeFrom(version: Int, extra: List<String> = emptyList()): Journal {
        reset()
        val path=app.getDatabasePath("journal.db").apply { parentFile!!.mkdirs(); delete() }
        SQLiteDatabase.openOrCreateDatabase(path,null).use { db -> createVersion1(db); extra.forEach(db::execSQL); db.version=version }
        return journal.also { it.today = { now } }
    }

    @Test fun upgradingTheFirstDatabaseKeepsItsData() {
        val upgraded=upgradeFrom(1)
        assertEquals(listOf("Legs"),upgraded.routines().map { it.name })
        assertEquals(listOf(10,10,10),upgraded.plan(1).single().reps)
        assertEquals(listOf(500.0),upgraded.samples(Kind.VOLUME,1).map { it.value })
        assertEquals(1,upgraded.samples(Kind.ROUTINE,1).size)
        upgraded.saveCycle(null,"Week",now,listOf(listOf(1L),listOf()))
        val id=upgraded.startRoutine(1)
        assertEquals(listOf(100.0,100.0,100.0),upgraded.rows(id).map { it.kg })
    }

    @Test fun upgradingCyclesKeepsTheDayThatWasNext() {
        val upgraded=upgradeFrom(2,listOf(
            "ALTER TABLE plan ADD COLUMN reps TEXT NOT NULL DEFAULT '10,10,10'",
            "ALTER TABLE session ADD COLUMN cycle INTEGER","ALTER TABLE session ADD COLUMN cycleDay INTEGER",
            "CREATE TABLE cycle(id INTEGER PRIMARY KEY,name TEXT NOT NULL,position INTEGER NOT NULL DEFAULT 0,active INTEGER NOT NULL DEFAULT 0)",
            "CREATE TABLE cycle_day(cycle INTEGER REFERENCES cycle ON DELETE CASCADE,day INTEGER,routine INTEGER REFERENCES routine ON DELETE SET NULL,PRIMARY KEY(cycle,day))",
            "CREATE TABLE body(id INTEGER PRIMARY KEY,at INTEGER NOT NULL,kg REAL NOT NULL)",
            "INSERT INTO cycle VALUES(1,'Split',2,1)",
            "INSERT INTO cycle_day VALUES(1,0,NULL)","INSERT INTO cycle_day VALUES(1,1,NULL)","INSERT INTO cycle_day VALUES(1,2,1)",
            "INSERT INTO session(id,name,started) VALUES(2,'Legs',3)"))
        val cycle=upgraded.activeCycle()!!
        assertEquals(listOf(listOf(),listOf(),listOf(1L)),cycle.days)
        assertEquals(2,cycle.dayIndex(now))
        assertEquals(DayState.PENDING,upgraded.todayRecord().state)
        assertEquals(1L,upgraded.active()!!.routine)
    }

    @Test fun punctualityShowsOnlyTheCurrentPassOfTheCycle() {
        assertTrue(journal.cyclePass().isEmpty())
        val a=routine("A",moves(1)[0])
        journal.saveCycle(null,"Split",now,listOf(listOf(a),emptyList(),listOf(a)))
        complete(a)
        assertEquals(listOf(now,now+1,now+2),journal.cyclePass().map { it.date })
        assertEquals(listOf(DayState.DONE,DayState.NONE,DayState.NONE),journal.cyclePass().map { it.state })
        // Days still to come carry what is planned.
        assertEquals(listOf(listOf(a),emptyList(),listOf(a)),journal.cyclePass().map { it.routines })
        now+=3
        assertEquals(listOf(now,now+1,now+2),journal.cyclePass().map { it.date })
        assertEquals(DayState.PENDING,journal.cyclePass().first().state)
    }

    @Test fun aGraphWidgetHoldsAStackAndTurnsThroughIt() {
        val first=GraphSpec(Kind.BODY)
        val second=GraphSpec(Kind.BODY,range=Range.ALL,fit=true)
        // A widget saved by the earlier version holds a single graph.
        app.getSharedPreferences("graph_widgets",0).edit().putString("7",first.encode()).apply()
        assertEquals(listOf(first),GraphWidget.load(app,7))
        GraphWidget.add(app,7,second)
        GraphWidget.add(app,7,second)
        assertEquals(listOf(first,second),GraphWidget.load(app,7))
        assertEquals(1,GraphWidget.page(app,7))
        fun turn(step: Int) = GraphWidget().onReceive(app,Intent(GraphWidget.TURN).setData(Uri.parse("liftlog://graph/7/$step")))
        turn(1)
        assertEquals(0,GraphWidget.page(app,7))
        turn(-1)
        assertEquals(1,GraphWidget.page(app,7))
        val view=GraphWidget.build(app,7).apply(app,FrameLayout(app))
        assertEquals("2/2",view.findViewById<TextView>(R.id.widget_position).text.toString())
    }

    @Test fun theWeightWidgetAdjustsLogsOnceAndUndoes() {
        now=java.time.LocalDate.now().toEpochDay()
        journal.logBodyWeight(80.0,System.currentTimeMillis()-86_400_000L*3)
        fun press(path: String) = WeightWidget().onReceive(app,Intent(WeightWidget.ACTION).setData(Uri.parse("liftlog://weight/$path")))
        press("step/-10"); press("step/1"); press("step/1")
        assertEquals(79.2,WeightWidget.value(app,journal),0.000001)
        assertEquals(1,journal.bodyWeights().size)
        press("log"); press("log")
        assertEquals(listOf(80.0,79.2),journal.bodyWeights().map { it.kg })
        val view=WeightWidget.build(app).apply(app,FrameLayout(app))
        assertEquals("79.2 kg",view.findViewById<TextView>(R.id.widget_weight).text.toString())
        assertEquals(View.VISIBLE,view.findViewById<View>(R.id.widget_undo).visibility)
        press("undo/"+journal.bodyWeights().last().id)
        assertEquals(listOf(80.0),journal.bodyWeights().map { it.kg })
        // A reading entered in the app replaces an unlogged adjustment.
        press("step/10")
        journal.logBodyWeight(78.0)
        assertEquals(78.0,WeightWidget.value(app,journal),0.000001)
        // In pounds the step is a tenth of a pound.
        journal.unit=UnitMode.LB
        press("step/1")
        assertEquals(172.1,WeightWidget.value(app,journal)*UnitMode.LB.factor,0.000001)
    }

    @Test fun tickingAGraphOptionRefreshesTheScreenInPlace() {
        journal.logBodyWeight(80.0)
        val open=Intent(app,MainActivity::class.java).setAction(MainActivity.OPEN_GRAPH)
            .putExtra(MainActivity.SPEC,GraphSpec(Kind.BODY).encode())
        val activity=org.robolectric.Robolectric.buildActivity(MainActivity::class.java,open).setup().get()
        fun all(view: View): List<View> = listOf(view) +
            if(view is android.view.ViewGroup) (0 until view.childCount).flatMap { all(view.getChildAt(it)) } else emptyList()
        fun content() = all(activity.findViewById(android.R.id.content))
        fun scroll() = content().filterIsInstance<android.widget.ScrollView>().single()
        fun box() = content().filterIsInstance<android.widget.CheckBox>().first { it.text=="Best fit curve" }
        val before=scroll()
        box().performClick()
        assertTrue(box().isChecked)
        // The same window stays up, so nothing flashes or scrolls back to the top.
        assertSame(before,scroll())
        box().performClick()
        assertFalse(box().isChecked)
        assertSame(before,scroll())
    }

    @Test fun loggedSetsStayReadableWhenThereAreMany() {
        val sets=(1..7).map { SetRow(it.toLong(),1,"Squat",it,60.0,8,true,null,null) }
        fun list(count: Int, lines: Int) = WorkoutWidget.loggedList(sets.take(count),UnitMode.KG,lines).split("\n")
        assertEquals(3,list(3,3).size)
        assertEquals(2,list(4,3).size)
        val crowded=list(7,3)
        // The last two lines hold sets 5 to 7.
        assertEquals("+4 earlier",crowded.first())
        assertTrue(crowded.last().startsWith("✓ 7:"))
    }

    @Test fun eachUnitKeepsItsOwnWeightStep() {
        assertEquals(2.5,journal.weightStep(UnitMode.KG),0.0)
        assertEquals(5.0,journal.weightStep(UnitMode.LB),0.0)
        journal.setWeightStep(UnitMode.KG,1.25)
        journal.setWeightStep(UnitMode.LB,2.5)
        val id=journal.start("Freestyle",moves(1))
        val set=journal.rows(id).first().id
        journal.widgetAction(id,set,"heavier")
        assertEquals(1.25,journal.row(set)!!.kg,0.000001)
        journal.unit=UnitMode.LB
        journal.widgetAction(id,set,"heavier")
        assertEquals(1.25+2.5/UnitMode.LB.factor,journal.row(set)!!.kg,0.000001)
    }

    @Test fun changingTheUnitRefreshesSettingsInPlace() {
        val activity=org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup().get()
        fun all(view: View): List<View> = listOf(view) +
            if(view is android.view.ViewGroup) (0 until view.childCount).flatMap { all(view.getChildAt(it)) } else emptyList()
        fun content() = all(activity.findViewById(android.R.id.content))
        fun press(title: String) = content().filterIsInstance<android.widget.Button>().first { it.text.toString()==title }.performClick()
        press("Settings")
        val before=content().filterIsInstance<android.widget.ScrollView>().single()
        press("lb")
        assertEquals(UnitMode.LB,journal.unit)
        assertSame(before,content().filterIsInstance<android.widget.ScrollView>().single())
    }
}
