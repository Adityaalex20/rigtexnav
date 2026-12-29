package com.rigtex.nav

import android.content.Context

object NavPreferences {

    private const val PREFS_NAME = "rigtexnav_prefs"
    private const val KEY_FORWARDING_ENABLED = "forwarding_enabled"
    private const val KEY_AUTO_DISMISS_SEC = "auto_dismiss_sec"
    private const val KEY_COOLDOWN_SEC = "cooldown_sec"
    private const val KEY_ARROW_STYLE = "arrow_style"
    private const val KEY_SHOW_ETA = "show_eta"

    // Default 2 detik memberi respons cepat tanpa membuat Band bergetar berlebihan.
    const val DEFAULT_COOLDOWN_SEC = 2
    const val DEFAULT_AUTO_DISMISS_SEC = 5

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isForwardingEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FORWARDING_ENABLED, true)

    fun setForwardingEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_FORWARDING_ENABLED, enabled).apply()
    }

    fun isShowEtaEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_ETA, true)

    fun setShowEtaEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_ETA, enabled).apply()
    }

    fun getAutoDismissSeconds(context: Context): Int =
        prefs(context).getInt(KEY_AUTO_DISMISS_SEC, DEFAULT_AUTO_DISMISS_SEC)

    fun setAutoDismissSeconds(context: Context, seconds: Int) {
        prefs(context).edit().putInt(KEY_AUTO_DISMISS_SEC, seconds.coerceIn(0, 300)).apply()
    }

    fun formatAutoDismissLabel(seconds: Int): String =
        if (seconds <= 0) "Tetap tampil" else "$seconds detik"

    fun getCooldownSeconds(context: Context): Int =
        prefs(context).getInt(KEY_COOLDOWN_SEC, DEFAULT_COOLDOWN_SEC)

    fun setCooldownSeconds(context: Context, seconds: Int) {
        prefs(context).edit().putInt(KEY_COOLDOWN_SEC, seconds.coerceIn(0, 300)).apply()
    }

    fun formatCooldownLabel(seconds: Int): String = when {
        seconds <= 0 -> "Instan (tanpa jeda)"
        seconds == 1 -> "Realtime (1 detik)"
        seconds == 2 -> "Cepat (2 detik)"
        else -> "Jeda $seconds detik"
    }

    fun getArrowStyle(context: Context): DirectionArt.Style {
        val name = prefs(context).getString(
            KEY_ARROW_STYLE,
            DirectionArt.Style.COLORED_POSITIONED.name
        )
        return DirectionArt.Style.entries.firstOrNull { it.name == name }
            ?: DirectionArt.Style.COLORED_POSITIONED
    }

    fun setArrowStyle(context: Context, style: DirectionArt.Style) {
        prefs(context).edit().putString(KEY_ARROW_STYLE, style.name).apply()
    }
}
