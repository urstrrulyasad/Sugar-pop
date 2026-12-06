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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.example.game.RoadAttackSide
import com.example.game.RoadProp
import com.example.game.RoadPropKind
import com.example.game.RoadRacer
import com.example.game.RoadRashEngine
import com.example.game.RoadRashTheme
import com.example.game.RoadRashWorldState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class RoadRashRenderScratch {
    val roadQuad = Path()
    val grassQuad = Path()
    val rumbleQuad = Path()
    val mountainPath = Path()
    val popupPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
}

private data class ThemePalette(
    val skyTop: Color,
    val skyBottom: Color,
    val sunColor: Color,
    val mountainColor: Color,
    val grassLight: Color,
    val grassDark: Color,
    val roadLight: Color,
    val roadDark: Color,
    val rumbleLight: Color,
    val rumbleDark: Color
)

private fun paletteFor(theme: RoadRashTheme): ThemePalette = when (theme) {
    RoadRashTheme.SUNSET_COAST -> ThemePalette(
        skyTop = Color(0xFF1B1042),
        skyBottom = Color(0xFFFF6F61),
        sunColor = Color(0xFFFFD54F),
        mountainColor = Color(0xFF3E1F5C),
        grassLight = Color(0xFF2E7D32),
        grassDark = Color(0xFF1B5E20),
        roadLight = Color(0xFF424656),
        roadDark = Color(0xFF343846),
        rumbleLight = Color(0xFFFF5252),
        rumbleDark = Color(0xFFF5F5F5)
    )
    RoadRashTheme.REDWOOD_CANYON -> ThemePalette(
        skyTop = Color(0xFF102A43),
        skyBottom = Color(0xFF48A9A6),
        sunColor = Color(0xFFFFE082),
        mountainColor = Color(0xFF243B53),
        grassLight = Color(0xFF388E3C),
        grassDark = Color(0xFF256029),
        roadLight = Color(0xFF4B4E58),
        roadDark = Color(0xFF3C3F48),
        rumbleLight = Color(0xFFFF9800),
        rumbleDark = Color(0xFFEEEEEE)
    )
    RoadRashTheme.NEON_HIGHWAY -> ThemePalette(
        skyTop = Color(0xFF09041A),
        skyBottom = Color(0xFF511C78),
        sunColor = Color(0xFFFF4081),
        mountainColor = Color(0xFF1A0B3B),
        grassLight = Color(0xFF1E1342),
        grassDark = Color(0xFF140B2E),
        roadLight = Color(0xFF2B2444),
        roadDark = Color(0xFF201A36),
        rumbleLight = Color(0xFF00E5FF),
        rumbleDark = Color(0xFFFF4081)
    )
    RoadRashTheme.DESERT_HEAT -> ThemePalette(
        skyTop = Color(0xFF2C1654),
        skyBottom = Color(0xFFFFB74D),
        sunColor = Color(0xFFFFF176),
        mountainColor = Color(0xFF8D4E32),
        grassLight = Color(0xFFD49A56),
        grassDark = Color(0xFFB57C3C),
        roadLight = Color(0xFF4E4745),
        roadDark = Color(0xFF3E3836),
        rumbleLight = Color(0xFFFFD54F),
        rumbleDark = Color(0xFFBF360C)
    )
    RoadRashTheme.STORM_RIDGE -> ThemePalette(
        skyTop = Color(0xFF0B132B),
        skyBottom = Color(0xFF3A506B),
        sunColor = Color(0xFF80DEEA),
        mountainColor = Color(0xFF1C2541),
        grassLight = Color(0xFF2B4C3F),
        grassDark = Color(0xFF1D352B),
        roadLight = Color(0xFF373F4D),
        roadDark = Color(0xFF2A313D),
        rumbleLight = Color(0xFFFFEB3B),
        rumbleDark = Color(0xFF212121)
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
    val depthDist: Float,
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
    val horizonY = h * 0.40f + shakeY - RoadRashEngine.hillAt(state.playerDistance, state.stage.level) * h * 0.045f

    // 1. Sky Gradient + Sun/Moon
    drawRect(
        brush = Brush.verticalGradient(
            listOf(pal.skyTop, pal.skyBottom),
            startY = 0f,
            endY = horizonY + 20f
        ),
        topLeft = Offset.Zero,
        size = Size(w, horizonY + 24f)
    )
    val curveShift = RoadRashEngine.curveAt(state.playerDistance, state.stage.level)
    val sunX = w * 0.5f - curveShift * w * 0.12f + shakeX * 0.25f
    val sunY = horizonY * 0.56f
    drawCircle(
        color = pal.sunColor.copy(alpha = 0.28f),
        radius = w * 0.17f,
        center = Offset(sunX, sunY)
    )
    drawCircle(
        color = pal.sunColor,
        radius = w * 0.10f,
        center = Offset(sunX, sunY)
    )

    // 2. Parallax Distant Mountains
    val mt = scratch.mountainPath
    mt.reset()
    mt.moveTo(0f, horizonY + 8f)
    val ridgeShift = (state.playerDistance * 0.35f) % w
    val stepX = w / 7f
    for (i in -1..9) {
        val px = i * stepX - (ridgeShift * 0.18f) - curveShift * 35f
        val peakH = h * (0.07f + 0.05f * abs(sin(i * 1.3f + state.stage.level)))
        mt.lineTo(px + stepX * 0.5f, horizonY - peakH)
        mt.lineTo(px + stepX, horizonY + 4f)
    }
    mt.lineTo(w, horizonY + 20f)
    mt.lineTo(0f, horizonY + 20f)
    mt.close()
    drawPath(mt, color = pal.mountainColor)

    // 3. Build 2.5D Road Slices from Horizon down to Bottom
    val sliceCount = 46
    val drawDistMeters = 155f
    val segmentMeters = drawDistMeters / sliceCount
    val slices = ArrayList<ProjectedSlice>(sliceCount + 1)

    val playerXOffset = state.playerLaneX
    var accumCurve = 0f
    for (i in 0..sliceCount) {
        // t goes 0 (bottom/near camera) to 1 (horizon/far)
        val t = i.toFloat() / sliceCount
        // Perspective depth mapping
        val zNorm = 1f - t // 1 at camera, 0 at horizon
        val worldZ = (t * t) * drawDistMeters
        val distAtSlice = state.playerDistance + worldZ
        val segCurve = RoadRashEngine.curveAt(distAtSlice, state.stage.level)
        accumCurve += segCurve * 0.018f
        val segHill = RoadRashEngine.hillAt(distAtSlice, state.stage.level) -
            RoadRashEngine.hillAt(state.playerDistance, state.stage.level)

        val persp = 1f - t * 0.87f // ~1.0 at bottom, ~0.13 at horizon
        val roadHalfW = w * 0.52f * persp
        val y = horizonY + (h - horizonY) * (1f - t * t * 0.94f) - segHill * h * 0.06f * (1f - persp)
        val cx = w * 0.5f - (playerXOffset * roadHalfW * 0.82f) + (accumCurve * w * 0.38f * t) + shakeX

        val stripeIdx = ((distAtSlice / 6.5f).toInt())
        slices += ProjectedSlice(
            y = y.coerceIn(horizonY - 12f, h + 12f),
            centerX = cx,
            halfWidth = roadHalfW,
            scale = persp,
            stripeIndex = stripeIdx
        )
    }

    // Draw road polygons back-to-front (from horizon down to camera)
    val depthItems = ArrayList<DepthRenderItem>(40)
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

        // Rumble shoulders
        val farRumble = far.halfWidth * 1.13f
        val nearRumble = near.halfWidth * 1.13f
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

        // Dashed 2-lane highway dividers
        if (isAlt) {
            val laneLineW = (near.halfWidth * 0.028f).coerceAtLeast(1.5f)
            for (laneFactor in listOf(-0.34f, 0.34f)) {
                drawLine(
                    color = Color.White.copy(alpha = 0.78f),
                    start = Offset(far.centerX + far.halfWidth * laneFactor, far.y),
                    end = Offset(near.centerX + near.halfWidth * laneFactor, near.y),
                    strokeWidth = laneLineW
                )
            }
        }

        // Roadside trees / lampposts every 5th stripe
        if (i % 5 == 0) {
            val treeDepth = i * segmentMeters
            val treeSide = if ((far.stripeIndex / 5) % 2 == 0) -1f else 1f
            val treeXLeft = near.centerX - near.halfWidth * 1.38f
            val treeXRight = near.centerX + near.halfWidth * 1.38f
            val treeY = near.y
            val treeScale = near.scale
            depthItems += DepthRenderItem(treeDepth, -treeDepth) {
                drawRoadsideScenery(pal, state.stage.theme, treeXLeft, treeY, treeScale, isLeft = true)
                drawRoadsideScenery(pal, state.stage.theme, treeXRight, treeY, treeScale, isLeft = false)
            }
        }
    }

    // Finish Line Banner near track end
    val distToGoal = state.stage.trackLengthMeters - state.playerDistance
    if (distToGoal in 2f..drawDistMeters) {
        val slice = interpolateSlice(slices, distToGoal, drawDistMeters)
        if (slice != null) {
            depthItems += DepthRenderItem(distToGoal, -distToGoal) {
                drawCheckeredFinishGate(slice)
            }
        }
    }

    // 4. Collect depth-sorted highway props & rival bikes
    for (prop in state.props) {
        if (prop.collected) continue
        val dz = prop.distanceMeters - state.playerDistance
        if (dz !in 1.5f..drawDistMeters) continue
        val slice = interpolateSlice(slices, dz, drawDistMeters) ?: continue
        val sx = slice.centerX + prop.laneX * slice.halfWidth
        depthItems += DepthRenderItem(dz, -dz) {
            drawProjectedProp(prop, sx, slice.y, slice.scale, clockSec)
        }
    }

    for (rival in state.rivals) {
        val dz = rival.distanceMeters - state.playerDistance
        if (dz !in 1.5f..drawDistMeters) continue
        val slice = interpolateSlice(slices, dz, drawDistMeters) ?: continue
        val sx = slice.centerX + rival.laneX * slice.halfWidth
        depthItems += DepthRenderItem(dz, -dz) {
            drawRivalBike(rival, sx, slice.y, slice.scale, clockSec)
        }
    }

    // Render all 2.5D objects far-to-near
    depthItems.sortBy { it.sortKey }
    for (item in depthItems) {
        item.drawBlock(this)
    }

    // 5. Player 2.5D Superbike in Foreground
    drawPlayerSuperbike(
        state = state,
        centerX = w * 0.5f + shakeX * 0.4f,
        baseY = h * 0.87f + shakeY * 0.4f,
        bikeScale = (w / 420f).coerceIn(0.75f, 1.45f),
        clockSec = clockSec
    )

    // 6. Nitro Speed Lines
    if (state.isNitroActive || state.playerSpeedMps > 56f) {
        val intensity = if (state.isNitroActive) 0.55f else 0.25f
        for (k in 0 until 12) {
            val side = if (k % 2 == 0) -1f else 1f
            val phase = ((clockSec * 4.5f + k * 0.21f) % 1f)
            val startX = w * 0.5f + side * w * (0.18f + (k % 4) * 0.08f)
            val startY = horizonY + phase * (h - horizonY) * 0.45f
            val endX = startX + side * w * 0.14f
            val endY = startY + h * 0.18f
            drawLine(
                color = if (state.isNitroActive) Color(0xFF00E5FF).copy(alpha = intensity) else Color.White.copy(alpha = intensity),
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }
    }

    // 7. Floating Combat / Boost Popups
    if (state.popups.isNotEmpty()) {
        val nc = drawContext.canvas.nativeCanvas
        scratch.popupPaint.textSize = (w * 0.056f).coerceIn(24f, 48f)
        for ((idx, popup) in state.popups.withIndex()) {
            val t = (popup.age / popup.duration).coerceIn(0f, 1f)
            val alpha = ((1f - t * 0.85f) * 255).toInt().coerceIn(0, 255)
            val px = w * 0.5f
            val py = h * 0.52f - t * h * 0.12f - idx * 32f
            scratch.popupPaint.color = android.graphics.Color.argb(alpha, 15, 10, 30)
            nc.drawText(popup.text, px + 3f, py + 3f, scratch.popupPaint)
            scratch.popupPaint.color = Color(popup.colorArgb).copy(alpha = alpha / 255f).toArgb()
            nc.drawText(popup.text, px, py, scratch.popupPaint)
        }
    }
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
    isLeft: Boolean
) {
    val h = (120f * scale).coerceAtLeast(8f)
    when (theme) {
        RoadRashTheme.NEON_HIGHWAY -> {
            // Neon highway arch pylon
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
            // Saguaro cactus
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
            // Stylized 2.5D Palm / Pine tree
            drawRect(
                color = Color(0xFF5D4037),
                topLeft = Offset(x - 6f * scale, groundY - h * 0.55f),
                size = Size((12f * scale).coerceAtLeast(2f), h * 0.55f)
            )
            drawCircle(
                color = pal.grassLight.copy(alpha = 0.95f),
                radius = (26f * scale).coerceAtLeast(4f),
                center = Offset(x, groundY - h * 0.72f)
            )
            drawCircle(
                color = pal.sunColor.copy(alpha = 0.24f),
                radius = (18f * scale).coerceAtLeast(3f),
                center = Offset(x - 6f * scale, groundY - h * 0.80f)
            )
        }
    }
}

private fun DrawScope.drawCheckeredFinishGate(slice: ProjectedSlice) {
    val gateH = (96f * slice.scale).coerceAtLeast(14f)
    val left = slice.centerX - slice.halfWidth * 1.05f
    val width = slice.halfWidth * 2.10f
    // Pillars
    drawRect(Color.White, Offset(left, slice.y - gateH), Size((10f * slice.scale).coerceAtLeast(3f), gateH))
    drawRect(Color.White, Offset(left + width - 10f * slice.scale, slice.y - gateH), Size((10f * slice.scale).coerceAtLeast(3f), gateH))
    // Checkered banner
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
            val w = 112f * s
            val h = 62f * s
            val bodyColor = when (prop.colorIndex % 4) {
                0 -> Color(0xFFEF5350)
                1 -> Color(0xFF42A5F5)
                2 -> Color(0xFFECEFF1)
                else -> Color(0xFFFFCA28)
            }
            // Shadow
            drawOval(Color.Black.copy(alpha = 0.35f), Offset(x - w * 0.52f, y - h * 0.14f), Size(w * 1.04f, h * 0.26f))
            // Car body
            drawRoundRect(
                color = bodyColor,
                topLeft = Offset(x - w * 0.5f, y - h * 0.65f),
                size = Size(w, h * 0.56f),
                cornerRadius = CornerRadius(12f * s)
            )
            // Cabin / rear window
            drawRoundRect(
                color = Color(0xFF263238),
                topLeft = Offset(x - w * 0.36f, y - h * 0.96f),
                size = Size(w * 0.72f, h * 0.42f),
                cornerRadius = CornerRadius(10f * s)
            )
            // Glowing taillights
            drawCircle(Color(0xFFFF1744), 7f * s, Offset(x - w * 0.35f, y - h * 0.38f))
            drawCircle(Color(0xFFFF1744), 7f * s, Offset(x + w * 0.35f, y - h * 0.38f))
        }
        RoadPropKind.TRAFFIC_TRUCK -> {
            val w = 132f * s
            val h = 110f * s
            drawOval(Color.Black.copy(alpha = 0.38f), Offset(x - w * 0.52f, y - h * 0.08f), Size(w * 1.04f, h * 0.18f))
            drawRoundRect(
                color = Color(0xFF78909C),
                topLeft = Offset(x - w * 0.5f, y - h),
                size = Size(w, h * 0.92f),
                cornerRadius = CornerRadius(8f * s)
            )
            drawRect(
                color = Color(0xFFFFB300),
                topLeft = Offset(x - w * 0.44f, y - h * 0.88f),
                size = Size(w * 0.88f, h * 0.12f)
            )
            drawCircle(Color(0xFFFF1744), 8f * s, Offset(x - w * 0.36f, y - h * 0.2f))
            drawCircle(Color(0xFFFF1744), 8f * s, Offset(x + w * 0.36f, y - h * 0.2f))
        }
        RoadPropKind.OIL_SLICK -> {
            val ow = 84f * s
            val oh = 24f * s
            drawOval(
                color = Color(0xFF1A1423).copy(alpha = 0.88f),
                topLeft = Offset(x - ow / 2f, y - oh * 0.6f),
                size = Size(ow, oh)
            )
            drawOval(
                color = Color(0xFF9C27B0).copy(alpha = 0.32f),
                topLeft = Offset(x - ow * 0.32f, y - oh * 0.45f),
                size = Size(ow * 0.64f, oh * 0.6f)
            )
        }
        RoadPropKind.NITRO_CANISTER -> {
            val bob = sin(clockSec * 6f + prop.id) * 6f * s
            val cw = 36f * s
            val ch = 56f * s
            drawCircle(Color(0xFF00E5FF).copy(alpha = 0.26f), cw * 1.1f, Offset(x, y - ch * 0.6f + bob))
            drawRoundRect(
                color = Color(0xFF00E5FF),
                topLeft = Offset(x - cw / 2f, y - ch + bob),
                size = Size(cw, ch),
                cornerRadius = CornerRadius(10f * s)
            )
            drawRect(Color.White, Offset(x - cw * 0.3f, y - ch * 0.72f + bob), Size(cw * 0.6f, ch * 0.2f))
        }
        RoadPropKind.BOOST_PAD -> {
            val pw = 96f * s
            val ph = 26f * s
            drawRoundRect(
                color = Color(0xFF00E676).copy(alpha = 0.82f),
                topLeft = Offset(x - pw / 2f, y - ph * 0.7f),
                size = Size(pw, ph),
                cornerRadius = CornerRadius(6f * s)
            )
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

private fun DrawScope.drawRivalBike(
    rival: RoadRacer,
    x: Float,
    y: Float,
    scale: Float,
    clockSec: Float
) {
    val s = scale.coerceAtLeast(0.15f)
    val suitColor = if (rival.hitFlashTimer > 0f) Color.White else Color(rival.suitColorArgb)
    val tilt = if (rival.crashTimer > 0f) {
        sin(clockSec * 18f) * 52f
    } else {
        ((rival.targetLaneX - rival.laneX) * 28f).coerceIn(-18f, 18f)
    }

    drawOval(
        color = Color.Black.copy(alpha = 0.35f),
        topLeft = Offset(x - 28f * s, y - 9f * s),
        size = Size(56f * s, 18f * s)
    )

    rotate(degrees = tilt, pivot = Offset(x, y)) {
        // Rear tire
        drawRoundRect(
            color = Color(0xFF18181B),
            topLeft = Offset(x - 10f * s, y - 42f * s),
            size = Size(20f * s, 42f * s),
            cornerRadius = CornerRadius(8f * s)
        )
        // Bike fairing
        drawRoundRect(
            color = suitColor,
            topLeft = Offset(x - 18f * s, y - 62f * s),
            size = Size(36f * s, 32f * s),
            cornerRadius = CornerRadius(10f * s)
        )
        // Rider torso
        drawRoundRect(
            color = Color(0xFF212121),
            topLeft = Offset(x - 15f * s, y - 94f * s),
            size = Size(30f * s, 38f * s),
            cornerRadius = CornerRadius(10f * s)
        )
        // Racing stripe
        drawRect(
            color = suitColor,
            topLeft = Offset(x - 4f * s, y - 92f * s),
            size = Size(8f * s, 30f * s)
        )
        // Helmet
        drawCircle(suitColor, 15f * s, Offset(x, y - 105f * s))
        drawCircle(Color(0xFF111827), 9f * s, Offset(x, y - 107f * s))
    }

    // Mini HP bar when rival is close & damaged
    if (scale > 0.32f && rival.hp < 85f && rival.crashTimer <= 0f) {
        val barW = 48f * s
        val frac = (rival.hp / 100f).coerceIn(0f, 1f)
        drawRect(Color.Black.copy(alpha = 0.6f), Offset(x - barW / 2f, y - 134f * s), Size(barW, 7f * s))
        drawRect(Color(0xFFFF5252), Offset(x - barW / 2f, y - 134f * s), Size(barW * frac, 7f * s))
    }
}

private fun DrawScope.drawPlayerSuperbike(
    state: RoadRashWorldState,
    centerX: Float,
    baseY: Float,
    bikeScale: Float,
    clockSec: Float
) {
    val s = bikeScale
    val bounce = if (state.crashTimer > 0f) {
        sin(clockSec * 22f) * 14f * s
    } else {
        sin(clockSec * (16f + state.playerSpeedMps * 0.25f)) * 2.5f * s
    }
    val cy = baseY + bounce - state.wheelieAmount * 14f * s
    val tiltDeg = if (state.crashTimer > 0f) {
        sin(clockSec * 16f) * 44f
    } else {
        state.playerLean * 22f
    }

    // Ground shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.44f),
        topLeft = Offset(centerX - 42f * s, baseY - 8f * s),
        size = Size(84f * s, 22f * s)
    )

    rotate(degrees = tiltDeg, pivot = Offset(centerX, baseY)) {
        // Exhaust Nitro Flames!
        if (state.isNitroActive) {
            val flicker = 0.8f + 0.3f * sin(clockSec * 45f)
            drawCircle(
                color = Color(0xFF00E5FF).copy(alpha = 0.65f),
                radius = 18f * s * flicker,
                center = Offset(centerX - 20f * s, cy - 10f * s)
            )
            drawCircle(
                color = Color(0xFFFFD54F).copy(alpha = 0.85f),
                radius = 12f * s * flicker,
                center = Offset(centerX + 20f * s, cy - 10f * s)
            )
        }

        // Fat rear superbike tire + tread groove
        drawRoundRect(
            color = Color(0xFF141418),
            topLeft = Offset(centerX - 15f * s, cy - 48f * s),
            size = Size(30f * s, 52f * s),
            cornerRadius = CornerRadius(12f * s)
        )
        drawLine(
            color = Color(0xFF424242),
            start = Offset(centerX, cy - 42f * s),
            end = Offset(centerX, cy - 4f * s),
            strokeWidth = 4f * s
        )

        // Tail cowl & twin brake lights
        drawRoundRect(
            color = Color(0xFFFF3D71),
            topLeft = Offset(centerX - 28f * s, cy - 72f * s),
            size = Size(56f * s, 34f * s),
            cornerRadius = CornerRadius(14f * s)
        )
        drawCircle(Color(0xFFFF1744), 6f * s, Offset(centerX - 16f * s, cy - 56f * s))
        drawCircle(Color(0xFFFF1744), 6f * s, Offset(centerX + 16f * s, cy - 56f * s))

        // Rider Leather Jacket
        drawRoundRect(
            color = Color(0xFF1F2937),
            topLeft = Offset(centerX - 22f * s, cy - 116f * s),
            size = Size(44f * s, 50f * s),
            cornerRadius = CornerRadius(14f * s)
        )
        drawRect(
            color = Color(0xFFFFD54F),
            topLeft = Offset(centerX - 5f * s, cy - 112f * s),
            size = Size(10f * s, 40f * s)
        )

        // Attack Limb + Swoosh!
        if (state.attackSide != RoadAttackSide.NONE) {
            val dir = if (state.attackSide == RoadAttackSide.LEFT) -1f else 1f
            val progress = 1f - (state.attackTimer / 0.30f).coerceIn(0f, 1f)
            val reach = (36f + 44f * sin(progress * Math.PI).toFloat()) * s
            val yAnchor = if (state.attackSide == RoadAttackSide.LEFT) cy - 92f * s else cy - 64f * s
            drawLine(
                color = Color(0xFFFFD54F),
                start = Offset(centerX + dir * 16f * s, yAnchor),
                end = Offset(centerX + dir * reach, yAnchor + 4f * s),
                strokeWidth = 11f * s,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = Color(0xFFFF5252),
                radius = 12f * s,
                center = Offset(centerX + dir * reach, yAnchor + 4f * s)
            )
            drawArc(
                color = Color.White.copy(alpha = 0.65f),
                startAngle = if (dir < 0) 130f else -50f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(centerX + dir * (reach - 18f * s) - 24f * s, yAnchor - 24f * s),
                size = Size(48f * s, 48f * s),
                style = Stroke(width = 4f * s)
            )
        }

        // Rider Racing Helmet
        drawCircle(Color(0xFFFF3D71), 20f * s, Offset(centerX, cy - 130f * s))
        drawCircle(Color(0xFF0F172A), 13f * s, Offset(centerX, cy - 133f * s))
        drawArc(
            color = Color.White.copy(alpha = 0.72f),
            startAngle = 210f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(centerX - 15f * s, cy - 146f * s),
            size = Size(30f * s, 30f * s),
            style = Stroke(width = 3f * s)
        )
    }
}
