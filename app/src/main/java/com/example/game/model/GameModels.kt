package com.example.game.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AppleFlesh
import com.example.ui.theme.AppleSkin
import com.example.ui.theme.ArcadeViolet
import com.example.ui.theme.BananaYellow
import com.example.ui.theme.ClassicEmerald
import com.example.ui.theme.DojoGold
import com.example.ui.theme.DoubleMagenta
import com.example.ui.theme.FreezeIce
import com.example.ui.theme.FrenzyFire
import com.example.ui.theme.OrangeFlesh
import com.example.ui.theme.OrangeSkin
import com.example.ui.theme.PineappleGold
import com.example.ui.theme.StrawberryFlesh
import com.example.ui.theme.StrawberryRed
import com.example.ui.theme.WatermelonFlesh
import com.example.ui.theme.WatermelonRind
import com.example.ui.theme.ZenJade

enum class GameMode(
    val durationSeconds: Int,
    val hasBombs: Boolean,
    val hasLives: Boolean,
    val accentColor: Color,
    val menuFruit: FruitType
) {
    CLASSIC(
        durationSeconds = 0,
        hasBombs = true,
        hasLives = true,
        accentColor = ClassicEmerald,
        menuFruit = FruitType.WATERMELON
    ),
    ZEN(
        durationSeconds = 90,
        hasBombs = false,
        hasLives = false,
        accentColor = ZenJade,
        menuFruit = FruitType.APPLE
    ),
    ARCADE(
        durationSeconds = 60,
        hasBombs = true,
        hasLives = false,
        accentColor = ArcadeViolet,
        menuFruit = FruitType.BANANA
    )
}

enum class GamePhase {
    MENU,
    MENU_TRANSITION,
    PLAYING,
    PAUSED,
    BOMB_EXPLOSION,
    GAME_OVER
}

/**
 * Selectable katana blade themes with unique glowing ribbons and swipe sparks.
 */
enum class BladeStyle(
    val label: String,
    val auraColor: Color,
    val coreColor: Color,
    val sparkColor: Color
) {
    STEEL(
        label = "STEEL",
        auraColor = Color(0xFF6CE5FF),
        coreColor = Color.White,
        sparkColor = Color(0xFFB8F3FF)
    ),
    FLAME(
        label = "FLAME",
        auraColor = FrenzyFire,
        coreColor = Color(0xFFFFF4C2),
        sparkColor = DojoGold
    ),
    SAKURA(
        label = "SAKURA",
        auraColor = Color(0xFFFF5CA8),
        coreColor = Color(0xFFFFEAF4),
        sparkColor = Color(0xFFFF9ECE)
    ),
    THUNDER(
        label = "JADE",
        auraColor = Color(0xFF39FF88),
        coreColor = Color(0xFFE8FFF1),
        sparkColor = Color(0xFF9BFF52)
    )
}

enum class FruitType(
    val baseRadiusRatio: Float, // Relative to min(screenWidth, screenHeight)
    val juiceColor: Color,
    val secondaryColor: Color,
    val points: Int = 1,
    val isSpecialBanana: Boolean = false,
    val isBonusFruit: Boolean = false
) {
    WATERMELON(0.116f, WatermelonFlesh, WatermelonRind, points = 1),
    APPLE(0.086f, AppleSkin, AppleFlesh, points = 1),
    BANANA(0.095f, BananaYellow, BananaYellow, points = 1),
    ORANGE(0.088f, OrangeSkin, OrangeFlesh, points = 1),
    PINEAPPLE(0.104f, PineappleGold, PineappleGold, points = 1),
    STRAWBERRY(0.075f, StrawberryRed, StrawberryFlesh, points = 1),
    DRAGONFRUIT(0.094f, Color(0xFFFF2E88), DojoGold, points = 10, isBonusFruit = true),
    FREEZE_BANANA(0.098f, FreezeIce, Color.White, points = 1, isSpecialBanana = true),
    FRENZY_BANANA(0.098f, FrenzyFire, BananaYellow, points = 1, isSpecialBanana = true),
    DOUBLE_POINTS_BANANA(0.098f, DoubleMagenta, BananaYellow, points = 1, isSpecialBanana = true);

    companion object {
        val STANDARD_FRUITS = listOf(
            WATERMELON, APPLE, BANANA, ORANGE, PINEAPPLE, STRAWBERRY
        )
        val SPECIAL_BANANAS = listOf(
            FREEZE_BANANA, FRENZY_BANANA, DOUBLE_POINTS_BANANA
        )
    }
}

/**
 * Lightweight zero-allocation object pool for 60 FPS gameplay entities.
 */
class GameObjectPool<T>(
    initialCapacity: Int,
    private val maxCapacity: Int,
    private val factory: () -> T
) {
    private val available = ArrayDeque<T>(initialCapacity)

    init {
        repeat(initialCapacity) {
            available.addLast(factory())
        }
    }

    fun acquire(): T {
        return if (available.isNotEmpty()) available.removeLast() else factory()
    }

    fun release(item: T) {
        if (available.size < maxCapacity) {
            available.addLast(item)
        }
    }
}

/**
 * Airborne fruit or bomb launched along a parabolic arc.
 */
class AirborneItem {
    var id: Long = 0L
    var active: Boolean = false
    var isBomb: Boolean = false
    var fruitType: FruitType = FruitType.WATERMELON
    var x: Float = 0f
    var y: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var radius: Float = 60f
    var rotation: Float = 0f
    var angularVelocity: Float = 0f
    var sliced: Boolean = false
    var hasEnteredScreen: Boolean = false
    var fuseSparkPhase: Float = 0f

    fun reset() {
        id = 0L
        active = false
        isBomb = false
        fruitType = FruitType.WATERMELON
        x = 0f
        y = 0f
        vx = 0f
        vy = 0f
        radius = 60f
        rotation = 0f
        angularVelocity = 0f
        sliced = false
        hasEnteredScreen = false
        fuseSparkPhase = 0f
    }
}

/**
 * One half of a sliced fruit tumbling away with opposing impulse and spin.
 */
class SlicedHalf {
    var active: Boolean = false
    var fruitType: FruitType = FruitType.WATERMELON
    var x: Float = 0f
    var y: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var radius: Float = 60f
    var rotation: Float = 0f
    var angularVelocity: Float = 0f
    var sliceAngleDeg: Float = 0f
    var isUpperHalf: Boolean = true
    var alpha: Float = 1f

    fun reset() {
        active = false
        x = 0f
        y = 0f
        vx = 0f
        vy = 0f
        radius = 60f
        rotation = 0f
        angularVelocity = 0f
        sliceAngleDeg = 0f
        isUpperHalf = true
        alpha = 1f
    }
}

/**
 * Persistent background juice stain stamped onto the wooden dojo wall.
 */
class JuiceSplatter {
    var active: Boolean = false
    var x: Float = 0f
    var y: Float = 0f
    var color: Color = WatermelonFlesh
    var baseRadius: Float = 40f
    var age: Float = 0f
    var maxAge: Float = 3.8f
    // Preallocated lobe offsets (angle, distRatio, sizeRatio) for 6 bold organic blobs
    val lobeAngles = FloatArray(6)
    val lobeDists = FloatArray(6)
    val lobeSizes = FloatArray(6)

    fun reset() {
        active = false
        age = 0f
    }
}

/**
 * High-velocity juice droplets, bomb embers, and blade/fever sparkles.
 */
class JuiceParticle {
    var active: Boolean = false
    var x: Float = 0f
    var y: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var radius: Float = 8f
    var color: Color = WatermelonFlesh
    var age: Float = 0f
    var maxAge: Float = 0.6f
    var gravityScale: Float = 1f

    fun reset() {
        active = false
        age = 0f
    }
}

/**
 * Razor-sharp katana slash flash across a freshly sliced fruit.
 */
class SliceFlash {
    var active: Boolean = false
    var x: Float = 0f
    var y: Float = 0f
    var angleDeg: Float = 0f
    var length: Float = 180f
    var color: Color = Color.White
    var age: Float = 0f
    var maxAge: Float = 0.16f

    fun reset() {
        active = false
        age = 0f
    }
}

/**
 * Expanding energy shockwave ring for combos, critical slices, and power-ups.
 */
class ImpactRing {
    var active: Boolean = false
    var x: Float = 0f
    var y: Float = 0f
    var maxRadius: Float = 180f
    var color: Color = DojoGold
    var age: Float = 0f
    var maxAge: Float = 0.36f

    fun reset() {
        active = false
        age = 0f
    }
}

/**
 * Floating score, combo, critical, or power-up callout rendered near the slice.
 */
class FloatingText {
    var active: Boolean = false
    var x: Float = 0f
    var y: Float = 0f
    var vy: Float = -110f
    var title: String = ""
    var subtitle: String = ""
    var color: Color = Color.White
    var age: Float = 0f
    var maxAge: Float = 1.05f
    var baseScale: Float = 1f

    fun reset() {
        active = false
        title = ""
        subtitle = ""
        age = 0f
    }
}

/**
 * Red X indicator pulsing along the bottom edge when a fruit is dropped in Classic mode.
 */
class MissIndicator {
    var active: Boolean = false
    var x: Float = 0f
    var age: Float = 0f
    var maxAge: Float = 0.9f

    fun reset() {
        active = false
        age = 0f
    }
}

/**
 * Point along the player's continuous katana swipe trail.
 */
class BladePoint {
    var x: Float = 0f
    var y: Float = 0f
    var age: Float = 0f
    var maxAge: Float = 0.15f
}

/**
 * Interactive spinning ring on the Main Menu that launches a game mode when sliced!
 */
class MenuRing(
    val mode: GameMode,
    var centerX: Float = 0f,
    var centerY: Float = 0f,
    var ringRadius: Float = 100f,
    var fruitRadius: Float = 56f,
    var ringRotationDeg: Float = 0f,
    var fruitRotationDeg: Float = 0f,
    var sliced: Boolean = false
)

/**
 * Immutable HUD state observed by Jetpack Compose overlays.
 * Uses whole-second display fields so Compose overlays only recompose when visible HUD values change.
 */
data class GameHudState(
    val phase: GamePhase = GamePhase.MENU,
    val mode: GameMode = GameMode.CLASSIC,
    val bladeStyle: BladeStyle = BladeStyle.STEEL,
    val score: Int = 0,
    val bestScore: Int = 0,
    val isNewHighScore: Boolean = false,
    val livesRemaining: Int = 3,
    val maxLives: Int = 3,
    val timeRemainingDisplaySec: Int = 0,
    val soundEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val freezeDisplaySec: Int = 0,
    val frenzyDisplaySec: Int = 0,
    val doublePointsDisplaySec: Int = 0,
    val streak: Int = 0,
    val blitzLevel: Int = 0,
    val fruitsSliced: Int = 0,
    val maxCombo: Int = 0,
    val endedByTimeUp: Boolean = false,
    val bestClassic: Int = 0,
    val bestZen: Int = 0,
    val bestArcade: Int = 0
)
