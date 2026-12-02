package com.example.fingermouse

import android.content.Context

object Prefs {
    private const val NAME = "fingermouse_prefs"
    private const val KEY_MODE = "mode"
    private const val KEY_SCROLL_DISTANCE = "scroll_distance"
    private const val KEY_COOLDOWN_MS = "cooldown_ms"

    const val MODE_SCROLL = "scroll"
    const val MODE_MOUSE = "mouse"

    fun getMode(context: Context): String =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getString(KEY_MODE, MODE_SCROLL) ?: MODE_SCROLL

    fun setMode(context: Context, mode: String) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODE, mode).apply()
    }

    fun getScrollDistance(context: Context): Int =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getInt(KEY_SCROLL_DISTANCE, 600)

    fun setScrollDistance(context: Context, px: Int) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_SCROLL_DISTANCE, px).apply()
    }

    fun getCooldownMs(context: Context): Int =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getInt(KEY_COOLDOWN_MS, 900)

    fun setCooldownMs(context: Context, ms: Int) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_COOLDOWN_MS, ms).apply()
    }
}
