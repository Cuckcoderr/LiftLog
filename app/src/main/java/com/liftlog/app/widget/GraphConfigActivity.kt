package com.liftlog.app.widget

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import com.liftlog.app.*

/**
 * Shown when a graph widget is added, reconfigured or edited from its Edit button: manage the
 * stack of graphs and choose each one's duration and tick boxes.
 */
class GraphConfigActivity : Activity() {
    private var widget = AppWidgetManager.INVALID_APPWIDGET_ID
    private val specs = mutableListOf<GraphSpec>()
    private var selected = 0
    private lateinit var body: LinearLayout

    override fun onCreate(state: Bundle?) {
        Palette.load(this)
        setTheme(Palette.theme.style)
        super.onCreate(state)
        widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID)
        // Backing out must not leave an empty widget behind.
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widget))
        if(widget==AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val saved = state?.getStringArray("specs")?.mapNotNull { GraphSpec.decode(it) }
        specs.addAll(saved ?: GraphWidget.load(this,widget).ifEmpty { listOf(GraphSpec(Kind.BODY)) })
        selected = (state?.getInt("selected") ?: GraphWidget.page(this,widget)).coerceIn(0,specs.lastIndex)
        build()
        draw()
    }
    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putStringArray("specs",specs.map { it.encode() }.toTypedArray()); out.putInt("selected",selected)
    }

    /** Offers every graph, keeping [like]'s duration and tick boxes. */
    private fun choose(title: String, like: GraphSpec, chosen: (GraphSpec) -> Unit) {
        val journal = Journal.get(this)
        val graphs = mutableListOf(like.copy(kind = Kind.BODY, id = 0))
        journal.cycles().forEach { graphs.add(like.copy(kind = Kind.CYCLE, id = it.id)) }
        journal.routines().forEach { graphs.add(like.copy(kind = Kind.ROUTINE, id = it.id)) }
        journal.routineMoves().forEach { move -> listOf(Kind.VOLUME,Kind.TOP,Kind.ORM).forEach { graphs.add(like.copy(kind = it, id = move)) } }
        AlertDialog.Builder(this).setTitle(title).setItems(graphs.map { journal.graphTitle(it) }.toTypedArray()) { _,i ->
            chosen(graphs[i])
        }.show()
    }

    /** The window is built once; changes replace only its content, so it neither flickers nor jumps. */
    private fun build() {
        val root = column().apply { setBackgroundColor(Palette.ground) }
        root.fitSystemBars()
        body = column().apply { setPadding(dp(16),dp(12),dp(16),dp(24)) }
        root.addView(ScrollView(this).apply { addView(body) })
        setContentView(root)
        systemBarIcons(window)
    }

    private fun draw() {
        val journal = Journal.get(this)
        body.removeAllViews()
        body.text("Graph widget",26,Palette.ink,true)
        body.text("The widget shows one graph at a time. Its arrows move through this list.",14,Palette.muted)
        specs.forEachIndexed { i,spec ->
            body.button("${i+1}.  ${journal.graphTitle(spec)} · ${spec.range.label}",if(i==selected) Style.PRIMARY else Style.SOFT) {
                selected = i; draw()
            }.apply { textSize = 13f }
        }
        body.button("+ Add graph",Style.QUIET) {
            choose("Add a graph",specs[selected]) { specs.add(it); selected = specs.lastIndex; draw() }
        }
        val spec = specs[selected]
        body.text("Graph ${selected+1}",18,Palette.ink,true)
        body.button(journal.graphTitle(spec)+"  ▾") { choose("Change this graph",spec) { specs[selected] = it; draw() } }
        body.card().chart(journal.plot(spec)) {}
        graphOptions(body,spec) { specs[selected] = it; draw() }
        if(specs.size>1) {
            val line = body.row(4)
            fun move(step: Int) {
                val other = selected+step
                specs[selected] = specs[other].also { specs[other] = specs[selected] }
                selected = other; draw()
            }
            if(selected>0) line.button("Move up") { move(-1) }.fill()
            if(selected<specs.lastIndex) line.button("Move down") { move(1) }.fill()
            line.button("Remove") { specs.removeAt(selected); selected = minOf(selected,specs.lastIndex); draw() }.fill()
        }
        body.button("Save widget",Style.PRIMARY) {
            GraphWidget.save(this,widget,specs,selected); GraphWidget.refresh(this)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widget))
            finish()
        }
    }
}
