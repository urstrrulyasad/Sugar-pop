package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.example.game.RoadAttackSide
import com.example.game.RoadAttackStyle
import com.example.game.RoadProp
import com.example.game.RoadPropKind
import com.example.game.RoadRacer
import com.example.game.RoadRashEngine
import com.example.game.RoadRashTheme
import com.example.game.RoadRashWorldState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class RoadRashRenderScratch {
    val roadQuad = Path()
    val grassQuad = Path()
    val rumbleQuad = Path()
    val mountainPath = Path()
    val bikePath = Path()
    val riderPath = Path()
    val popupPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val hudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    val leftLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
}

private data class ThemePalette(
    val skyTop: Color,
    val skyBottom: Color,
    val sunColor: Color,
    val mountainColor: Color,
    val mountainHighlight: Color,
    val grassLight: Color,
    val grassDark: Color,
    val shoulderColor: Color,
    val roadLight: Color,
    val roadDark: Color,
    val rumbleLight: Color,
    val rumbleDark: Color
)

private fun paletteFor(theme: RoadRashTheme): ThemePalette = when (theme) {
    RoadRashTheme.SUNSET_COAST -> ThemePalette(
        skyTop = Color(0xFF141E46),
        skyBottom = Color(0xFFFF7B54),
        sunColor = Color(0xFFFFD95A),
        mountainColor = Color(0xFF3E225D),
        mountainHighlight = Color(0xFF5D347E),
        grassLight = Color(0xFF3C8D40),
        grassDark = Color(0xFF286B2C),
        shoulderColor = Color(0xFFA1887F),
        roadLight = Color(0xFF474B59),
        roadDark = Color(0xFF393D4A),
        rumbleLight = Color(0xFFEF4444),
        rumbleDark = Color(0xFFF3F4F6)
    )
    RoadRashTheme.REDWOOD_CANYON -> ThemePalette(
        skyTop = Color(0xFF0E2944),
        skyBottom = Color(0xFF5EB1BF),
        sunColor = Color(0xFFFFE58F),
        mountainColor = Color(0xFF233D54),
        mountainHighlight = Color(0xFF365978),
        grassLight = Color(0xFF3E8948),
        grassDark = Color(0xFF296632),
        shoulderColor = Color(0xFF8D7B68),
        roadLight = Color(0xFF4C505C),
        roadDark = Color(0xFF3D404B),
        rumbleLight = Color(0xFFF59E0B),
        rumbleDark = Color(0xFFE5E7EB)
    )
    RoadRashTheme.NEON_HIGHWAY -> ThemePalette(
        skyTop = Color(0xFF070417),
        skyBottom = Color(0xFF4C1D7A),
        sunColor = Color(0xFFFF3D7F),
        mountainColor = Color(0xFF190C36),
        mountainHighlight = Color(0xFF2E175E),
        grassLight = Color(0xFF1E1442),
        grassDark = Color(0xFF140C2E),
        shoulderColor = Color(0xFF2E2356),
        roadLight = Color(0xFF2D2748),
        roadDark = Color(0xFF221D3A),
        rumbleLight = Color(0xFF00E5FF),
        rumbleDark = Color(0xFFFF4081)
    )
    RoadRashTheme.DESERT_HEAT -> ThemePalette(
        skyTop = Color(0xFF2B1B54),
        skyBottom = Color(0xFFFFA94D),
        sunColor = Color(0xFFFFF394),
        mountainColor = Color(0xFF7D452D),
        mountainHighlight = Color(0xFFA05B3D),
        grassLight = Color(0xFFD69A54),
        grassDark = Color(0xFFBC803D),
        shoulderColor = Color(0xFF9C6635),
        roadLight = Color(0xFF524A47),
        roadDark = Color(0xFF423B38),
        rumbleLight = Color(0xFFFFD54F),
        rumbleDark = Color(0xFFBF360C)
    )
    RoadRashTheme.STORM_RIDGE -> ThemePalette(
        skyTop = Color(0xFF0A1224),
        skyBottom = Color(0xFF3F5775),
        sunColor = Color(0xFF99E9F2),
        mountainColor = Color(0xFF1D2842),
        mountainHighlight = Color(0xFF2E3F66),
        grassLight = Color(0xFF2E5443),
        grassDark = Color(0xFF1F3C2F),
        shoulderColor = Color(0xFF545B66),
        roadLight = Color(0xFF3A4250),
        roadDark = Color(0xFF2C333F),
        rumbleLight = Color(0xFFFACC15),
        rumbleDark = Color(0xFF1F2937)
    )
}

private data class ProjectedSlice(
    val y: Float,
    val centerX: Float,
    val halfWidth: Float,
    val scale: Float,
    val stripeIndex: Int
)

private data class DepthRenderItem(
    val sortKey: Float,
    val drawBlock: DrawScope.() -> Unit
)

fun DrawScope.drawRoadRashWorld(
    state: RoadRashWorldState,
    clockSec: Float,
    scratch: RoadRashRenderScratch
) {
    val w = size.width
    val h = size.height
    if (w <= 1f || h <= 1f) return

    val shakeX = if (state.screenShake > 0.1f) sin(clockSec * 58f) * state.screenShake else 0f
    val shakeY = if (state.screenShake > 0.1f) cos(clockSec * 49f) * state.screenShake * 0.6f else 0f

    val pal = paletteFor(state.stage.theme)
    val horizonY = h * 0.36f + shakeY - RoadRashEngine.hillAt(state.playerDistance, state.stage.level) * h * 0.042f

    // 1. Sky Gradient + Retro Sun/Moon
    drawRect(
        brush = Brush.verticalGradient(
            listOf(pal.skyTop, pal.skyBottom),
            startY = 0f,
            endY = horizonY + 24f
        ),
        topLeft = Offset.Zero,
        size = Size(w, horizonY + 24f)
    )
    val curveShift = RoadRashEngine.curveAt(state.playerDistance, state.stage.level)
    val sunX = w * 0.5f - curveShift * w * 0.11f + shakeX * 0.2f
    val sunY = horizonY * 0.54f
    drawCircle(color = pal.sunColor.copy(alpha = 0.24f), radius = w * 0.16f, center = Offset(sunX, sunY))
    drawCircle(color = pal.sunColor, radius = w * 0.092f, center = Offset(sunX, sunY))

    // 2. Parallax Distant Mountains + City/Ridge Layer
    val mt = scratch.mountainPath
    mt.reset()
    mt.moveTo(0f, horizonY + 8f)
    val ridgeShift = (state.playerDistance * 0.30f) % w
    val stepX = w / 7f
    for (i in -1..9) {
        val px = i * stepX - (ridgeShift * 0.16f) - curveShift * 34f
        val peakH = h * (0.065f + 0.055f * abs(sin(i * 1.35f + state.stage.level)))
        mt.lineTo(px + stepX * 0.48f, horizonY - peakH)
        mt.lineTo(px + stepX, horizonY + 3f)
    }
    mt.lineTo(w, horizonY + 20f)
    mt.lineTo(0f, horizonY + 20f)
    mt.close()
    drawPath(mt, color = pal.mountainColor)

    // 3. Build 2.5D Road Slices from Camera up to Horizon
    val sliceCount = 48
    val drawDistMeters = 158f
    val segmentMeters = drawDistMeters / sliceCount
    val slices = ArrayList<ProjectedSlice>(sliceCount + 1)

    val playerXOffset = state.playerLaneX
    var accumCurve = 0f
    for (i in 0..sliceCount) {
        val t = i.toFloat() / sliceCount
        val worldZ = (t * t) * drawDistMeters
        val distAtSlice = state.playerDistance + worldZ
        val segCurve = RoadRashEngine.curveAt(distAtSlice, state.stage.level)
        accumCurve += segCurve * 0.017f
        val segHill = RoadRashEngine.hillAt(distAtSlice, state.stage.level) -
            RoadRashEngine.hillAt(state.playerDistance, state.stage.level)

        val persp = 1f - t * 0.875f
        val roadHalfW = w * 0.54f * persp
        val y = horizonY + (h - horizonY) * (1f - t * t * 0.945f) - segHill * h * 0.055f * (1f - persp)
        val cx = w * 0.5f - (playerXOffset * roadHalfW * 0.82f) + (accumCurve * w * 0.38f * t) + shakeX

        val stripeIdx = (distAtSlice / 6.2f).toInt()
        slices += ProjectedSlice(
            y = y.coerceIn(horizonY - 12f, h + 16f),
            centerX = cx,
            halfWidth = roadHalfW,
            scale = persp,
            stripeIndex = stripeIdx
        )
    }

    // Draw road polygons far-to-near
    val depthItems = ArrayList<DepthRenderItem>(48)
    for (i in sliceCount downTo 1) {
        val far = slices[i]
        val near = slices[i - 1]
        val isAlt = (far.stripeIndex % 2) == 0

        // Grass/Terrain band
        val grass = scratch.grassQuad
        grass.reset()
        grass.moveTo(0f, far.y - 1f)
        grass.lineTo(w, far.y - 1f)
        grass.lineTo(w, near.y + 1f)
        grass.lineTo(0f, near.y + 1f)
        grass.close()
        drawPath(grass, if (isAlt) pal.grassLight else pal.grassDark)

        // Gravel shoulder
        val farShoulder = far.halfWidth * 1.24f
        val nearShoulder = near.halfWidth * 1.24f
        val shoulder = scratch.rumbleQuad
        shoulder.reset()
        shoulder.moveTo(far.centerX - farShoulder, far.y)
        shoulder.lineTo(far.centerX + farShoulder, far.y)
        shoulder.lineTo(near.centerX + nearShoulder, near.y)
        shoulder.lineTo(near.centerX - nearShoulder, near.y)
        shoulder.close()
        drawPath(shoulder, pal.shoulderColor.copy(alpha = if (isAlt) 0.55f else 0.42f))

        // Rumble curbs
        val farRumble = far.halfWidth * 1.11f
        val nearRumble = near.halfWidth * 1.11f
        val rumble = scratch.rumbleQuad
        rumble.reset()
        rumble.moveTo(far.centerX - farRumble, far.y)
        rumble.lineTo(far.centerX + farRumble, far.y)
        rumble.lineTo(near.centerX + nearRumble, near.y)
        rumble.lineTo(near.centerX - nearRumble, near.y)
        rumble.close()
        drawPath(rumble, if (isAlt) pal.rumbleLight else pal.rumbleDark)

        // Asphalt surface
        val road = scratch.roadQuad
        road.reset()
        road.moveTo(far.centerX - far.halfWidth, far.y)
        road.lineTo(far.centerX + far.halfWidth, far.y)
        road.lineTo(near.centerX + near.halfWidth, near.y)
        road.lineTo(near.centerX - near.halfWidth, near.y)
        road.close()
        drawPath(road, if (isAlt) pal.roadLight else pal.roadDark)

        // Outer solid edge stripes
        val edgeW = (near.halfWidth * 0.022f).coerceAtLeast(1.2f)
        drawLine(
            color = Color.White.copy(alpha = 0.65f),
            start = Offset(far.centerX - far.halfWidth * 0.96f, far.y),
            end = Offset(near.centerX - near.halfWidth * 0.96f, near.y),
            strokeWidth = edgeW
        )
        drawLine(
            color = Color.White.copy(alpha = 0.65f),
            start = Offset(far.centerX + far.halfWidth * 0.96f, far.y),
            end = Offset(near.centerX + near.halfWidth * 0.96f, near.y),
            strokeWidth = edgeW
        )

        // Classic Road Rash dashed yellow center line + side lane dividers
        if (isAlt) {
            val centerLineW = (near.halfWidth * 0.032f).coerceAtLeast(1.6f)
            drawLine(
                color = Color(0xFFFFD54F).copy(alpha = 0.9f),
                start = Offset(far.centerX, far.y),
                end = Offset(near.centerX, near.y),
                strokeWidth = centerLineW
            )
            val sideLaneW = (near.halfWidth * 0.020f).coerceAtLeast(1.1f)
            for (laneFactor in listOf(-0.48f, 0.48f)) {
                drawLine(
                    color = Color.White.copy(alpha = 0.72f),
                    start = Offset(far.centerX + far.halfWidth * laneFactor, far.y),
                    end = Offset(near.centerX + near.halfWidth * laneFactor, near.y),
                    strokeWidth = sideLaneW
                )
            }
        }

        // Roadside trees / signs / highway pylons
        if (i % 5 == 0) {
            val depth = i * segmentMeters
            val leftX = near.centerX - near.halfWidth * 1.38f
            val rightX = near.centerX + near.halfWidth * 1.38f
            val yGround = near.y
            val sScale = near.scale
            val showSign = (far.stripeIndex / 5) % 4 == 0
            depthItems += DepthRenderItem(-depth) {
                drawRoadsideScenery(pal, state.stage.theme, leftX, yGround, sScale, isLeft = true, showSign = showSign)
                drawRoadsideScenery(pal, state.stage.theme, rightX, yGround, sScale, isLeft = false, showSign = false)
            }
        }
    }

    // Finish Line Gate
    val distToGoal = state.stage.trackLengthMeters - state.playerDistance
    if (distToGoal in 2f..drawDistMeters) {
        val slice = interpolateSlice(slices, distToGoal, drawDistMeters)
        if (slice != null) {
            depthItems += DepthRenderItem(-distToGoal) {
                drawCheckeredFinishGate(slice)
            }
        }
    }

    // 4. Collect depth-sorted props & rival bikes
    for (prop in state.props) {
        if (prop.collected) continue
        val dz = prop.distanceMeters - state.playerDistance
        if (dz !in 1.5f..drawDistMeters) continue
        val slice = interpolateSlice(slices, dz, drawDistMeters) ?: continue
        val sx = slice.centerX + prop.laneX * slice.halfWidth
        depthItems += DepthRenderItem(-dz) {
            drawProjectedProp(prop, sx, slice.y, slice.scale, clockSec)
        }
    }

    var closestRival: RoadRacer? = null
    var closestRivalAbsDz = 999f
    for (rival in state.rivals) {
        val dz = rival.distanceMeters - state.playerDistance
        if (abs(dz) < closestRivalAbsDz && rival.crashTimer <= 0f) {
            closestRivalAbsDz = abs(dz)
            closestRival = rival
        }
        if (dz !in 1.2f..drawDistMeters) continue
        val slice = interpolateSlice(slices, dz, drawDistMeters) ?: continue
        val sx = slice.centerX + rival.laneX * slice.halfWidth
        depthItems += DepthRenderItem(-dz) {
            drawRivalMotorcycleWithRider(
                rival = rival,
                x = sx,
                y = slice.y,
                scale = slice.scale,
                clockSec = clockSec,
                scratch = scratch
            )
        }
    }

    // Render all 2.5D world items far-to-near
    depthItems.sortBy { it.sortKey }
    for (item in depthItems) {
        item.drawBlock(this)
    }

    // 5. Player Superbike + Rider (Foreground Chase View above Cockpit Dash)
    val playerBikeScale = (w / 390f).coerceIn(0.82f, 1.48f)
    val playerBaseY = h * 0.815f + shakeY * 0.4f
    drawPlayerMotorcycleWithRider(
        state = state,
        centerX = w * 0.5f + shakeX * 0.45f,
        baseY = playerBaseY,
        bikeScale = playerBikeScale,
        clockSec = clockSec,
        scratch = scratch
    )

    // 6. High-Speed / Nitro Wind Streaks
    if (state.isNitroActive || state.playerSpeedMps > 54f) {
        val intensity = if (state.isNitroActive) 0.58f else 0.24f
        for (k in 0 until 12) {
            val side = if (k % 2 == 0) -1f else 1f
            val phase = (clockSec * 4.6f + k * 0.21f) % 1f
            val startX = w * 0.5f + side * w * (0.19f + (k % 4) * 0.08f)
            val startY = horizonY + phase * (h - horizonY) * 0.44f
            val endX = startX + side * w * 0.14f
            val endY = startY + h * 0.17f
            drawLine(
                color = if (state.isNitroActive) Color(0xFF00E5FF).copy(alpha = intensity) else Color.White.copy(alpha = intensity),
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = 2.8f,
                cap = StrokeCap.Round
            )
        }
    }

    // 7. Classic Road Rash Twin-Dial Cockpit Dash at Bottom of Screen
    drawRoadRashCockpitDash(
        state = state,
        closestRival = if (closestRivalAbsDz < 28f) closestRival else null,
        w = w,
        h = h,
        clockSec = clockSec,
        scratch = scratch
    )

    // 8. Floating Combat / Near-Miss Popups
    if (state.popups.isNotEmpty()) {
        val nc = drawContext.canvas.nativeCanvas
        scratch.popupPaint.textSize = (w * 0.056f).coerceIn(24f, 48f)
        for ((idx, popup) in state.popups.withIndex()) {
            val t = (popup.age / popup.duration).coerceIn(0f, 1f)
            val alpha = ((1f - t * 0.85f) * 255).toInt().coerceIn(0, 255)
            val px = w * 0.5f
            val py = h * 0.48f - t * h * 0.11f - idx * 32f
            scratch.popupPaint.color = android.graphics.Color.argb(alpha, 12, 8, 26)
            nc.drawText(popup.text, px + 3f, py + 3f, scratch.popupPaint)
            scratch.popupPaint.color = Color(popup.colorArgb).copy(alpha = alpha / 255f).toArgb()
            nc.drawText(popup.text, px, py, scratch.popupPaint)
        }
    }
}

private fun DrawScope.drawPlayerMotorcycleWithRider(
    state: RoadRashWorldState,
    centerX: Float,
    baseY: Float,
    bikeScale: Float,
    clockSec: Float,
    scratch: RoadRashRenderScratch
) {
    val s = bikeScale
    val engineVibe = if (state.crashTimer > 0f) {
        sin(clockSec * 24f) * 14f * s
    } else {
        sin(clockSec * (18f + state.playerSpeedMps * 0.25f)) * 2.2f * s
    }
    val cy = baseY + engineVibe - state.wheelieAmount * 18f * s
    val tiltDeg = if (state.crashTimer > 0f) {
        sin(clockSec * 16f) * 46f
    } else {
        state.playerLean * 25f
    }

    drawDetailedMotorcycleWithRider(
        x = centerX,
        y = cy,
        groundY = baseY,
        scale = s,
        leanDeg = tiltDeg,
        wheelSpinPhase = state.playerDistance,
        bikeColor = Color(0xFFFF2E63),
        jacketColor = Color(0xFF1A1F2B),
        accentColor = Color(0xFFFFD54F),
        helmetColor = Color(0xFFFF2E63),
        isNitroActive = state.isNitroActive,
        wheelieAmount = state.wheelieAmount,
        isCrashed = state.crashTimer > 0f,
        attackSide = state.attackSide,
        attackStyle = state.attackStyle,
        attackProgress = if (state.attackTimer > 0f) 1f - (state.attackTimer / 0.30f).coerceIn(0f, 1f) else 0f,
        clockSec = clockSec,
        scratch = scratch
    )
}

private fun DrawScope.drawRivalMotorcycleWithRider(
    rival: RoadRacer,
    x: Float,
    y: Float,
    scale: Float,
    clockSec: Float,
    scratch: RoadRashRenderScratch
) {
    val s = scale.coerceAtLeast(0.14f)
    val mainColor = if (rival.hitFlashTimer > 0f) Color.White else Color(rival.suitColorArgb)
    val tilt = if (rival.crashTimer > 0f) {
        sin(clockSec * 20f) * 58f
    } else {
        ((rival.targetLaneX - rival.laneX) * 32f).coerceIn(-22f, 22f)
    }

    drawDetailedMotorcycleWithRider(
        x = x,
        y = y,
        groundY = y,
        scale = s * 0.80f,
        leanDeg = tilt,
        wheelSpinPhase = rival.distanceMeters,
        bikeColor = mainColor,
        jacketColor = Color(0xFF1E222D),
        accentColor = mainColor,
        helmetColor = mainColor,
        isNitroActive = rival.speedMps > 62f && rival.crashTimer <= 0f,
        wheelieAmount = 0f,
        isCrashed = rival.crashTimer > 0f,
        attackSide = RoadAttackSide.NONE,
        attackStyle = RoadAttackStyle.PUNCH,
        attackProgress = 0f,
        clockSec = clockSec,
        scratch = scratch
    )

    // Rival Name & HP Bar above nearby rivals (just like Road Rash)
    if (scale > 0.28f && rival.crashTimer <= 0f) {
        val tagW = (62f * s).coerceAtLeast(36f)
        val tagY = y - 122f * s
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.68f),
            topLeft = Offset(x - tagW * 0.56f, tagY - 14f * s),
            size = Size(tagW * 1.12f, 22f * s),
            cornerRadius = CornerRadius(6f * s)
        )
        val nc = drawContext.canvas.nativeCanvas
        scratch.hudPaint.textSize = (13f * s).coerceIn(13f, 28f)
        scratch.hudPaint.color = android.graphics.Color.WHITE
        nc.drawText(rival.name.uppercase(), x, tagY - 1f * s, scratch.hudPaint)

        val hpFrac = (rival.hp / 100f).coerceIn(0f, 1f)
        drawRect(
            color = Color(0xFF374151),
            topLeft = Offset(x - tagW * 0.45f, tagY + 2f * s),
            size = Size(tagW * 0.9f, (4.5f * s).coerceAtLeast(3f))
        )
        drawRect(
            color = if (hpFrac > 0.45f) Color(0xFF4ADE80) else Color(0xFFFF5252),
            topLeft = Offset(x - tagW * 0.45f, tagY + 2f * s),
            size = Size(tagW * 0.9f * hpFrac, (4.5f * s).coerceAtLeast(3f))
        )
    }
}

/**
 * Detailed articulated 2.5D Superbike + Leather-Clad Rider rendered from rear chase angle.
 * Includes rear tire tread, twin chrome exhausts, sculpted fairing, windscreen, handlebars,
 * mirrors, crouched torso with racing stripes, bent knees on tank, boots on pegs, helmet visor,
 * and dynamic Punch / Side-Kick combat limbs.
 */
private fun DrawScope.drawDetailedMotorcycleWithRider(
    x: Float,
    y: Float,
    groundY: Float,
    scale: Float,
    leanDeg: Float,
    wheelSpinPhase: Float,
    bikeColor: Color,
    jacketColor: Color,
    accentColor: Color,
    helmetColor: Color,
    isNitroActive: Boolean,
    wheelieAmount: Float,
    isCrashed: Boolean,
    attackSide: RoadAttackSide,
    attackStyle: RoadAttackStyle,
    attackProgress: Float,
    clockSec: Float,
    scratch: RoadRashRenderScratch
) {
    val s = scale
    val counterHeadShift = -leanDeg * 0.14f * s

    // Ground Contact Shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.45f),
        topLeft = Offset(x - 42f * s, groundY - 7f * s),
        size = Size(84f * s, 20f * s)
    )

    rotate(degrees = leanDeg, pivot = Offset(x, groundY)) {
        // 1. Nitro Twin Exhaust Afterburner Flames
        if (isNitroActive && !isCrashed) {
            val flicker = 0.82f + 0.34f * sin(clockSec * 50f)
            for (side in listOf(-1f, 1f)) {
                drawCircle(
                    color = Color(0xFF00E5FF).copy(alpha = 0.7f),
                    radius = 15f * s * flicker,
                    center = Offset(x + side * 21f * s, y - 14f * s)
                )
                drawCircle(
                    color = Color(0xFFFFD54F).copy(alpha = 0.9f),
                    radius = 8.5f * s * flicker,
                    center = Offset(x + side * 21f * s, y - 14f * s)
                )
            }
        }

        // 2. Front Wheel / Fork & Upper Nose Fairing peeking during leans or wheelies
        val frontLift = wheelieAmount * 14f * s
        val frontSteerX = x + leanDeg * 0.25f * s
        drawRoundRect(
            color = Color(0xFF0F172A),
            topLeft = Offset(frontSteerX - 8f * s, y - 82f * s - frontLift),
            size = Size(16f * s, 28f * s),
            cornerRadius = CornerRadius(6f * s)
        )
        // Wide Sports Bike Upper Fairing & Dark Bubble Windscreen
        val nose = scratch.bikePath
        nose.reset()
        nose.moveTo(x - 28f * s, y - 62f * s - frontLift)
        nose.lineTo(x - 16f * s, y - 92f * s - frontLift)
        nose.lineTo(x + 16f * s, y - 92f * s - frontLift)
        nose.lineTo(x + 28f * s, y - 62f * s - frontLift)
        nose.close()
        drawPath(nose, color = bikeColor)
        drawRoundRect(
            color = Color(0xFF0B1120),
            topLeft = Offset(x - 13f * s, y - 96f * s - frontLift),
            size = Size(26f * s, 16f * s),
            cornerRadius = CornerRadius(8f * s)
        )
        // Specular glare on windscreen
        drawLine(
            color = Color.White.copy(alpha = 0.5f),
            start = Offset(x - 8f * s, y - 92f * s - frontLift),
            end = Offset(x + 2f * s, y - 83f * s - frontLift),
            strokeWidth = (2.2f * s).coerceAtLeast(1f),
            cap = StrokeCap.Round
        )

        // Side Rearview Mirrors on Stalks
        for (side in listOf(-1f, 1f)) {
            drawLine(
                color = Color(0xFF94A3B8),
                start = Offset(x + side * 16f * s, y - 86f * s - frontLift),
                end = Offset(x + side * 34f * s, y - 96f * s - frontLift),
                strokeWidth = (2.6f * s).coerceAtLeast(1f)
            )
            drawRoundRect(
                color = Color(0xFF1E293B),
                topLeft = Offset(x + side * 34f * s - 6f * s, y - 101f * s - frontLift),
                size = Size(12f * s, 8f * s),
                cornerRadius = CornerRadius(3f * s)
            )
        }

        // Clip-on Handlebars & Levers
        drawLine(
            color = Color(0xFFCBD5E1),
            start = Offset(x - 36f * s, y - 76f * s - frontLift),
            end = Offset(x + 36f * s, y - 76f * s - frontLift),
            strokeWidth = (5f * s).coerceAtLeast(2f),
            cap = StrokeCap.Round
        )
        for (side in listOf(-1f, 1f)) {
            drawRoundRect(
                color = Color(0xFF111827),
                topLeft = Offset(x + side * 30f * s - 8f * s, y - 80f * s - frontLift),
                size = Size(16f * s, 8f * s),
                cornerRadius = CornerRadius(3f * s)
            )
        }

        // 3. Twin Chrome Exhaust Pipes (Left & Right)
        for (side in listOf(-1f, 1f)) {
            drawRoundRect(
                color = Color(0xFF94A3B8),
                topLeft = Offset(x + side * 20f * s - 5.5f * s, y - 34f * s),
                size = Size(11f * s, 26f * s),
                cornerRadius = CornerRadius(5f * s)
            )
            drawCircle(
                color = Color(0xFF0F172A),
                radius = 3.5f * s,
                center = Offset(x + side * 20f * s, y - 12f * s)
            )
        }

        // 4. Fat Rear Slick Tire + Spinning Tread + Swingarm
        drawRoundRect(
            color = Color(0xFF111318),
            topLeft = Offset(x - 14f * s, y - 44f * s),
            size = Size(28f * s, 46f * s),
            cornerRadius = CornerRadius(12f * s)
        )
        // Animated spinning tread bars on tire
        val treadOffset = ((wheelSpinPhase * 2.2f) % 1f)
        for (tIdx in 0..2) {
            val ty = y - 38f * s + ((tIdx * 0.33f + treadOffset) % 1f) * 34f * s
            drawLine(
                color = Color(0xFF334155),
                start = Offset(x - 8f * s, ty),
                end = Offset(x + 8f * s, ty),
                strokeWidth = (2.6f * s).coerceAtLeast(1f)
            )
        }
        // Rear mudguard & License plate
        drawRect(
            color = Color(0xFF1E293B),
            topLeft = Offset(x - 9f * s, y - 42f * s),
            size = Size(18f * s, 12f * s)
        )
        drawRect(
            color = Color(0xFFF8FAFC),
            topLeft = Offset(x - 7f * s, y - 40f * s),
            size = Size(14f * s, 8f * s)
        )

        // 5. Sculpted Tail Fairing & Twin Glowing Taillights
        val tail = scratch.bikePath
        tail.reset()
        tail.moveTo(x - 27f * s, y - 46f * s)
        tail.lineTo(x - 20f * s, y - 70f * s)
        tail.lineTo(x + 20f * s, y - 70f * s)
        tail.lineTo(x + 27f * s, y - 46f * s)
        tail.lineTo(x + 12f * s, y - 38f * s)
        tail.lineTo(x - 12f * s, y - 38f * s)
        tail.close()
        drawPath(tail, color = bikeColor)

        // Dark leather saddle
        drawRoundRect(
            color = Color(0xFF18181B),
            topLeft = Offset(x - 15f * s, y - 68f * s),
            size = Size(30f * s, 16f * s),
            cornerRadius = CornerRadius(6f * s)
        )
        // Glowing twin taillights
        drawRoundRect(
            color = Color(0xFFFF1744),
            topLeft = Offset(x - 21f * s, y - 53f * s),
            size = Size(13f * s, 7f * s),
            cornerRadius = CornerRadius(3f * s)
        )
        drawRoundRect(
            color = Color(0xFFFF1744),
            topLeft = Offset(x + 8f * s, y - 53f * s),
            size = Size(13f * s, 7f * s),
            cornerRadius = CornerRadius(3f * s)
        )

        // 6. Rider Legs, Bent Knees & Racing Boots (with Side-Kick animation!)
        for (side in listOf(-1f, 1f)) {
            val isKickingThisSide = attackStyle == RoadAttackStyle.KICK &&
                ((side < 0f && attackSide == RoadAttackSide.LEFT) || (side > 0f && attackSide == RoadAttackSide.RIGHT))

            if (isKickingThisSide && attackProgress > 0f) {
                val ext = sin(attackProgress * PI).toFloat()
                val hip = Offset(x + side * 14f * s, y - 62f * s)
                val knee = Offset(x + side * (28f + 16f * ext) * s, y - 58f * s)
                val boot = Offset(x + side * (42f + 46f * ext) * s, y - 54f * s)
                drawLine(Color(0xFF111827), hip, knee, strokeWidth = (12f * s).coerceAtLeast(3f), cap = StrokeCap.Round)
                drawLine(Color(0xFF1F2937), knee, boot, strokeWidth = (10f * s).coerceAtLeast(2.5f), cap = StrokeCap.Round)
                drawCircle(accentColor, radius = 9f * s, center = boot)
                // Boot sole & Road Rash kick swoosh
                drawArc(
                    color = Color.White.copy(alpha = 0.8f),
                    startAngle = if (side < 0f) 135f else -45f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(boot.x - 20f * s, boot.y - 20f * s),
                    size = Size(40f * s, 40f * s),
                    style = Stroke(width = (4f * s).coerceAtLeast(1.5f))
                )
            } else {
                // Thigh + Knee hugging tank + Boot planted on footpeg
                val hip = Offset(x + side * 14f * s, y - 62f * s)
                val knee = Offset(x + side * 24f * s, y - 56f * s)
                val boot = Offset(x + side * 21f * s, y - 34f * s)
                drawLine(Color(0xFF0F172A), hip, knee, strokeWidth = (12f * s).coerceAtLeast(3f), cap = StrokeCap.Round)
                drawLine(Color(0xFF1E293B), knee, boot, strokeWidth = (9.5f * s).coerceAtLeast(2.5f), cap = StrokeCap.Round)
                drawRoundRect(
                    color = Color(0xFF334155),
                    topLeft = Offset(boot.x - 6f * s, boot.y - 4f * s),
                    size = Size(12f * s, 9f * s),
                    cornerRadius = CornerRadius(3f * s)
                )
            }
        }

        // 7. Rider Crouched Leather Jacket Torso + Spine Armor + Fluttering Scarf/Collar
        val torso = scratch.riderPath
        torso.reset()
        torso.moveTo(x - 16f * s, y - 62f * s)
        torso.lineTo(x - 24f * s, y - 102f * s)
        torso.lineTo(x + 24f * s, y - 102f * s)
        torso.lineTo(x + 16f * s, y - 62f * s)
        torso.close()
        drawPath(torso, color = jacketColor)

        // Racing stripes down the jacket back
        drawRect(
            color = accentColor,
            topLeft = Offset(x - 4.5f * s, y - 100f * s),
            size = Size(9f * s, 34f * s)
        )
        // Shoulder pads
        drawCircle(jacketColor, 9.5f * s, Offset(x - 22f * s, y - 97f * s))
        drawCircle(jacketColor, 9.5f * s, Offset(x + 22f * s, y - 97f * s))
        drawCircle(accentColor, 4.5f * s, Offset(x - 22f * s, y - 97f * s))
        drawCircle(accentColor, 4.5f * s, Offset(x + 22f * s, y - 97f * s))

        // Fluttering neck scarf tail in the slipstream
        val scarfWave = sin(clockSec * 22f) * 6f * s
        drawLine(
            color = accentColor,
            start = Offset(x + 4f * s, y - 106f * s),
            end = Offset(x + 18f * s + scarfWave, y - 96f * s + abs(scarfWave) * 0.4f),
            strokeWidth = (4.5f * s).coerceAtLeast(1.5f),
            cap = StrokeCap.Round
        )

        // 8. Rider Arms gripping Handlebars (or Punching outward!)
        for (side in listOf(-1f, 1f)) {
            val isPunchingThisSide = attackStyle == RoadAttackStyle.PUNCH &&
                ((side < 0f && attackSide == RoadAttackSide.LEFT) || (side > 0f && attackSide == RoadAttackSide.RIGHT))

            val shoulder = Offset(x + side * 22f * s, y - 96f * s)
            if (isPunchingThisSide && attackProgress > 0f) {
                val ext = sin(attackProgress * PI).toFloat()
                val elbow = Offset(x + side * (32f + 14f * ext) * s, y - 92f * s)
                val fist = Offset(x + side * (42f + 44f * ext) * s, y - 88f * s)
                drawLine(jacketColor, shoulder, elbow, strokeWidth = (10f * s).coerceAtLeast(2.5f), cap = StrokeCap.Round)
                drawLine(accentColor, elbow, fist, strokeWidth = (9f * s).coerceAtLeast(2.5f), cap = StrokeCap.Round)
                drawCircle(Color(0xFFFF5252), radius = 10f * s, center = fist)
                drawArc(
                    color = Color.White.copy(alpha = 0.8f),
                    startAngle = if (side < 0f) 130f else -50f,
                    sweepAngle = 95f,
                    useCenter = false,
                    topLeft = Offset(fist.x - 20f * s, fist.y - 20f * s),
                    size = Size(40f * s, 40f * s),
                    style = Stroke(width = (4f * s).coerceAtLeast(1.5f))
                )
            } else {
                val elbow = Offset(x + side * 29f * s, y - 86f * s)
                val grip = Offset(x + side * 31f * s, y - 76f * s - frontLift)
                drawLine(jacketColor, shoulder, elbow, strokeWidth = (9.5f * s).coerceAtLeast(2.5f), cap = StrokeCap.Round)
                drawLine(Color(0xFF334155), elbow, grip, strokeWidth = (8f * s).coerceAtLeast(2f), cap = StrokeCap.Round)
                // Racing gauntlet glove on handlebar
                drawCircle(accentColor, radius = 5.5f * s, center = grip)
            }
        }

        // 9. Aerodynamic Full-Face Racing Helmet
        val hx = x + counterHeadShift
        val hy = y - 116f * s
        drawCircle(helmetColor, radius = 17.5f * s, center = Offset(hx, hy))
        // Helmet center racing stripe
        drawRect(
            color = accentColor,
            topLeft = Offset(hx - 3f * s, hy - 17f * s),
            size = Size(6f * s, 14f * s)
        )
        // Dark tinted visor band across front-upper curve
        drawRoundRect(
            color = Color(0xFF090D16),
            topLeft = Offset(hx - 12f * s, hy - 7f * s),
            size = Size(24f * s, 10f * s),
            cornerRadius = CornerRadius(5f * s)
        )
        // Visor glossy reflection arc
        drawArc(
            color = Color.White.copy(alpha = 0.78f),
            startAngle = 212f,
            sweepAngle = 72f,
            useCenter = false,
            topLeft = Offset(hx - 13f * s, hy - 13f * s),
            size = Size(26f * s, 26f * s),
            style = Stroke(width = (2.6f * s).coerceAtLeast(1f))
        )

        // Crash sparks around wrecked bike
        if (isCrashed) {
            for (sp in 0 until 6) {
                val ang = clockSec * 14f + sp * 1.05f
                val rad = (18f + (sp % 3) * 14f) * s
                drawCircle(
                    color = if (sp % 2 == 0) Color(0xFFFFD54F) else Color(0xFFFF5722),
                    radius = (4.5f * s).coerceAtLeast(1.5f),
                    center = Offset(x + cos(ang) * rad, y - 40f * s + sin(ang) * rad * 0.6f)
                )
            }
        }
    }
}

private fun DrawScope.drawRoadRashCockpitDash(
    state: RoadRashWorldState,
    closestRival: RoadRacer?,
    w: Float,
    h: Float,
    clockSec: Float,
    scratch: RoadRashRenderScratch
) {
    val dashTop = h * 0.845f
    val dashH = h - dashTop
    if (dashH < 36f) return

    // Metallic retro cockpit bezel
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF10131C).copy(alpha = 0.90f), Color(0xFF06080E).copy(alpha = 0.96f)),
            startY = dashTop,
            endY = h
        ),
        topLeft = Offset(0f, dashTop),
        size = Size(w, dashH)
    )
    drawLine(
        color = Color(0xFF334155),
        start = Offset(0f, dashTop),
        end = Offset(w, dashTop),
        strokeWidth = 2.5f
    )

    val dialRadius = (dashH * 0.41f).coerceIn(20f, 38f)
    val dialCenterY = dashTop + dashH * 0.54f
    val speedDialX = w * 0.14f
    val rpmDialX = w * 0.34f

    val speedKmh = (state.playerSpeedMps * 3.6f).coerceIn(0f, 290f)
    val speedFrac = (speedKmh / 290f).coerceIn(0f, 1f)
    val rpmFrac = ((speedKmh % 62f) / 62f * 0.52f + speedFrac * 0.48f + if (state.isNitroActive) 0.14f else 0f)
        .coerceIn(0.10f, 1f)

    // Left Dial: Speedometer
    drawAnalogGauge(
        center = Offset(speedDialX, dialCenterY),
        radius = dialRadius,
        fraction = speedFrac,
        accentColor = Color(0xFF00E5FF),
        needleColor = Color(0xFFFFD54F),
        label = "${speedKmh.roundToInt()}",
        unit = "KM/H",
        scratch = scratch
    )

    // Center-Left Dial: Tachometer (RPM)
    drawAnalogGauge(
        center = Offset(rpmDialX, dialCenterY),
        radius = dialRadius,
        fraction = rpmFrac,
        accentColor = Color(0xFFFF3D71),
        needleColor = Color(0xFFFF5252),
        label = "${(rpmFrac * 12).roundToInt()}K",
        unit = "RPM",
        scratch = scratch
    )

    // Center-Right Info Panel: Rival Proximity Bar (Classic Road Rash!) + Player Bike/Nitro
    val panelX = w * 0.48f
    val panelW = w * 0.48f
    val nc = drawContext.canvas.nativeCanvas
    scratch.leftLabelPaint.textSize = (dashH * 0.18f).coerceIn(14f, 22f)

    if (closestRival != null) {
        scratch.leftLabelPaint.color = android.graphics.Color.rgb(255, 213, 79)
        nc.drawText("RIVAL: ${closestRival.name.uppercase()}", panelX, dashTop + dashH * 0.28f, scratch.leftLabelPaint)
        val rFrac = (closestRival.hp / 100f).coerceIn(0f, 1f)
        drawRoundRect(
            color = Color(0xFF1F2937),
            topLeft = Offset(panelX, dashTop + dashH * 0.34f),
            size = Size(panelW, dashH * 0.14f),
            cornerRadius = CornerRadius(4f)
        )
        drawRoundRect(
            color = Color(closestRival.suitColorArgb),
            topLeft = Offset(panelX, dashTop + dashH * 0.34f),
            size = Size(panelW * rFrac, dashH * 0.14f),
            cornerRadius = CornerRadius(4f)
        )
    } else {
        scratch.leftLabelPaint.color = android.graphics.Color.rgb(148, 163, 184)
        val statusMsg = if (state.rank == 1) "PACK LEADER! KEEP PUSHING" else "POS #${state.rank} · CHASING PACK"
        nc.drawText(statusMsg, panelX, dashTop + dashH * 0.34f, scratch.leftLabelPaint)
    }

    // Bottom split bars inside Dash: Bike Armor + Nitro Boost
    val barW = panelW * 0.47f
    val barY = dashTop + dashH * 0.72f
    val barH = dashH * 0.14f
    scratch.leftLabelPaint.textSize = (dashH * 0.15f).coerceIn(12f, 18f)

    // Bike HP
    scratch.leftLabelPaint.color = android.graphics.Color.rgb(74, 222, 128)
    nc.drawText("BIKE", panelX, barY - 4f, scratch.leftLabelPaint)
    drawRoundRect(Color(0xFF1E293B), Offset(panelX, barY), Size(barW, barH), CornerRadius(4f))
    drawRoundRect(
        color = if (state.playerHp < 30f) Color(0xFFFF5252) else Color(0xFF4ADE80),
        topLeft = Offset(panelX, barY),
        size = Size(barW * (state.playerHp / 100f).coerceIn(0f, 1f), barH),
        cornerRadius = CornerRadius(4f)
    )

    // Nitro
    val nitroX = panelX + panelW * 0.53f
    val nitroColor = if (state.isNitroActive) Color(0xFFFFD54F) else Color(0xFF00E5FF)
    scratch.leftLabelPaint.color = nitroColor.toArgb()
    nc.drawText("NITRO", nitroX, barY - 4f, scratch.leftLabelPaint)
    drawRoundRect(Color(0xFF1E293B), Offset(nitroX, barY), Size(barW, barH), CornerRadius(4f))
    drawRoundRect(
        color = nitroColor,
        topLeft = Offset(nitroX, barY),
        size = Size(barW * (state.playerNitro / 100f).coerceIn(0f, 1f), barH),
        cornerRadius = CornerRadius(4f)
    )
}

private fun DrawScope.drawAnalogGauge(
    center: Offset,
    radius: Float,
    fraction: Float,
    accentColor: Color,
    needleColor: Color,
    label: String,
    unit: String,
    scratch: RoadRashRenderScratch
) {
    drawCircle(Color(0xFF0F172A), radius, center)
    drawCircle(Color(0xFF475569), radius, center, style = Stroke(width = 2.2f))

    // Sweep arc from 135 deg to 405 deg (270 deg span)
    drawArc(
        color = accentColor.copy(alpha = 0.25f),
        startAngle = 135f,
        sweepAngle = 270f,
        useCenter = false,
        topLeft = Offset(center.x - radius * 0.8f, center.y - radius * 0.8f),
        size = Size(radius * 1.6f, radius * 1.6f),
        style = Stroke(width = radius * 0.14f, cap = StrokeCap.Round)
    )
    drawArc(
        color = accentColor,
        startAngle = 135f,
        sweepAngle = 270f * fraction.coerceIn(0f, 1f),
        useCenter = false,
        topLeft = Offset(center.x - radius * 0.8f, center.y - radius * 0.8f),
        size = Size(radius * 1.6f, radius * 1.6f),
        style = Stroke(width = radius * 0.14f, cap = StrokeCap.Round)
    )

    // Sweeping Needle
    val angleRad = ((135f + 270f * fraction.coerceIn(0f, 1f)) * PI / 180.0)
    val tip = Offset(
        center.x + (cos(angleRad) * radius * 0.72f).toFloat(),
        center.y + (sin(angleRad) * radius * 0.72f).toFloat()
    )
    drawLine(needleColor, center, tip, strokeWidth = 2.6f, cap = StrokeCap.Round)
    drawCircle(Color.White, radius * 0.12f, center)

    val nc = drawContext.canvas.nativeCanvas
    scratch.hudPaint.textSize = (radius * 0.44f).coerceIn(11f, 20f)
    scratch.hudPaint.color = android.graphics.Color.WHITE
    nc.drawText(label, center.x, center.y + radius * 0.50f, scratch.hudPaint)
    scratch.hudPaint.textSize = (radius * 0.26f).coerceIn(8f, 13f)
    scratch.hudPaint.color = android.graphics.Color.rgb(148, 163, 184)
    nc.drawText(unit, center.x, center.y + radius * 0.78f, scratch.hudPaint)
}

private fun interpolateSlice(
    slices: List<ProjectedSlice>,
    dz: Float,
    maxDist: Float
): ProjectedSlice? {
    val norm = kotlin.math.sqrt((dz / maxDist).coerceIn(0f, 1f))
    val idxFloat = norm * (slices.size - 1)
    val i0 = idxFloat.toInt().coerceIn(0, slices.size - 2)
    val frac = idxFloat - i0
    val a = slices[i0]
    val b = slices[i0 + 1]
    return ProjectedSlice(
        y = a.y + (b.y - a.y) * frac,
        centerX = a.centerX + (b.centerX - a.centerX) * frac,
        halfWidth = a.halfWidth + (b.halfWidth - a.halfWidth) * frac,
        scale = a.scale + (b.scale - a.scale) * frac,
        stripeIndex = a.stripeIndex
    )
}

private fun DrawScope.drawRoadsideScenery(
    pal: ThemePalette,
    theme: RoadRashTheme,
    x: Float,
    groundY: Float,
    scale: Float,
    isLeft: Boolean,
    showSign: Boolean
) {
    val h = (122f * scale).coerceAtLeast(8f)
    if (showSign) {
        val postW = (5f * scale).coerceAtLeast(2f)
        drawRect(Color(0xFF94A3B8), Offset(x - postW * 0.5f, groundY - h * 0.85f), Size(postW, h * 0.85f))
        val signW = (44f * scale).coerceAtLeast(8f)
        val signH = (26f * scale).coerceAtLeast(5f)
        drawRoundRect(
            color = Color(0xFFFFD54F),
            topLeft = Offset(x - signW * 0.5f, groundY - h * 0.96f),
            size = Size(signW, signH),
            cornerRadius = CornerRadius(4f * scale)
        )
        drawRoundRect(
            color = Color(0xFF1E293B),
            topLeft = Offset(x - signW * 0.5f, groundY - h * 0.96f),
            size = Size(signW, signH),
            cornerRadius = CornerRadius(4f * scale),
            style = Stroke(width = (2.5f * scale).coerceAtLeast(1f))
        )
        return
    }

    when (theme) {
        RoadRashTheme.NEON_HIGHWAY -> {
            drawLine(
                color = Color(0xFF90A4AE),
                start = Offset(x, groundY),
                end = Offset(x, groundY - h * 1.15f),
                strokeWidth = (8f * scale).coerceAtLeast(2f)
            )
            val armEnd = if (isLeft) x + h * 0.35f else x - h * 0.35f
            drawLine(
                color = Color(0xFF00E5FF),
                start = Offset(x, groundY - h * 1.15f),
                end = Offset(armEnd, groundY - h * 1.08f),
                strokeWidth = (6f * scale).coerceAtLeast(2f),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = Color(0xFF80F8FF),
                radius = (11f * scale).coerceAtLeast(2.5f),
                center = Offset(armEnd, groundY - h * 1.06f)
            )
        }
        RoadRashTheme.DESERT_HEAT -> {
            val cw = (12f * scale).coerceAtLeast(3f)
            drawRoundRect(
                color = Color(0xFF2E7D32),
                topLeft = Offset(x - cw / 2f, groundY - h * 0.9f),
                size = Size(cw, h * 0.9f),
                cornerRadius = CornerRadius(cw / 2f)
            )
            drawLine(
                color = Color(0xFF388E3C),
                start = Offset(x - cw * 1.2f, groundY - h * 0.55f),
                end = Offset(x + cw * 1.2f, groundY - h * 0.55f),
                strokeWidth = cw * 0.7f,
                cap = StrokeCap.Round
            )
        }
        else -> {
            drawRect(
                color = Color(0xFF5D4037),
                topLeft = Offset(x - 6f * scale, groundY - h * 0.58f),
                size = Size((12f * scale).coerceAtLeast(2f), h * 0.58f)
            )
            drawCircle(
                color = pal.grassLight.copy(alpha = 0.96f),
                radius = (26f * scale).coerceAtLeast(4f),
                center = Offset(x, groundY - h * 0.74f)
            )
            drawCircle(
                color = pal.sunColor.copy(alpha = 0.22f),
                radius = (17f * scale).coerceAtLeast(3f),
                center = Offset(x - 6f * scale, groundY - h * 0.82f)
            )
        }
    }
}

private fun DrawScope.drawCheckeredFinishGate(slice: ProjectedSlice) {
    val gateH = (96f * slice.scale).coerceAtLeast(14f)
    val left = slice.centerX - slice.halfWidth * 1.05f
    val width = slice.halfWidth * 2.10f
    drawRect(Color.White, Offset(left, slice.y - gateH), Size((10f * slice.scale).coerceAtLeast(3f), gateH))
    drawRect(Color.White, Offset(left + width - 10f * slice.scale, slice.y - gateH), Size((10f * slice.scale).coerceAtLeast(3f), gateH))
    val bannerH = gateH * 0.26f
    val squares = 10
    val sqW = width / squares
    for (c in 0 until squares) {
        drawRect(
            color = if (c % 2 == 0) Color.Black else Color.White,
            topLeft = Offset(left + c * sqW, slice.y - gateH),
            size = Size(sqW + 1f, bannerH)
        )
    }
}

private fun DrawScope.drawProjectedProp(
    prop: RoadProp,
    x: Float,
    y: Float,
    scale: Float,
    clockSec: Float
) {
    val s = scale.coerceAtLeast(0.14f)
    when (prop.kind) {
        RoadPropKind.TRAFFIC_SEDAN -> {
            val w = 114f * s
            val h = 64f * s
            val bodyColor = when (prop.colorIndex % 4) {
                0 -> Color(0xFFEF5350)
                1 -> Color(0xFF42A5F5)
                2 -> Color(0xFFECEFF1)
                else -> Color(0xFFFFCA28)
            }
            drawOval(Color.Black.copy(alpha = 0.36f), Offset(x - w * 0.54f, y - h * 0.14f), Size(w * 1.08f, h * 0.26f))
            // Rear tires
            drawRoundRect(Color(0xFF111827), Offset(x - w * 0.45f, y - h * 0.22f), Size(w * 0.16f, h * 0.24f), CornerRadius(4f * s))
            drawRoundRect(Color(0xFF111827), Offset(x + w * 0.29f, y - h * 0.22f), Size(w * 0.16f, h * 0.24f), CornerRadius(4f * s))
            // Car body
            drawRoundRect(
                color = bodyColor,
                topLeft = Offset(x - w * 0.5f, y - h * 0.66f),
                size = Size(w, h * 0.56f),
                cornerRadius = CornerRadius(12f * s)
            )
            // Rear window & roof
            drawRoundRect(
                color = Color(0xFF1E293B),
                topLeft = Offset(x - w * 0.36f, y - h * 0.98f),
                size = Size(w * 0.72f, h * 0.42f),
                cornerRadius = CornerRadius(10f * s)
            )
            // Bumper & license plate
            drawRect(Color(0xFF263238), Offset(x - w * 0.46f, y - h * 0.24f), Size(w * 0.92f, h * 0.12f))
            drawRect(Color.White, Offset(x - w * 0.10f, y - h * 0.36f), Size(w * 0.20f, h * 0.11f))
            // Glowing taillights
            drawRoundRect(Color(0xFFFF1744), Offset(x - w * 0.42f, y - h * 0.46f), Size(w * 0.16f, h * 0.14f), CornerRadius(3f * s))
            drawRoundRect(Color(0xFFFF1744), Offset(x + w * 0.26f, y - h * 0.46f), Size(w * 0.16f, h * 0.14f), CornerRadius(3f * s))
        }
        RoadPropKind.TRAFFIC_TRUCK -> {
            val w = 136f * s
            val h = 116f * s
            drawOval(Color.Black.copy(alpha = 0.40f), Offset(x - w * 0.54f, y - h * 0.08f), Size(w * 1.08f, h * 0.18f))
            drawRoundRect(Color(0xFF111827), Offset(x - w * 0.46f, y - h * 0.16f), Size(w * 0.18f, h * 0.18f), CornerRadius(4f * s))
            drawRoundRect(Color(0xFF111827), Offset(x + w * 0.28f, y - h * 0.16f), Size(w * 0.18f, h * 0.18f), CornerRadius(4f * s))
            drawRoundRect(
                color = Color(0xFF78909C),
                topLeft = Offset(x - w * 0.5f, y - h),
                size = Size(w, h * 0.88f),
                cornerRadius = CornerRadius(8f * s)
            )
            drawRect(Color(0xFF546E7A), Offset(x - w * 0.01f, y - h * 0.94f), Size((2f * s).coerceAtLeast(1f), h * 0.78f))
            drawRect(Color(0xFFFFB300), Offset(x - w * 0.44f, y - h * 0.88f), Size(w * 0.88f, h * 0.10f))
            drawCircle(Color(0xFFFF1744), 8f * s, Offset(x - w * 0.36f, y - h * 0.22f))
            drawCircle(Color(0xFFFF1744), 8f * s, Offset(x + w * 0.36f, y - h * 0.22f))
        }
        RoadPropKind.OIL_SLICK -> {
            val ow = 84f * s
            val oh = 24f * s
            drawOval(Color(0xFF1A1423).copy(alpha = 0.88f), Offset(x - ow / 2f, y - oh * 0.6f), Size(ow, oh))
            drawOval(Color(0xFF9C27B0).copy(alpha = 0.32f), Offset(x - ow * 0.32f, y - oh * 0.45f), Size(ow * 0.64f, oh * 0.6f))
        }
        RoadPropKind.NITRO_CANISTER -> {
            val bob = sin(clockSec * 6f + prop.id) * 6f * s
            val cw = 36f * s
            val ch = 56f * s
            drawCircle(Color(0xFF00E5FF).copy(alpha = 0.26f), cw * 1.1f, Offset(x, y - ch * 0.6f + bob))
            drawRoundRect(Color(0xFF00E5FF), Offset(x - cw / 2f, y - ch + bob), Size(cw, ch), CornerRadius(10f * s))
            drawRect(Color.White, Offset(x - cw * 0.3f, y - ch * 0.72f + bob), Size(cw * 0.6f, ch * 0.2f))
        }
        RoadPropKind.BOOST_PAD -> {
            val pw = 96f * s
            val ph = 26f * s
            drawRoundRect(Color(0xFF00E676).copy(alpha = 0.82f), Offset(x - pw / 2f, y - ph * 0.7f), Size(pw, ph), CornerRadius(6f * s))
        }
        RoadPropKind.GOLD_COIN -> {
            val bob = sin(clockSec * 7f + prop.id) * 5f * s
            val r = 22f * s
            drawCircle(Color(0xFFFFD54F).copy(alpha = 0.25f), r * 1.35f, Offset(x, y - r * 1.2f + bob))
            drawCircle(Color(0xFFFFD54F), r, Offset(x, y - r * 1.2f + bob))
            drawCircle(Color(0xFFFFF59D), r * 0.55f, Offset(x, y - r * 1.2f + bob))
        }
    }
}
