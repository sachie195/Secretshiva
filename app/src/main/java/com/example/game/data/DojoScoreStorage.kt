package com.example.game.data

import android.content.Context
import android.content.SharedPreferences
import com.example.game.model.BladeStyle
import com.example.game.model.GameMode

/**
 * Local persistent storage backed by SharedPreferences for per-mode high scores,
 * selected katana blade style, and audio preferences.
 */
class DojoScoreStorage(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getBestScore(mode: GameMode): Int {
        return prefs.getInt(keyForMode(mode), 0)
    }

    /**
     * Saves [score] if it beats the existing best for [mode].
     * Returns true when a new personal best is achieved.
     */
    fun recordScore(mode: GameMode, score: Int): Boolean {
        val currentBest = getBestScore(mode)
        if (score > currentBest && score > 0) {
            prefs.edit().putInt(keyForMode(mode), score).apply()
            return true
        }
        return false
    }

    fun getBladeStyle(): BladeStyle {
        val savedName = prefs.getString(KEY_BLADE_STYLE, BladeStyle.STEEL.name)
        return BladeStyle.entries.firstOrNull { it.name == savedName } ?: BladeStyle.STEEL
    }

    fun setBladeStyle(style: BladeStyle) {
        prefs.edit().putString(KEY_BLADE_STYLE, style.name).apply()
    }

    fun isSoundEnabled(): Boolean = prefs.getBoolean(KEY_SOUND_ENABLED, true)

    fun setSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SOUND_ENABLED, enabled).apply()
    }

    fun isMusicEnabled(): Boolean = prefs.getBoolean(KEY_MUSIC_ENABLED, true)

    fun setMusicEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MUSIC_ENABLED, enabled).apply()
    }

    private fun keyForMode(mode: GameMode): String = when (mode) {
        GameMode.CLASSIC -> KEY_BEST_CLASSIC
        GameMode.ZEN -> KEY_BEST_ZEN
        GameMode.ARCADE -> KEY_BEST_ARCADE
    }

    companion object {
        private const val PREFS_NAME = "dojo_slice_prefs"
        private const val KEY_BEST_CLASSIC = "best_score_classic"
        private const val KEY_BEST_ZEN = "best_score_zen"
        private const val KEY_BEST_ARCADE = "best_score_arcade"
        private const val KEY_BLADE_STYLE = "blade_style"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val KEY_MUSIC_ENABLED = "music_enabled"
    }
}
