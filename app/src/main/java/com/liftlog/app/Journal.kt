package com.liftlog.app

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.Locale

data class Move(val id: Long, val name: String, val muscle: String, val gear: String)
data class Entry(val id: Long, val name: String)
data class SetRow(val id: Long, val move: Long, val name: String, val number: Int, val kg: Double,
                  val reps: Int, val done: Boolean, val previousKg: Double?, val previousReps: Int?)
data class Session(val id: Long, val name: String, val started: Long, val finished: Long?)

enum class UnitMode(val label: String, val factor: Double, val step: Double) {
    KG("kg", 1.0, 2.5), LB("lb", 2.20462262185, 5.0);
    fun display(kg: Double) = String.format(Locale.US, "%.2f", kg * factor).trimEnd('0').trimEnd('.')
}

class Journal private constructor(private val context: Context) : SQLiteOpenHelper(context, "journal.db", null, 1) {
    companion object {
        @Volatile private var instance: Journal? = null
        fun get(c: Context) = instance ?: synchronized(this) {
            instance ?: Journal(c.applicationContext).also { instance = it }
        }
    }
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
    }
    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = error("Unknown database version")
    private val db get() = writableDatabase
    private fun <T> query(sql: String, vararg args: Any, row: (Cursor)->T): List<T> =
        db.rawQuery(sql,args.map { it.toString() }.toTypedArray()).use { c -> buildList { while(c.moveToNext()) add(row(c)) } }
    private fun <T> transaction(action: ()->T): T {
        db.beginTransaction()
        try { return action().also { db.setTransactionSuccessful() } } finally { db.endTransaction() }
    }
    private fun lastId() = query("SELECT last_insert_rowid()"){ it.getLong(0) }.single()
    fun library() = query("SELECT * FROM movement ORDER BY name"){ Move(it.getLong(0),it.getString(1),it.getString(2),it.getString(3)) }
    fun custom(name: String): Long = transaction {
        db.execSQL("INSERT OR IGNORE INTO movement(name,muscle,gear) VALUES(?,'Custom','')", arrayOf(name.trim()))
        query("SELECT id FROM movement WHERE name=?",name.trim()){it.getLong(0)}.single()
    }
    fun routines() = query("SELECT * FROM routine ORDER BY id DESC"){Entry(it.getLong(0),it.getString(1))}
    fun plan(id: Long) = query("SELECT move FROM plan WHERE routine=? ORDER BY position",id){it.getLong(0)}
    fun saveRoutine(id: Long?, name: String, moves: List<Long>) = transaction {
        val key = id ?: run {
            db.execSQL("INSERT INTO routine(name) VALUES(?)", arrayOf(name))
            lastId()
        }
        db.execSQL("UPDATE routine SET name=? WHERE id=?", arrayOf(name,key))
        db.execSQL("DELETE FROM plan WHERE routine=?", arrayOf(key))
        moves.distinct().forEachIndexed { i,m -> db.execSQL("INSERT INTO plan VALUES(?,?,?)", arrayOf(key,m,i)) }
    }
    private fun session(c: Cursor) = Session(c.getLong(0),c.getString(1),c.getLong(2),if(c.isNull(3)) null else c.getLong(3))
    fun active() = query("SELECT * FROM session WHERE finished IS NULL",row=::session).firstOrNull()
    fun history() = query("SELECT * FROM session WHERE finished IS NOT NULL ORDER BY finished DESC,id DESC",row=::session)
    fun start(name: String, moves: List<Long>): Long = transaction {
        active()?.id ?: run {
            db.execSQL("INSERT INTO session(name,started) VALUES(?,?)",arrayOf(name,System.currentTimeMillis()))
            val id = lastId()
            moves.forEach { seed(id,it) }
            id
        }
    }
    private fun seed(id: Long, move: Long) {
        val prior = query("""SELECT kg,reps FROM sets WHERE done=1 AND move=? AND session=(
            SELECT s.id FROM session s JOIN sets x ON x.session=s.id WHERE x.move=? AND x.done=1 AND s.finished IS NOT NULL
            ORDER BY s.finished DESC,s.id DESC LIMIT 1) ORDER BY number""",move,move){it.getDouble(0) to it.getInt(1)}
        repeat(if(prior.isEmpty()) 3 else prior.size) { i ->
            val p=prior.getOrNull(i)
            db.execSQL("INSERT INTO sets(session,move,number,kg,reps,prevKg,prevReps) VALUES(?,?,?,?,?,?,?)",
                arrayOf(id,move,i+1,p?.first ?: 0.0,p?.second ?: 8,p?.first,p?.second))
        }
    }
    fun addMove(id: Long, move: Long) = transaction {
        if(active()?.id==id && rows(id).none { it.move==move }) seed(id,move)
    }
    fun addSet(id: Long, move: Long) = transaction {
        val last=rows(id).lastOrNull { it.move==move }
        if(active()?.id==id && last!=null) db.execSQL("INSERT INTO sets(session,move,number,kg,reps) VALUES(?,?,?,?,?)",
            arrayOf(id,move,last.number+1,last.kg,last.reps))
    }
    fun rows(id: Long) = query("""SELECT x.id,x.move,m.name,x.number,x.kg,x.reps,x.done,x.prevKg,x.prevReps
        FROM sets x JOIN movement m ON m.id=x.move WHERE x.session=? ORDER BY x.id""",id) {
        SetRow(it.getLong(0),it.getLong(1),it.getString(2),it.getInt(3),it.getDouble(4),it.getInt(5),it.getInt(6)==1,
            if(it.isNull(7)) null else it.getDouble(7),if(it.isNull(8)) null else it.getInt(8))
    }
    fun next(id: Long) = rows(id).groupBy { it.move }.values.flatten().firstOrNull { !it.done }
    fun update(id: Long, kg: Double, reps: Int, done: Boolean) {
        require(kg.isFinite() && kg>=0 && reps>0)
        db.execSQL("UPDATE sets SET kg=?,reps=?,done=? WHERE id=? AND session IN (SELECT id FROM session WHERE finished IS NULL)",
            arrayOf(kg,reps,if(done) 1 else 0,id))
    }
    fun widgetAction(session: Long, set: Long, action: String) = transaction {
        if(active()?.id != session) return@transaction
        val row=next(session)?.takeIf { it.id==set } ?: return@transaction
        val step=unit.step/unit.factor
        when(action) {
            "heavier" -> update(set,row.kg+step,row.reps,false)
            "lighter" -> update(set,(row.kg-step).coerceAtLeast(0.0),row.reps,false)
            "more" -> update(set,row.kg,row.reps+1,false)
            "less" -> update(set,row.kg,(row.reps-1).coerceAtLeast(1),false)
            "log" -> update(set,row.kg,row.reps,true)
        }
    }
    fun finish(id: Long) = transaction {
        if(active()?.id==id && rows(id).any { it.done }) {
            db.execSQL("DELETE FROM sets WHERE session=? AND done=0",arrayOf(id))
            db.execSQL("UPDATE session SET finished=? WHERE id=?", arrayOf(System.currentTimeMillis(),id))
        }
    }
    fun discard(id: Long) = db.execSQL("DELETE FROM session WHERE id=? AND finished IS NULL",arrayOf(id))
    var unit: UnitMode
        get() = UnitMode.valueOf(context.getSharedPreferences("settings",0).getString("unit","KG") ?: "KG")
        set(value) { context.getSharedPreferences("settings",0).edit().putString("unit",value.name).apply() }
}
