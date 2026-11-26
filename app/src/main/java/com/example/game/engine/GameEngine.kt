package com.example.game.engine

import androidx.compose.ui.graphics.Color
import com.example.game.audio.DojoSoundEngine
import com.example.game.data.DojoScoreStorage
import com.example.game.model.AirborneItem
import com.example.game.model.BladeStyle
import com.example.game.model.FloatingText
import com.example.game.model.FruitType
import com.example.game.model.GameHudState
import com.example.game.model.GameMode
import com.example.game.model.GameObjectPool
import com.example.game.model.GamePhase
import com.example.game.model.ImpactRing
import com.example.game.model.JuiceParticle
import com.example.game.model.JuiceSplatter
import com.example.game.model.MenuRing
import com.example.game.model.MissIndicator
import com.example.game.model.SliceFlash
import com.example.game.model.SlicedHalf
import com.example.ui.theme.BombDanger
import com.example.ui.theme.DojoGold
import com.example.ui.theme.DoubleMagenta
import com.example.ui.theme.FreezeIce
import com.example.ui.theme.FrenzyFire
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Core 60 FPS GameManager and 2D physics simulation engine.
 * Zero-allocation hot paths, object pools, choreographed waves, selectable katana blades,
 * Critical Slices, Blitz Fever combos, hit-stop, camera shake, and quantized HUD updates.
 */
class GameEngine(
    private val scoreStorage: DojoScoreStorage,
    private val soundEngine: DojoSoundEngine
) {
    private val random = Random.Default

    // --- Object Pools (Zero-allocation 60 FPS loop) ---
    private val itemPool = GameObjectPool(28, 64) { AirborneItem() }
    private val halfPool = GameObjectPool(36, 72) { SlicedHalf() }
    private val splatterPool = GameObjectPool(16, 24) { JuiceSplatter() }
    private val particlePool = GameObjectPool(96, 120) { JuiceParticle() }
    private val flashPool = GameObjectPool(14, 28) { SliceFlash() }
    private val ringPool = GameObjectPool(10, 20) { ImpactRing() }
    private val floatingTextPool = GameObjectPool(14, 28) { FloatingText() }
    private val missPool = GameObjectPool(6, 12) { MissIndicator() }

    // --- Active Renderable Entity Lists ---
    val airborneItems: MutableList<AirborneItem> = ArrayList(32)
    val slicedHalves: MutableList<SlicedHalf> = ArrayList(40)
    val juiceSplatters: MutableList<JuiceSplatter> = ArrayList(18)
    val juiceParticles: MutableList<JuiceParticle> = ArrayList(110)
    val sliceFlashes: MutableList<SliceFlash> = ArrayList(18)
    val impactRings: MutableList<ImpactRing> = ArrayList(12)
    val floatingTexts: MutableList<FloatingText> = ArrayList(18)
    val missIndicators: MutableList<MissIndicator> = ArrayList(6)

    // Reusable scratch buffer to avoid per-move list allocation in checkGameplaySlice
    private val hitScratchBuffer: MutableList<AirborneItem> = ArrayList(12)

    // Interactive Main Menu "slice-to-start" rings
    val menuRings: List<MenuRing> = listOf(
        MenuRing(GameMode.CLASSIC),
        MenuRing(GameMode.ZEN),
        MenuRing(GameMode.ARCADE)
    )

    val bladeController = BladeController(
        onSwoosh = { soundEngine.playSwoosh() },
        onComboResolved = { count, cx, cy -> handleComboAwarded(count, cx, cy) }
    )

    private val fruitSpawner = FruitSpawner(itemPool, random)

    // Viewport dimensions
    var canvasWidth: Float = 0f
        private set
    var canvasHeight: Float = 0f
        private set

    // --- Core Game State ---
    var phase: GamePhase = GamePhase.MENU
        private set
    var mode: GameMode = GameMode.CLASSIC
        private set
    var bladeStyle: BladeStyle = scoreStorage.getBladeStyle()
        private set

    private var score: Int = 0
    private var bestScore: Int = 0
    private var isNewHighScore: Boolean = false
    private var livesRemaining: Int = MAX_LIVES
    private var timeRemaining: Float = 0f
    private var elapsedGameTime: Float = 0f
    private var fruitsSlicedCount: Int = 0
    private var maxComboAchieved: Int = 0
    private var endedByTimeUp: Boolean = false

    // Momentum: Streak, Swipe Chain Pitch & Blitz Fever
    private var streak: Int = 0
    private var blitzLevel: Int = 0
    private var blitzDecayTimer: Float = 0f
    private var swipeChainCount: Int = 0
    private var sparkEmitAccumulator: Float = 0f
    private var bombSparkAccumulator: Float = 0f

    // Menu slice-to-start transition timer
    private var pendingStartMode: GameMode? = null
    private var menuTransitionTimer: Float = 0f

    // --- Juice & Polish Effects ---
    var hitStopTimer: Float = 0f
        private set
    var shakeOffsetX: Float = 0f
        private set
    var shakeOffsetY: Float = 0f
        private set
    private var shakeIntensity: Float = 0f

    // Bomb explosion visual state
    var bombExplosionX: Float = 0f
        private set
    var bombExplosionY: Float = 0f
        private set
    var bombExplosionProgress: Float = 0f
        private set
    private var bombExplosionTimer: Float = 0f

    // Short flash overlays
    var screenFlashAlpha: Float = 0f
        private set
    var screenFlashColor: Color = Color.White
        private set

    // Arcade Power-Up Timers
    var freezeTimer: Float = 0f
        private set
    var frenzyTimer: Float = 0f
        private set
    var doublePointsTimer: Float = 0f
        private set

    // Clock for continuous subtle animations
    var visualTimeSec: Float = 0f
        private set

    // Track last emitted quantized seconds to avoid unnecessary Compose recompositions
    private var lastEmittedTimeSec: Int = -1
    private var lastEmittedFreezeSec: Int = -1
    private var lastEmittedFrenzySec: Int = -1
    private var lastEmittedDoubleSec: Int = -1

    private val _hudState = MutableStateFlow(buildHudState())
    val hudState: StateFlow<GameHudState> = _hudState.asStateFlow()

    init {
        soundEngine.initialize(
            initialSoundEnabled = scoreStorage.isSoundEnabled(),
            initialMusicEnabled = scoreStorage.isMusicEnabled()
        )
        emitHudState()
    }

    fun updateViewport(width: Float, height: Float) {
        if (width <= 1f || height <= 1f) return
        val changed = width != canvasWidth || height != canvasHeight
        canvasWidth = width
        canvasHeight = height
        if (changed) {
            layoutMenuRings()
        }
    }

    private fun layoutMenuRings() {
        if (canvasWidth <= 1f || canvasHeight <= 1f) return
        val minDim = min(canvasWidth, canvasHeight)
        val isLandscape = canvasWidth > canvasHeight * 1.05f

        val ringRadius = (minDim * if (isLandscape) 0.165f else 0.172f).coerceIn(76f, 165f)
        val fruitRadius = ringRadius * 0.56f

        if (isLandscape) {
            val y = canvasHeight * 0.58f
            val xs = floatArrayOf(canvasWidth * 0.22f, canvasWidth * 0.50f, canvasWidth * 0.78f)
            menuRings.forEachIndexed { idx, ring ->
                ring.centerX = xs[idx]
                ring.centerY = y
                ring.ringRadius = ringRadius
                ring.fruitRadius = fruitRadius
            }
        } else {
            // Balanced triangular dojo formation cleanly between header and blade/high-score bars
            val topRowY = canvasHeight * 0.42f
            val bottomRowY = canvasHeight * 0.63f
            menuRings[0].apply {
                centerX = canvasWidth * 0.27f
                centerY = topRowY
                this.ringRadius = ringRadius
                this.fruitRadius = fruitRadius
            }
            menuRings[1].apply {
                centerX = canvasWidth * 0.73f
                centerY = topRowY
                this.ringRadius = ringRadius
                this.fruitRadius = fruitRadius
            }
            menuRings[2].apply {
                centerX = canvasWidth * 0.50f
                centerY = bottomRowY
                this.ringRadius = ringRadius
                this.fruitRadius = fruitRadius
            }
        }
    }

    // --- Public Controls ---

    fun startMode(selectedMode: GameMode) {
        mode = selectedMode
        phase = GamePhase.PLAYING
        score = 0
        bestScore = scoreStorage.getBestScore(selectedMode)
        isNewHighScore = false
        livesRemaining = MAX_LIVES
        timeRemaining = selectedMode.durationSeconds.toFloat()
        elapsedGameTime = 0f
        fruitsSlicedCount = 0
        maxComboAchieved = 0
        endedByTimeUp = false
        streak = 0
        blitzLevel = 0
        blitzDecayTimer = 0f
        swipeChainCount = 0
        pendingStartMode = null
        menuTransitionTimer = 0f

        freezeTimer = 0f
        frenzyTimer = 0f
        doublePointsTimer = 0f
        hitStopTimer = 0f
        shakeIntensity = 0f
        shakeOffsetX = 0f
        shakeOffsetY = 0f
        bombExplosionTimer = 0f
        bombExplosionProgress = 0f
        screenFlashAlpha = 0f

        clearAllEntities()
        fruitSpawner.reset()
        bladeController.clear()
        emitHudState()
    }

    fun returnToMenu() {
        phase = GamePhase.MENU
        pendingStartMode = null
        menuTransitionTimer = 0f
        freezeTimer = 0f
        frenzyTimer = 0f
        doublePointsTimer = 0f
        streak = 0
        blitzLevel = 0
        blitzDecayTimer = 0f
        hitStopTimer = 0f
        shakeIntensity = 0f
        shakeOffsetX = 0f
        shakeOffsetY = 0f
        bombExplosionProgress = 0f
        screenFlashAlpha = 0f
        clearAllEntities()
        bladeController.clear()
        menuRings.forEach { it.sliced = false }
        layoutMenuRings()
        emitHudState()
    }

    fun pauseGame() {
        if (phase == GamePhase.PLAYING) {
            phase = GamePhase.PAUSED
            bladeController.onPointerUp()
            emitHudState()
        }
    }

    fun resumeGame() {
        if (phase == GamePhase.PAUSED) {
            phase = GamePhase.PLAYING
            emitHudState()
        }
    }

    fun retryGame() {
        startMode(mode)
    }

    fun selectBladeStyle(style: BladeStyle) {
        if (bladeStyle == style) return
        bladeStyle = style
        scoreStorage.setBladeStyle(style)
        soundEngine.playSwoosh()
        emitHudState()
    }

    fun toggleSound() {
        val next = !scoreStorage.isSoundEnabled()
        scoreStorage.setSoundEnabled(next)
        soundEngine.setSoundEnabled(next)
        emitHudState()
    }

    fun toggleMusic() {
        val next = !scoreStorage.isMusicEnabled()
        scoreStorage.setMusicEnabled(next)
        soundEngine.setMusicEnabled(next)
        emitHudState()
    }

    /**
     * Accessible tap fallback for menu rings: triggers the same satisfying fruit slice
     * animation and launches the selected mode.
     */
    fun triggerMenuRingTap(targetMode: GameMode) {
        if (phase != GamePhase.MENU) return
        val ring = menuRings.firstOrNull { it.mode == targetMode && !it.sliced } ?: return
        sliceMenuRing(ring, sliceAngleDeg = -32f)
    }

    // --- Pointer Input Forwarding ---

    fun onPointerDown(x: Float, y: Float) {
        if (phase == GamePhase.PLAYING || phase == GamePhase.MENU || phase == GamePhase.MENU_TRANSITION) {
            swipeChainCount = 0
            bladeController.onPointerDown(x, y)
        }
    }

    fun onPointerMove(x: Float, y: Float) {
        if (phase != GamePhase.PLAYING && phase != GamePhase.MENU && phase != GamePhase.MENU_TRANSITION) return
        val segment = bladeController.onPointerMove(x, y) ?: return

        // Emit subtle katana sparks on rapid blade sweeps!
        if (segment.speedPxPerSec > 1250f && sparkEmitAccumulator <= 0f) {
            sparkEmitAccumulator = 0.032f
            spawnBladeSpark(segment.endX, segment.endY)
        }

        when (phase) {
            GamePhase.MENU -> checkMenuRingSlice(segment)
            GamePhase.PLAYING -> checkGameplaySlice(segment)
            else -> Unit
        }
    }

    fun onPointerUp() {
        swipeChainCount = 0
        bladeController.onPointerUp()
    }

    // --- 60 FPS Frame Update ---

    fun stepFrame(rawDtSeconds: Float) {
        val dt = rawDtSeconds.coerceIn(0f, 0.05f)
        visualTimeSec += dt
        if (sparkEmitAccumulator > 0f) sparkEmitAccumulator -= dt

        // Always age blade trail smoothly except when paused
        if (phase != GamePhase.PAUSED) {
            bladeController.update(dt)
        }

        // Decay screen flash
        if (screenFlashAlpha > 0f) {
            screenFlashAlpha = (screenFlashAlpha - dt * 2.8f).coerceAtLeast(0f)
        }

        // Update camera shake
        updateCameraShake(dt)

        when (phase) {
            GamePhase.MENU -> {
                updateMenuRings(dt)
                updateVisualEffects(dt, physicsGravity())
            }
            GamePhase.MENU_TRANSITION -> {
                updateMenuRings(dt)
                updateVisualEffects(dt, physicsGravity())
                menuTransitionTimer -= dt
                if (menuTransitionTimer <= 0f) {
                    val target = pendingStartMode ?: GameMode.CLASSIC
                    startMode(target)
                }
            }
            GamePhase.PLAYING -> {
                stepPlaying(dt)
            }
            GamePhase.BOMB_EXPLOSION -> {
                bombExplosionTimer -= dt
                bombExplosionProgress = (1f - (bombExplosionTimer / BOMB_EXPLOSION_DURATION)).coerceIn(0f, 1f)
                updateParticlesAndTextsOnly(dt)
                if (bombExplosionTimer <= 0f) {
                    finalizeGameOver(byTimeUp = false)
                }
            }
            GamePhase.PAUSED, GamePhase.GAME_OVER -> {
                if (phase == GamePhase.GAME_OVER) {
                    updateParticlesAndTextsOnly(dt)
                }
            }
        }
    }

    private fun stepPlaying(dt: Float) {
        // Hit-stop: brief crisp 0.045s freeze frame on combos & criticals!
        if (hitStopTimer > 0f) {
            hitStopTimer = (hitStopTimer - dt).coerceAtLeast(0f)
            return
        }

        // Decay Blitz combo momentum if player doesn't land another combo within 5.5s
        if (blitzLevel > 0) {
            blitzDecayTimer -= dt
            if (blitzDecayTimer <= 0f) {
                blitzLevel = 0
                emitHudState()
            }
        }

        // Update Arcade power-up timers
        if (freezeTimer > 0f) freezeTimer = (freezeTimer - dt).coerceAtLeast(0f)
        if (frenzyTimer > 0f) frenzyTimer = (frenzyTimer - dt).coerceAtLeast(0f)
        if (doublePointsTimer > 0f) doublePointsTimer = (doublePointsTimer - dt).coerceAtLeast(0f)

        val physicsTimeScale = if (freezeTimer > 0f) 0.42f else 1.0f
        val scaledDt = dt * physicsTimeScale
        val gravity = physicsGravity()

        elapsedGameTime += scaledDt

        // Countdown timer for Zen (90s) and Arcade (60s) — Freeze banana pauses the clock!
        if (mode.durationSeconds > 0 && freezeTimer <= 0f) {
            timeRemaining = (timeRemaining - dt).coerceAtLeast(0f)
            if (timeRemaining <= 0f) {
                finalizeGameOver(byTimeUp = true)
                return
            }
        }

        // Spawn choreographed waves
        val bombSpawned = fruitSpawner.update(
            dt = scaledDt,
            mode = mode,
            score = score,
            elapsedSeconds = elapsedGameTime,
            isFrenzyActive = frenzyTimer > 0f,
            width = canvasWidth,
            height = canvasHeight,
            gravity = gravity,
            activeItems = airborneItems
        )
        if (bombSpawned) {
            soundEngine.playBombFuse()
        }

        // Emit occasional live sparks from bomb fuses
        bombSparkAccumulator -= dt
        val emitBombSpark = bombSparkAccumulator <= 0f
        if (emitBombSpark) bombSparkAccumulator = 0.085f

        // Integrate airborne items
        var i = airborneItems.size - 1
        while (i >= 0) {
            val item = airborneItems[i]
            item.x += item.vx * scaledDt
            item.vy += gravity * scaledDt
            item.y += item.vy * scaledDt
            item.rotation += item.angularVelocity * scaledDt
            item.fuseSparkPhase += dt * 16f

            if (emitBombSpark && item.isBomb && item.y < canvasHeight) {
                spawnBombFuseSpark(item)
            }

            if (item.y < canvasHeight - item.radius * 0.25f) {
                item.hasEnteredScreen = true
            }

            val fellOffBottom = item.y > canvasHeight + item.radius * 1.45f && item.vy > 0f
            val flewWaySideways = item.x < -item.radius * 3f || item.x > canvasWidth + item.radius * 3f

            if (fellOffBottom || flewWaySideways) {
                if (fellOffBottom && !item.isBomb && !item.sliced && item.hasEnteredScreen) {
                    // Dropping any fruit resets momentum streak
                    if (streak > 0 && !item.fruitType.isBonusFruit) {
                        streak = 0
                        emitHudState()
                    }
                    if (mode.hasLives && !item.fruitType.isBonusFruit) {
                        handleFruitMissed(item.x)
                        if (phase != GamePhase.PLAYING) return
                    }
                }
                itemPool.release(airborneItems.removeAt(i))
            }
            i--
        }

        // Update halves, splatters, flashes, rings, particles, floating texts, and miss indicators
        updateVisualEffects(scaledDt, gravity)

        // Quantized HUD check: only push StateFlow update when displayed whole second changes!
        val curTimeSec = ceil(timeRemaining).toInt().coerceAtLeast(0)
        val curFreezeSec = ceil(freezeTimer).toInt().coerceAtLeast(0)
        val curFrenzySec = ceil(frenzyTimer).toInt().coerceAtLeast(0)
        val curDoubleSec = ceil(doublePointsTimer).toInt().coerceAtLeast(0)

        if (curTimeSec != lastEmittedTimeSec ||
            curFreezeSec != lastEmittedFreezeSec ||
            curFrenzySec != lastEmittedFrenzySec ||
            curDoubleSec != lastEmittedDoubleSec
        ) {
            emitHudState()
        }
    }

    private fun updateMenuRings(dt: Float) {
        menuRings.forEachIndexed { idx, ring ->
            val dir = if (idx % 2 == 0) 1f else -1f
            ring.ringRotationDeg = (ring.ringRotationDeg + dir * 30f * dt) % 360f
            ring.fruitRotationDeg = (ring.fruitRotationDeg - dir * 56f * dt) % 360f
        }
    }

    private fun updateVisualEffects(dt: Float, gravity: Float) {
        var h = slicedHalves.size - 1
        while (h >= 0) {
            val half = slicedHalves[h]
            half.x += half.vx * dt
            half.vy += gravity * 1.06f * dt
            half.y += half.vy * dt
            half.rotation += half.angularVelocity * dt
            if (half.y > canvasHeight + half.radius * 2.2f) {
                halfPool.release(slicedHalves.removeAt(h))
            }
            h--
        }

        var s = juiceSplatters.size - 1
        while (s >= 0) {
            val splat = juiceSplatters[s]
            splat.age += dt
            if (splat.age >= splat.maxAge) {
                splatterPool.release(juiceSplatters.removeAt(s))
            }
            s--
        }

        updateParticlesAndTextsOnly(dt)
    }

    private fun updateParticlesAndTextsOnly(dt: Float) {
        val gravity = physicsGravity()

        var f = sliceFlashes.size - 1
        while (f >= 0) {
            val flash = sliceFlashes[f]
            flash.age += dt
            if (flash.age >= flash.maxAge) {
                flashPool.release(sliceFlashes.removeAt(f))
            }
            f--
        }

        var r = impactRings.size - 1
        while (r >= 0) {
            val ring = impactRings[r]
            ring.age += dt
            if (ring.age >= ring.maxAge) {
                ringPool.release(impactRings.removeAt(r))
            }
            r--
        }

        var p = juiceParticles.size - 1
        while (p >= 0) {
            val pt = juiceParticles[p]
            pt.age += dt
            pt.x += pt.vx * dt
            pt.vy += gravity * pt.gravityScale * dt
            pt.y += pt.vy * dt
            if (pt.age >= pt.maxAge) {
                particlePool.release(juiceParticles.removeAt(p))
            }
            p--
        }

        var t = floatingTexts.size - 1
        while (t >= 0) {
            val txt = floatingTexts[t]
            txt.age += dt
            txt.y += txt.vy * dt
            txt.vy *= (1f - dt * 2.4f).coerceAtLeast(0.5f)
            if (txt.age >= txt.maxAge) {
                floatingTextPool.release(floatingTexts.removeAt(t))
            }
            t--
        }

        var m = missIndicators.size - 1
        while (m >= 0) {
            val miss = missIndicators[m]
            miss.age += dt
            if (miss.age >= miss.maxAge) {
                missPool.release(missIndicators.removeAt(m))
            }
            m--
        }
    }

    // --- Collision & Slicing ---

    private fun checkMenuRingSlice(segment: SwipeSegment) {
        for (ring in menuRings) {
            if (ring.sliced) continue
            val hit = PhysicsTrajectoryUtil.segmentIntersectsCircle(
                startX = segment.startX,
                startY = segment.startY,
                endX = segment.endX,
                endY = segment.endY,
                centerX = ring.centerX,
                centerY = ring.centerY,
                radius = ring.fruitRadius * 1.22f
            )
            if (hit) {
                sliceMenuRing(ring, segment.angleDeg)
                break
            }
        }
    }

    private fun sliceMenuRing(ring: MenuRing, sliceAngleDeg: Float) {
        ring.sliced = true
        pendingStartMode = ring.mode
        phase = GamePhase.MENU_TRANSITION
        menuTransitionTimer = 0.38f

        soundEngine.playSlice(0.08f)
        spawnSliceFlash(ring.centerX, ring.centerY, sliceAngleDeg, ring.ringRadius * 2.2f, bladeStyle.coreColor)
        spawnImpactRing(ring.centerX, ring.centerY, ring.ringRadius * 1.45f, ring.mode.accentColor)
        spawnFruitHalves(
            fruitType = ring.mode.menuFruit,
            x = ring.centerX,
            y = ring.centerY,
            baseVx = 0f,
            baseVy = -140f,
            radius = ring.fruitRadius,
            rotation = ring.fruitRotationDeg,
            sliceAngleDeg = sliceAngleDeg
        )
        spawnJuiceSplatter(ring.centerX, ring.centerY, ring.mode.menuFruit.juiceColor, ring.fruitRadius)
        spawnJuiceBurst(ring.centerX, ring.centerY, ring.mode.menuFruit.juiceColor, count = 16)
        triggerShake(6f)
        emitHudState()
    }

    /**
     * Zero-allocation hot-path collision sweep using PhysicsTrajectoryUtil.
     */
    private fun checkGameplaySlice(segment: SwipeSegment) {
        hitScratchBuffer.clear()
        for (i in 0 until airborneItems.size) {
            val item = airborneItems[i]
            if (item.sliced) continue
            val hitScale = if (item.isBomb) {
                PhysicsTrajectoryUtil.DEFAULT_BOMB_HITBOX_SCALE
            } else {
                PhysicsTrajectoryUtil.DEFAULT_FRUIT_HITBOX_SCALE
            }
            if (PhysicsTrajectoryUtil.segmentIntersectsCircle(
                    startX = segment.startX,
                    startY = segment.startY,
                    endX = segment.endX,
                    endY = segment.endY,
                    centerX = item.x,
                    centerY = item.y,
                    radius = item.radius * hitScale
                )
            ) {
                hitScratchBuffer.add(item)
            }
        }

        if (hitScratchBuffer.isEmpty()) return

        for (i in 0 until hitScratchBuffer.size) {
            val item = hitScratchBuffer[i]
            if (item.sliced) continue
            item.sliced = true
            airborneItems.remove(item)
            if (item.isBomb) {
                val bx = item.x
                val by = item.y
                itemPool.release(item)
                handleBombSliced(bx, by)
                if (phase != GamePhase.PLAYING) {
                    hitScratchBuffer.clear()
                    return
                }
            } else {
                handleFruitSliced(item, segment.angleDeg, segment.speedPxPerSec)
                itemPool.release(item)
            }
        }
        hitScratchBuffer.clear()
    }

    private fun handleFruitSliced(item: AirborneItem, sliceAngleDeg: Float, swipeSpeed: Float) {
        fruitsSlicedCount++
        streak++
        swipeChainCount++

        val multiplier = if (doublePointsTimer > 0f) 2 else 1
        val isCritical = !item.fruitType.isBonusFruit &&
            !item.fruitType.isSpecialBanana &&
            swipeSpeed > 1550f &&
            random.nextFloat() < 0.12f

        val basePoints = if (isCritical) 10 else item.fruitType.points
        val pointsEarned = basePoints * multiplier
        score += pointsEarned
        if (score > bestScore) {
            bestScore = score
            isNewHighScore = true
        }

        // Register for continuous swipe combo system
        bladeController.registerFruitSlice(item.x, item.y)

        // Visceral razor slash flash across cut plane!
        spawnSliceFlash(
            x = item.x,
            y = item.y,
            angleDeg = sliceAngleDeg,
            length = item.radius * 3.1f,
            color = if (isCritical || item.fruitType.isBonusFruit) DojoGold else bladeStyle.coreColor
        )

        // Split into two halves flying apart with opposing impulse & spin
        spawnFruitHalves(
            fruitType = item.fruitType,
            x = item.x,
            y = item.y,
            baseVx = item.vx,
            baseVy = item.vy,
            radius = item.radius,
            rotation = item.rotation,
            sliceAngleDeg = sliceAngleDeg
        )

        // Juice splatter decal on wooden dojo background + bursting droplets
        spawnJuiceSplatter(item.x, item.y, item.fruitType.juiceColor, item.radius)
        spawnJuiceBurst(item.x, item.y, item.fruitType.juiceColor, count = if (isCritical) 18 else 11)

        // Ascending musical pitch on rapid multi-slice swipes!
        val pitchBoost = ((swipeChainCount - 1) * 0.08f).coerceAtMost(0.42f)

        // Handle special fruits & criticals
        when {
            item.fruitType == FruitType.DRAGONFRUIT -> {
                soundEngine.playCombo(5)
                spawnImpactRing(item.x, item.y, item.radius * 2.5f, DojoGold)
                spawnFloatingText(item.x, item.y - 24f, "DRAGONFRUIT!", "+$pointsEarned BONUS", DojoGold, 1.32f)
                triggerScreenFlash(DojoGold, 0.28f)
                hitStopTimer = 0.048f
                triggerShake(10f)
            }
            item.fruitType == FruitType.FREEZE_BANANA -> {
                freezeTimer = 5.0f
                soundEngine.playPowerup()
                spawnImpactRing(item.x, item.y, item.radius * 2.3f, FreezeIce)
                spawnFloatingText(item.x, item.y - 24f, "FREEZE!", "TIME SLOWED", FreezeIce, 1.2f)
                triggerScreenFlash(FreezeIce, 0.30f)
                triggerShake(8f)
            }
            item.fruitType == FruitType.FRENZY_BANANA -> {
                frenzyTimer = 6.0f
                soundEngine.playPowerup()
                spawnImpactRing(item.x, item.y, item.radius * 2.3f, FrenzyFire)
                spawnFloatingText(item.x, item.y - 24f, "FRENZY!", "FRUIT STORM!", FrenzyFire, 1.25f)
                triggerScreenFlash(FrenzyFire, 0.30f)
                triggerShake(9f)
            }
            item.fruitType == FruitType.DOUBLE_POINTS_BANANA -> {
                doublePointsTimer = 6.0f
                soundEngine.playPowerup()
                spawnImpactRing(item.x, item.y, item.radius * 2.3f, DoubleMagenta)
                spawnFloatingText(item.x, item.y - 24f, "DOUBLE!", "2X POINTS!", DoubleMagenta, 1.22f)
                triggerScreenFlash(DoubleMagenta, 0.30f)
                triggerShake(8f)
            }
            isCritical -> {
                soundEngine.playCombo(4)
                spawnImpactRing(item.x, item.y, item.radius * 2.2f, DojoGold)
                spawnFloatingText(item.x, item.y - 20f, "CRITICAL!", "+$pointsEarned", DojoGold, 1.22f)
                hitStopTimer = 0.04f
                triggerShake(8f)
            }
            else -> {
                soundEngine.playSlice(pitchBoost)
                if (multiplier > 1) {
                    spawnFloatingText(item.x, item.y - 16f, "+$pointsEarned", "", DoubleMagenta, 0.82f)
                }
            }
        }

        emitHudState()
    }

    private fun handleComboAwarded(count: Int, centerX: Float, centerY: Float) {
        if (phase != GamePhase.PLAYING) return

        // Escalate Blitz Fever tier on consecutive combos!
        blitzLevel = (blitzLevel + 1).coerceAtMost(3)
        blitzDecayTimer = 6.0f
        val blitzBonus = if (blitzLevel >= 2) (blitzLevel - 1) * 5 else 0

        val multiplier = if (doublePointsTimer > 0f) 2 else 1
        val comboBonus = (count + blitzBonus) * multiplier
        score += comboBonus
        if (count > maxComboAchieved) {
            maxComboAchieved = count
        }
        if (score > bestScore) {
            bestScore = score
            isNewHighScore = true
        }

        soundEngine.playCombo(count + blitzLevel)

        // Crisp 0.05s hit-stop freeze frame on combos (punchier on 5+ massive combos)
        hitStopTimer = if (count >= 5) 0.06f else 0.048f
        triggerShake(if (count >= 4) 11f else 7f)

        val clampedX = centerX.coerceIn(canvasWidth * 0.22f, canvasWidth * 0.78f)
        val clampedY = centerY.coerceIn(canvasHeight * 0.20f, canvasHeight * 0.75f)
        spawnImpactRing(clampedX, clampedY, 210f, if (blitzLevel >= 2) FrenzyFire else DojoGold)

        val subText = if (blitzBonus > 0) "+$comboBonus • BLITZ!" else "+$comboBonus BONUS"
        spawnFloatingText(
            x = clampedX,
            y = clampedY,
            title = "$count FRUIT COMBO!",
            subtitle = subText,
            color = if (blitzLevel >= 2) FrenzyFire else DojoGold,
            scale = (1.14f + (count - 3) * 0.1f).coerceAtMost(1.55f)
        )
        emitHudState()
    }

    private fun handleBombSliced(bx: Float, by: Float) {
        streak = 0
        blitzLevel = 0
        blitzDecayTimer = 0f
        soundEngine.playBombExplode()
        spawnBombExplosionParticles(bx, by)
        spawnImpactRing(bx, by, 300f, BombDanger)

        if (mode == GameMode.ARCADE) {
            score = (score - 10).coerceAtLeast(0)
            triggerShake(22f)
            triggerScreenFlash(Color.White, 0.72f)
            spawnFloatingText(
                x = bx.coerceIn(canvasWidth * 0.2f, canvasWidth * 0.8f),
                y = by.coerceIn(canvasHeight * 0.22f, canvasHeight * 0.76f),
                title = "-10",
                subtitle = "BOMB HIT!",
                color = BombDanger,
                scale = 1.35f
            )
            for (item in airborneItems) {
                val dx = item.x - bx
                val dy = item.y - by
                val dist = hypot(dx, dy).coerceAtLeast(40f)
                val impulse = (520f / (dist / 160f + 1f))
                item.vx += (dx / dist) * impulse
                item.vy += (dy / dist) * impulse - 180f
            }
            emitHudState()
        } else {
            phase = GamePhase.BOMB_EXPLOSION
            bombExplosionX = bx
            bombExplosionY = by
            bombExplosionTimer = BOMB_EXPLOSION_DURATION
            bombExplosionProgress = 0f
            triggerShake(30f)
            triggerScreenFlash(Color.White, 0.92f)
            bladeController.onPointerUp()
            emitHudState()
        }
    }

    private fun handleFruitMissed(dropX: Float) {
        livesRemaining = (livesRemaining - 1).coerceAtLeast(0)
        streak = 0
        blitzLevel = 0
        blitzDecayTimer = 0f
        soundEngine.playMiss()
        triggerScreenFlash(BombDanger, 0.26f)
        triggerShake(9f)

        val indicator = missPool.acquire()
        indicator.reset()
        indicator.active = true
        indicator.x = dropX.coerceIn(canvasWidth * 0.12f, canvasWidth * 0.88f)
        indicator.maxAge = 0.9f
        missIndicators.add(indicator)

        if (livesRemaining <= 0) {
            finalizeGameOver(byTimeUp = false)
        } else {
            emitHudState()
        }
    }

    private fun finalizeGameOver(byTimeUp: Boolean) {
        phase = GamePhase.GAME_OVER
        endedByTimeUp = byTimeUp
        val beatPreviousBest = scoreStorage.recordScore(mode, score)
        isNewHighScore = beatPreviousBest
        bestScore = scoreStorage.getBestScore(mode)
        soundEngine.playGameOver()
        bladeController.onPointerUp()
        emitHudState()
    }

    // --- Entity Spawners (Pooled & Capped for Silky 60 FPS) ---

    private fun spawnSliceFlash(x: Float, y: Float, angleDeg: Float, length: Float, color: Color) {
        if (sliceFlashes.size >= MAX_FLASHES) {
            flashPool.release(sliceFlashes.removeAt(0))
        }
        val flash = flashPool.acquire()
        flash.reset()
        flash.active = true
        flash.x = x
        flash.y = y
        flash.angleDeg = angleDeg
        flash.length = length
        flash.color = color
        flash.maxAge = 0.16f
        sliceFlashes.add(flash)
    }

    private fun spawnImpactRing(x: Float, y: Float, maxRadius: Float, color: Color) {
        if (impactRings.size >= MAX_RINGS) {
            ringPool.release(impactRings.removeAt(0))
        }
        val ring = ringPool.acquire()
        ring.reset()
        ring.active = true
        ring.x = x
        ring.y = y
        ring.maxRadius = maxRadius
        ring.color = color
        ring.maxAge = 0.34f
        impactRings.add(ring)
    }

    private fun spawnBladeSpark(x: Float, y: Float) {
        if (juiceParticles.size >= MAX_PARTICLES) {
            particlePool.release(juiceParticles.removeAt(0))
        }
        val pt = particlePool.acquire()
        pt.reset()
        pt.active = true
        pt.x = x
        pt.y = y
        pt.vx = (random.nextFloat() - 0.5f) * 260f
        pt.vy = (random.nextFloat() - 0.5f) * 260f
        pt.radius = 4.5f + random.nextFloat() * 5.5f
        pt.color = bladeStyle.sparkColor
        pt.maxAge = 0.24f + random.nextFloat() * 0.18f
        pt.gravityScale = 0.25f
        juiceParticles.add(pt)
    }

    private fun spawnBombFuseSpark(bomb: AirborneItem) {
        if (juiceParticles.size >= MAX_PARTICLES) {
            particlePool.release(juiceParticles.removeAt(0))
        }
        val rad = Math.toRadians((bomb.rotation - 65f).toDouble())
        val tipX = bomb.x + cos(rad).toFloat() * bomb.radius * 1.45f
        val tipY = bomb.y + sin(rad).toFloat() * bomb.radius * 1.45f

        val pt = particlePool.acquire()
        pt.reset()
        pt.active = true
        pt.x = tipX
        pt.y = tipY
        pt.vx = bomb.vx * 0.25f + (random.nextFloat() - 0.5f) * 280f
        pt.vy = -120f - random.nextFloat() * 180f
        pt.radius = 5f + random.nextFloat() * 5f
        pt.color = if (random.nextBoolean()) DojoGold else FrenzyFire
        pt.maxAge = 0.28f
        pt.gravityScale = 0.45f
        juiceParticles.add(pt)
    }

    private fun spawnFruitHalves(
        fruitType: FruitType,
        x: Float,
        y: Float,
        baseVx: Float,
        baseVy: Float,
        radius: Float,
        rotation: Float,
        sliceAngleDeg: Float
    ) {
        val normalRad = Math.toRadians((sliceAngleDeg + 90f).toDouble())
        val nx = cos(normalRad).toFloat()
        val ny = sin(normalRad).toFloat()
        val splitSpeed = (canvasWidth.coerceAtLeast(800f) * 0.19f)

        for (upper in listOf(true, false)) {
            val sign = if (upper) -1f else 1f
            val half = halfPool.acquire()
            half.reset()
            half.active = true
            half.fruitType = fruitType
            half.x = x + nx * sign * (radius * 0.16f)
            half.y = y + ny * sign * (radius * 0.16f)
            half.vx = baseVx + nx * sign * splitSpeed + (if (upper) -55f else 55f)
            half.vy = (baseVy * 0.72f).coerceAtMost(-95f) + ny * sign * (splitSpeed * 0.65f)
            half.radius = radius
            half.rotation = rotation
            half.sliceAngleDeg = sliceAngleDeg
            half.isUpperHalf = upper
            half.angularVelocity = sign * (185f + random.nextFloat() * 165f)
            slicedHalves.add(half)
        }
    }

    private fun spawnJuiceSplatter(x: Float, y: Float, color: Color, fruitRadius: Float) {
        if (juiceSplatters.size >= MAX_SPLATTERS) {
            splatterPool.release(juiceSplatters.removeAt(0))
        }
        val splat = splatterPool.acquire()
        splat.reset()
        splat.active = true
        splat.x = x
        splat.y = y
        splat.color = color
        splat.baseRadius = fruitRadius * (0.50f + random.nextFloat() * 0.30f)
        splat.maxAge = 3.6f + random.nextFloat() * 0.9f

        for (k in splat.lobeAngles.indices) {
            splat.lobeAngles[k] = (k * (2f * PI.toFloat() / splat.lobeAngles.size)) + random.nextFloat() * 0.55f
            splat.lobeDists[k] = 0.45f + random.nextFloat() * 1.20f
            splat.lobeSizes[k] = 0.16f + random.nextFloat() * 0.36f
        }
        juiceSplatters.add(splat)
    }

    private fun spawnJuiceBurst(x: Float, y: Float, color: Color, count: Int) {
        val baseSpeed = min(canvasWidth, canvasHeight).coerceAtLeast(600f) * 0.48f
        repeat(count) {
            if (juiceParticles.size >= MAX_PARTICLES) {
                particlePool.release(juiceParticles.removeAt(0))
            }
            val pt = particlePool.acquire()
            pt.reset()
            pt.active = true
            pt.x = x
            pt.y = y
            val angle = random.nextFloat() * (2f * PI.toFloat())
            val spd = baseSpeed * (0.35f + random.nextFloat() * 0.92f)
            pt.vx = cos(angle) * spd
            pt.vy = sin(angle) * spd - baseSpeed * 0.25f
            pt.radius = 5.5f + random.nextFloat() * 10.5f
            pt.color = color
            pt.maxAge = 0.36f + random.nextFloat() * 0.28f
            pt.gravityScale = 0.95f
            juiceParticles.add(pt)
        }
    }

    private fun spawnBombExplosionParticles(x: Float, y: Float) {
        val baseSpeed = min(canvasWidth, canvasHeight).coerceAtLeast(600f) * 0.85f
        val colors = arrayOf(Color.White, DojoGold, FrenzyFire, BombDanger)
        repeat(28) {
            if (juiceParticles.size >= MAX_PARTICLES) {
                particlePool.release(juiceParticles.removeAt(0))
            }
            val pt = particlePool.acquire()
            pt.reset()
            pt.active = true
            pt.x = x
            pt.y = y
            val angle = random.nextFloat() * (2f * PI.toFloat())
            val spd = baseSpeed * (0.25f + random.nextFloat() * 1.15f)
            pt.vx = cos(angle) * spd
            pt.vy = sin(angle) * spd
            pt.radius = 6f + random.nextFloat() * 14f
            pt.color = colors[random.nextInt(colors.size)]
            pt.maxAge = 0.50f + random.nextFloat() * 0.38f
            pt.gravityScale = 0.35f
            juiceParticles.add(pt)
        }
    }

    private fun spawnFloatingText(
        x: Float,
        y: Float,
        title: String,
        subtitle: String,
        color: Color,
        scale: Float
    ) {
        val txt = floatingTextPool.acquire()
        txt.reset()
        txt.active = true
        txt.x = x
        txt.y = y
        txt.vy = -125f
        txt.title = title
        txt.subtitle = subtitle
        txt.color = color
        txt.baseScale = scale
        txt.maxAge = 1.05f
        floatingTexts.add(txt)
    }

    private fun triggerShake(intensity: Float) {
        shakeIntensity = maxOf(shakeIntensity, intensity)
    }

    private fun triggerScreenFlash(color: Color, alpha: Float) {
        screenFlashColor = color
        screenFlashAlpha = maxOf(screenFlashAlpha, alpha)
    }

    private fun updateCameraShake(dt: Float) {
        if (shakeIntensity > 0.2f) {
            shakeOffsetX = (random.nextFloat() * 2f - 1f) * shakeIntensity
            shakeOffsetY = (random.nextFloat() * 2f - 1f) * shakeIntensity
            shakeIntensity *= (1f - dt * 9.0f).coerceAtLeast(0.1f)
        } else {
            shakeIntensity = 0f
            shakeOffsetX = 0f
            shakeOffsetY = 0f
        }
    }

    private fun physicsGravity(): Float {
        return PhysicsTrajectoryUtil.computeScreenGravity(canvasHeight)
    }

    private fun clearAllEntities() {
        airborneItems.forEach { itemPool.release(it) }
        airborneItems.clear()
        slicedHalves.forEach { halfPool.release(it) }
        slicedHalves.clear()
        juiceSplatters.forEach { splatterPool.release(it) }
        juiceSplatters.clear()
        juiceParticles.forEach { particlePool.release(it) }
        juiceParticles.clear()
        sliceFlashes.forEach { flashPool.release(it) }
        sliceFlashes.clear()
        impactRings.forEach { ringPool.release(it) }
        impactRings.clear()
        floatingTexts.forEach { floatingTextPool.release(it) }
        floatingTexts.clear()
        missIndicators.forEach { missPool.release(it) }
        missIndicators.clear()
    }

    private fun buildHudState(): GameHudState {
        val timeSec = ceil(timeRemaining).toInt().coerceAtLeast(0)
        val freezeSec = ceil(freezeTimer).toInt().coerceAtLeast(0)
        val frenzySec = ceil(frenzyTimer).toInt().coerceAtLeast(0)
        val doubleSec = ceil(doublePointsTimer).toInt().coerceAtLeast(0)
        lastEmittedTimeSec = timeSec
        lastEmittedFreezeSec = freezeSec
        lastEmittedFrenzySec = frenzySec
        lastEmittedDoubleSec = doubleSec

        return GameHudState(
            phase = phase,
            mode = mode,
            bladeStyle = bladeStyle,
            score = score,
            bestScore = bestScore,
            isNewHighScore = isNewHighScore,
            livesRemaining = livesRemaining,
            maxLives = MAX_LIVES,
            timeRemainingDisplaySec = timeSec,
            soundEnabled = scoreStorage.isSoundEnabled(),
            musicEnabled = scoreStorage.isMusicEnabled(),
            freezeDisplaySec = freezeSec,
            frenzyDisplaySec = frenzySec,
            doublePointsDisplaySec = doubleSec,
            streak = streak,
            blitzLevel = blitzLevel,
            fruitsSliced = fruitsSlicedCount,
            maxCombo = maxComboAchieved,
            endedByTimeUp = endedByTimeUp,
            bestClassic = scoreStorage.getBestScore(GameMode.CLASSIC),
            bestZen = scoreStorage.getBestScore(GameMode.ZEN),
            bestArcade = scoreStorage.getBestScore(GameMode.ARCADE)
        )
    }

    private fun emitHudState() {
        _hudState.value = buildHudState()
    }

    companion object {
        const val MAX_LIVES = 3
        private const val MAX_SPLATTERS = 14
        private const val MAX_PARTICLES = 96
        private const val MAX_FLASHES = 16
        private const val MAX_RINGS = 10
        private const val BOMB_EXPLOSION_DURATION = 1.05f
    }
}
