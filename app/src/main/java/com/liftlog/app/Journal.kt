package com.liftlog.app

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToLong

data class Move(val id: Long, val name: String, val muscle: String, val gear: String)
data class Entry(val id: Long, val name: String)
/** One exercise in a routine; the list holds the target reps of each set. */
data class PlanItem(val move: Long, val reps: List<Int>)
data class SetRow(val id: Long, val move: Long, val name: String, val number: Int, val kg: Double,
                  val reps: Int, val done: Boolean, val previousKg: Double?, val previousReps: Int?)
data class Session(val id: Long, val name: String, val started: Long, val finished: Long?, val routine: Long?)
/**
 * A repeating plan of any length that follows the calendar: [start] is a date (epoch day) that
 * falls on day 1. Each day lists its routines; an empty day is a rest day.
 */
data class Cycle(val id: Long, val name: String, val active: Boolean, val start: Long, val days: List<List<Long>>) {
    fun dayIndex(date: Long) = Math.floorMod(date-start, days.size.toLong()).toInt()
}
enum class DayState { NONE, PENDING, REST, DONE, REDUCED, PARTIAL, MISSED, RECOVERED, MAKEUP }
/** How one calendar date went. [routines] were planned for it and [done] of them were completed. */
data class DayRecord(val date: Long, val state: DayState, val routines: List<Long> = emptyList(), val done: List<Long> = emptyList())
/** A routine still owed from an earlier day. */
data class Owed(val date: Long, val routine: Long)
data class BodyWeight(val id: Long, val at: Long, val kg: Double)
data class Total(val sets: Int, val volume: Double)

const val MAX_SETS = 20
const val MAX_REPS = 999
const val MAX_KG = 2000.0
/** The range of the amount − and + change a weight by, in the displayed unit. */
val WEIGHT_STEPS = 0.05..100.0
/** How many days back a missed workout can still be made up. */
const val MAKE_UP_DAYS = 14L

enum class UnitMode(val label: String, val factor: Double, val defaultStep: Double) {
    KG("kg", 1.0, 2.5), LB("lb", 2.20462262185, 5.0);
    fun display(kg: Double) = String.format(Locale.US, "%.2f", kg * factor).trimEnd('0').trimEnd('.')
    /** Volume totals are large, so they are shown as grouped whole numbers. */
    fun total(kg: Double) = String.format(Locale.US, "%,d", (kg * factor).roundToLong())
}

class Journal private constructor(private val context: Context) : SQLiteOpenHelper(context, "journal.db", null, 3) {
    companion object {
        @Volatile private var instance: Journal? = null
        fun get(c: Context) = instance ?: synchronized(this) {
            instance ?: Journal(c.applicationContext).also { instance = it }
        }
    }
    /** Today as an epoch day; replaced in tests. */
    internal var today: () -> Long = { LocalDate.now().toEpochDay() }

    override fun onConfigure(db: SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE movement(id INTEGER PRIMARY KEY,name TEXT NOT NULL UNIQUE COLLATE NOCASE,muscle TEXT,gear TEXT)")
        db.execSQL("CREATE TABLE routine(id INTEGER PRIMARY KEY,name TEXT NOT NULL)")
        db.execSQL("CREATE TABLE plan(routine INTEGER REFERENCES routine ON DELETE CASCADE,move INTEGER REFERENCES movement,position INTEGER,PRIMARY KEY(routine,move))")
        db.execSQL("CREATE TABLE session(id INTEGER PRIMARY KEY,name TEXT,started INTEGER,finished INTEGER)")
        db.execSQL("CREATE UNIQUE INDEX one_live ON session((1)) WHERE finished IS NULL")
        db.execSQL("CREATE TABLE sets(id INTEGER PRIMARY KEY AUTOINCREMENT,session INTEGER REFERENCES session ON DELETE CASCADE,move INTEGER REFERENCES movement,number INTEGER,kg REAL,reps INTEGER,done INTEGER DEFAULT 0,prevKg REAL,prevReps INTEGER,UNIQUE(session,move,number))")
        db.execSQL("CREATE INDEX recall ON sets(move,session,done)")
        context.assets.open("movements.tsv").bufferedReader().useLines { lines ->
            lines.forEach { line ->
                val fields = line.split('\t')
                db.execSQL("INSERT OR IGNORE INTO movement(name,muscle,gear) VALUES(?,?,?)", arrayOf(fields[0],fields.getOrElse(1){""},fields.getOrElse(2){""}))
            }
        }
        onUpgrade(db, 1, 3)
    }
    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        if(old < 2) {
            db.execSQL("ALTER TABLE plan ADD COLUMN reps TEXT NOT NULL DEFAULT '10,10,10'")
            db.execSQL("ALTER TABLE session ADD COLUMN cycle INTEGER")
            db.execSQL("ALTER TABLE session ADD COLUMN cycleDay INTEGER")
            db.execSQL("CREATE TABLE cycle(id INTEGER PRIMARY KEY,name TEXT NOT NULL,position INTEGER NOT NULL DEFAULT 0,active INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE TABLE cycle_day(cycle INTEGER REFERENCES cycle ON DELETE CASCADE,day INTEGER,routine INTEGER REFERENCES routine ON DELETE SET NULL,PRIMARY KEY(cycle,day))")
            db.execSQL("CREATE TABLE body(id INTEGER PRIMARY KEY,at INTEGER NOT NULL,kg REAL NOT NULL)")
        }
        if(old < 3) upgradeToCalendar(db)
    }
    /** Version 3: cycles follow the calendar, days can hold several routines, and sessions remember their routine. */
    private fun upgradeToCalendar(db: SQLiteDatabase) {
        val now = today()
        db.execSQL("ALTER TABLE session ADD COLUMN routine INTEGER")
        db.execSQL("ALTER TABLE session ADD COLUMN planned TEXT")
        db.execSQL("ALTER TABLE session ADD COLUMN day INTEGER")
        db.execSQL("ALTER TABLE session ADD COLUMN madeUpOn INTEGER")
        db.execSQL("ALTER TABLE session ADD COLUMN reduced INTEGER NOT NULL DEFAULT 0")
        // Earlier workouts only kept a name; a routine of the same name is the one they were started from.
        db.execSQL("UPDATE session SET routine=(SELECT id FROM routine WHERE routine.name=session.name ORDER BY id DESC LIMIT 1)")
        db.execSQL("UPDATE session SET day=$now WHERE finished IS NULL")
        db.execSQL("UPDATE session SET planned=(SELECT group_concat(move) FROM plan WHERE plan.routine=session.routine) WHERE finished IS NULL")
        db.execSQL("ALTER TABLE cycle ADD COLUMN length INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE cycle ADD COLUMN start INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE TABLE cycle_item(cycle INTEGER REFERENCES cycle ON DELETE CASCADE,day INTEGER,slot INTEGER,routine INTEGER REFERENCES routine ON DELETE CASCADE,PRIMARY KEY(cycle,day,slot))")
        db.execSQL("INSERT INTO cycle_item SELECT cycle,day,0,routine FROM cycle_day WHERE routine IS NOT NULL")
        // The day that was up next becomes today.
        db.execSQL("UPDATE cycle SET length=(SELECT COUNT(*) FROM cycle_day WHERE cycle_day.cycle=cycle.id),start=$now-position")
        db.execSQL("DROP TABLE cycle_day")
        db.execSQL("CREATE TABLE plan_day(date INTEGER PRIMARY KEY,cycle INTEGER,round INTEGER,routines TEXT NOT NULL)")
        db.execSQL("CREATE TABLE meta(key TEXT PRIMARY KEY,value INTEGER)")
    }

    private val db get() = writableDatabase
    private fun <T> query(sql: String, vararg args: Any, row: (Cursor)->T): List<T> =
        db.rawQuery(sql,args.map { it.toString() }.toTypedArray()).use { c -> buildList { while(c.moveToNext()) add(row(c)) } }
    private fun <T> transaction(action: ()->T): T {
        db.beginTransaction()
        try { return action().also { db.setTransactionSuccessful() } } finally { db.endTransaction() }
    }
    private fun run(sql: String, vararg args: Any?) = db.execSQL(sql, args)
    private fun Cursor.longOrNull(column: Int) = if(isNull(column)) null else getLong(column)
    private fun ids(text: String?) = text.orEmpty().split(',').mapNotNull { it.toLongOrNull() }
    private fun lastId() = query("SELECT last_insert_rowid()"){ it.getLong(0) }.single()

    // Exercises
    fun library() = query("SELECT * FROM movement ORDER BY name"){ Move(it.getLong(0),it.getString(1),it.getString(2),it.getString(3)) }
    fun custom(name: String): Long = transaction {
        run("INSERT OR IGNORE INTO movement(name,muscle,gear) VALUES(?,'Custom','')", name.trim())
        query("SELECT id FROM movement WHERE name=?",name.trim()){it.getLong(0)}.single()
    }

    // Routines
    fun routines() = query("SELECT * FROM routine ORDER BY id DESC"){Entry(it.getLong(0),it.getString(1))}
    fun plan(id: Long) = query("SELECT move,reps FROM plan WHERE routine=? ORDER BY position",id) { c ->
        PlanItem(c.getLong(0), c.getString(1).split(',').map { it.toInt() })
    }
    fun saveRoutine(id: Long?, name: String, items: List<PlanItem>): Long = transaction {
        val key = id ?: run {
            run("INSERT INTO routine(name) VALUES(?)", name)
            lastId()
        }
        run("UPDATE routine SET name=? WHERE id=?", name, key)
        run("DELETE FROM plan WHERE routine=?", key)
        items.distinctBy { it.move }.forEachIndexed { i,item ->
            require(item.reps.size in 1..MAX_SETS && item.reps.all { it in 1..MAX_REPS })
            run("INSERT INTO plan(routine,move,position,reps) VALUES(?,?,?,?)", key, item.move, i, item.reps.joinToString(","))
        }
        key
    }

    // Cycles
    fun cycles() = query("SELECT id,name,active,start,length FROM cycle ORDER BY id DESC") { c ->
        val id = c.getLong(0)
        val items = query("SELECT day,routine FROM cycle_item WHERE cycle=? ORDER BY day,slot",id) { it.getInt(0) to it.getLong(1) }
        Cycle(id, c.getString(1), c.getInt(2)==1, c.getLong(3),
            List(c.getInt(4)) { day -> items.filter { it.first==day }.map { it.second } })
    }
    fun activeCycle() = cycles().firstOrNull { it.active && it.days.isNotEmpty() }
    fun saveCycle(id: Long?, name: String, start: Long, days: List<List<Long>>): Long = changeSchedule {
        require(days.isNotEmpty())
        val key = id ?: run {
            run("INSERT INTO cycle(name,active) VALUES(?,NOT EXISTS(SELECT 1 FROM cycle WHERE active=1))", name)
            lastId()
        }
        run("UPDATE cycle SET name=?,start=?,length=? WHERE id=?", name, start, days.size, key)
        run("DELETE FROM cycle_item WHERE cycle=?", key)
        days.forEachIndexed { day,routines -> routines.distinct().forEachIndexed { slot,routine ->
            run("INSERT INTO cycle_item(cycle,day,slot,routine) VALUES(?,?,?,?)", key, day, slot, routine)
        } }
        key
    }
    fun useCycle(id: Long) = changeSchedule { run("UPDATE cycle SET active=(id=?)", id) }
    fun deleteCycle(id: Long) = changeSchedule {
        run("DELETE FROM cycle WHERE id=?", id)
        run("UPDATE cycle SET active=1 WHERE id=(SELECT MAX(id) FROM cycle) AND NOT EXISTS(SELECT 1 FROM cycle WHERE active=1)")
    }

    // Calendar
    /** Past days keep what was planned at the time; a change to the schedule applies from today. */
    private fun <T> changeSchedule(change: () -> T): T = transaction {
        sync()
        change().also {
            run("DELETE FROM plan_day WHERE date>=?", today())
            activeCycle()?.let { record(it,today()) }
        }
    }
    private fun record(cycle: Cycle, date: Long) {
        if(date<cycle.start) return
        val index = cycle.dayIndex(date)
        run("INSERT OR IGNORE INTO plan_day(date,cycle,round,routines) VALUES(?,?,?,?)",
            date, cycle.id, date-index, cycle.days[index].joinToString(","))
    }
    /** Writes down what was planned for each date since the app last looked, up to today. */
    fun sync() = transaction {
        val now = today()
        val seen = query("SELECT value FROM meta WHERE key='synced'") { it.getLong(0) }.firstOrNull()
        activeCycle()?.let { cycle ->
            // Today is included every time so a cycle whose start date arrives is picked up.
            val first = seen?.let { maxOf(minOf(it+1,now), now-400) } ?: now
            for(date in first..now) record(cycle,date)
        }
        if(seen==null || now>seen) run("INSERT OR REPLACE INTO meta(key,value) VALUES('synced',?)", now)
    }
    private class Log(val day: Long?, val routine: Long?, val madeUpOn: Long?, val reduced: Boolean)
    /** The state of every date from [from] to [to], in order. */
    fun days(from: Long, to: Long): List<DayRecord> {
        sync()
        val now = today()
        val planned = query("SELECT date,routines FROM plan_day WHERE date BETWEEN ? AND ?",from,to) { it.getLong(0) to ids(it.getString(1)) }.toMap()
        val logs = query("""SELECT day,routine,madeUpOn,reduced FROM session WHERE finished IS NOT NULL
            AND (day BETWEEN ? AND ? OR madeUpOn BETWEEN ? AND ?)""",from,to,from,to) {
            Log(it.longOrNull(0),it.longOrNull(1),it.longOrNull(2),it.getInt(3)==1)
        }
        return (from..to).map { date ->
            val routines = planned[date] ?: return@map DayRecord(date, DayState.NONE)
            if(routines.isEmpty()) return@map DayRecord(date, if(logs.any { it.madeUpOn==date }) DayState.MAKEUP else DayState.REST)
            val own = logs.filter { it.day==date && it.routine in routines }
            val done = routines.filter { r -> own.any { it.routine==r } }
            val state = when {
                done.size==routines.size -> when {
                    own.any { it.madeUpOn!=null } -> DayState.RECOVERED
                    // A routine counts as complete in full if any one of its sessions kept every exercise.
                    done.any { r -> own.filter { it.routine==r }.all { it.reduced } } -> DayState.REDUCED
                    else -> DayState.DONE
                }
                done.isNotEmpty() -> DayState.PARTIAL
                date<now -> DayState.MISSED
                else -> DayState.PENDING
            }
            DayRecord(date, state, routines, done)
        }
    }
    fun todayRecord() = today().let { days(it,it).single() }
    /** Routines that a rest day can be used to make up, newest first. Empty unless today is a rest day. */
    fun owed(): List<Owed> {
        val now = today()
        if(todayRecord().state !in setOf(DayState.REST,DayState.MAKEUP)) return emptyList()
        val existing = routines().map { it.id }.toSet()
        return days(now-MAKE_UP_DAYS,now-1).asReversed()
            .filter { it.state==DayState.MISSED || it.state==DayState.PARTIAL }
            .flatMap { day -> day.routines.filter { it !in day.done && it in existing }.map { Owed(day.date,it) } }
    }

    // Sessions
    private fun session(c: Cursor) = Session(c.getLong(0),c.getString(1),c.getLong(2),c.longOrNull(3),c.longOrNull(4))
    private val sessions = "SELECT id,name,started,finished,routine FROM session"
    fun active() = query("$sessions WHERE finished IS NULL",row=::session).firstOrNull()
    fun history() = query("$sessions WHERE finished IS NOT NULL ORDER BY finished DESC,id DESC",row=::session)
    private fun create(name: String): Long {
        run("INSERT INTO session(name,started,day) VALUES(?,?,?)", name, System.currentTimeMillis(), today())
        return lastId()
    }
    /** Starts a freestyle or repeated workout. Returns the running session if there already is one. */
    fun start(name: String, moves: List<Long>): Long = transaction {
        active()?.id ?: create(name).also { id -> moves.forEach { seed(id,it,null) } }
    }
    /** Starts a routine. Pass [makeUpFor] to count it toward an earlier day, using today's rest day. */
    fun startRoutine(routine: Long, makeUpFor: Long? = null): Long = transaction {
        sync()
        active()?.id ?: create(routines().first { it.id==routine }.name).also { id ->
            val items = plan(routine)
            run("UPDATE session SET routine=?,planned=? WHERE id=?", routine, items.joinToString(",") { it.move.toString() }, id)
            if(makeUpFor!=null) run("UPDATE session SET day=?,madeUpOn=? WHERE id=?", makeUpFor, today(), id)
            items.forEach { seed(id,it.move,it.reps) }
        }
    }
    /**
     * Prefills an exercise. A routine decides the sets and reps; otherwise they repeat the last
     * time, falling back to the defaults. Weights always come from the last time.
     */
    private fun seed(id: Long, move: Long, targets: List<Int>?) {
        val prior = query("""SELECT kg,reps FROM sets WHERE done=1 AND move=? AND session=(
            SELECT s.id FROM session s JOIN sets x ON x.session=s.id WHERE x.move=? AND x.done=1 AND s.finished IS NOT NULL
            ORDER BY s.finished DESC,s.id DESC LIMIT 1) ORDER BY number""",move,move){it.getDouble(0) to it.getInt(1)}
        val reps = targets ?: prior.map { it.second }.ifEmpty { List(defaultSets) { defaultReps } }
        reps.forEachIndexed { i,target ->
            val same = prior.getOrNull(i)
            run("INSERT INTO sets(session,move,number,kg,reps,prevKg,prevReps) VALUES(?,?,?,?,?,?,?)",
                id, move, i+1, (same ?: prior.lastOrNull())?.first ?: 0.0, target, same?.first, same?.second)
        }
    }
    fun addMove(id: Long, move: Long) = transaction {
        if(active()?.id==id && rows(id).none { it.move==move }) seed(id,move,null)
    }
    /** Takes an exercise out of this workout only, including anything logged for it. The routine is unchanged. */
    fun removeMove(id: Long, move: Long) = transaction {
        if(active()?.id==id) run("DELETE FROM sets WHERE session=? AND move=?", id, move)
    }
    fun addSet(id: Long, move: Long) = transaction {
        val sets = rows(id).filter { it.move==move }
        val last = sets.lastOrNull()
        if(active()?.id==id && last!=null && sets.size<MAX_SETS)
            run("INSERT INTO sets(session,move,number,kg,reps) VALUES(?,?,?,?,?)", id, move, last.number+1, last.kg, last.reps)
    }
    /** Removes the last set that is not locked, keeping at least one. Returns false if none can go. */
    fun removeSet(id: Long, move: Long): Boolean = transaction {
        val sets = rows(id).filter { it.move==move }
        val target = sets.lastOrNull { !it.done }
        if(active()?.id!=id || sets.size<2 || target==null) false else {
            run("DELETE FROM sets WHERE id=?", target.id)
            sets.filter { it.number>target.number }.forEach { run("UPDATE sets SET number=? WHERE id=?", it.number-1, it.id) }
            true
        }
    }

    // Sets
    private val select = """SELECT x.id,x.move,m.name,x.number,x.kg,x.reps,x.done,x.prevKg,x.prevReps
        FROM sets x JOIN movement m ON m.id=x.move"""
    private fun setRow(c: Cursor) = SetRow(c.getLong(0),c.getLong(1),c.getString(2),c.getInt(3),c.getDouble(4),c.getInt(5),
        c.getInt(6)==1, if(c.isNull(7)) null else c.getDouble(7), if(c.isNull(8)) null else c.getInt(8))
    fun rows(id: Long) = query("$select WHERE x.session=? ORDER BY x.id",id,row=::setRow)
    fun row(set: Long) = query("$select WHERE x.id=?",set,row=::setRow).firstOrNull()
    private val live = "session IN (SELECT id FROM session WHERE finished IS NULL)"
    fun update(id: Long, kg: Double, reps: Int, done: Boolean) {
        require(kg.isFinite() && kg in 0.0..MAX_KG && reps in 1..MAX_REPS)
        run("UPDATE sets SET kg=?,reps=?,done=? WHERE id=? AND $live", kg, reps, if(done) 1 else 0, id)
    }
    /** Later unlocked sets that share this set's weight, so they can change along with it. */
    fun followers(set: Long) = query("""SELECT y.id FROM sets x JOIN sets y ON y.session=x.session AND y.move=x.move
        AND y.number>x.number AND y.kg=x.kg WHERE x.id=? AND y.done=0""",set){it.getLong(0)}
    fun setWeight(set: Long, kg: Double, followers: List<Long> = emptyList()) = transaction {
        require(kg.isFinite() && kg in 0.0..MAX_KG)
        (followers+set).forEach { run("UPDATE sets SET kg=? WHERE id=? AND done=0 AND $live", kg, it) }
    }
    fun setReps(set: Long, reps: Int) {
        require(reps in 1..MAX_REPS)
        run("UPDATE sets SET reps=? WHERE id=? AND done=0 AND $live", reps, set)
    }
    fun setDone(set: Long, done: Boolean) = run("UPDATE sets SET done=? WHERE id=? AND $live", if(done) 1 else 0, set)
    /** A button on the logging widget. It does nothing if the set is stale or already locked. */
    fun widgetAction(session: Long, set: Long, action: String) = transaction {
        if(active()?.id != session) return@transaction
        val row=rows(session).firstOrNull { it.id==set && !it.done } ?: return@transaction
        val step=weightStep(unit)/unit.factor
        when(action) {
            "heavier" -> setWeight(set,(row.kg+step).coerceAtMost(MAX_KG),followers(set))
            "lighter" -> setWeight(set,(row.kg-step).coerceAtLeast(0.0),followers(set))
            "more" -> setReps(set,(row.reps+1).coerceAtMost(MAX_REPS))
            "less" -> setReps(set,(row.reps-1).coerceAtLeast(1))
            "log" -> setDone(set,true)
        }
    }
    fun finish(id: Long) = transaction {
        val logged = rows(id).filter { it.done }
        if(active()?.id==id && logged.isNotEmpty()) {
            // A planned exercise with nothing logged was dropped from this workout.
            val planned = query("SELECT planned FROM session WHERE id=?",id) { ids(it.getString(0)) }.single()
            val reduced = planned.any { move -> logged.none { it.move==move } }
            run("DELETE FROM sets WHERE session=? AND done=0", id)
            run("UPDATE session SET finished=?,reduced=? WHERE id=?", System.currentTimeMillis(), if(reduced) 1 else 0, id)
        }
    }
    fun discard(id: Long) = run("DELETE FROM session WHERE id=? AND finished IS NULL", id)

    // Progress
    fun totals() = query("SELECT session,COUNT(*),SUM(kg*reps) FROM sets WHERE done=1 GROUP BY session") {
        it.getLong(0) to Total(it.getInt(1), it.getDouble(2))
    }.toMap()
    /** Exercises that are part of at least one routine; these have progress graphs. */
    fun routineMoves() = query("""SELECT p.move FROM plan p JOIN movement m ON m.id=p.move
        GROUP BY p.move ORDER BY m.name""") { it.getLong(0) }
    /** The dots of a graph over all time, oldest first. */
    fun samples(kind: Kind, id: Long): List<Sample> {
        fun sample(c: Cursor) = Sample(c.getLong(0),c.getDouble(1))
        fun exercise(value: String) = query("""SELECT s.finished,$value FROM sets x JOIN session s ON s.id=x.session
            WHERE x.done=1 AND x.move=? AND s.finished IS NOT NULL GROUP BY s.id ORDER BY s.finished,s.id""",id,row=::sample)
        return when(kind) {
            Kind.BODY -> bodyWeights().map { Sample(it.at,it.kg) }
            Kind.VOLUME -> exercise("SUM(x.kg*x.reps)")
            Kind.TOP -> exercise("MAX(x.kg)")
            Kind.REPS -> exercise("SUM(x.reps)")
            // Each set is estimated on its own; the workout's value is the highest.
            Kind.ORM -> query("""SELECT s.finished,s.id,x.kg,x.reps FROM sets x JOIN session s ON s.id=x.session
                WHERE x.done=1 AND x.move=? AND s.finished IS NOT NULL ORDER BY s.finished,s.id""",id) {
                    Triple(it.getLong(0),it.getLong(1),oneRepMax(it.getDouble(2),it.getInt(3)))
                }.groupBy { it.second }.values.mapNotNull { sets ->
                    sets.mapNotNull { it.third }.maxOrNull()?.let { Sample(sets.first().first,it) }
                }
            Kind.ROUTINE -> query("""SELECT s.finished,SUM(x.kg*x.reps) FROM session s JOIN sets x ON x.session=s.id
                WHERE x.done=1 AND s.routine=? AND s.finished IS NOT NULL GROUP BY s.id ORDER BY s.finished,s.id""",id,row=::sample)
            // One dot per pass through the cycle, placed on the date its day 1 fell on.
            Kind.CYCLE -> query("""SELECT p.round,SUM(x.kg*x.reps) FROM session s JOIN plan_day p ON p.date=s.day
                JOIN sets x ON x.session=s.id WHERE x.done=1 AND p.cycle=? AND s.routine IS NOT NULL AND s.finished IS NOT NULL
                GROUP BY p.round ORDER BY p.round""",id) { Sample(startOf(it.getLong(0)),it.getDouble(1)) }
        }
    }
    fun bodyWeights() = query("SELECT id,at,kg FROM body ORDER BY at,id") { BodyWeight(it.getLong(0),it.getLong(1),it.getDouble(2)) }
    fun logBodyWeight(kg: Double, at: Long = System.currentTimeMillis()) {
        require(kg.isFinite() && kg>0 && kg<=MAX_KG)
        run("INSERT INTO body(at,kg) VALUES(?,?)", at, kg)
    }
    fun deleteBodyWeight(id: Long) = run("DELETE FROM body WHERE id=?", id)

    // Settings
    private val settings get() = context.getSharedPreferences("settings",0)
    var unit: UnitMode
        get() = UnitMode.valueOf(settings.getString("unit","KG") ?: "KG")
        set(value) { settings.edit().putString("unit",value.name).apply() }
    /** How much − and + change a weight while logging, in [unit]; each unit keeps its own. */
    fun weightStep(unit: UnitMode = this.unit): Double =
        settings.getString("step_"+unit.name,null)?.toDoubleOrNull()?.takeIf { it in WEIGHT_STEPS } ?: unit.defaultStep
    fun setWeightStep(unit: UnitMode, step: Double) {
        require(step in WEIGHT_STEPS)
        settings.edit().putString("step_"+unit.name,step.toString()).apply()
    }
    var defaultSets: Int
        get() = settings.getInt("sets",3)
        set(value) { settings.edit().putInt("sets",value.coerceIn(1,MAX_SETS)).apply() }
    var defaultReps: Int
        get() = settings.getInt("reps",10)
        set(value) { settings.edit().putInt("reps",value.coerceIn(1,MAX_REPS)).apply() }
}
