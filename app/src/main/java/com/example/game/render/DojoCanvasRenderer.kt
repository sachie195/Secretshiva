package com.example.game.render

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.example.R
import com.example.game.engine.GameEngine
import com.example.game.model.AirborneItem
import com.example.game.model.FruitType
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.MenuRing
import com.example.game.model.SlicedHalf
import com.example.ui.theme.AppleFlesh
import com.example.ui.theme.AppleLeaf
import com.example.ui.theme.AppleSkin
import com.example.ui.theme.BananaTip
import com.example.ui.theme.BananaYellow
import com.example.ui.theme.BombDanger
import com.example.ui.theme.BombHighlight
import com.example.ui.theme.BombIron
import com.example.ui.theme.DojoGold
import com.example.ui.theme.DojoWoodDark
import com.example.ui.theme.DoubleMagenta
import com.example.ui.theme.FreezeIce
import com.example.ui.theme.FrenzyFire
import com.example.ui.theme.OrangeFlesh
import com.example.ui.theme.OrangeSkin
import com.example.ui.theme.PineappleCross
import com.example.ui.theme.PineappleCrown
import com.example.ui.theme.PineappleGold
import com.example.ui.theme.StrawberryFlesh
import com.example.ui.theme.StrawberryRed
import com.example.ui.theme.WatermelonFlesh
import com.example.ui.theme.WatermelonPith
import com.example.ui.theme.WatermelonRind
import com.example.ui.theme.WatermelonStripe
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Ultra-smooth 60 FPS Canvas renderer for Dojo Slice.
 * Eliminates all per-frame Shader/Brush gradient allocations by using crisp layered
 * cel-shaded vector geometry and preallocated Paint/Path objects for zero-jank performance.
 */
class DojoCanvasRenderer(context: Context) {

    private val displayTypeface: Typeface =
        runCatching { ResourcesCompat.getFont(context, R.font.shojumaru) }.getOrNull()
            ?: Typeface.DEFAULT_BOLD

    private val uiTypeface: Typeface =
        runCatching { ResourcesCompat.getFont(context, R.font.outfit) }.getOrNull()
            ?: Typeface.DEFAULT_BOLD

    private val titleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = displayTypeface
        textAlign = Paint.Align.CENTER
        style = Paint.Style.FILL
    }

    private val titleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = displayTypeface
        textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        color = Color(0xFF1A0D07).toArgb()
    }

    private val subFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = uiTypeface
        textAlign = Paint.Align.CENTER
        style = Paint.Style.FILL
        isFakeBoldText = true
    }

    private val subStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = uiTypeface
        textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        color = Color(0xFF1A0D07).toArgb()
        isFakeBoldText = true
    }

    private val reusablePath = Path()

    fun DrawScope.render(engine: GameEngine) {
        translate(left = engine.shakeOffsetX, top = engine.shakeOffsetY) {
            // 1. Power-up or Blitz Fever crisp border frame (zero shader allocation!)
            drawPowerupBorder(engine)

            // 2. Background juice splatter decals stamped on dojo wall
            drawJuiceSplatters(engine)

            // 3. Main Menu spinning slice-to-start rings
            if (engine.phase == GamePhase.MENU || engine.phase == GamePhase.MENU_TRANSITION) {
                for (i in 0 until engine.menuRings.size) {
                    drawMenuRing(engine.menuRings[i], engine.visualTimeSec)
                }
            }

            // 4. Sliced fruit halves tumbling away
            for (i in 0 until engine.slicedHalves.size) {
                drawSlicedHalf(engine.slicedHalves[i])
            }

            // 5. Airborne fruits & bombs
            for (i in 0 until engine.airborneItems.size) {
                val item = engine.airborneItems[i]
                if (item.isBomb) {
                    drawBomb(item)
                } else {
                    drawWholeFruit(
                        fruitType = item.fruitType,
                        cx = item.x,
                        cy = item.y,
                        radius = item.radius,
                        rotationDeg = item.rotation,
                        timeSec = engine.visualTimeSec
                    )
                }
            }

            // 6. Expanding energy shockwave rings (combos, criticals, Dragonfruit, power-ups)
            drawImpactRings(engine)

            // 7. Bursting juice droplets & sparks
            drawParticles(engine)

            // 8. Razor katana slice cut flashes
            drawSliceFlashes(engine)

            // 9. Classic mode bottom missed-fruit red X indicators
            drawMissIndicators(engine)

            // 10. Floating combo / critical / power-up callouts
            drawFloatingTexts(engine)

            // 11. Glowing tapered katana blade trail
            drawBladeTrail(engine)

            // 12. Bomb explosion radial light beams (Classic mode)
            if (engine.phase == GamePhase.BOMB_EXPLOSION) {
                drawBombExplosionBeams(engine)
            }
        }

        // 13. Screen flash overlay
        if (engine.screenFlashAlpha > 0.01f) {
            drawRect(
                color = engine.screenFlashColor.copy(alpha = engine.screenFlashAlpha.coerceIn(0f, 1f)),
                size = size
            )
        }
    }

    private fun DrawScope.drawPowerupBorder(engine: GameEngine) {
        val edgeColor = when {
            engine.freezeTimer > 0f -> FreezeIce
            engine.frenzyTimer > 0f -> FrenzyFire
            engine.doublePointsTimer > 0f -> DoubleMagenta
            else -> return
        }
        val pulse = 0.28f + 0.14f * sin(engine.visualTimeSec * 8f)
        // Layered translucent border stroke — zero radial gradient allocation!
        drawRect(
            color = edgeColor.copy(alpha = pulse * 0.45f),
            size = size,
            style = Stroke(width = 48f)
        )
        drawRect(
            color = edgeColor.copy(alpha = pulse),
            size = size,
            style = Stroke(width = 16f)
        )
    }

    private fun DrawScope.drawJuiceSplatters(engine: GameEngine) {
        val splatters = engine.juiceSplatters
        for (i in 0 until splatters.size) {
            val splat = splatters[i]
            val lifeFrac = (1f - (splat.age / splat.maxAge)).coerceIn(0f, 1f)
            val alpha = (lifeFrac * 0.48f).coerceIn(0f, 0.48f)
            val col = splat.color.copy(alpha = alpha)

            drawCircle(
                color = col,
                radius = splat.baseRadius * 0.72f,
                center = Offset(splat.x, splat.y)
            )
            for (k in splat.lobeAngles.indices) {
                val dist = splat.baseRadius * splat.lobeDists[k]
                val lx = splat.x + cos(splat.lobeAngles[k]) * dist
                val ly = splat.y + sin(splat.lobeAngles[k]) * dist
                val lr = splat.baseRadius * splat.lobeSizes[k]
                drawCircle(color = col, radius = lr, center = Offset(lx, ly))
            }
        }
    }

    private fun DrawScope.drawMenuRing(ring: MenuRing, timeSec: Float) {
        val center = Offset(ring.centerX, ring.centerY)
        val r = ring.ringRadius
        val ringAlpha = if (ring.sliced) 0.25f else 1f

        // Crisp translucent outer halo (no shader allocation)
        drawCircle(
            color = ring.mode.accentColor.copy(alpha = 0.14f * ringAlpha),
            radius = r * 1.24f,
            center = center
        )

        // Dark lacquered wooden backing disc
        drawCircle(
            color = DojoWoodDark.copy(alpha = 0.78f * ringAlpha),
            radius = r,
            center = center
        )

        // Spinning segmented dojo ring border
        rotate(degrees = ring.ringRotationDeg, pivot = center) {
            drawCircle(
                color = ring.mode.accentColor.copy(alpha = 0.88f * ringAlpha),
                radius = r,
                center = center,
                style = Stroke(width = r * 0.14f)
            )
            for (k in 0 until 8) {
                val rad = k * (PI / 4.0)
                val cosA = cos(rad).toFloat()
                val sinA = sin(rad).toFloat()
                drawLine(
                    color = DojoGold.copy(alpha = 0.92f * ringAlpha),
                    start = Offset(center.x + cosA * (r * 0.84f), center.y + sinA * (r * 0.84f)),
                    end = Offset(center.x + cosA * (r * 1.07f), center.y + sinA * (r * 1.07f)),
                    strokeWidth = 4.5f,
                    cap = StrokeCap.Round
                )
            }
        }

        drawCircle(
            color = Color.White.copy(alpha = 0.22f * ringAlpha),
            radius = r * 0.86f,
            center = center,
            style = Stroke(width = 2.5f)
        )

        // Floating whole fruit inside ring
        if (!ring.sliced) {
            val bobY = sin(timeSec * 3.4f + ring.mode.ordinal * 1.4f) * (r * 0.055f)
            drawWholeFruit(
                fruitType = ring.mode.menuFruit,
                cx = ring.centerX,
                cy = ring.centerY - r * 0.04f + bobY,
                radius = ring.fruitRadius,
                rotationDeg = ring.fruitRotationDeg,
                timeSec = timeSec
            )
        }

        val label = when (ring.mode) {
            GameMode.CLASSIC -> "CLASSIC"
            GameMode.ZEN -> "ZEN"
            GameMode.ARCADE -> "ARCADE"
        }
        val subtitle = when (ring.mode) {
            GameMode.CLASSIC -> "3 LIVES"
            GameMode.ZEN -> "90 SEC"
            GameMode.ARCADE -> "60 SEC • 2X"
        }

        val nativeCanvas = drawContext.canvas.nativeCanvas
        titleStrokePaint.textSize = r * 0.28f
        titleStrokePaint.strokeWidth = r * 0.075f
        titleFillPaint.textSize = r * 0.28f
        titleFillPaint.color = DojoGold.copy(alpha = ringAlpha).toArgb()

        val labelY = ring.centerY + r * 1.25f
        nativeCanvas.drawText(label, ring.centerX, labelY, titleStrokePaint)
        nativeCanvas.drawText(label, ring.centerX, labelY, titleFillPaint)

        subStrokePaint.textSize = r * 0.165f
        subStrokePaint.strokeWidth = r * 0.045f
        subFillPaint.textSize = r * 0.165f
        subFillPaint.color = Color(0xFFFFF4E0).copy(alpha = 0.92f * ringAlpha).toArgb()

        val subY = labelY + r * 0.22f
        nativeCanvas.drawText(subtitle, ring.centerX, subY, subStrokePaint)
        nativeCanvas.drawText(subtitle, ring.centerX, subY, subFillPaint)
    }

    private fun DrawScope.drawSlicedHalf(half: SlicedHalf) {
        val center = Offset(half.x, half.y)
        val r = half.radius
        val clipExtent = r * 1.65f

        rotate(degrees = half.sliceAngleDeg, pivot = center) {
            clipRect(
                left = center.x - clipExtent,
                top = if (half.isUpperHalf) center.y - clipExtent else center.y,
                right = center.x + clipExtent,
                bottom = if (half.isUpperHalf) center.y else center.y + clipExtent
            ) {
                drawWholeFruit(
                    fruitType = half.fruitType,
                    cx = half.x,
                    cy = half.y,
                    radius = r,
                    rotationDeg = half.rotation - half.sliceAngleDeg,
                    timeSec = 0f,
                    showSlicedInterior = true
                )
            }
            drawLine(
                color = Color.White.copy(alpha = 0.72f),
                start = Offset(center.x - r * 0.88f, center.y),
                end = Offset(center.x + r * 0.88f, center.y),
                strokeWidth = 4.2f,
                cap = StrokeCap.Round
            )
        }
    }

    private fun DrawScope.drawWholeFruit(
        fruitType: FruitType,
        cx: Float,
        cy: Float,
        radius: Float,
        rotationDeg: Float,
        timeSec: Float,
        showSlicedInterior: Boolean = false
    ) {
        val center = Offset(cx, cy)

        // Subtle drop shadow against the wooden dojo planks
        drawCircle(
            color = Color.Black.copy(alpha = 0.26f),
            radius = radius * 0.95f,
            center = Offset(cx + radius * 0.09f, cy + radius * 0.13f)
        )

        rotate(degrees = rotationDeg, pivot = center) {
            when (fruitType) {
                FruitType.WATERMELON -> drawWatermelon(center, radius, showSlicedInterior)
                FruitType.APPLE -> drawApple(center, radius, showSlicedInterior)
                FruitType.BANANA -> drawBanana(center, radius, BananaYellow, null, timeSec)
                FruitType.ORANGE -> drawOrange(center, radius, showSlicedInterior)
                FruitType.PINEAPPLE -> drawPineapple(center, radius, showSlicedInterior)
                FruitType.STRAWBERRY -> drawStrawberry(center, radius, showSlicedInterior)
                FruitType.DRAGONFRUIT -> drawDragonfruit(center, radius, showSlicedInterior, timeSec)
                FruitType.FREEZE_BANANA -> drawBanana(center, radius, FreezeIce, FreezeIce, timeSec)
                FruitType.FRENZY_BANANA -> drawBanana(center, radius, FrenzyFire, FrenzyFire, timeSec)
                FruitType.DOUBLE_POINTS_BANANA -> drawBanana(center, radius, DoubleMagenta, DoubleMagenta, timeSec)
            }
        }
    }

    private fun DrawScope.drawWatermelon(center: Offset, r: Float, interior: Boolean) {
        drawCircle(color = WatermelonRind, radius = r, center = center)
        for (i in 0 until 6) {
            rotate(i * 60f, pivot = center) {
                drawArc(
                    color = WatermelonStripe,
                    startAngle = -14f,
                    sweepAngle = 28f,
                    useCenter = false,
                    topLeft = Offset(center.x - r * 0.90f, center.y - r * 0.90f),
                    size = Size(r * 1.80f, r * 1.80f),
                    style = Stroke(width = r * 0.16f, cap = StrokeCap.Round)
                )
            }
        }
        if (interior) {
            drawCircle(color = WatermelonPith, radius = r * 0.84f, center = center)
            drawCircle(color = WatermelonFlesh, radius = r * 0.76f, center = center)
            drawCircle(color = Color(0xFFFF6680), radius = r * 0.42f, center = Offset(center.x - r * 0.1f, center.y - r * 0.1f))
            for (k in 0 until 8) {
                val rad = k * (PI / 4.0)
                val sx = center.x + cos(rad).toFloat() * r * 0.45f
                val sy = center.y + sin(rad).toFloat() * r * 0.45f
                drawCircle(color = Color(0xFF211111), radius = r * 0.055f, center = Offset(sx, sy))
            }
        } else {
            drawOval(
                color = Color.White.copy(alpha = 0.26f),
                topLeft = Offset(center.x - r * 0.56f, center.y - r * 0.62f),
                size = Size(r * 0.65f, r * 0.34f)
            )
        }
        drawCircle(color = Color(0xFF0A2E14), radius = r, center = center, style = Stroke(width = 3.5f))
    }

    private fun DrawScope.drawApple(center: Offset, r: Float, interior: Boolean) {
        val bodyCenter = Offset(center.x, center.y + r * 0.04f)
        drawCircle(color = Color(0xFFB81426), radius = r * 0.94f, center = bodyCenter)
        drawCircle(color = AppleSkin, radius = r * 0.86f, center = Offset(center.x - r * 0.06f, center.y - r * 0.02f))
        if (interior) {
            drawCircle(color = AppleFlesh, radius = r * 0.79f, center = bodyCenter)
            drawCircle(color = Color(0xFF5A3318), radius = r * 0.07f, center = Offset(center.x - r * 0.14f, center.y + r * 0.04f))
            drawCircle(color = Color(0xFF5A3318), radius = r * 0.07f, center = Offset(center.x + r * 0.14f, center.y + r * 0.04f))
        } else {
            drawOval(
                color = Color.White.copy(alpha = 0.34f),
                topLeft = Offset(center.x - r * 0.52f, center.y - r * 0.45f),
                size = Size(r * 0.34f, r * 0.48f)
            )
        }
        drawLine(
            color = BananaTip,
            start = Offset(center.x, center.y - r * 0.72f),
            end = Offset(center.x + r * 0.12f, center.y - r * 1.12f),
            strokeWidth = r * 0.13f,
            cap = StrokeCap.Round
        )
        drawOval(
            color = AppleLeaf,
            topLeft = Offset(center.x + r * 0.05f, center.y - r * 1.14f),
            size = Size(r * 0.50f, r * 0.28f)
        )
    }

    private fun DrawScope.drawBanana(
        center: Offset,
        r: Float,
        primary: Color,
        auraColor: Color?,
        timeSec: Float
    ) {
        if (auraColor != null) {
            val pulse = 0.24f + 0.14f * sin(timeSec * 10f)
            drawCircle(color = auraColor.copy(alpha = pulse), radius = r * 1.32f, center = center)
            drawCircle(
                color = auraColor.copy(alpha = 0.75f),
                radius = r * 1.12f,
                center = center,
                style = Stroke(width = 4f)
            )
        }

        reusablePath.reset()
        reusablePath.moveTo(center.x - r * 0.92f, center.y - r * 0.35f)
        reusablePath.quadraticTo(
            center.x - r * 0.05f, center.y + r * 0.98f,
            center.x + r * 0.94f, center.y - r * 0.26f
        )
        reusablePath.quadraticTo(
            center.x + r * 0.02f, center.y + r * 0.32f,
            center.x - r * 0.92f, center.y - r * 0.35f
        )
        reusablePath.close()

        drawPath(path = reusablePath, color = primary)
        drawPath(
            path = reusablePath,
            color = Color(0xFF4F3405),
            style = Stroke(width = 3.5f, join = StrokeJoin.Round)
        )

        drawCircle(color = BananaTip, radius = r * 0.11f, center = Offset(center.x - r * 0.92f, center.y - r * 0.35f))
        drawCircle(color = BananaTip, radius = r * 0.09f, center = Offset(center.x + r * 0.94f, center.y - r * 0.26f))

        if (auraColor != null) {
            drawCircle(color = Color.White.copy(alpha = 0.90f), radius = r * 0.15f, center = Offset(center.x, center.y + r * 0.22f))
        }
    }

    private fun DrawScope.drawOrange(center: Offset, r: Float, interior: Boolean) {
        drawCircle(color = Color(0xFFD96400), radius = r, center = center)
        drawCircle(color = OrangeSkin, radius = r * 0.91f, center = Offset(center.x - r * 0.05f, center.y - r * 0.05f))
        if (interior) {
            drawCircle(color = Color(0xFFFFF0D4), radius = r * 0.85f, center = center)
            drawCircle(color = OrangeFlesh, radius = r * 0.76f, center = center)
            for (k in 0 until 8) {
                val rad = k * (PI / 4.0)
                drawLine(
                    color = Color(0xFFFFF0D4),
                    start = center,
                    end = Offset(center.x + cos(rad).toFloat() * r * 0.77f, center.y + sin(rad).toFloat() * r * 0.77f),
                    strokeWidth = 3.2f
                )
            }
            drawCircle(color = Color(0xFFFFF0D4), radius = r * 0.14f, center = center)
        } else {
            drawCircle(color = Color.White.copy(alpha = 0.28f), radius = r * 0.25f, center = Offset(center.x - r * 0.34f, center.y - r * 0.34f))
            drawCircle(color = Color(0xFF2F7D32), radius = r * 0.11f, center = Offset(center.x, center.y - r * 0.86f))
        }
        drawCircle(color = Color(0xFF993D00), radius = r, center = center, style = Stroke(width = 3f))
    }

    private fun DrawScope.drawPineapple(center: Offset, r: Float, interior: Boolean) {
        reusablePath.reset()
        reusablePath.moveTo(center.x - r * 0.42f, center.y - r * 0.62f)
        reusablePath.lineTo(center.x - r * 0.54f, center.y - r * 1.12f)
        reusablePath.lineTo(center.x - r * 0.18f, center.y - r * 0.84f)
        reusablePath.lineTo(center.x, center.y - r * 1.28f)
        reusablePath.lineTo(center.x + r * 0.18f, center.y - r * 0.84f)
        reusablePath.lineTo(center.x + r * 0.54f, center.y - r * 1.12f)
        reusablePath.lineTo(center.x + r * 0.42f, center.y - r * 0.62f)
        reusablePath.close()
        drawPath(path = reusablePath, color = PineappleCrown)

        val bodyTopLeft = Offset(center.x - r * 0.76f, center.y - r * 0.72f)
        val bodySize = Size(r * 1.52f, r * 1.66f)
        drawOval(color = PineappleGold, topLeft = bodyTopLeft, size = bodySize)
        if (interior) {
            drawOval(
                color = Color(0xFFFFEE88),
                topLeft = Offset(center.x - r * 0.60f, center.y - r * 0.56f),
                size = Size(r * 1.20f, r * 1.34f)
            )
            drawCircle(color = Color(0xFFE6C235), radius = r * 0.22f, center = Offset(center.x, center.y + r * 0.10f))
        } else {
            for (offset in listOf(-0.34f, 0f, 0.34f)) {
                drawLine(
                    color = PineappleCross.copy(alpha = 0.65f),
                    start = Offset(center.x - r * 0.54f, center.y + r * offset - r * 0.22f),
                    end = Offset(center.x + r * 0.54f, center.y + r * offset + r * 0.32f),
                    strokeWidth = 3.2f
                )
                drawLine(
                    color = PineappleCross.copy(alpha = 0.65f),
                    start = Offset(center.x + r * 0.54f, center.y + r * offset - r * 0.22f),
                    end = Offset(center.x - r * 0.54f, center.y + r * offset + r * 0.32f),
                    strokeWidth = 3.2f
                )
            }
        }
        drawOval(color = Color(0xFF7D4B00), topLeft = bodyTopLeft, size = bodySize, style = Stroke(width = 3.2f))
    }

    private fun DrawScope.drawStrawberry(center: Offset, r: Float, interior: Boolean) {
        reusablePath.reset()
        reusablePath.moveTo(center.x, center.y + r * 1.02f)
        reusablePath.cubicTo(
            center.x - r * 1.06f, center.y + r * 0.32f,
            center.x - r * 1.02f, center.y - r * 0.78f,
            center.x, center.y - r * 0.72f
        )
        reusablePath.cubicTo(
            center.x + r * 1.02f, center.y - r * 0.78f,
            center.x + r * 1.06f, center.y + r * 0.32f,
            center.x, center.y + r * 1.02f
        )
        reusablePath.close()

        drawPath(path = reusablePath, color = StrawberryRed)
        if (interior) {
            drawCircle(color = StrawberryFlesh, radius = r * 0.55f, center = Offset(center.x, center.y + r * 0.05f))
            drawCircle(color = Color(0xFFFFD6DE), radius = r * 0.24f, center = Offset(center.x, center.y + r * 0.05f))
        } else {
            val seeds = arrayOf(
                -0.36f to -0.18f, 0f to -0.14f, 0.36f to -0.18f,
                -0.28f to 0.22f, 0.28f to 0.22f, 0f to 0.48f
            )
            for ((sx, sy) in seeds) {
                drawCircle(
                    color = Color(0xFFFFE066),
                    radius = r * 0.065f,
                    center = Offset(center.x + r * sx, center.y + r * sy)
                )
            }
        }
        drawRoundRect(
            color = AppleLeaf,
            topLeft = Offset(center.x - r * 0.52f, center.y - r * 0.92f),
            size = Size(r * 1.04f, r * 0.32f),
            cornerRadius = CornerRadius(r * 0.16f, r * 0.16f)
        )
    }

    /**
     * Radiant bonus Golden Dragonfruit (+10 PTS!) with pulsing gold halo and spiky lime fins.
     */
    private fun DrawScope.drawDragonfruit(center: Offset, r: Float, interior: Boolean, timeSec: Float) {
        if (!interior) {
            val pulse = 0.25f + 0.14f * sin(timeSec * 12f)
            drawCircle(color = DojoGold.copy(alpha = pulse), radius = r * 1.38f, center = center)
            drawCircle(color = DojoGold.copy(alpha = 0.85f), radius = r * 1.15f, center = center, style = Stroke(width = 4.5f))
        }

        // Spiky lime-tipped dragon fins
        for (k in 0 until 6) {
            val rad = k * (PI / 3.0)
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            drawLine(
                color = Color(0xFF76FF03),
                start = Offset(center.x + cosA * r * 0.72f, center.y + sinA * r * 0.72f),
                end = Offset(center.x + cosA * r * 1.18f, center.y + sinA * r * 1.18f),
                strokeWidth = r * 0.18f,
                cap = StrokeCap.Round
            )
        }

        // Hot magenta body
        drawCircle(color = Color(0xFFFF2E88), radius = r * 0.92f, center = center)
        if (interior) {
            drawCircle(color = Color(0xFFFFF8FB), radius = r * 0.75f, center = center)
            for (k in 0 until 8) {
                val rad = k * (PI / 4.0)
                drawCircle(
                    color = Color(0xFF211111),
                    radius = r * 0.055f,
                    center = Offset(center.x + cos(rad).toFloat() * r * 0.42f, center.y + sin(rad).toFloat() * r * 0.42f)
                )
            }
        } else {
            drawCircle(color = DojoGold, radius = r * 0.34f, center = Offset(center.x - r * 0.2f, center.y - r * 0.2f))
        }
        drawCircle(color = Color(0xFF8C0D47), radius = r * 0.92f, center = center, style = Stroke(width = 3.5f))
    }

    private fun DrawScope.drawBomb(item: AirborneItem) {
        val center = Offset(item.x, item.y)
        val r = item.radius

        // Pulsing flat crimson warning halo (zero shader allocation)
        val dangerPulse = 0.20f + 0.12f * sin(item.fuseSparkPhase * 0.6f)
        drawCircle(color = BombDanger.copy(alpha = dangerPulse), radius = r * 1.32f, center = center)

        rotate(degrees = item.rotation, pivot = center) {
            drawCircle(color = BombIron, radius = r, center = center)
            drawCircle(
                color = BombHighlight,
                radius = r * 0.34f,
                center = Offset(center.x - r * 0.32f, center.y - r * 0.32f)
            )

            // Metal fuse cap
            drawRoundRect(
                color = Color(0xFF494D59),
                topLeft = Offset(center.x - r * 0.28f, center.y - r * 1.15f),
                size = Size(r * 0.56f, r * 0.26f),
                cornerRadius = CornerRadius(6f, 6f)
            )

            // Braided fuse cord
            reusablePath.reset()
            reusablePath.moveTo(center.x, center.y - r * 1.15f)
            reusablePath.quadraticTo(
                center.x + r * 0.25f, center.y - r * 1.55f,
                center.x + r * 0.62f, center.y - r * 1.38f
            )
            drawPath(
                path = reusablePath,
                color = Color(0xFFD2B48C),
                style = Stroke(width = r * 0.11f, cap = StrokeCap.Round)
            )

            // Blazing spark at fuse tip
            val sparkTip = Offset(center.x + r * 0.62f, center.y - r * 1.38f)
            val sparkR = r * (0.28f + 0.14f * sin(item.fuseSparkPhase))
            drawCircle(color = FrenzyFire.copy(alpha = 0.85f), radius = sparkR * 1.35f, center = sparkTip)
            drawCircle(color = DojoGold, radius = sparkR * 0.88f, center = sparkTip)
            drawCircle(color = Color.White, radius = sparkR * 0.45f, center = sparkTip)

            // Bold painted red danger "X" emblem
            val xSpan = r * 0.42f
            drawLine(
                color = BombDanger,
                start = Offset(center.x - xSpan, center.y - xSpan),
                end = Offset(center.x + xSpan, center.y + xSpan),
                strokeWidth = r * 0.20f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = BombDanger,
                start = Offset(center.x + xSpan, center.y - xSpan),
                end = Offset(center.x - xSpan, center.y + xSpan),
                strokeWidth = r * 0.20f,
                cap = StrokeCap.Round
            )

            drawCircle(color = Color(0xFF0A0B0E), radius = r, center = center, style = Stroke(width = 3.5f))
        }
    }

    private fun DrawScope.drawImpactRings(engine: GameEngine) {
        val rings = engine.impactRings
        for (i in 0 until rings.size) {
            val ring = rings[i]
            val p = (ring.age / ring.maxAge).coerceIn(0f, 1f)
            val eased = 1f - (1f - p) * (1f - p)
            val radius = 24f + eased * ring.maxRadius
            val alpha = (1f - p).coerceIn(0f, 1f)
            drawCircle(
                color = ring.color.copy(alpha = alpha * 0.85f),
                radius = radius,
                center = Offset(ring.x, ring.y),
                style = Stroke(width = 14f * alpha + 2f)
            )
        }
    }

    private fun DrawScope.drawSliceFlashes(engine: GameEngine) {
        val flashes = engine.sliceFlashes
        for (i in 0 until flashes.size) {
            val flash = flashes[i]
            val p = (flash.age / flash.maxAge).coerceIn(0f, 1f)
            val alpha = (1f - p).coerceIn(0f, 1f)
            val halfLen = flash.length * (0.45f + 0.55f * p) * 0.5f
            val rad = Math.toRadians(flash.angleDeg.toDouble())
            val dx = cos(rad).toFloat() * halfLen
            val dy = sin(rad).toFloat() * halfLen
            val start = Offset(flash.x - dx, flash.y - dy)
            val end = Offset(flash.x + dx, flash.y + dy)

            drawLine(
                color = flash.color.copy(alpha = alpha * 0.45f),
                start = start,
                end = end,
                strokeWidth = 22f * alpha,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White.copy(alpha = alpha),
                start = start,
                end = end,
                strokeWidth = 7f * alpha,
                cap = StrokeCap.Round
            )
        }
    }

    private fun DrawScope.drawParticles(engine: GameEngine) {
        val particles = engine.juiceParticles
        for (i in 0 until particles.size) {
            val pt = particles[i]
            val life = (1f - pt.age / pt.maxAge).coerceIn(0f, 1f)
            drawCircle(
                color = pt.color.copy(alpha = life),
                radius = pt.radius * (0.35f + 0.65f * life),
                center = Offset(pt.x, pt.y)
            )
        }
    }

    private fun DrawScope.drawMissIndicators(engine: GameEngine) {
        val baseY = size.height - 96f
        val misses = engine.missIndicators
        for (i in 0 until misses.size) {
            val miss = misses[i]
            val life = (1f - miss.age / miss.maxAge).coerceIn(0f, 1f)
            val scale = 0.85f + 0.35f * sin(miss.age * 10f).coerceAtLeast(0f)
            val span = 30f * scale
            val col = BombDanger.copy(alpha = life)
            drawLine(
                color = col,
                start = Offset(miss.x - span, baseY - span),
                end = Offset(miss.x + span, baseY + span),
                strokeWidth = 11f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = col,
                start = Offset(miss.x + span, baseY - span),
                end = Offset(miss.x - span, baseY + span),
                strokeWidth = 11f,
                cap = StrokeCap.Round
            )
        }
    }

    private fun DrawScope.drawFloatingTexts(engine: GameEngine) {
        val nativeCanvas = drawContext.canvas.nativeCanvas
        val texts = engine.floatingTexts
        for (i in 0 until texts.size) {
            val txt = texts[i]
            val progress = (txt.age / txt.maxAge).coerceIn(0f, 1f)
            val popScale = if (progress < 0.16f) {
                0.65f + (progress / 0.16f) * 0.45f
            } else {
                1.10f - (progress - 0.16f) * 0.15f
            }
            val alpha = (1f - ((progress - 0.55f) / 0.45f).coerceIn(0f, 1f))
            val alphaInt = (alpha * 255).toInt().coerceIn(0, 255)

            val mainSize = 52f * txt.baseScale * popScale
            titleStrokePaint.textSize = mainSize
            titleStrokePaint.strokeWidth = mainSize * 0.22f
            titleStrokePaint.alpha = alphaInt
            titleFillPaint.textSize = mainSize
            titleFillPaint.color = txt.color.toArgb()
            titleFillPaint.alpha = alphaInt

            nativeCanvas.drawText(txt.title, txt.x, txt.y, titleStrokePaint)
            nativeCanvas.drawText(txt.title, txt.x, txt.y, titleFillPaint)

            if (txt.subtitle.isNotEmpty()) {
                val subSize = 30f * txt.baseScale * popScale
                subStrokePaint.textSize = subSize
                subStrokePaint.strokeWidth = subSize * 0.22f
                subStrokePaint.alpha = alphaInt
                subFillPaint.textSize = subSize
                subFillPaint.color = Color.White.toArgb()
                subFillPaint.alpha = alphaInt

                val subY = txt.y + subSize * 1.18f
                nativeCanvas.drawText(txt.subtitle, txt.x, subY, subStrokePaint)
                nativeCanvas.drawText(txt.subtitle, txt.x, subY, subFillPaint)
            }
        }
        titleStrokePaint.alpha = 255
        titleFillPaint.alpha = 255
        subStrokePaint.alpha = 255
        subFillPaint.alpha = 255
    }

    private fun DrawScope.drawBladeTrail(engine: GameEngine) {
        val points = engine.bladeController.trailPoints
        if (points.size < 2) return

        val auraColor = when {
            engine.freezeTimer > 0f -> FreezeIce
            engine.frenzyTimer > 0f -> FrenzyFire
            engine.doublePointsTimer > 0f -> DoubleMagenta
            else -> engine.bladeStyle.auraColor
        }
        val coreColor = engine.bladeStyle.coreColor

        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            val frac = i.toFloat() / (points.size - 1).coerceAtLeast(1)
            val ageAlpha = (1f - curr.age / curr.maxAge).coerceIn(0f, 1f)
            val width = (3f + 26f * frac) * ageAlpha

            val p1 = Offset(prev.x, prev.y)
            val p2 = Offset(curr.x, curr.y)

            drawLine(
                color = auraColor.copy(alpha = 0.48f * ageAlpha),
                start = p1,
                end = p2,
                strokeWidth = width * 2.15f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = coreColor.copy(alpha = 0.96f * ageAlpha),
                start = p1,
                end = p2,
                strokeWidth = width * 0.86f,
                cap = StrokeCap.Round
            )
        }
    }

    private fun DrawScope.drawBombExplosionBeams(engine: GameEngine) {
        val progress = engine.bombExplosionProgress
        val origin = Offset(engine.bombExplosionX, engine.bombExplosionY)
        val maxLen = maxOf(size.width, size.height) * 1.6f
        val beamCount = 12

        for (k in 0 until beamCount) {
            val baseAngle = (k * (2.0 * PI / beamCount)) + progress * 0.45
            val spread = 0.08 + progress * 0.14
            reusablePath.reset()
            reusablePath.moveTo(origin.x, origin.y)
            reusablePath.lineTo(
                origin.x + cos(baseAngle - spread).toFloat() * maxLen,
                origin.y + sin(baseAngle - spread).toFloat() * maxLen
            )
            reusablePath.lineTo(
                origin.x + cos(baseAngle + spread).toFloat() * maxLen,
                origin.y + sin(baseAngle + spread).toFloat() * maxLen
            )
            reusablePath.close()

            drawPath(
                path = reusablePath,
                color = if (k % 2 == 0) {
                    Color.White.copy(alpha = (0.35f + progress * 0.65f).coerceAtMost(0.95f))
                } else {
                    DojoGold.copy(alpha = (0.28f + progress * 0.55f).coerceAtMost(0.85f))
                }
            )
        }

        drawCircle(
            color = DojoGold.copy(alpha = (0.65f * progress).coerceIn(0f, 0.7f)),
            radius = maxLen * (0.20f + progress * 0.65f),
            center = origin
        )
        drawCircle(
            color = Color.White.copy(alpha = (0.85f * progress).coerceIn(0f, 0.92f)),
            radius = maxLen * (0.12f + progress * 0.45f),
            center = origin
        )
    }
}
