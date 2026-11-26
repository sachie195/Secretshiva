package com.example.game.engine

import com.example.game.model.AirborneItem
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Computed initial velocity vector and total airborne duration for a parabolic arc.
 */
data class LaunchVector(
    val vx: Float,
    val vy: Float,
    val flightTimeSeconds: Float
)

/**
 * Instantaneous 2D kinematic state along a parabolic trajectory.
 */
data class ParabolicState(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float
)

/**
 * Result of testing a touch-drag swipe segment against a circular game object.
 */
data class SwipeCollisionResult(
    val hit: Boolean,
    val contactX: Float,
    val contactY: Float,
    val segmentFraction: Float,
    val distanceToCenter: Float
)

/**
 * Stateless physics and geometry utility for parabolic fruit/bomb launches
 * and continuous touch-drag swipe collision detection.
 */
object PhysicsTrajectoryUtil {

    const val DEFAULT_GRAVITY_HEIGHT_FACTOR = 1.18f
    const val DEFAULT_FRUIT_HITBOX_SCALE = 1.14f
    const val DEFAULT_BOMB_HITBOX_SCALE = 0.80f

    /**
     * Computes viewport-scaled downward gravity (px/s^2) so arcs look and feel
     * consistent across phones, foldables, and tablets.
     */
    fun computeScreenGravity(
        viewportHeight: Float,
        gravityFactor: Float = DEFAULT_GRAVITY_HEIGHT_FACTOR
    ): Float {
        return viewportHeight.coerceAtLeast(1000f) * gravityFactor
    }

    /**
     * Computes the negative (upward) initial vertical velocity needed to rise from
     * [startY] to [apexY] under downward acceleration [gravity].
     *
     * Derived from v^2 = v0^2 + 2 * g * dy with v = 0 at apex -> v0 = -sqrt(2 * g * (startY - apexY)).
     */
    fun computeUpwardLaunchSpeed(
        startY: Float,
        apexY: Float,
        gravity: Float,
        minRiseDistance: Float = 1f
    ): Float {
        val safeGravity = gravity.coerceAtLeast(1f)
        val riseDistance = (startY - apexY).coerceAtLeast(minRiseDistance)
        return -sqrt(2f * safeGravity * riseDistance)
    }

    /**
     * Computes a full parabolic [LaunchVector] from ([startX], [startY]) peaking at [apexY]
     * and crossing near [targetX] as it descends back to launch elevation.
     */
    fun computeParabolicLaunch(
        startX: Float,
        startY: Float,
        targetX: Float,
        apexY: Float,
        gravity: Float,
        minRiseDistance: Float = 1f,
        maxHorizontalSpeed: Float = Float.MAX_VALUE
    ): LaunchVector {
        val safeGravity = gravity.coerceAtLeast(1f)
        val vy = computeUpwardLaunchSpeed(startY, apexY, safeGravity, minRiseDistance)
        val flightTime = (2f * (-vy) / safeGravity).coerceAtLeast(0.1f)
        val rawVx = (targetX - startX) / flightTime
        val vx = rawVx.coerceIn(-maxHorizontalSpeed, maxHorizontalSpeed)
        return LaunchVector(vx = vx, vy = vy, flightTimeSeconds = flightTime)
    }

    /**
     * Computes a side-entry parabolic [LaunchVector] (e.g., Frenzy side-cannon waves)
     * given a desired horizontal speed and peak [apexY].
     */
    fun computeSideLaunch(
        startY: Float,
        apexY: Float,
        horizontalVelocity: Float,
        gravity: Float,
        minRiseDistance: Float = 1f
    ): LaunchVector {
        val safeGravity = gravity.coerceAtLeast(1f)
        val vy = computeUpwardLaunchSpeed(startY, apexY, safeGravity, minRiseDistance)
        val flightTime = (2f * (-vy) / safeGravity).coerceAtLeast(0.1f)
        return LaunchVector(vx = horizontalVelocity, vy = vy, flightTimeSeconds = flightTime)
    }

    /**
     * Evaluates the closed-form parabolic position and velocity after [elapsedSeconds].
     */
    fun evaluateAtTime(
        startX: Float,
        startY: Float,
        vx: Float,
        vy: Float,
        gravity: Float,
        elapsedSeconds: Float
    ): ParabolicState {
        val t = elapsedSeconds.coerceAtLeast(0f)
        val x = startX + vx * t
        val y = startY + vy * t + 0.5f * gravity * t * t
        val currentVy = vy + gravity * t
        return ParabolicState(x = x, y = y, vx = vx, vy = currentVy)
    }

    /**
     * Advances a body one frame step [dt] under downward [gravity] using semi-implicit Euler integration.
     */
    fun integrateStep(
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        gravity: Float,
        dt: Float
    ): ParabolicState {
        val nextVy = vy + gravity * dt
        val nextX = x + vx * dt
        val nextY = y + nextVy * dt
        return ParabolicState(x = nextX, y = nextY, vx = vx, vy = nextVy)
    }

    /**
     * Computes the swipe direction angle in degrees for slicing fruit halves along the cut plane.
     */
    fun computeSwipeAngleDegrees(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float
    ): Float {
        return Math.toDegrees(atan2((endY - startY).toDouble(), (endX - startX).toDouble())).toFloat()
    }

    /**
     * Performs continuous line-segment to circle collision detection between a touch-drag
     * gesture segment ([startX], [startY]) -> ([endX], [endY]) and a circular object at
     * ([centerX], [centerY]) with [radius].
     *
     * Uses orthogonal projection clamped to t in [0, 1] so rapid swipes never tunnel past objects.
     */
    fun detectSwipeCircleCollision(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        centerX: Float,
        centerY: Float,
        radius: Float
    ): SwipeCollisionResult {
        val dx = endX - startX
        val dy = endY - startY
        val lenSq = dx * dx + dy * dy

        val t = if (lenSq < 1e-4f) {
            0f
        } else {
            (((centerX - startX) * dx + (centerY - startY) * dy) / lenSq).coerceIn(0f, 1f)
        }

        val closestX = startX + t * dx
        val closestY = startY + t * dy
        val distX = centerX - closestX
        val distY = centerY - closestY
        val distSq = distX * distX + distY * distY
        val safeRadius = radius.coerceAtLeast(0f)

        return SwipeCollisionResult(
            hit = distSq <= safeRadius * safeRadius,
            contactX = closestX,
            contactY = closestY,
            segmentFraction = t,
            distanceToCenter = sqrt(distSq)
        )
    }

    /**
     * Zero-allocation fast boolean check for continuous line-segment to circle intersection.
     */
    fun segmentIntersectsCircle(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        centerX: Float,
        centerY: Float,
        radius: Float
    ): Boolean {
        val dx = endX - startX
        val dy = endY - startY
        val lenSq = dx * dx + dy * dy
        val safeRadius = radius.coerceAtLeast(0f)
        val radiusSq = safeRadius * safeRadius

        if (lenSq < 1e-4f) {
            val distX = centerX - startX
            val distY = centerY - startY
            return distX * distX + distY * distY <= radiusSq
        }

        val t = (((centerX - startX) * dx + (centerY - startY) * dy) / lenSq).coerceIn(0f, 1f)
        val closestX = startX + t * dx
        val closestY = startY + t * dy
        val distX = centerX - closestX
        val distY = centerY - closestY
        return distX * distX + distY * distY <= radiusSq
    }

    /**
     * Finds all active, unsliced [AirborneItem] objects intersected by a touch-drag segment,
     * applying separate hitbox tolerances for fruits vs. bombs and sorting hits in sweep order.
     */
    fun findIntersectedItems(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        items: List<AirborneItem>,
        fruitHitboxScale: Float = DEFAULT_FRUIT_HITBOX_SCALE,
        bombHitboxScale: Float = DEFAULT_BOMB_HITBOX_SCALE
    ): List<AirborneItem> {
        val hits = ArrayList<Pair<Float, AirborneItem>>()
        for (i in items.indices) {
            val item = items[i]
            if (!item.active || item.sliced) continue
            val effectiveRadius = item.radius * if (item.isBomb) bombHitboxScale else fruitHitboxScale
            val result = detectSwipeCircleCollision(
                startX = startX,
                startY = startY,
                endX = endX,
                endY = endY,
                centerX = item.x,
                centerY = item.y,
                radius = effectiveRadius
            )
            if (result.hit) {
                hits.add(result.segmentFraction to item)
            }
        }
        hits.sortBy { it.first }
        return hits.map { it.second }
    }
}
