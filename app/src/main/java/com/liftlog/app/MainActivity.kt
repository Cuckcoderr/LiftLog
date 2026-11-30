package com.liftlog.app

import android.app.Activity
import android.app.AlertDialog
import android.content.*
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.text.Editable
import android.text.TextWatcher
import android.view.*
import android.widget.*
import com.liftlog.app.widget.WorkoutWidget
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val journal by lazy { Journal.get(this) }
    private val catalog by lazy { journal.library().toMutableList() }
    private val ink=Color.rgb(242,245,235)
    private val muted=Color.rgb(171,184,166)
    private val lime=Color.rgb(202,242,118)
    private val ground=Color.rgb(15,21,17)
    private val panel=Color.rgb(31,40,33)
    private var screen="Train"
    private lateinit var body: LinearLayout
    private lateinit var scroll: ScrollView
    private var routineId: Long?=null
    private var draftName=""
    private val draft=mutableListOf<Long>()
    private var historyId=0L
    private val changes=object: BroadcastReceiver() {
        override fun onReceive(c: Context,i: Intent) { if(screen=="Workout" || screen=="Train") draw(true) }
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        screen=state?.getString("screen") ?: if(journal.active()!=null) "Workout" else "Train"
        routineId=state?.getLong("routine",-1)?.takeIf { it>=0 }
        draftName=state?.getString("name").orEmpty()
        state?.getLongArray("draft")?.let { draft.addAll(it.toList()) }
        historyId=state?.getLong("detail") ?: 0
        draw()
    }
    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("screen",screen); out.putLong("routine",routineId ?: -1); out.putString("name",draftName)
        out.putLongArray("draft",draft.toLongArray()); out.putLong("detail",historyId)
    }
    override fun onStart() {
        super.onStart()
        if(Build.VERSION.SDK_INT>=33) registerReceiver(changes, IntentFilter(WorkoutWidget.CHANGED),RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(changes,IntentFilter(WorkoutWidget.CHANGED))
        if(screen=="Workout" || screen=="Train") draw(true)
    }
    override fun onStop() { unregisterReceiver(changes); super.onStop() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); go(if(journal.active()!=null) "Workout" else "Train") }
    private fun dp(value: Int)=(resources.displayMetrics.density*value).roundToInt()
    private fun bg(color: Int,radius: Int)=GradientDrawable().apply { setColor(color); cornerRadius=dp(radius).toFloat() }
    private fun column()=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
    private fun row(parent: LinearLayout)=LinearLayout(this).also { it.gravity=Gravity.CENTER_VERTICAL; parent.addView(it) }
    private fun label(parent: LinearLayout,value: String,size: Int=16,color: Int=ink,bold: Boolean=false): TextView =
        TextView(this).apply {
            text=value; textSize=size.toFloat(); setTextColor(color)
            if(bold) setTypeface(Typeface.DEFAULT,Typeface.BOLD)
            setPadding(0,dp(3),0,dp(3)); parent.addView(this)
        }
    private fun flex(v: View) { v.layoutParams=LinearLayout.LayoutParams(0,-2,1f) }
    private fun button(parent: LinearLayout,title: String,primary: Boolean=false,click: ()->Unit): Button =
        Button(this).apply {
            text=title; isAllCaps=false; textSize=14f; minWidth=0; minimumWidth=0; minHeight=dp(48)
            setTextColor(if(primary) ground else lime); background=bg(if(primary) lime else panel,12)
            setPadding(dp(9),dp(4),dp(9),dp(4))
            parent.addView(this,LinearLayout.LayoutParams(if(parent.orientation==LinearLayout.VERTICAL) -1 else -2,-2).apply {setMargins(0,dp(4),dp(3),dp(4))})
            setOnClickListener { click() }
        }
    private fun card(): LinearLayout=column().apply {
        background=bg(panel,16); setPadding(dp(14),dp(10),dp(14),dp(10))
        body.addView(this,LinearLayout.LayoutParams(-1,-2).apply { setMargins(0,dp(6),0,dp(6)) })
    }
    private fun field(value: String,hintText: String,type: Int=InputType.TYPE_CLASS_TEXT)=EditText(this).apply {
        inputType=type; isSingleLine=true; setText(value); hint=hintText; setSelectAllOnFocus(true)
    }
    private fun watch(input: EditText, onChange:(String)->Unit) { input.addTextChangedListener(object:TextWatcher {
        override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
        override fun afterTextChanged(s:Editable?) { onChange(s.toString()) }
        override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) {}
    }) }
    private fun go(target:String) { screen=target; draw() }
    private fun changed() { WorkoutWidget.refresh(this); draw(true) }
    private fun draw(keep:Boolean=false) {
        val y=if(keep && ::scroll.isInitialized) scroll.scrollY else 0
        val root=column().apply { setBackgroundColor(ground); isFocusableInTouchMode=true }
        root.setOnApplyWindowInsetsListener { v,insets ->
            @Suppress("DEPRECATION")
            v.setPadding(insets.systemWindowInsetLeft,insets.systemWindowInsetTop,insets.systemWindowInsetRight,insets.systemWindowInsetBottom)
            insets
        }
        window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        setContentView(root)
        val bar=row(root).apply { setPadding(dp(18),dp(8),dp(14),0) }
        flex(label(bar,"LiftLog",24,lime,true))
        button(bar,"Settings") { go("Settings") }
        scroll=ScrollView(this)
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        body=column().apply { setPadding(dp(18),dp(10),dp(18),dp(22)) }
        scroll.addView(body)
        when(screen) {
            "Workout" -> live()
            "History" -> history()
            "Detail" -> detail()
            "Routine" -> editor()
            "Settings" -> settings()
            "Library" -> library()
            else -> train()
        }
        val nav=row(root).apply { setPadding(dp(8),0,dp(8),dp(4)) }
        listOf("Train","Library","History").forEach { tab -> flex(button(nav,tab,tab==screen){go(tab)}) }
        if(y>0) scroll.post { scroll.scrollTo(0,y) }
    }
    private fun heading(s:String) { label(body,s,30,ink,true) }
    private fun cue(s:String) { label(body,s,14,muted) }
    private fun train() {
        heading("Training")
        val active=journal.active()
        if(active!=null) button(body,"Resume "+active.name,true){go("Workout")}
        else button(body,"Start empty workout",true){start("Freestyle", emptyList())}
        val title=row(body); flex(label(title,"Your routines",21,ink,true))
        button(title,"+ New"){ editRoutine(null) }
        val routines=journal.routines()
        if(routines.isEmpty()) cue("Create a routine to keep your exercises in order for next time.")
        routines.forEach { routine ->
            val c=card(); label(c,routine.name,20,ink,true)
            val moves=journal.plan(routine.id)
            label(c,moves.joinToString("  ·  "){ id -> catalog.first { it.id==id }.name },14,muted)
            val actions=row(c)
            if(active==null) button(actions,"Start",true){start(routine.name,moves)}
            button(actions,"Edit"){editRoutine(routine)}
        }
    }
    private fun start(name:String,moves:List<Long>) { journal.start(name,moves); WorkoutWidget.refresh(this); go("Workout") }
    private fun editRoutine(r:Entry?) {
        routineId=r?.id; draftName=r?.name.orEmpty(); draft.clear()
        r?.let { draft.addAll(journal.plan(it.id)) }; go("Routine")
    }
    private fun editor() {
        heading(if(routineId==null) "New routine" else "Edit routine")
        val name=field(draftName,"Routine name"); body.addView(name); watch(name){draftName=it}
        draft.forEachIndexed { i,id ->
            val r=row(body); flex(label(r,catalog.first { it.id==id }.name))
            if(i>0) button(r,"↑"){draft.add(i-1,draft.removeAt(i));draw(true)}
            button(r,"Remove"){draft.remove(id);draw(true)}
        }
        button(body,"Add exercise"){pick(draft.toSet()){draft.add(it);draw(true)}}
        button(body,"Save routine",true){
            if(draftName.isBlank()) name.error="Enter a name"
            else if(draft.isEmpty()) toast("Add an exercise first")
            else { journal.saveRoutine(routineId,draftName.trim(),draft); go("Train") }
        }
    }
    private fun library() {
        heading("Exercise library"); cue(catalog.size.toString()+" exercises")
        button(body,"Browse exercises",true){pick(emptySet(),browse=true){}}
        catalog.groupingBy { it.muscle }.eachCount().toSortedMap().forEach { (muscle,count) ->
            button(body,muscle.replaceFirstChar { it.uppercase() }+"  ·  "+count){pick(emptySet(),muscle,true){}}
        }
    }
    private fun pick(exclude:Set<Long>,initial:String="",browse:Boolean=false,select:(Long)->Unit) {
        val box=column().apply {setPadding(dp(16),0,dp(16),0)}
        val search=field(initial,"Search name, muscle or equipment");box.addView(search)
        val list=ListView(this); box.addView(list,LinearLayout.LayoutParams(-1,dp(330)))
        val dialog=AlertDialog.Builder(this).setTitle(if(browse) "Exercise library" else "Add exercise").setView(box)
            .setNegativeButton("Close",null).setNeutralButton("Custom",null).create()
        var matches=listOf<Move>()
        fun filter(q:String) {
            val words=q.trim().split(Regex("\\s+"))
            matches=catalog.filter { m -> m.id !in exclude && words.all { (m.name+" "+m.muscle+" "+m.gear).contains(it,true) } }
            list.adapter=ArrayAdapter(this,android.R.layout.simple_list_item_1,matches.map { it.name+"\n"+it.muscle+" · "+it.gear })
        }
        filter(initial);watch(search,::filter)
        list.setOnItemClickListener { _,_,i,_ ->
            val m=matches[i];dialog.dismiss()
            if(!browse) select(m.id)
            else AlertDialog.Builder(this).setTitle(m.name).setMessage(m.muscle+" · "+m.gear)
                .setPositiveButton("Close",null).show()
        }
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            val input=field(search.text.toString(),"Exercise name")
            val custom=AlertDialog.Builder(this).setTitle("Custom exercise").setView(input).setPositiveButton("Save",null).setNegativeButton("Cancel",null).show()
            custom.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if(input.text.isBlank()) input.error="Enter a name" else {
                    val id=journal.custom(input.text.toString())
                    if(id in exclude) input.error="Already added" else {
                        catalog.clear();catalog.addAll(journal.library());custom.dismiss();dialog.dismiss()
                        if(browse) draw(true) else select(id)
                    }
                }
            }
        }
    }
    private fun live() {
        val s=journal.active() ?: run { screen="Train";train();return }
        val all=journal.rows(s.id); heading(s.name)
        cue(all.count{it.done}.toString()+" of "+all.size+" sets complete")
        all.groupBy { it.move }.forEach { (move,sets) ->
            val c=card();label(c,sets.first().name,20,ink,true)
            for(set in sets) {
                val r=row(c);val info=column();r.addView(info);flex(info)
                label(info,"Set "+set.number+"   "+performance(set.kg,set.reps),16,ink,true)
                label(info,set.previousKg?.let { "Previous: "+performance(it,set.previousReps!!) } ?: "No previous set",13,muted)
                info.setOnClickListener { editSet(set) }
                button(r,"Edit"){editSet(set)}
                button(r,if(set.done) "✓" else "Log",!set.done){
                    journal.update(set.id,set.kg,set.reps,!set.done);changed()
                }.contentDescription=if(set.done) "Undo set "+set.number else "Complete set "+set.number
            }
            button(c,"+ Set"){journal.addSet(s.id,move);changed()}
        }
        button(body,"+ Exercise"){pick(all.map { it.move }.toSet()){journal.addMove(s.id,it);changed()}}
        button(body,"Finish workout",true){
            if(all.none { it.done }) toast("Log at least one set first")
            else confirm("Save workout?", "Save "+all.count { it.done }+" completed sets to history.") {
                journal.finish(s.id);WorkoutWidget.refresh(this);go("History")
            }
        }
        button(body,"Discard workout"){confirm("Discard workout?","Discard this session and its sets?"){journal.discard(s.id);WorkoutWidget.refresh(this);go("Train")}}
    }
    private fun performance(kg:Double,reps:Int)=journal.unit.display(kg)+" "+journal.unit.label+" × "+reps
    private fun editSet(s:SetRow) {
        val box=column().apply {setPadding(dp(20),0,dp(20),0)}
        val mode=journal.unit
        label(box,"Weight ("+mode.label+")");val weight=field(mode.display(s.kg),"0",InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL);box.addView(weight)
        label(box,"Reps");val reps=field(s.reps.toString(),"8",InputType.TYPE_CLASS_NUMBER);box.addView(reps)
        val d=AlertDialog.Builder(this).setTitle(s.name+" · Set "+s.number).setView(box)
            .setPositiveButton("Save",null).setNegativeButton("Cancel",null).show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val w=weight.text.toString().replace(',','.').toDoubleOrNull()
            val n=reps.text.toString().toIntOrNull()
            if(w==null || !w.isFinite() || w<0) weight.error="Enter a valid weight"
            else if(n==null || n<1) reps.error="Enter at least one rep"
            else {journal.update(s.id,if(weight.text.toString()==mode.display(s.kg)) s.kg else w/mode.factor,n,s.done);d.dismiss();changed()}
        }
    }
    private fun history() {
        heading("Workout history");val sessions=journal.history()
        if(sessions.isEmpty()) cue("Your completed workouts will appear here.")
        sessions.forEach { s ->
            val c=card();label(c,DateFormat.getDateTimeInstance().format(Date(s.started)),13,muted)
            label(c,s.name,21,ink,true);button(c,"View sets"){historyId=s.id;go("Detail")}
        }
    }
    private fun detail() {
        val s=journal.history().find { it.id==historyId } ?: return
        heading(s.name);cue(DateFormat.getDateTimeInstance().format(Date(s.started)))
        val groups=journal.rows(s.id).groupBy { it.move }
        groups.values.forEach { rows ->
            val c=card();label(c,rows.first().name,19,ink,true)
            rows.forEach { label(c,"Set "+it.number+"    "+performance(it.kg,it.reps)) }
        }
        if(journal.active()==null) button(body,"Repeat workout",true){ start(s.name,groups.keys.toList()) }
    }
    private fun settings() {
        heading("Settings");label(body,"Weight unit",20,ink,true)
        val r=row(body);UnitMode.values().forEach { u -> flex(button(r,u.label,journal.unit==u){journal.unit=u;changed()}) }
        cue("Your saved weights convert when you switch units.")
        label(body,"Workout widget",20,ink,true);cue("Touch and hold your home screen, choose Widgets, then add LiftLog.")
        button(body,"Add workout widget"){
            val manager=android.appwidget.AppWidgetManager.getInstance(this)
            if(manager.isRequestPinAppWidgetSupported) manager.requestPinAppWidget(ComponentName(this,WorkoutWidget::class.java),null,null)
            else toast("Add LiftLog from your home screen’s widget picker")
        }
    }
    private fun toast(message:String) { Toast.makeText(this,message,Toast.LENGTH_SHORT).show() }
    private fun confirm(title:String,message:String,yes:()->Unit) { AlertDialog.Builder(this).setTitle(title).setMessage(message)
        .setNegativeButton("Cancel",null).setPositiveButton("Confirm"){_,_->yes()}.show() }
    @Deprecated("Platform navigation")
    override fun onBackPressed() {
        when(screen) { "Train" -> super.onBackPressed(); "Detail" -> go("History"); else -> go("Train") }
    }
}
