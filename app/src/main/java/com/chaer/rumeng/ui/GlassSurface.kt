package com.chaer.rumeng.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object Appearance {
    private const val DEFAULT_TRANSPARENCY = .24f
    var dark by mutableStateOf(true)
    var transparency by mutableFloatStateOf(DEFAULT_TRANSPARENCY)
    val windowTransparency get() = .20f * transparency
    private var prefs: SharedPreferences? = null

    fun load(context: Context) {
        if (prefs != null) return
        val saved = context.getSharedPreferences("rumeng-appearance", Context.MODE_PRIVATE)
        prefs = saved
        dark = saved.getBoolean("dark", true)
        transparency = saved.getFloat("transparency", DEFAULT_TRANSPARENCY).let {
            if (it.isFinite()) it.coerceIn(0f, .85f) else DEFAULT_TRANSPARENCY
        }
    }

    fun save() {
        prefs?.edit()?.putBoolean("dark", dark)?.putFloat("transparency", transparency)?.apply()
    }

    fun reset() {
        dark = true
        transparency = DEFAULT_TRANSPARENCY
        save()
    }
}
