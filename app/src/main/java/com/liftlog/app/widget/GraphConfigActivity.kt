package com.liftlog.app.widget

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.ScrollView
import com.liftlog.app.*

/** Shown when a graph widget is added or reconfigured: choose the graph, duration and tick boxes. */
class GraphConfigActivity : Activity() {
    private var widget = AppWidgetManager.INVALID_APPWIDGET_ID
    private var spec = GraphSpec(Kind.BODY)

    override fun onCreate(state: Bundle?) {
        Palette.load(this)
        setTheme(Palette.theme.style)
        super.onCreate(state)
        widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID)
        // Backing out must not leave an empty widget behind.
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widget))
        if(widget==AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        spec = state?.getString("spec")?.let { GraphSpec.decode(it) } ?: GraphWidget.load(this,widget) ?: spec
        draw()
    }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("spec",spec.encode()) }

    private fun choices(journal: Journal): List<Pair<String,GraphSpec>> {
        val graphs = mutableListOf(spec.copy(kind = Kind.BODY, id = 0))
        journal.cycles().forEach { graphs.add(spec.copy(kind = Kind.CYCLE, id = it.id)) }
        journal.routines().forEach { graphs.add(spec.copy(kind = Kind.ROUTINE, id = it.id)) }
        journal.routineMoves().forEach { move -> listOf(Kind.VOLUME,Kind.TOP,Kind.ORM).forEach { graphs.add(spec.copy(kind = it, id = move)) } }
        return graphs.map { journal.graphTitle(it) to it }
    }

    private fun draw() {
        val journal = Journal.get(this)
        val root = column().apply { setBackgroundColor(Palette.ground) }
        root.fitSystemBars()
        val scroll = ScrollView(this)
        val body = column().apply { setPadding(dp(16),dp(12),dp(16),dp(24)) }
        scroll.addView(body); root.addView(scroll)
        setContentView(root)
        systemBarIcons(window)
        body.text("Graph widget",26,Palette.ink,true)
        body.button(journal.graphTitle(spec)+"  ▾") {
            val options = choices(journal)
            AlertDialog.Builder(this).setTitle("Choose a graph").setItems(options.map { it.first }.toTypedArray()) { _,i ->
                spec = options[i].second; draw()
            }.show()
        }
        body.card().chart(journal.plot(spec)) {}
        graphOptions(body,spec) { spec = it; draw() }
        body.button("Save widget",Style.PRIMARY) {
            GraphWidget.save(this,widget,spec); GraphWidget.refresh(this)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widget))
            finish()
        }
    }
}
