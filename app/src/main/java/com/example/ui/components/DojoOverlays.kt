package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.BladeStyle
import com.example.game.model.GameHudState
import com.example.game.model.GameMode
import com.example.ui.theme.ArcadeViolet
import com.example.ui.theme.BombDanger
import com.example.ui.theme.ClassicEmerald
import com.example.ui.theme.DojoAmber
import com.example.ui.theme.DojoCrimson
import com.example.ui.theme.DojoGold
import com.example.ui.theme.DojoParchment
import com.example.ui.theme.DojoParchmentMuted
import com.example.ui.theme.DojoWoodDark
import com.example.ui.theme.DojoWoodMid
import com.example.ui.theme.DojoWoodSurface
import com.example.ui.theme.DoubleMagenta
import com.example.ui.theme.FreezeIce
import com.example.ui.theme.FrenzyFire
import com.example.ui.theme.ZenJade

@Composable
fun MainMenuOverlay(
    hudState: GameHudState,
    onToggleSound: () -> Unit,
    onToggleMusic: () -> Unit,
    onSelectBlade: (BladeStyle) -> Unit,
    onSelectMode: (GameMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Top Header: Title + Audio Controls
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DojoCircleIconButton(
                    icon = if (hudState.soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = stringResource(R.string.hud_sound_toggle),
                    active = hudState.soundEnabled,
                    onClick = onToggleSound,
                    testTag = "sound_toggle_button"
                )
                Spacer(modifier = Modifier.width(10.dp))
                DojoCircleIconButton(
                    icon = if (hudState.musicEnabled) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
                    contentDescription = stringResource(R.string.hud_music_toggle),
                    active = hudState.musicEnabled,
                    onClick = onToggleMusic,
                    testTag = "music_toggle_button"
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = stringResource(R.string.menu_title),
                style = MaterialTheme.typography.displayLarge.copy(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.85f),
                        offset = Offset(4f, 6f),
                        blurRadius = 10f
                    )
                ),
                color = DojoGold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                shape = RoundedCornerShape(50),
                color = DojoWoodDark.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, DojoGold.copy(alpha = 0.45f))
            ) {
                Text(
                    text = stringResource(R.string.menu_subtitle),
                    style = MaterialTheme.typography.labelLarge,
                    color = DojoParchment,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp)
                )
            }
        }

        // Bottom Dock: Katana Blade Selector + Mode High Scores
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Tactile Katana Blade Selector (swipe anywhere to preview!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (style in BladeStyle.entries) {
                    val selected = hudState.bladeStyle == style
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) DojoWoodSurface.copy(alpha = 0.94f) else DojoWoodDark.copy(alpha = 0.72f),
                        border = BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) style.auraColor else style.auraColor.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectBlade(style) }
                            .testTag("blade_style_${style.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(style.auraColor)
                                    .border(1.5.dp, style.coreColor, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = style.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) style.auraColor else DojoParchmentMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Personal Best Bar (also acts as accessible one-tap mode selector)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ModeBestPill(
                    label = stringResource(R.string.mode_classic),
                    best = hudState.bestClassic,
                    accent = ClassicEmerald,
                    onClick = { onSelectMode(GameMode.CLASSIC) },
                    testTag = "mode_classic_button",
                    modifier = Modifier.weight(1f)
                )
                ModeBestPill(
                    label = stringResource(R.string.mode_zen),
                    best = hudState.bestZen,
                    accent = ZenJade,
                    onClick = { onSelectMode(GameMode.ZEN) },
                    testTag = "mode_zen_button",
                    modifier = Modifier.weight(1f)
                )
                ModeBestPill(
                    label = stringResource(R.string.mode_arcade),
                    best = hudState.bestArcade,
                    accent = ArcadeViolet,
                    onClick = { onSelectMode(GameMode.ARCADE) },
                    testTag = "mode_arcade_button",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ModeBestPill(
    label: String,
    best: Int,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = DojoWoodDark.copy(alpha = 0.80f),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.75f)),
        modifier = modifier
            .height(60.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    tint = DojoGold,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = best.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = DojoParchment
                )
            }
        }
    }
}

@Composable
fun InGameHudOverlay(
    hudState: GameHudState,
    onPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scoreScale by animateFloatAsState(
        targetValue = if (hudState.score > 0) 1f else 0.96f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "scoreScale"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // Top-Left: Current Score & Personal Best
        Column(
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            Text(
                text = hudState.score.toString(),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 44.sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.85f),
                        offset = Offset(3f, 5f),
                        blurRadius = 8f
                    )
                ),
                color = DojoGold,
                modifier = Modifier
                    .scale(scoreScale)
                    .testTag("hud_score_text")
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = DojoWoodDark.copy(alpha = 0.68f),
                border = BorderStroke(1.dp, DojoGold.copy(alpha = 0.35f))
            ) {
                Text(
                    text = stringResource(R.string.hud_best_label, hudState.bestScore),
                    style = MaterialTheme.typography.labelMedium,
                    color = DojoParchment,
                    modifier = Modifier
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                        .testTag("hud_best_text")
                )
            }
        }

        // Top-Center: Active Power-ups & Blitz/Streak Momentum Pills
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (hudState.blitzLevel >= 2) {
                PowerupBadge(
                    icon = Icons.Filled.LocalFireDepartment,
                    label = stringResource(R.string.hud_blitz_label, (hudState.blitzLevel - 1) * 5),
                    color = FrenzyFire
                )
            } else if (hudState.streak >= 5) {
                PowerupBadge(
                    icon = Icons.Filled.Bolt,
                    label = stringResource(R.string.hud_streak_label, hudState.streak),
                    color = DojoGold
                )
            }
            if (hudState.freezeDisplaySec > 0) {
                PowerupBadge(
                    icon = Icons.Filled.AcUnit,
                    label = "${stringResource(R.string.powerup_freeze)} ${hudState.freezeDisplaySec}s",
                    color = FreezeIce
                )
            }
            if (hudState.frenzyDisplaySec > 0) {
                PowerupBadge(
                    icon = Icons.Filled.LocalFireDepartment,
                    label = "${stringResource(R.string.powerup_frenzy)} ${hudState.frenzyDisplaySec}s",
                    color = FrenzyFire
                )
            }
            if (hudState.doublePointsDisplaySec > 0) {
                PowerupBadge(
                    icon = Icons.Filled.Bolt,
                    label = "${stringResource(R.string.powerup_double)} ${hudState.doublePointsDisplaySec}s",
                    color = DoubleMagenta
                )
            }
        }

        // Top-Right: Lives (Classic) or Countdown Timer (Zen/Arcade) + Pause Button
        Row(
            modifier = Modifier.align(Alignment.TopEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hudState.mode.hasLives) {
                LivesIndicatorRow(
                    livesRemaining = hudState.livesRemaining,
                    maxLives = hudState.maxLives
                )
            } else {
                CountdownBadge(
                    secondsRemaining = hudState.timeRemainingDisplaySec,
                    isFrozen = hudState.freezeDisplaySec > 0
                )
            }

            DojoCircleIconButton(
                icon = Icons.Filled.Pause,
                contentDescription = stringResource(R.string.hud_pause),
                active = true,
                onClick = onPause,
                testTag = "pause_button"
            )
        }
    }
}

@Composable
private fun PowerupBadge(
    icon: ImageVector,
    label: String,
    color: Color
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = DojoWoodDark.copy(alpha = 0.85f),
        border = BorderStroke(1.5.dp, color)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = color
            )
        }
    }
}

@Composable
private fun LivesIndicatorRow(
    livesRemaining: Int,
    maxLives: Int
) {
    val lostCount = (maxLives - livesRemaining).coerceIn(0, maxLives)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = DojoWoodDark.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, DojoGold.copy(alpha = 0.35f)),
        modifier = Modifier.testTag("hud_lives_row")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 0 until maxLives) {
                val isLost = i < lostCount
                val scale by animateFloatAsState(
                    targetValue = if (isLost) 1.15f else 0.92f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "lifeXScale"
                )
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(
                        if (isLost) R.string.hud_life_lost else R.string.hud_life_active
                    ),
                    tint = if (isLost) BombDanger else DojoParchmentMuted.copy(alpha = 0.38f),
                    modifier = Modifier
                        .size(26.dp)
                        .scale(scale)
                )
            }
        }
    }
}

@Composable
private fun CountdownBadge(
    secondsRemaining: Int,
    isFrozen: Boolean
) {
    val totalSec = secondsRemaining.coerceAtLeast(0)
    val mins = totalSec / 60
    val secs = totalSec % 60
    val formatted = "%d:%02d".format(mins, secs)
    val accent = when {
        isFrozen -> FreezeIce
        totalSec <= 10 -> BombDanger
        else -> DojoGold
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = DojoWoodDark.copy(alpha = 0.78f),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.8f)),
        modifier = Modifier.testTag("hud_timer_text")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isFrozen) Icons.Filled.AcUnit else Icons.Filled.Timer,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = formatted,
                style = MaterialTheme.typography.headlineMedium,
                color = accent
            )
        }
    }
}

@Composable
fun PauseOverlay(
    visible: Boolean,
    hudState: GameHudState,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onMainMenu: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleMusic: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.9f),
        exit = fadeOut() + scaleOut(targetScale = 0.9f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            DojoScrollCard(
                modifier = Modifier
                    .widthIn(max = 380.dp)
                    .fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.pause_title),
                    style = MaterialTheme.typography.displayMedium,
                    color = DojoGold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DojoCircleIconButton(
                        icon = if (hudState.soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = stringResource(R.string.hud_sound_toggle),
                        active = hudState.soundEnabled,
                        onClick = onToggleSound,
                        testTag = "pause_sound_toggle"
                    )
                    DojoCircleIconButton(
                        icon = if (hudState.musicEnabled) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
                        contentDescription = stringResource(R.string.hud_music_toggle),
                        active = hudState.musicEnabled,
                        onClick = onToggleMusic,
                        testTag = "pause_music_toggle"
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                DojoPrimaryButton(
                    text = stringResource(R.string.action_resume),
                    icon = Icons.Filled.PlayArrow,
                    onClick = onResume,
                    testTag = "resume_button"
                )
                Spacer(modifier = Modifier.height(12.dp))
                DojoSecondaryButton(
                    text = stringResource(R.string.action_retry),
                    icon = Icons.Filled.Refresh,
                    onClick = onRetry,
                    testTag = "pause_retry_button"
                )
                Spacer(modifier = Modifier.height(12.dp))
                DojoSecondaryButton(
                    text = stringResource(R.string.action_main_menu),
                    icon = Icons.Filled.Home,
                    onClick = onMainMenu,
                    testTag = "pause_menu_button"
                )
            }
        }
    }
}

@Composable
fun GameOverOverlay(
    visible: Boolean,
    hudState: GameHudState,
    onRetry: () -> Unit,
    onMainMenu: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(
            initialScale = 0.86f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
        ),
        exit = fadeOut() + scaleOut(targetScale = 0.9f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.68f))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            DojoScrollCard(
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
            ) {
                Text(
                    text = stringResource(
                        if (hudState.endedByTimeUp) R.string.game_over_time_up else R.string.game_over_title
                    ),
                    style = MaterialTheme.typography.displayMedium,
                    color = if (hudState.endedByTimeUp) DojoGold else DojoCrimson,
                    textAlign = TextAlign.Center
                )

                if (hudState.isNewHighScore) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = DojoGold,
                        modifier = Modifier.testTag("new_high_score_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EmojiEvents,
                                contentDescription = null,
                                tint = DojoWoodDark,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.game_over_new_best),
                                style = MaterialTheme.typography.labelLarge,
                                color = DojoWoodDark
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = stringResource(R.string.game_over_final_score),
                    style = MaterialTheme.typography.labelLarge,
                    color = DojoParchmentMuted
                )
                Text(
                    text = hudState.score.toString(),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 54.sp),
                    color = DojoGold,
                    modifier = Modifier.testTag("game_over_score_text")
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatBox(
                        label = stringResource(R.string.game_over_best_score),
                        value = hudState.bestScore.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatBox(
                        label = stringResource(R.string.game_over_fruits_sliced),
                        value = hudState.fruitsSliced.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatBox(
                        label = stringResource(R.string.game_over_max_combo),
                        value = if (hudState.maxCombo >= 3) "${hudState.maxCombo}x" else "-",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                DojoPrimaryButton(
                    text = stringResource(R.string.action_retry),
                    icon = Icons.Filled.Refresh,
                    onClick = onRetry,
                    testTag = "retry_button"
                )
                Spacer(modifier = Modifier.height(12.dp))
                DojoSecondaryButton(
                    text = stringResource(R.string.action_main_menu),
                    icon = Icons.Filled.Home,
                    onClick = onMainMenu,
                    testTag = "main_menu_button"
                )
            }
        }
    }
}

@Composable
private fun StatBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = DojoWoodDark.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, DojoGold.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = DojoParchment
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = DojoParchmentMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DojoScrollCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .shadow(18.dp, RoundedCornerShape(26.dp))
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(DojoWoodSurface, DojoWoodMid, DojoWoodDark)
                )
            )
            .border(
                width = 2.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(DojoGold, DojoAmber.copy(alpha = 0.5f))
                ),
                shape = RoundedCornerShape(26.dp)
            )
            .padding(horizontal = 24.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        content()
    }
}

@Composable
private fun DojoPrimaryButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = DojoGold,
            contentColor = DojoWoodDark
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag(testTag)
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun DojoSecondaryButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, DojoGold.copy(alpha = 0.65f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = DojoWoodDark.copy(alpha = 0.55f),
            contentColor = DojoParchment
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag(testTag)
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun DojoCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(DojoWoodDark.copy(alpha = 0.78f))
            .border(
                width = 1.5.dp,
                color = if (active) DojoGold.copy(alpha = 0.8f) else DojoParchmentMuted.copy(alpha = 0.35f),
                shape = CircleShape
            )
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) DojoGold else DojoParchmentMuted.copy(alpha = 0.6f),
            modifier = Modifier.size(24.dp)
        )
    }
}
