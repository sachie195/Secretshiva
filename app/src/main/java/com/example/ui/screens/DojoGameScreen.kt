package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.game.engine.GameEngine
import com.example.game.model.GamePhase
import com.example.game.render.DojoCanvasRenderer
import com.example.game.viewmodel.GameViewModel
import com.example.ui.components.GameOverOverlay
import com.example.ui.components.InGameHudOverlay
import com.example.ui.components.MainMenuOverlay
import com.example.ui.components.PauseOverlay
import com.example.ui.input.dojoSwipeInput
import kotlin.math.hypot

@Composable
fun DojoGameScreen(
    viewModel: GameViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val engine = viewModel.gameEngine
    val renderer = remember(context) { DojoCanvasRenderer(context) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                engine.updateViewport(size.width.toFloat(), size.height.toFloat())
            }
    ) {
        // Layer 1: Hardware-cached wooden dojo backdrop (never recomposes during gameplay)
        Image(
            painter = painterResource(id = R.drawable.img_dojo_wood_bg),
            contentDescription = stringResource(R.string.dojo_background_desc),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer()
        )

        // Layer 2: Isolated 60 FPS Game Canvas — decoupled from HUD state recompositions!
        DojoPlayfieldCanvas(
            engine = engine,
            renderer = renderer
        )

        // Layer 3: HUD & Modal Overlays (only recomposes when quantized HUD values change)
        DojoHudLayer(viewModel = viewModel)
    }
}

@Composable
private fun DojoPlayfieldCanvas(
    engine: GameEngine,
    renderer: DojoCanvasRenderer
) {
    var frameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(engine) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = (frameNanos - lastNanos) / 1_000_000_000f
                    engine.stepFrame(dt)
                }
                lastNanos = frameNanos
                frameTick++
            }
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("game_playfield_canvas")
            .dojoSwipeInput(
                key = engine,
                onSwipeStart = { startOffset ->
                    engine.onPointerDown(startOffset.x, startOffset.y)
                },
                onSwipeSegment = { segment ->
                    engine.onPointerMove(segment.end.x, segment.end.y)
                },
                onSwipeEnd = {
                    engine.onPointerUp()
                },
                onTap = { tapOffset ->
                    if (engine.phase == GamePhase.MENU) {
                        val tappedRing = engine.menuRings.firstOrNull { ring ->
                            !ring.sliced &&
                                hypot(tapOffset.x - ring.centerX, tapOffset.y - ring.centerY) <= ring.ringRadius * 1.15f
                        }
                        if (tappedRing != null) {
                            engine.triggerMenuRingTap(tappedRing.mode)
                        }
                    }
                }
            )
    ) {
        @Suppress("UNUSED_EXPRESSION")
        frameTick
        with(renderer) {
            render(engine)
        }
    }
}

@Composable
private fun DojoHudLayer(
    viewModel: GameViewModel
) {
    val hudState by viewModel.hudState.collectAsStateWithLifecycle()

    BackHandler(enabled = hudState.phase != GamePhase.MENU) {
        when (hudState.phase) {
            GamePhase.PLAYING -> viewModel.pauseGame()
            GamePhase.PAUSED -> viewModel.resumeGame()
            GamePhase.GAME_OVER -> viewModel.returnToMenu()
            else -> Unit
        }
    }

    if (hudState.phase == GamePhase.MENU) {
        MainMenuOverlay(
            hudState = hudState,
            onToggleSound = viewModel::toggleSound,
            onToggleMusic = viewModel::toggleMusic,
            onSelectBlade = viewModel::selectBladeStyle,
            onSelectMode = viewModel::triggerMenuRingTap
        )
    }

    if (hudState.phase == GamePhase.PLAYING ||
        hudState.phase == GamePhase.PAUSED ||
        hudState.phase == GamePhase.BOMB_EXPLOSION
    ) {
        InGameHudOverlay(
            hudState = hudState,
            onPause = viewModel::pauseGame
        )
    }

    PauseOverlay(
        visible = hudState.phase == GamePhase.PAUSED,
        hudState = hudState,
        onResume = viewModel::resumeGame,
        onRetry = viewModel::retryGame,
        onMainMenu = viewModel::returnToMenu,
        onToggleSound = viewModel::toggleSound,
        onToggleMusic = viewModel::toggleMusic
    )

    GameOverOverlay(
        visible = hudState.phase == GamePhase.GAME_OVER,
        hudState = hudState,
        onRetry = viewModel::retryGame,
        onMainMenu = viewModel::returnToMenu
    )
}
