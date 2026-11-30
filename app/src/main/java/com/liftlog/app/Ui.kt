package com.liftlog.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

enum class Style { PRIMARY, SOFT, QUIET }

fun Context.dp(value: Int) = (resources.displayMetrics.density*value).roundToInt()
fun Context.rounded(color: Int, radius: Int = 12) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
private fun Context.pressable(color: Int, radius: Int = 12) =
    RippleDrawable(ColorStateList.valueOf((Palette.ink and 0xFFFFFF) or (0x32 shl 24)), rounded(color,radius), rounded(Color.WHITE,radius))

fun Context.hideKeyboard(view: View) {
    getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(view.windowToken,0)
}
fun plural(count: Int, noun: String) = "$count $noun" + if(count==1) "" else "s"

/** Keeps content clear of the status bar, navigation bar and keyboard. */
@Suppress("DEPRECATION")
fun View.fitSystemBars() = setOnApplyWindowInsetsListener { v,insets ->
    v.setPadding(insets.systemWindowInsetLeft,insets.systemWindowInsetTop,insets.systemWindowInsetRight,insets.systemWindowInsetBottom)
    insets
}

/** Draws behind the system bars, with dark icons on light themes. */
@Suppress("DEPRECATION")
fun systemBarIcons(window: Window) {
    var flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    if(Palette.theme.light) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    window.decorView.systemUiVisibility = flags
}

fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

fun LinearLayout.row(top: Int = 0): LinearLayout = LinearLayout(context).also {
    it.gravity = Gravity.CENTER_VERTICAL
    addView(it, LinearLayout.LayoutParams(-1,-2).apply { topMargin = context.dp(top) })
}

fun LinearLayout.card(): LinearLayout = context.column().also {
    it.background = context.rounded(Palette.surface,16)
    it.setPadding(context.dp(14),context.dp(12),context.dp(14),context.dp(12))
    addView(it, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = context.dp(10) })
}

fun LinearLayout.text(value: String, size: Int = 15, color: Int = Palette.ink, bold: Boolean = false): TextView =
    TextView(context).also {
        it.text = value; it.textSize = size.toFloat(); it.setTextColor(color)
        if(bold) it.typeface = Typeface.create("sans-serif-medium",Typeface.NORMAL)
        it.setPadding(0,context.dp(2),0,context.dp(2))
        addView(it)
    }

/** Makes a view in a horizontal row take the remaining width. */
fun <T: View> T.fill(weight: Float = 1f): T {
    val old = layoutParams as? LinearLayout.LayoutParams
    layoutParams = LinearLayout.LayoutParams(0, old?.height ?: -2, weight).apply { old?.let { setMargins(it.leftMargin,it.topMargin,it.rightMargin,it.bottomMargin) } }
    return this
}

fun LinearLayout.button(title: String, style: Style = Style.SOFT, click: () -> Unit): Button = Button(context).also {
    it.text = title; it.isAllCaps = false; it.textSize = 14f
    it.minWidth = 0; it.minimumWidth = 0; it.minHeight = context.dp(44); it.minimumHeight = context.dp(44)
    it.stateListAnimator = null
    it.setTextColor(if(style==Style.PRIMARY) Palette.ground else Palette.accent)
    it.background = context.pressable(when(style) { Style.PRIMARY -> Palette.accent; Style.SOFT -> Palette.raised; Style.QUIET -> Color.TRANSPARENT })
    val side = context.dp(if(style==Style.QUIET) 8 else 16)
    it.setPadding(side,0,side,0)
    val stacked = orientation==LinearLayout.VERTICAL
    addView(it, LinearLayout.LayoutParams(if(stacked) -1 else -2, -2).apply {
        if(stacked) { topMargin = context.dp(4); bottomMargin = context.dp(4) } else marginEnd = context.dp(6)
    })
    it.setOnClickListener { _ -> click() }
}

fun Context.field(value: String, hintText: String, type: Int = InputType.TYPE_CLASS_TEXT) = EditText(this).apply {
    inputType = type; isSingleLine = true; setText(value); hint = hintText; setSelectAllOnFocus(true)
    setTextColor(Palette.ink); setHintTextColor(Palette.muted)
}

fun EditText.watch(onChange: (String) -> Unit) = addTextChangedListener(object: TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    override fun afterTextChanged(s: Editable?) { onChange(s.toString()) }
})

const val DECIMAL = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
const val WHOLE = InputType.TYPE_CLASS_NUMBER

fun parseNumber(text: String) = text.trim().replace(',','.').toDoubleOrNull()?.takeIf { it.isFinite() }

/**
 * A compact − value + control. The value can also be typed.
 * [read] returns the stored value, [bump] changes it by one step, and [type] stores typed text,
 * returning false when the text is not a valid value.
 */
fun LinearLayout.stepper(name: String, inputType: Int, read: () -> String, bump: (Int) -> Unit,
                         type: (String) -> Boolean, focused: () -> Unit = {}): EditText {
    val box = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; background = context.rounded(Palette.raised,10) }
    addView(box, LinearLayout.LayoutParams(-2,context.dp(46)).apply { marginEnd = context.dp(6) })
    val input = context.field(read(),"0",inputType).apply {
        background = null; gravity = Gravity.CENTER; textSize = 16f; setPadding(0,0,0,0)
        contentDescription = name
    }
    var writing = false
    fun show() { writing = true; input.setText(read()); input.error = null; writing = false }
    fun key(symbol: String, label: String, direction: Int) = TextView(context).apply {
        text = symbol; textSize = 20f; gravity = Gravity.CENTER; setTextColor(Palette.accent)
        contentDescription = "$label $name"
        background = context.pressable(Color.TRANSPARENT,10)
        setOnClickListener { context.hideKeyboard(this); input.clearFocus(); bump(direction); show() }
    }
    box.addView(key("−","Decrease",-1), LinearLayout.LayoutParams(context.dp(32),-1))
    box.addView(input, LinearLayout.LayoutParams(0,-1,1f))
    box.addView(key("+","Increase",1), LinearLayout.LayoutParams(context.dp(32),-1))
    input.watch { if(!writing) input.error = if(type(it)) null else "Invalid" }
    input.setOnFocusChangeListener { _,has -> if(has) focused() else if(input.error==null) show() }
    input.tag = Runnable { show() }
    return input
}

/** Shows a stepper's stored value again after something else changed it. */
fun EditText.reload() { (tag as Runnable).run() }

/** A stepper for whole numbers held by the caller. */
fun LinearLayout.counter(name: String, range: IntRange, read: () -> Int, write: (Int) -> Unit) =
    stepper(name, WHOLE, { read().toString() }, { write((read()+it).coerceIn(range)) }, { text ->
        val n = text.toIntOrNull()?.takeIf { it in range }
        if(n!=null) write(n)
        n!=null
    })
