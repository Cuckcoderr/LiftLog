package com.liftlog.app

import android.app.AlertDialog
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

private fun title(value: String) = value.replaceFirstChar { it.uppercase() }

/** Search, muscle filters and the exercise cards. Used by the library and by the picker. */
internal fun MainActivity.exercisePanel(parent: LinearLayout, exclude: Set<Long>, select: (Move) -> Unit): () -> String {
    val search = field("","Search exercises").apply {
        background = rounded(Palette.surface,12); setPadding(dp(14),dp(12),dp(14),dp(12))
    }
    parent.addView(search, LinearLayout.LayoutParams(-1,-2))
    val chips = LinearLayout(this)
    parent.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) },
        LinearLayout.LayoutParams(-1,-2).apply { topMargin = dp(4) })
    val count = parent.text("",12,Palette.muted)

    var muscle: String? = null
    var matches = listOf<Move>()
    val adapter = object: BaseAdapter() {
        override fun getCount() = matches.size
        override fun getItem(position: Int) = matches[position]
        override fun getItemId(position: Int) = matches[position].id
        override fun getView(position: Int, old: View?, group: ViewGroup): View {
            val move = matches[position]
            // The wrapper's padding is the gap between cards.
            val row = old as? LinearLayout ?: column().also { wrap ->
                wrap.setPadding(0,dp(4),0,dp(4))
                val card = wrap.card()
                (card.layoutParams as LinearLayout.LayoutParams).bottomMargin = 0
                card.orientation = LinearLayout.HORIZONTAL; card.gravity = Gravity.CENTER_VERTICAL
                val words = column(); card.addView(words, LinearLayout.LayoutParams(0,-2,1f))
                words.text("",16,Palette.ink,true); words.text("",12,Palette.muted)
                card.text("",22,Palette.accent).setPadding(dp(10),0,dp(2),0)
            }
            val card = row.getChildAt(0) as LinearLayout
            val words = card.getChildAt(0) as LinearLayout
            (words.getChildAt(0) as TextView).text = move.name
            (words.getChildAt(1) as TextView).text = listOf(title(move.muscle),move.gear).filter { it.isNotEmpty() }.joinToString("  ·  ")
            (card.getChildAt(1) as TextView).text = "›"
            return row
        }
    }
    val list = ListView(this).apply {
        this.adapter = adapter; divider = null; dividerHeight = 0
        selector = StateListDrawable(); isVerticalScrollBarEnabled = false
        setOnItemClickListener { _,_,i,_ -> select(matches[i]) }
    }
    fun filter() {
        val words = search.text.toString().trim().split(Regex("\\s+"))
        matches = catalog.filter { m -> m.id !in exclude && (muscle==null || m.muscle==muscle) &&
            words.all { (m.name+" "+m.muscle+" "+m.gear).contains(it,true) } }
        count.text = plural(matches.size,"exercise")
        adapter.notifyDataSetChanged()
    }
    fun drawChips() {
        chips.removeAllViews()
        (listOf<String?>(null) + catalog.map { it.muscle }.distinct().sorted()).forEach { option ->
            chips.button(option?.let(::title) ?: "All",if(muscle==option) Style.PRIMARY else Style.SOFT) {
                muscle = option; drawChips(); filter(); list.setSelection(0)
            }.textSize = 13f
        }
    }
    drawChips(); filter()
    search.watch { filter() }
    parent.addView(list, LinearLayout.LayoutParams(-1,0,1f))
    return { search.text.toString() }
}

/** Asks for the name of an exercise that is not in the library. */
internal fun MainActivity.newExercise(suggestion: String, exclude: Set<Long>, saved: (Long) -> Unit) {
    val input = field(suggestion,"Exercise name")
    val box = column().apply { setPadding(dp(20),0,dp(20),0); addView(input) }
    val dialog = AlertDialog.Builder(this).setTitle("Custom exercise").setView(box).setPositiveButton("Save",null).setNegativeButton("Cancel",null).show()
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        if(input.text.isBlank()) input.error = "Enter a name" else {
            val id = journal.custom(input.text.toString())
            if(id in exclude) input.error = "Already added" else {
                catalog.clear(); catalog.addAll(journal.library()); dialog.dismiss(); saved(id)
            }
        }
    }
}

/** A full-screen exercise picker in the app's own style. */
internal fun MainActivity.pick(exclude: Set<Long>, select: (Long) -> Unit) {
    val dialog = Dialog(this,Palette.theme.style)
    val root = column().apply { setBackgroundColor(Palette.ground) }
    root.fitSystemBars()
    val bar = root.row().apply { setPadding(dp(16),dp(8),dp(10),dp(4)) }
    bar.text("Add exercise",22,Palette.ink,true).fill()
    bar.button("Close",Style.QUIET) { dialog.dismiss() }
    val box = column().apply { setPadding(dp(16),0,dp(16),0) }
    root.addView(box, LinearLayout.LayoutParams(-1,0,1f))
    val query = exercisePanel(box,exclude) { dialog.dismiss(); select(it.id) }
    box.button("+ Custom exercise") { newExercise(query(),exclude) { dialog.dismiss(); select(it) } }
    dialog.setContentView(root)
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setLayout(-1,-1)
        setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }
    dialog.show()
    dialog.window?.let { systemBarIcons(it) }
}

internal fun MainActivity.libraryScreen() {
    heading("Exercise library")
    val query = exercisePanel(body,emptySet()) { move ->
        AlertDialog.Builder(this).setTitle(move.name)
            .setMessage(listOf(title(move.muscle),move.gear).filter { it.isNotEmpty() }.joinToString("  ·  "))
            .setPositiveButton("Close",null).show()
    }
    body.button("+ Custom exercise") { newExercise(query(),emptySet()) { draw() } }
}
