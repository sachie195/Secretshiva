package com.example.ui.input

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import com.example.game.engine.PhysicsTrajectoryUtil
import kotlin.math.hypot

/**
 * Single directed segment along a player's touch-drag swipe path used for
 * continuous collision intersection checks against airborne game objects.
 */
data class SwipePathSegment(
    val start: Offset,
    val end: Offset,
    val angleDeg: Float,
    val lengthPx: Float,
    val speedPxPerSec: Float
)

/**
 * Tracks a continuous touch gesture, calculates ordered path segments for collision
 * detection, and distinguishes quick taps from active blade swipes.
 */
class SwipePathTracker(
    private val minSegmentLengthPx: Float = 4f,
    private val tapMaxDisplacementPx: Float = 32f
) {
    private val _pathPoints = ArrayList<Offset>(32)
    val pathPoints: List<Offset> get() = _pathPoints

    private var downPosition: Offset = Offset.Zero
    private var lastPosition: Offset = Offset.Zero
    private var lastTimestampMs: Long = 0L
    private var maxDisplacementPx: Float = 0f
    private var active: Boolean = false

    fun begin(position: Offset, timestampMs: Long) {
        _pathPoints.clear()
        _pathPoints.add(position)
        downPosition = position
        lastPosition = position
        lastTimestampMs = timestampMs
        maxDisplacementPx = 0f
        active = true
    }

    /**
     * Appends a new sample along the drag gesture and returns a [SwipePathSegment]
     * whenever the pointer has moved beyond [minSegmentLengthPx].
     */
    fun appendSample(position: Offset, timestampMs: Long): SwipePathSegment? {
        if (!active) {
            begin(position, timestampMs)
            return null
        }

        val displacementFromDown = hypot(position.x - downPosition.x, position.y - downPosition.y)
        if (displacementFromDown > maxDisplacementPx) {
            maxDisplacementPx = displacementFromDown
        }

        val dx = position.x - lastPosition.x
        val dy = position.y - lastPosition.y
        val length = hypot(dx, dy)
        if (length < minSegmentLengthPx) return null

        val dtSec = ((timestampMs - lastTimestampMs).coerceAtLeast(4L)) / 1000f
        val angleDeg = PhysicsTrajectoryUtil.computeSwipeAngleDegrees(
            startX = lastPosition.x,
            startY = lastPosition.y,
            endX = position.x,
            endY = position.y
        )
        val segment = SwipePathSegment(
            start = lastPosition,
            end = position,
            angleDeg = angleDeg,
            lengthPx = length,
            speedPxPerSec = length / dtSec
        )

        _pathPoints.add(position)
        lastPosition = position
        lastTimestampMs = timestampMs
        return segment
    }

    /**
     * Finalizes the gesture and returns true if the interaction was a short tap
     * rather than a drag swipe.
     */
    fun finish(): Boolean {
        val wasTap = active && maxDisplacementPx < tapMaxDisplacementPx
        active = false
        return wasTap
    }

    fun reset() {
        _pathPoints.clear()
        maxDisplacementPx = 0f
        active = false
    }
}

/**
 * Jetpack Compose [pointerInput] modifier tailored for the 60 FPS game canvas.
 * Captures touch-down, hardware-batched historical move samples, release, and cancellation
 * events to produce a smooth multi-segment swipe path for collision detection.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.dojoSwipeInput(
    key: Any?,
    onSwipeStart: (Offset) -> Unit,
    onSwipeSegment: (SwipePathSegment) -> Unit,
    onSwipeEnd: (path: List<Offset>) -> Unit,
    onTap: (Offset) -> Unit = {}
): Modifier = this.pointerInput(key) {
    awaitPointerEventScope {
        val tracker = SwipePathTracker()
        var activePointerId: PointerId? = null

        while (true) {
            val event = awaitPointerEvent()
            when (event.type) {
                PointerEventType.Press -> {
                    if (activePointerId == null) {
                        val downChange = event.changes.firstOrNull { it.pressed } ?: continue
                        activePointerId = downChange.id
                        tracker.begin(downChange.position, downChange.uptimeMillis)
                        onSwipeStart(downChange.position)
                    }
                }

                PointerEventType.Move -> {
                    val pointerId = activePointerId
                    val moveChange = if (pointerId != null) {
                        event.changes.firstOrNull { it.id == pointerId }
                    } else {
                        event.changes.firstOrNull { it.pressed }?.also {
                            activePointerId = it.id
                            tracker.begin(it.position, it.uptimeMillis)
                            onSwipeStart(it.position)
                        }
                    } ?: continue

                    // Process high-frequency hardware historical samples first so fast curved
                    // swipes maintain accurate collision geometry without chordal skipping.
                    for (historical in moveChange.historical) {
                        tracker.appendSample(historical.position, historical.uptimeMillis)
                            ?.let(onSwipeSegment)
                    }

                    tracker.appendSample(moveChange.position, moveChange.uptimeMillis)
                        ?.let(onSwipeSegment)

                    moveChange.consume()
                }

                PointerEventType.Release -> {
                    val pointerId = activePointerId ?: continue
                    val releaseChange = event.changes.firstOrNull { it.id == pointerId }
                    if (releaseChange != null && !releaseChange.pressed) {
                        val wasTap = tracker.finish()
                        val finalPath = tracker.pathPoints.toList()
                        activePointerId = null
                        if (wasTap) {
                            onTap(releaseChange.position)
                        }
                        onSwipeEnd(finalPath)
                        tracker.reset()
                    }
                }

                PointerEventType.Exit -> {
                    if (activePointerId != null && event.changes.none { it.pressed }) {
                        val finalPath = tracker.pathPoints.toList()
                        activePointerId = null
                        tracker.reset()
                        onSwipeEnd(finalPath)
                    }
                }

                else -> {
                    // Clean up safely if all pointers are cancelled/lifted unexpectedly
                    if (activePointerId != null && event.changes.none { it.pressed }) {
                        val finalPath = tracker.pathPoints.toList()
                        activePointerId = null
                        tracker.reset()
                        onSwipeEnd(finalPath)
                    }
                }
            }
        }
    }
}
