package com.example.game.engine

import com.example.game.model.BladePoint
import com.example.game.model.GameObjectPool
import kotlin.math.hypot

/**
 * Callback invoked whenever a swipe segment moves across the playfield.
 */
data class SwipeSegment(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val angleDeg: Float,
    val speedPxPerSec: Float
)

/**
 * Manages continuous touch-and-drag gestures, tapered katana blade trail points,
 * line-segment collision geometry, swoosh detection, and multi-fruit combo tracking.
 */
class BladeController(
    private val onSwoosh: () -> Unit,
    private val onComboResolved: (count: Int, centerX: Float, centerY: Float) -> Unit
) {
    private val pointPool = GameObjectPool(
        initialCapacity = 48,
        maxCapacity = 96,
        factory = { BladePoint() }
    )

    val trailPoints: MutableList<BladePoint> = ArrayList(48)

    private var isDragging: Boolean = false
    private var lastX: Float = 0f
    private var lastY: Float = 0f
    private var lastMoveTimeSec: Float = 0f
    private var clockSec: Float = 0f
    private var swooshCooldown: Float = 0f

    // Active continuous-swipe combo accumulator
    private var comboCount: Int = 0
    private var comboSumX: Float = 0f
    private var comboSumY: Float = 0f
    private var comboWindowTimer: Float = 0f

    fun clear() {
        for (i in trailPoints.indices) {
            pointPool.release(trailPoints[i])
        }
        trailPoints.clear()
        isDragging = false
        resetComboState()
    }

    fun onPointerDown(x: Float, y: Float) {
        isDragging = true
        lastX = x
        lastY = y
        lastMoveTimeSec = clockSec
        resetComboState()
        appendTrailPoint(x, y)
    }

    /**
     * Records a drag motion and returns a [SwipeSegment] if the finger moved far enough
     * to constitute an active blade cut.
     */
    fun onPointerMove(x: Float, y: Float): SwipeSegment? {
        if (!isDragging) {
            onPointerDown(x, y)
            return null
        }

        val dx = x - lastX
        val dy = y - lastY
        val dist = hypot(dx, dy)
        if (dist < 4f) return null

        val dt = (clockSec - lastMoveTimeSec).coerceAtLeast(0.008f)
        val speed = dist / dt

        appendTrailPoint(x, y)

        if (speed > SWOOSH_SPEED_THRESHOLD && swooshCooldown <= 0f) {
            swooshCooldown = 0.22f
            onSwoosh()
        }

        val angleDeg = PhysicsTrajectoryUtil.computeSwipeAngleDegrees(lastX, lastY, x, y)
        val segment = SwipeSegment(
            startX = lastX,
            startY = lastY,
            endX = x,
            endY = y,
            angleDeg = angleDeg,
            speedPxPerSec = speed
        )

        lastX = x
        lastY = y
        lastMoveTimeSec = clockSec
        return segment
    }

    fun onPointerUp() {
        isDragging = false
        flushComboIfReady()
    }

    /**
     * Called when a fruit is sliced during the current swipe.
     */
    fun registerFruitSlice(x: Float, y: Float) {
        comboCount++
        comboSumX += x
        comboSumY += y
        comboWindowTimer = COMBO_WINDOW_SEC
    }

    /**
     * Ages blade trail points and resolves pending combos when the swipe window expires.
     */
    fun update(dt: Float) {
        clockSec += dt
        if (swooshCooldown > 0f) {
            swooshCooldown = (swooshCooldown - dt).coerceAtLeast(0f)
        }

        var i = trailPoints.size - 1
        while (i >= 0) {
            val pt = trailPoints[i]
            pt.age += dt
            if (pt.age >= pt.maxAge) {
                pointPool.release(trailPoints.removeAt(i))
            }
            i--
        }

        if (comboCount > 0) {
            comboWindowTimer -= dt
            if (comboWindowTimer <= 0f) {
                flushComboIfReady()
            }
        }
    }

    private fun flushComboIfReady() {
        if (comboCount >= 3) {
            val cx = comboSumX / comboCount
            val cy = comboSumY / comboCount
            onComboResolved(comboCount, cx, cy)
        }
        resetComboState()
    }

    private fun resetComboState() {
        comboCount = 0
        comboSumX = 0f
        comboSumY = 0f
        comboWindowTimer = 0f
    }

    private fun appendTrailPoint(x: Float, y: Float) {
        if (trailPoints.size >= MAX_TRAIL_POINTS) {
            pointPool.release(trailPoints.removeAt(0))
        }
        val pt = pointPool.acquire()
        pt.x = x
        pt.y = y
        pt.age = 0f
        pt.maxAge = TRAIL_LIFETIME_SEC
        trailPoints.add(pt)
    }

    companion object {
        private const val MAX_TRAIL_POINTS = 24
        private const val TRAIL_LIFETIME_SEC = 0.16f
        private const val SWOOSH_SPEED_THRESHOLD = 1450f
        private const val COMBO_WINDOW_SEC = 0.28f

        /**
         * Exact line-segment to circle intersection test so fast swipes never tunnel
         * through airborne fruits or bombs.
         */
        fun segmentIntersectsCircle(
            ax: Float,
            ay: Float,
            bx: Float,
            by: Float,
            cx: Float,
            cy: Float,
            radius: Float
        ): Boolean = PhysicsTrajectoryUtil.segmentIntersectsCircle(
            startX = ax,
            startY = ay,
            endX = bx,
            endY = by,
            centerX = cx,
            centerY = cy,
            radius = radius
        )
    }
}
