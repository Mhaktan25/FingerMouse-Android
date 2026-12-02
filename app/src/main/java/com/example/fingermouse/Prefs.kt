package com.example.fingermouse

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    const val NAME = "fingermouse_prefs"
    const val KEY_MODE = "mode"
    const val KEY_SCROLL_DISTANCE = "scroll_distance"
    const val KEY_COOLDOWN_MS = "cooldown_ms"
    const val KEY_ENABLED = "enabled"

    const val MODE_PEN_PAD = "pen_pad"
    const val MODE_AIR_SWIPE = "air_swipe"
    const val MODE_SCROLL = "scroll"
    const val MODE_MOUSE = "mouse"

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun getMode(context: Context): String =
        prefs(context).getString(KEY_MODE, MODE_PEN_PAD) ?: MODE_PEN_PAD

    fun setMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_MODE, mode).apply()
    }

    fun getScrollDistance(context: Context): Int =
        prefs(context).getInt(KEY_SCROLL_DISTANCE, 600)

    fun setScrollDistance(context: Context, px: Int) {
        prefs(context).edit().putInt(KEY_SCROLL_DISTANCE, px).apply()
    }

    fun getCooldownMs(context: Context): Int =
        prefs(context).getInt(KEY_COOLDOWN_MS, 800)

    fun setCooldownMs(context: Context, ms: Int) {
        prefs(context).edit().putInt(KEY_COOLDOWN_MS, ms).apply()
    }

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }
}
