package com.liftlog.app

import android.app.AlertDialog
import com.liftlog.app.widget.Widgets

/** Home: what to train today, then the user's routines and cycles. */
internal fun MainActivity.trainScreen() {
    heading("Train")
    val active = journal.active()
    val routines = journal.routines()
    val names = routines.associate { it.id to it.name }
    val cycle = journal.activeCycle()
    if(active!=null) {
        val c = body.card()
        c.text("In progress",13,Palette.muted)
        c.text(active.name,22,Palette.ink,true)
        c.button("Resume workout",Style.PRIMARY) { go("Workout") }
    } else {
        if(cycle!=null) todayCard(cycle,names)
        body.button("Start empty workout",if(cycle==null) Style.PRIMARY else Style.SOFT) {
            journal.start("Freestyle", emptyList()); Widgets.refresh(this); go("Workout")
        }
    }

    section("Routines","+ New") { editRoutine(null) }
    if(routines.isEmpty()) cue("A routine is one workout: its exercises, sets and reps.")
    routines.forEach { routine ->
        val c = body.card()
        c.text(routine.name,18,Palette.ink,true)
        c.text(journal.plan(routine.id).joinToString("\n") { moveName(it.move)+"  "+scheme(it.reps) },13,Palette.muted)
        val actions = c.row(8)
        if(active==null) actions.button("Start") { startRoutine(routine.id) }
        actions.button("Edit",Style.QUIET) { editRoutine(routine) }
    }

    section("Cycles","+ New") {
        if(routines.isEmpty()) toast("Create a routine first") else editCycle(null)
    }
    val cycles = journal.cycles()
    if(cycles.isEmpty()) cue("A cycle repeats your routines and rest days over any number of days.")
    cycles.forEach { item ->
        val c = body.card()
        c.text(item.name + if(item.active) "  ·  Active" else "",18,Palette.ink,true)
        c.text(item.days.mapIndexed { i,day -> "Day ${i+1}  " + dayLabel(day,names) }.joinToString("\n"),13,Palette.muted)
        val actions = c.row(8)
        if(!item.active) actions.button("Use") { journal.useCycle(item.id); changed() }
        actions.button("Edit",Style.QUIET) { editCycle(item) }
    }
}

private fun dayLabel(routines: List<Long>, names: Map<Long,String>) =
    if(routines.isEmpty()) "Rest" else routines.joinToString(" + ") { names[it] ?: "?" }

/** Today's routines from the cycle, or the rest day and anything that can be made up. */
private fun MainActivity.todayCard(cycle: Cycle, names: Map<Long,String>) {
    val today = journal.todayRecord()
    val c = body.card()
    if(today.state==DayState.NONE) {
        c.text(cycle.name,13,Palette.muted)
        c.text("Starts "+date(cycle.start),18,Palette.ink,true)
        return
    }
    c.text(cycle.name+"  ·  Day "+(cycle.dayIndex(today.date)+1)+" of "+cycle.days.size,13,Palette.muted)
    if(today.routines.isEmpty()) {
        c.text("Rest day",22,Palette.ink,true)
        val owed = journal.owed()
        if(owed.isNotEmpty()) c.text("Use today to make up a missed workout:",13,Palette.muted)
        owed.take(3).forEach { item ->
            c.button("Make up ${names[item.routine]}  ·  ${date(item.date)}") {
                journal.startRoutine(item.routine,item.date); Widgets.refresh(this); go("Workout")
            }
        }
        return
    }
    today.routines.forEach { id ->
        val line = c.row(8)
        line.text(names[id] ?: "?",20,Palette.ink,true).fill()
        if(id in today.done) line.text("✓ Done",15,Palette.good,true)
        else line.button("Start",Style.PRIMARY) { startRoutine(id) }
    }
}

/** "3 × 10" when every set matches, otherwise the reps of each set. */
private fun scheme(reps: List<Int>) = if(reps.distinct().size==1) "${reps.size} × ${reps.first()}" else reps.joinToString(" / ")

private fun MainActivity.startRoutine(id: Long) { journal.startRoutine(id); Widgets.refresh(this); go("Workout") }

private fun MainActivity.editRoutine(routine: Entry?) {
    routineId = routine?.id; draftName = routine?.name.orEmpty(); draft.clear()
    routine?.let { r -> journal.plan(r.id).forEach { draft.add(DraftItem(it.move, it.reps.toMutableList())) } }
    go("Routine")
}

internal fun MainActivity.routineScreen() {
    heading(if(routineId==null) "New routine" else "Edit routine")
    val name = field(draftName,"Routine name"); body.addView(name); name.watch { draftName = it }
    draft.forEachIndexed { i,item ->
        val c = body.card()
        val title = c.row()
        title.text(moveName(item.move),17,Palette.ink,true).fill()
        if(i>0) title.button("↑",Style.QUIET) { draft.add(i-1,draft.removeAt(i)); draw(true) }.contentDescription = "Move up"
        title.button("✕",Style.QUIET) { draft.remove(item); draw(true) }.contentDescription = "Remove exercise"
        val sets = c.row(4)
        sets.text("Sets",14,Palette.muted).fill()
        sets.stepper("sets",WHOLE,{ item.reps.size.toString() },{ step ->
            if(step>0 && item.reps.size<MAX_SETS) item.reps.add(item.reps.last())
            if(step<0 && item.reps.size>1) item.reps.removeAt(item.reps.lastIndex)
            draw(true)
        },{ false }).apply { isEnabled = false; setTextColor(Palette.ink) }.widen()
        item.reps.indices.forEach { index ->
            val line = c.row(6)
            line.text("Set "+(index+1)+" reps",14,Palette.muted).fill()
            line.counter("reps for set "+(index+1),1..MAX_REPS,{ item.reps[index] },{ item.reps[index] = it }).widen()
        }
    }
    body.button("+ Add exercise") {
        pick(draft.map { it.move }.toSet()) {
            draft.add(DraftItem(it, MutableList(journal.defaultSets) { journal.defaultReps })); draw(true)
        }
    }
    body.button("Save routine",Style.PRIMARY) {
        if(draftName.isBlank()) name.error = "Enter a name"
        else if(draft.isEmpty()) toast("Add an exercise first")
        else if(draft.any { item -> item.reps.any { it !in 1..MAX_REPS } }) toast("Check the reps")
        else {
            journal.saveRoutine(routineId,draftName.trim(),draft.map { PlanItem(it.move,it.reps.toList()) })
            Widgets.refresh(this); go("Train")
        }
    }
}

/** Gives a lone stepper's value enough room; in a log row the layout weights do this instead. */
internal fun android.widget.EditText.widen() { layoutParams = layoutParams.apply { width = context.dp(64); if(this is android.widget.LinearLayout.LayoutParams) weight = 0f } }

private fun MainActivity.editCycle(cycle: Cycle?) {
    cycleId = cycle?.id; cycleName = cycle?.name.orEmpty(); cycleStart = cycle?.start ?: journal.today(); cycleDays.clear()
    cycle?.days?.forEach { cycleDays.add(it.toMutableList()) }
    go("Cycle")
}

internal fun MainActivity.cycleScreen() {
    heading(if(cycleId==null) "New cycle" else "Edit cycle")
    cue("The cycle follows the calendar and repeats after its last day. A day can hold several routines; a day with none is a rest day.")
    val name = field(cycleName,"Cycle name"); body.addView(name); name.watch { cycleName = it }
    val start = body.row(4)
    start.text("Day 1 falls on",14,Palette.muted).fill()
    start.button(date(cycleStart)) { pickDate("Day 1 falls on",cycleStart) { cycleStart = it; draw(true) } }
    val routines = journal.routines()
    val names = routines.associate { it.id to it.name }
    cycleDays.forEachIndexed { i,day ->
        val c = body.card()
        val title = c.row()
        title.text("Day "+(i+1)+if(day.isEmpty()) "  ·  Rest" else "",15,Palette.ink,true).fill()
        if(i>0) title.button("↑",Style.QUIET) { cycleDays.add(i-1,cycleDays.removeAt(i)); draw(true) }.contentDescription = "Move day up"
        title.button("✕",Style.QUIET) { cycleDays.removeAt(i); draw(true) }.contentDescription = "Remove day"
        day.forEach { id ->
            val line = c.row()
            line.text(names[id] ?: "?",15).fill()
            line.button("Remove",Style.QUIET) { day.remove(id); draw(true) }.contentDescription = "Remove ${names[id]} from day ${i+1}"
        }
        val available = routines.filter { it.id !in day }
        if(available.isNotEmpty()) c.button("+ Routine") {
            AlertDialog.Builder(this).setTitle("Add to day ${i+1}").setItems(available.map { it.name }.toTypedArray()) { _,index ->
                day.add(available[index].id); draw(true)
            }.show()
        }.contentDescription = "Add routine to day ${i+1}"
    }
    body.button("+ Add day") { cycleDays.add(mutableListOf()); draw(true) }
    body.button("Save cycle",Style.PRIMARY) {
        if(cycleName.isBlank()) name.error = "Enter a name"
        else if(cycleDays.all { it.isEmpty() }) toast("Add at least one routine to a day")
        else { journal.saveCycle(cycleId,cycleName.trim(),cycleStart,cycleDays.map { it.toList() }); Widgets.refresh(this); go("Train") }
    }
    cycleId?.let { id ->
        body.button("Delete cycle",Style.QUIET) {
            confirm("Delete cycle?","Your routines and history are kept.") { journal.deleteCycle(id); Widgets.refresh(this); go("Train") }
        }
    }
}
