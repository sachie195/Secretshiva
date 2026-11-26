package com.example.game.engine

import com.example.game.model.AirborneItem
import com.example.game.model.FruitType
import com.example.game.model.GameMode
import com.example.game.model.GameObjectPool
import kotlin.math.min
import kotlin.random.Random

/**
 * Handles choreographed arcade wave patterns (Fan Arc, Cross-Slash, Cascade, Burst),
 * parabolic launch kinematics, Golden Dragonfruit bonus spawns, Arcade special bananas,
 * and Frenzy side-cannon storms.
 */
class FruitSpawner(
    private val itemPool: GameObjectPool<AirborneItem>,
    private val random: Random = Random.Default
) {
    private enum class WavePattern {
        FAN_ARC,
        CROSS_SLASH,
        CASCADE,
        BURST
    }

    private var nextEntityId: Long = 1L
    private var waveTimer: Float = 0.35f
    private var frenzyCannonTimer: Float = 0f
    private var specialBananaCooldown: Float = 6.5f
    private var dragonfruitCooldown: Float = 11f
    private var frenzySideLeft: Boolean = true
    private var waveIndex: Int = 0

    fun reset() {
        waveTimer = 0.35f
        frenzyCannonTimer = 0f
        specialBananaCooldown = 6.0f
        dragonfruitCooldown = 10.5f
        frenzySideLeft = true
        waveIndex = 0
    }

    /**
     * Advances spawn timers and populates [activeItems] with newly launched items.
     * Returns true if at least one bomb was spawned (to play fuse sound).
     */
    fun update(
        dt: Float,
        mode: GameMode,
        score: Int,
        elapsedSeconds: Float,
        isFrenzyActive: Boolean,
        width: Float,
        height: Float,
        gravity: Float,
        activeItems: MutableList<AirborneItem>
    ): Boolean {
        if (width <= 1f || height <= 1f) return false
        var bombSpawned = false

        // Frenzy side-cannon fruit storm (Arcade mode, zero bombs!)
        if (isFrenzyActive) {
            frenzyCannonTimer -= dt
            if (frenzyCannonTimer <= 0f) {
                frenzyCannonTimer = 0.21f
                spawnFrenzyFruit(width, height, gravity, frenzySideLeft, activeItems)
                frenzySideLeft = !frenzySideLeft
            }
        }

        if (mode == GameMode.ARCADE) {
            specialBananaCooldown = (specialBananaCooldown - dt).coerceAtLeast(0f)
        }
        dragonfruitCooldown = (dragonfruitCooldown - dt).coerceAtLeast(0f)

        waveTimer -= dt
        if (waveTimer <= 0f) {
            waveIndex++
            val difficulty = computeDifficulty(score, elapsedSeconds, mode)
            val minWave = if (difficulty < 0.15f) 2 else if (difficulty < 0.5f) 3 else 4
            val maxWave = (3 + (difficulty * 3.8f).toInt()).coerceAtMost(7)
            val waveCount = random.nextInt(minWave, maxWave + 1)

            // Bomb ratio scales smoothly with score & time
            val bombChance = when (mode) {
                GameMode.ZEN -> 0f
                GameMode.CLASSIC -> (0.10f + difficulty * 0.15f).coerceAtMost(0.25f)
                GameMode.ARCADE -> if (isFrenzyActive) 0f else (0.10f + difficulty * 0.11f).coerceAtMost(0.21f)
            }

            // Pick an exciting choreographed wave pattern!
            val pattern = when {
                waveIndex == 1 -> WavePattern.FAN_ARC // Opening combo-ready fan!
                waveIndex % 4 == 0 -> WavePattern.CROSS_SLASH
                waveIndex % 3 == 0 -> WavePattern.FAN_ARC
                waveIndex % 2 == 0 -> WavePattern.CASCADE
                else -> WavePattern.BURST
            }

            bombSpawned = when (pattern) {
                WavePattern.FAN_ARC -> spawnFanArcWave(
                    count = waveCount.coerceIn(3, 5),
                    mode = mode,
                    difficulty = difficulty,
                    score = score,
                    elapsedSeconds = elapsedSeconds,
                    bombChance = bombChance,
                    width = width,
                    height = height,
                    gravity = gravity,
                    activeItems = activeItems
                )
                WavePattern.CROSS_SLASH -> spawnCrossSlashWave(
                    count = waveCount.coerceIn(2, 5),
                    mode = mode,
                    width = width,
                    height = height,
                    gravity = gravity,
                    activeItems = activeItems
                )
                WavePattern.CASCADE, WavePattern.BURST -> spawnBurstOrCascadeWave(
                    count = waveCount,
                    isCascade = pattern == WavePattern.CASCADE,
                    mode = mode,
                    difficulty = difficulty,
                    score = score,
                    elapsedSeconds = elapsedSeconds,
                    bombChance = bombChance,
                    width = width,
                    height = height,
                    gravity = gravity,
                    activeItems = activeItems
                )
            }

            // Rare high-value Golden Dragonfruit (+10 PTS!) arcs swiftly across the sky
            if (dragonfruitCooldown <= 0f && random.nextFloat() < 0.42f) {
                dragonfruitCooldown = 14f + random.nextFloat() * 6f
                spawnBonusDragonfruit(width, height, gravity, activeItems)
            }

            // Tighter, punchier arcade cadence so there's never dull downtime
            val baseInterval = (1.52f - difficulty * 0.68f).coerceAtLeast(0.76f)
            val jitter = random.nextFloat() * 0.30f - 0.12f
            waveTimer = (baseInterval + jitter).coerceAtLeast(0.68f)
        }

        return bombSpawned
    }

    /**
     * Fans 3-5 fruits in a clean horizontal curve — invites satisfying single-swipe combos!
     */
    private fun spawnFanArcWave(
        count: Int,
        mode: GameMode,
        difficulty: Float,
        score: Int,
        elapsedSeconds: Float,
        bombChance: Float,
        width: Float,
        height: Float,
        gravity: Float,
        activeItems: MutableList<AirborneItem>
    ): Boolean {
        var bombSpawned = false
        val sharedApexY = height * (0.18f + random.nextFloat() * 0.14f)
        val allowBomb = mode.hasBombs && (score >= 5 || elapsedSeconds >= 5f)
        val bombSlot = if (allowBomb && random.nextFloat() < bombChance * 1.4f) {
            random.nextInt(count)
        } else {
            -1
        }

        for (i in 0 until count) {
            val frac = if (count <= 1) 0.5f else i.toFloat() / (count - 1)
            val spawnX = width * (0.18f + frac * 0.64f)
            val targetX = width * (0.24f + frac * 0.52f)
            val isBomb = i == bombSlot
            if (isBomb) bombSpawned = true

            spawnExactParabolicItem(
                spawnX = spawnX,
                spawnY = height + width * 0.12f + i * 24f,
                targetX = targetX,
                apexY = sharedApexY + (if (i % 2 == 0) 0f else height * 0.03f),
                width = width,
                height = height,
                gravity = gravity,
                isBomb = isBomb,
                fruitType = if (isBomb) FruitType.WATERMELON else pickFruitType(mode),
                activeItems = activeItems
            )
        }
        return bombSpawned
    }

    /**
     * Launches fruits from opposing bottom corners so trajectories intersect in an X mid-screen!
     */
    private fun spawnCrossSlashWave(
        count: Int,
        mode: GameMode,
        width: Float,
        height: Float,
        gravity: Float,
        activeItems: MutableList<AirborneItem>
    ): Boolean {
        val apexY = height * (0.16f + random.nextFloat() * 0.14f)
        for (i in 0 until count) {
            val fromLeft = i % 2 == 0
            val spawnX = if (fromLeft) width * (0.12f + random.nextFloat() * 0.14f) else width * (0.74f + random.nextFloat() * 0.14f)
            val targetX = if (fromLeft) width * (0.70f + random.nextFloat() * 0.16f) else width * (0.14f + random.nextFloat() * 0.16f)
            spawnExactParabolicItem(
                spawnX = spawnX,
                spawnY = height + width * 0.11f + (i / 2) * 58f,
                targetX = targetX,
                apexY = apexY + (i * 18f),
                width = width,
                height = height,
                gravity = gravity,
                isBomb = false,
                fruitType = pickFruitType(mode),
                activeItems = activeItems
            )
        }
        return false
    }

    private fun spawnBurstOrCascadeWave(
        count: Int,
        isCascade: Boolean,
        mode: GameMode,
        difficulty: Float,
        score: Int,
        elapsedSeconds: Float,
        bombChance: Float,
        width: Float,
        height: Float,
        gravity: Float,
        activeItems: MutableList<AirborneItem>
    ): Boolean {
        var bombSpawned = false
        var bombsInWave = 0
        val maxBombsInWave = if (difficulty > 0.5f) 2 else 1

        for (i in 0 until count) {
            val shouldSpawnBomb = mode.hasBombs &&
                bombsInWave < maxBombsInWave &&
                (score >= 3 || elapsedSeconds >= 3.5f) &&
                random.nextFloat() < bombChance

            if (shouldSpawnBomb) {
                bombsInWave++
                bombSpawned = true
            }

            val spawnX = width * (0.14f + random.nextFloat() * 0.72f)
            val targetX = if (spawnX < width * 0.5f) {
                width * (0.42f + random.nextFloat() * 0.44f)
            } else {
                width * (0.14f + random.nextFloat() * 0.44f)
            }
            val staggerStep = if (isCascade) 92f else 42f
            val apexY = height * (0.13f + random.nextFloat() * 0.22f)

            spawnExactParabolicItem(
                spawnX = spawnX,
                spawnY = height + width * 0.12f + i * staggerStep,
                targetX = targetX,
                apexY = apexY,
                width = width,
                height = height,
                gravity = gravity,
                isBomb = shouldSpawnBomb,
                fruitType = if (shouldSpawnBomb) FruitType.WATERMELON else pickFruitType(mode),
                activeItems = activeItems
            )
        }
        return bombSpawned
    }

    private fun spawnBonusDragonfruit(
        width: Float,
        height: Float,
        gravity: Float,
        activeItems: MutableList<AirborneItem>
    ) {
        val fromLeft = random.nextBoolean()
        val item = itemPool.acquire()
        item.reset()
        item.id = nextEntityId++
        item.active = true
        item.isBomb = false
        item.fruitType = FruitType.DRAGONFRUIT

        val minDim = min(width, height)
        val radius = minDim * FruitType.DRAGONFRUIT.baseRadiusRatio
        item.radius = radius

        item.x = if (fromLeft) -radius * 0.6f else width + radius * 0.6f
        item.y = height * 0.54f
        val speedX = width * 0.66f
        val launch = PhysicsTrajectoryUtil.computeSideLaunch(
            startY = item.y,
            apexY = height * 0.18f,
            horizontalVelocity = if (fromLeft) speedX else -speedX,
            gravity = gravity,
            minRiseDistance = height * 0.24f
        )
        item.vx = launch.vx
        item.vy = launch.vy
        item.rotation = random.nextFloat() * 360f
        item.angularVelocity = (if (fromLeft) 1f else -1f) * 240f
        item.hasEnteredScreen = true
        activeItems.add(item)
    }

    private fun computeDifficulty(score: Int, elapsedSeconds: Float, mode: GameMode): Float {
        val scoreFactor = (score / 75f).coerceIn(0f, 1f)
        val timeFactor = when (mode) {
            GameMode.CLASSIC -> (elapsedSeconds / 100f).coerceIn(0f, 1f)
            GameMode.ZEN -> (elapsedSeconds / 80f).coerceIn(0f, 1f)
            GameMode.ARCADE -> (elapsedSeconds / 55f).coerceIn(0f, 1f)
        }
        return (scoreFactor * 0.65f + timeFactor * 0.35f).coerceIn(0f, 1f)
    }

    private fun pickFruitType(mode: GameMode): FruitType {
        if (mode == GameMode.ARCADE && specialBananaCooldown <= 0f && random.nextFloat() < 0.28f) {
            specialBananaCooldown = 8.0f + random.nextFloat() * 3.8f
            return FruitType.SPECIAL_BANANAS[random.nextInt(FruitType.SPECIAL_BANANAS.size)]
        }
        return FruitType.STANDARD_FRUITS[random.nextInt(FruitType.STANDARD_FRUITS.size)]
    }

    private fun spawnExactParabolicItem(
        spawnX: Float,
        spawnY: Float,
        targetX: Float,
        apexY: Float,
        width: Float,
        height: Float,
        gravity: Float,
        isBomb: Boolean,
        fruitType: FruitType,
        activeItems: MutableList<AirborneItem>
    ) {
        val item = itemPool.acquire()
        item.reset()
        item.id = nextEntityId++
        item.active = true
        item.isBomb = isBomb
        item.fruitType = fruitType

        val minDim = min(width, height)
        item.radius = if (isBomb) minDim * 0.088f else minDim * fruitType.baseRadiusRatio

        val launch = PhysicsTrajectoryUtil.computeParabolicLaunch(
            startX = spawnX,
            startY = spawnY,
            targetX = targetX,
            apexY = apexY,
            gravity = gravity,
            minRiseDistance = height * 0.44f,
            maxHorizontalSpeed = width * 0.48f
        )

        item.x = spawnX
        item.y = spawnY
        item.vx = launch.vx
        item.vy = launch.vy
        item.rotation = random.nextFloat() * 360f
        item.angularVelocity = (if (random.nextBoolean()) 1f else -1f) * (95f + random.nextFloat() * 170f)
        item.fuseSparkPhase = random.nextFloat() * 6.28f

        activeItems.add(item)
    }

    private fun spawnFrenzyFruit(
        width: Float,
        height: Float,
        gravity: Float,
        fromLeft: Boolean,
        activeItems: MutableList<AirborneItem>
    ) {
        val item = itemPool.acquire()
        item.reset()
        item.id = nextEntityId++
        item.active = true
        item.isBomb = false
        item.fruitType = FruitType.STANDARD_FRUITS[random.nextInt(FruitType.STANDARD_FRUITS.size)]

        val minDim = min(width, height)
        val radius = minDim * item.fruitType.baseRadiusRatio
        item.radius = radius

        item.x = if (fromLeft) -radius * 0.7f else width + radius * 0.7f
        item.y = height * (0.40f + random.nextFloat() * 0.30f)

        val apexY = height * (0.14f + random.nextFloat() * 0.20f)
        val speedX = width * (0.46f + random.nextFloat() * 0.24f)
        val launch = PhysicsTrajectoryUtil.computeSideLaunch(
            startY = item.y,
            apexY = apexY,
            horizontalVelocity = if (fromLeft) speedX else -speedX,
            gravity = gravity,
            minRiseDistance = height * 0.16f
        )
        item.vx = launch.vx
        item.vy = launch.vy
        item.rotation = random.nextFloat() * 360f
        item.angularVelocity = (if (fromLeft) 1f else -1f) * (150f + random.nextFloat() * 140f)
        item.hasEnteredScreen = true

        activeItems.add(item)
    }
}
