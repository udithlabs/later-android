package com.udithlabs.later.core

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

class PrefsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isNightMode: Boolean
        get() = prefs.getBoolean(KEY_NIGHT_MODE, false)
        set(value) {
            prefs.edit { putBoolean(KEY_NIGHT_MODE, value) }
        }

    var isSoundEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND_ENABLED, true)
        set(value) {
            prefs.edit { putBoolean(KEY_SOUND_ENABLED, value) }
        }

    private companion object {
        const val PREFS_NAME = "later_prefs"
        const val KEY_NIGHT_MODE = "later_night_mode"
        const val KEY_SOUND_ENABLED = "later_sound_enabled"
    }
}
