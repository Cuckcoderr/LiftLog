package com.liftlog.app

import android.content.Context
import android.graphics.Color

/** A two-colour combination. Every other shade is mixed from these two and the text ink. */
enum class Theme(val label: String, background: String, highlight: String, val style: Int) {
    LIME("Lime", "#0F1211", "#C8F36B", R.style.Theme_LiftLog),
    OCEAN("Ocean", "#0B1320", "#5CC8FF", R.style.Theme_LiftLog_Ocean),
    EMBER("Ember", "#151110", "#FF8A4C", R.style.Theme_LiftLog_Ember),
    ROSE("Rose", "#171014", "#FF7AA8", R.style.Theme_LiftLog_Rose),
    VIOLET("Violet", "#12101A", "#B79CFF", R.style.Theme_LiftLog_Violet),
    GOLD("Gold", "#121110", "#F2C14E", R.style.Theme_LiftLog_Gold),
    MINT("Mint", "#0C1614", "#5EEAD4", R.style.Theme_LiftLog_Mint),
    CRIMSON("Crimson", "#140E0E", "#FF6B6B", R.style.Theme_LiftLog_Crimson),
    MONO("Mono", "#101010", "#EDEDED", R.style.Theme_LiftLog_Mono),
    PAPER("Paper", "#F6F4EF", "#1F5C4A", R.style.Theme_LiftLog_Paper),
    SKY("Sky", "#F3F6FB", "#2347B5", R.style.Theme_LiftLog_Sky),
    SAND("Sand", "#F7F0E4", "#8A3B12", R.style.Theme_LiftLog_Sand),
    BLUSH("Blush", "#FBF1F3", "#9B1C48", R.style.Theme_LiftLog_Blush);

    val ground = Color.parseColor(background)
    val accent = Color.parseColor(highlight)
    val light get() = Color.luminance(ground) > 0.5f
}

fun mix(from: Int, to: Int, amount: Float): Int {
    fun channel(a: Int, b: Int) = (a + (b - a) * amount).toInt()
    return Color.rgb(channel(Color.red(from), Color.red(to)), channel(Color.green(from), Color.green(to)),
        channel(Color.blue(from), Color.blue(to)))
}

/** Colours of the chosen theme. Call [load] before drawing outside the activity. */
object Palette {
    var theme = Theme.LIME
        private set
    val ground get() = theme.ground
    val accent get() = theme.accent
    val ink get() = if(theme.light) Color.rgb(24,28,26) else Color.rgb(237,240,234)
    val surface get() = mix(ground, ink, 0.055f)
    val raised get() = mix(ground, ink, 0.11f)
    val muted get() = mix(ground, ink, 0.62f)
    val locked get() = mix(ground, accent, 0.18f)
    // Attendance colours carry a meaning, so they stay the same hue in every theme.
    val good get() = Color.parseColor(if(theme.light) "#1F8A4C" else "#4CC77A")
    val bad get() = Color.parseColor(if(theme.light) "#C62F2C" else "#F0605D")
    val warn get() = Color.parseColor(if(theme.light) "#A87400" else "#F2C037")

    fun load(context: Context) {
        val saved = context.getSharedPreferences("settings",0).getString("theme",null)
        theme = Theme.entries.firstOrNull { it.name==saved } ?: Theme.LIME
    }
    fun choose(context: Context, choice: Theme) {
        context.getSharedPreferences("settings",0).edit().putString("theme",choice.name).apply()
        theme = choice
    }
}
