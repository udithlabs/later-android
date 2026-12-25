package com.udithlabs.later.core

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.core.content.edit

class PrefsStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isNightMode: Boolean
        get() {
            if (!prefs.contains(KEY_NIGHT_MODE)) {
                val nightMask = appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                return nightMask == Configuration.UI_MODE_NIGHT_YES
            }
            return prefs.getBoolean(KEY_NIGHT_MODE, false)
        }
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
