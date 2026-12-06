package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.SportsMma
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.RoadRashEngine
import com.example.game.RoadRashInput
import com.example.game.RoadRashStatus
import com.example.game.RoadRashWorldState
import com.example.ui.components.RoadRashRenderScratch
import com.example.ui.components.drawRoadRashWorld
import kotlin.math.roundToInt

private val RoadGold = Color(0xFFFFD54F)
private val RoadPink = Color(0xFFFF3D71)
private val RoadCyan = Color(0xFF00E5FF)

private data class RoadHudSnapshot(
    val level: Int,
    val stageName: String,
    val isHard: Boolean,
    val status: RoadRashStatus,
    val rank: Int,
    val totalRacers: Int,
    val targetRank: Int,
    val speedKmh: Int,
    val hpFraction: Float,
    val nitroFraction: Float,
    val distanceFraction: Float,
    val timeLeftInt: Int,
    val score: Int,
    val knockouts: Int
)

private fun RoadRashWorldState.toHudSnapshot(): RoadHudSnapshot = RoadHudSnapshot(
    level = stage.level,
    stageName = stage.name,
    isHard = stage.isHardLevel,
    status = status,
    rank = rank,
    totalRacers = stage.rivalCount + 1,
    targetRank = stage.targetFinishRank,
    speedKmh = (playerSpeedMps * 3.6f).roundToInt(),
    hpFraction = (playerHp / 100f).coerceIn(0f, 1f),
    nitroFraction = (playerNitro / 100f).coerceIn(0f, 1f),
    distanceFraction = (playerDistance / stage.trackLengthMeters.coerceAtLeast(1f)).coerceIn(0f, 1f),
    timeLeftInt = timeLeftSec.roundToInt().coerceAtLeast(0),
    score = score,
    knockouts = knockouts
)

@Composable
fun RoadRashGameContent(
    initialLevel: Int,
    highScore: Int,
    restartSignal: Int,
    isExternalDialogOpen: Boolean,
    onSaveProgress: (score: Int, level: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var currentLevel by remember(initialLevel) { mutableIntStateOf(initialLevel.coerceAtLeast(1)) }
    val worldRef = remember { mutableStateOf(RoadRashEngine.createRace(currentLevel)) }
    var hud by remember { mutableStateOf(worldRef.value.toHudSnapshot()) }

    var steerLeftHeld by remember { mutableStateOf(false) }
    var steerRightHeld by remember { mutableStateOf(false) }
    var dragSteer by remember { mutableFloatStateOf(0f) }
    var brakeHeld by remember { mutableStateOf(false) }
    var nitroHeld by remember { mutableStateOf(false) }
    var punchLeftQueued by remember { mutableStateOf(false) }
    var kickLeftQueued by remember { mutableStateOf(false) }
    var punchRightQueued by remember { mutableStateOf(false) }
    var kickRightQueued by remember { mutableStateOf(false) }
    var alternateLeftStyle by remember { mutableStateOf(false) }
    var alternateRightStyle by remember { mutableStateOf(false) }

    val scratch = remember { RoadRashRenderScratch() }
    var canvasTick by remember { mutableLongStateOf(0L) }
    var animClockSec by remember { mutableFloatStateOf(0f) }

    fun loadRace(level: Int) {
        currentLevel = level.coerceAtLeast(1)
        val fresh = RoadRashEngine.createRace(currentLevel)
        worldRef.value = fresh
        hud = fresh.toHudSnapshot()
        steerLeftHeld = false
        steerRightHeld = false
        dragSteer = 0f
        brakeHeld = false
        nitroHeld = false
        punchLeftQueued = false
        kickLeftQueued = false
        punchRightQueued = false
        kickRightQueued = false
    }

    LaunchedEffect(restartSignal) {
        if (restartSignal > 0) loadRace(currentLevel)
    }

    LaunchedEffect(isExternalDialogOpen) {
        var lastNs = 0L
        var lastStatus = worldRef.value.status
        while (true) {
            withFrameNanos { frameNs ->
                if (lastNs == 0L) {
                    lastNs = frameNs
                    return@withFrameNanos
                }
                val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.033f)
                lastNs = frameNs
                animClockSec += dt

                val cur = worldRef.value
                if (!isExternalDialogOpen && cur.status == RoadRashStatus.RACING) {
                    val btnSteer = (if (steerRightHeld) 1f else 0f) - (if (steerLeftHeld) 1f else 0f)
                    val totalSteer = (btnSteer + dragSteer).coerceIn(-1f, 1f)
                    val input = RoadRashInput(
                        steer = totalSteer,
                        brake = brakeHeld,
                        nitro = nitroHeld,
                        punchLeftJustPressed = punchLeftQueued,
                        kickRightJustPressed = kickRightQueued,
                        punchRightJustPressed = punchRightQueued,
                        kickLeftJustPressed = kickLeftQueued
                    )
                    punchLeftQueued = false
                    kickLeftQueued = false
                    punchRightQueued = false
                    kickRightQueued = false

                    val next = RoadRashEngine.step(cur, input, dt)
                    worldRef.value = next

                    if (next.status != lastStatus) {
                        lastStatus = next.status
                        if (next.status == RoadRashStatus.WON) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSaveProgress(next.score, next.stage.level + 1)
                        } else if (next.status != RoadRashStatus.RACING) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSaveProgress(next.score, next.stage.level)
                        }
                    }

                    if (canvasTick % 2L == 0L || next.status != RoadRashStatus.RACING) {
                        hud = next.toHudSnapshot()
                    }
                } else {
                    lastStatus = cur.status
                }
                canvasTick++
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 820.dp)
            .focusable()
            .onPreviewKeyEvent { ev ->
                val down = ev.type == KeyEventType.KeyDown
                when (ev.key) {
                    Key.DirectionLeft, Key.A -> { steerLeftHeld = down; true }
                    Key.DirectionRight, Key.D -> { steerRightHeld = down; true }
                    Key.DirectionDown, Key.S -> { brakeHeld = down; true }
                    Key.Spacebar, Key.W, Key.DirectionUp -> { nitroHeld = down; true }
                    Key.J, Key.Z -> { if (down) punchLeftQueued = true; true }
                    Key.K, Key.X -> { if (down) kickRightQueued = true; true }
                    else -> false
                }
            },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Compact Top Race Header (Dash gauges live inside the bottom of the 2.5D Viewport!)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (hud.isHard) Color(0xFF3E1025).copy(alpha = 0.80f) else Color.White.copy(alpha = 0.09f),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = if (hud.isHard) 1.5.dp else 1.dp,
                    color = if (hud.isHard) Color(0xFFFF5252).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(16.dp)
                )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "RACE ${hud.level} · ${hud.stageName}",
                            style = MaterialTheme.typography.labelLarge,
                            color = RoadGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (hud.isHard) {
                            Surface(
                                color = Color(0xFFD50000),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.testTag("roadrash_hard_badge")
                            ) {
                                Text(
                                    text = "HARD",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pos ${hud.rank}/${hud.totalRacers} (Top ${hud.targetRank})",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (hud.rank <= hud.targetRank) Color(0xFF69F0AE) else Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "KOs ${hud.knockouts}",
                            style = MaterialTheme.typography.labelMedium,
                            color = RoadGold,
                            fontWeight = FontWeight.Bold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Timer, null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Text(
                                text = " ${hud.timeLeftInt}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (hud.timeLeftInt <= 12) Color(0xFFFF5252) else Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                LinearProgressIndicator(
                    progress = { hud.distanceFraction },
                    color = RoadPink,
                    trackColor = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                )
            }
        }

        // 2.5D Road Canvas Viewport (with direct swipe-to-steer + Twin-Dial Cockpit!)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .border(2.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                .testTag("roadrash_game_canvas")
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = { dragSteer = 0f },
                            onDragCancel = { dragSteer = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                dragSteer = (dragSteer + dragAmount / (size.width * 0.14f)).coerceIn(-1f, 1f)
                            }
                        )
                    }
            ) {
                val frame = canvasTick
                drawRoadRashWorld(
                    state = worldRef.value,
                    clockSec = animClockSec,
                    scratch = scratch
                )
                if (frame < 0L) Unit
            }

            // Win / Crash / Time Up Overlay
            androidx.compose.animation.AnimatedVisibility(
                visible = hud.status != RoadRashStatus.RACING,
                enter = fadeIn(tween(220)) + scaleIn(spring(0.68f, Spring.StiffnessMediumLow)),
                exit = fadeOut(tween(150))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.74f)),
                    contentAlignment = Alignment.Center
                ) {
                    val won = hud.status == RoadRashStatus.WON
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = if (won) RoadGold else RoadPink,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = when (hud.status) {
                                RoadRashStatus.WON -> if (hud.isHard) "HARD RACE ${hud.level} WON!" else "Finish Rank #${hud.rank}!"
                                RoadRashStatus.CRASHED_OUT -> "Bike Wrecked!"
                                else -> "Finished #${hud.rank} (Need Top ${hud.targetRank})"
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Score: ${hud.score} · Best: ${maxOf(highScore, hud.score)} · KOs: ${hud.knockouts}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RoadGold
                        )
                        Button(
                            onClick = { loadRace(if (won) currentLevel + 1 else currentLevel) },
                            colors = ButtonDefaults.buttonColors(containerColor = RoadPink),
                            modifier = Modifier.testTag("roadrash_continue_btn")
                        ) {
                            Text(if (won) "Next Highway" else "Retry Race", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Ergonomic Two-Thumb Arcade Deck: Left D-Pad Steer | Right Combat Strikes + Throttle/Brake
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HoldSteerPad(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    label = "LEFT",
                    accent = Color.White,
                    testTag = "roadrash_left_btn",
                    modifier = Modifier.weight(1f),
                    onHoldChanged = { steerLeftHeld = it }
                )
                HoldSteerPad(
                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                    label = "RIGHT",
                    accent = Color.White,
                    testTag = "roadrash_right_btn",
                    modifier = Modifier.weight(1f),
                    onHoldChanged = { steerRightHeld = it }
                )
            }

            Column(
                modifier = Modifier.weight(1.3f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StrikeButton(
                        label = "◀ HIT",
                        accent = RoadGold,
                        testTag = "roadrash_punch_btn",
                        modifier = Modifier.weight(1f),
                        onTrigger = {
                            if (alternateLeftStyle) {
                                kickLeftQueued = true
                            } else {
                                punchLeftQueued = true
                            }
                            alternateLeftStyle = !alternateLeftStyle
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    )
                    StrikeButton(
                        label = "HIT ▶",
                        accent = RoadPink,
                        testTag = "roadrash_kick_btn",
                        modifier = Modifier.weight(1f),
                        onTrigger = {
                            if (alternateRightStyle) {
                                punchRightQueued = true
                            } else {
                                kickRightQueued = true
                            }
                            alternateRightStyle = !alternateRightStyle
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HoldActionPad(
                        icon = Icons.Rounded.FlashOn,
                        label = "BRAKE",
                        accent = Color(0xFFFF7043),
                        testTag = "roadrash_brake_btn",
                        modifier = Modifier.weight(1f),
                        onHoldChanged = { brakeHeld = it }
                    )
                    HoldActionPad(
                        icon = Icons.Rounded.Bolt,
                        label = "NITRO",
                        accent = RoadCyan,
                        testTag = "roadrash_nitro_btn",
                        modifier = Modifier.weight(1f),
                        onHoldChanged = { nitroHeld = it }
                    )
                }
            }
        }
    }
}

@Composable
private fun HoldSteerPad(
    icon: ImageVector,
    label: String,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onHoldChanged: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (pressed) accent.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.12f),
        modifier = modifier
            .height(94.dp)
            .border(1.5.dp, accent.copy(alpha = if (pressed) 1f else 0.42f), RoundedCornerShape(18.dp))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val isDown = event.changes.any { it.pressed }
                        if (isDown != pressed) {
                            pressed = isDown
                            onHoldChanged(isDown)
                        }
                    }
                }
            }
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(26.dp))
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HoldActionPad(
    icon: ImageVector,
    label: String,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onHoldChanged: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (pressed) accent.copy(alpha = 0.36f) else accent.copy(alpha = 0.14f),
        modifier = modifier
            .height(44.dp)
            .border(1.5.dp, accent.copy(alpha = if (pressed) 1f else 0.55f), RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val isDown = event.changes.any { it.pressed }
                        if (isDown != pressed) {
                            pressed = isDown
                            onHoldChanged(isDown)
                        }
                    }
                }
            }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StrikeButton(
    label: String,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onTrigger: () -> Unit
) {
    Surface(
        onClick = onTrigger,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.24f),
        modifier = modifier
            .height(44.dp)
            .border(1.5.dp, accent.copy(alpha = 0.78f), RoundedCornerShape(14.dp))
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.SportsMma, contentDescription = label, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}
