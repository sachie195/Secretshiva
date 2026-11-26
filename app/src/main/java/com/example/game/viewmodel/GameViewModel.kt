package com.example.game.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.game.audio.DojoSoundEngine
import com.example.game.data.DojoScoreStorage
import com.example.game.engine.GameEngine
import com.example.game.model.BladeStyle
import com.example.game.model.GameHudState
import com.example.game.model.GameMode
import kotlinx.coroutines.flow.StateFlow

/**
 * MVVM ViewModel hosting the Dojo Slice GameEngine, sound synthesizer,
 * and local SharedPreferences score persistence across configuration changes.
 */
class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val scoreStorage = DojoScoreStorage(application)
    private val soundEngine = DojoSoundEngine(application)
    val gameEngine = GameEngine(scoreStorage, soundEngine)

    val hudState: StateFlow<GameHudState> = gameEngine.hudState

    fun onHostResume() {
        soundEngine.onHostResume()
    }

    fun onHostPause() {
        soundEngine.onHostPause()
        gameEngine.pauseGame()
    }

    fun pauseGame() = gameEngine.pauseGame()
    fun resumeGame() = gameEngine.resumeGame()
    fun retryGame() = gameEngine.retryGame()
    fun returnToMenu() = gameEngine.returnToMenu()
    fun selectBladeStyle(style: BladeStyle) = gameEngine.selectBladeStyle(style)
    fun toggleSound() = gameEngine.toggleSound()
    fun toggleMusic() = gameEngine.toggleMusic()
    fun triggerMenuRingTap(mode: GameMode) = gameEngine.triggerMenuRingTap(mode)

    override fun onCleared() {
        super.onCleared()
        soundEngine.release()
    }
}
