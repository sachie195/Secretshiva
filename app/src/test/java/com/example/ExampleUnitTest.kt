package com.example

import androidx.compose.ui.geometry.Offset
import com.example.game.engine.BladeController
import com.example.game.engine.FruitSpawner
import com.example.game.engine.PhysicsTrajectoryUtil
import com.example.game.model.AirborneItem
import com.example.game.model.FruitType
import com.example.game.model.GameMode
import com.example.game.model.GameObjectPool
import com.example.ui.input.SwipePathTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun swipePathTracker_buildsCollisionSegmentsAndDistinguishesTaps() {
        val tracker = SwipePathTracker()
        tracker.begin(Offset(50f, 200f), timestampMs = 1000L)

        val seg1 = tracker.appendSample(Offset(150f, 200f), timestampMs = 1016L)
        val seg2 = tracker.appendSample(Offset(250f, 300f), timestampMs = 1032L)
        val wasTap = tracker.finish()

        assertNotNull(seg1)
        assertNotNull(seg2)
        assertFalse("Long drag should not be classified as a tap", wasTap)
        assertEquals(3, tracker.pathPoints.size)
        assertEquals(0f, seg1!!.angleDeg, 0.5f)
        assertEquals(45f, seg2!!.angleDeg, 0.5f)

        // Verify the calculated segment intersects a fruit placed along seg2
        val targetFruit = AirborneItem().apply {
            id = 99L; active = true; isBomb = false; fruitType = FruitType.WATERMELON
            x = 200f; y = 250f; radius = 48f
        }
        val hits = PhysicsTrajectoryUtil.findIntersectedItems(
            startX = seg2.start.x,
            startY = seg2.start.y,
            endX = seg2.end.x,
            endY = seg2.end.y,
            items = listOf(targetFruit)
        )
        assertEquals(1, hits.size)
        assertEquals(99L, hits.first().id)

        // Short press-and-release should register as a tap
        tracker.begin(Offset(100f, 100f), timestampMs = 2000L)
        tracker.appendSample(Offset(105f, 104f), timestampMs = 2020L)
        assertTrue(tracker.finish())
    }

    @Test
    fun parabolicLaunch_reachesExpectedApexAndReturnsToTargetX() {
        val gravity = PhysicsTrajectoryUtil.computeScreenGravity(1920f)
        val startX = 250f
        val startY = 2000f
        val targetX = 820f
        val apexY = 400f

        val launch = PhysicsTrajectoryUtil.computeParabolicLaunch(
            startX = startX,
            startY = startY,
            targetX = targetX,
            apexY = apexY,
            gravity = gravity
        )

        assertTrue("Upward launch velocity must be negative", launch.vy < 0f)
        assertTrue("Flight time must be positive", launch.flightTimeSeconds > 0f)

        // At half flight time, the object reaches the apex with vy ≈ 0
        val apexState = PhysicsTrajectoryUtil.evaluateAtTime(
            startX = startX,
            startY = startY,
            vx = launch.vx,
            vy = launch.vy,
            gravity = gravity,
            elapsedSeconds = launch.flightTimeSeconds * 0.5f
        )
        assertEquals(apexY, apexState.y, 1.0f)
        assertEquals(0f, apexState.vy, 1.0f)

        // At full flight time, the object crosses targetX at launch elevation
        val landingState = PhysicsTrajectoryUtil.evaluateAtTime(
            startX = startX,
            startY = startY,
            vx = launch.vx,
            vy = launch.vy,
            gravity = gravity,
            elapsedSeconds = launch.flightTimeSeconds
        )
        assertEquals(targetX, landingState.x, 1.0f)
        assertEquals(startY, landingState.y, 1.0f)
    }

    @Test
    fun detectSwipeCircleCollision_reportsExactContactPointAndMisses() {
        val hitResult = PhysicsTrajectoryUtil.detectSwipeCircleCollision(
            startX = 0f, startY = 100f,
            endX = 400f, endY = 100f,
            centerX = 200f, centerY = 115f,
            radius = 40f
        )
        assertTrue(hitResult.hit)
        assertEquals(200f, hitResult.contactX, 0.01f)
        assertEquals(100f, hitResult.contactY, 0.01f)
        assertEquals(0.5f, hitResult.segmentFraction, 0.01f)
        assertEquals(15f, hitResult.distanceToCenter, 0.01f)

        val missResult = PhysicsTrajectoryUtil.detectSwipeCircleCollision(
            startX = 0f, startY = 10f,
            endX = 400f, endY = 10f,
            centerX = 200f, centerY = 115f,
            radius = 40f
        )
        assertFalse(missResult.hit)
    }

    @Test
    fun findIntersectedItems_ordersHitsAlongSwipeAndRespectsBombTolerance() {
        val farFruit = AirborneItem().apply {
            id = 1L; active = true; isBomb = false; fruitType = FruitType.APPLE
            x = 300f; y = 200f; radius = 50f
        }
        val nearFruit = AirborneItem().apply {
            id = 2L; active = true; isBomb = false; fruitType = FruitType.ORANGE
            x = 120f; y = 200f; radius = 50f
        }
        // Bomb placed 46px away from swipe line: radius=50, bomb scale 0.80 -> effective 40px -> fair graze miss!
        val grazedBomb = AirborneItem().apply {
            id = 3L; active = true; isBomb = true
            x = 200f; y = 246f; radius = 50f
        }

        val hits = PhysicsTrajectoryUtil.findIntersectedItems(
            startX = 0f, startY = 200f,
            endX = 450f, endY = 200f,
            items = listOf(farFruit, nearFruit, grazedBomb)
        )

        assertEquals(2, hits.size)
        assertEquals(2L, hits[0].id) // Near fruit hit first along swipe
        assertEquals(1L, hits[1].id) // Far fruit hit second
    }

    @Test
    fun bladeController_awardsComboForThreeOrMoreFruits() {
        var resolvedCount = 0
        var resolvedX = 0f
        val blade = BladeController(
            onSwoosh = {},
            onComboResolved = { count, cx, _ ->
                resolvedCount = count
                resolvedX = cx
            }
        )

        blade.onPointerDown(100f, 300f)
        blade.registerFruitSlice(120f, 300f)
        blade.registerFruitSlice(180f, 300f)
        blade.registerFruitSlice(240f, 300f)
        blade.onPointerUp()

        assertEquals(3, resolvedCount)
        assertEquals(180f, resolvedX, 0.01f)
    }

    @Test
    fun fruitSpawner_zenModeNeverSpawnsBombsAndLaunchesUpward() {
        val pool = GameObjectPool(16, 32) { AirborneItem() }
        val spawner = FruitSpawner(pool)
        val active = mutableListOf<AirborneItem>()

        repeat(40) {
            spawner.update(
                dt = 0.25f,
                mode = GameMode.ZEN,
                score = 50,
                elapsedSeconds = 40f,
                isFrenzyActive = false,
                width = 1080f,
                height = 1920f,
                gravity = 2200f,
                activeItems = active
            )
        }

        assertTrue("Expected fruits to spawn in Zen mode", active.isNotEmpty())
        assertTrue("Zen mode must never spawn bombs", active.none { it.isBomb })
        assertTrue("All spawned fruits must launch upward (negative vy)", active.all { it.vy < 0f })
    }
}
