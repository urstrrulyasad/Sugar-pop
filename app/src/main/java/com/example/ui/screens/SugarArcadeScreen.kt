package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ArcadeGameMode
import com.example.data.VaultSecuritySettings

private val ArcadeScreenBg = Color(0xFF130B2B)
private val ArcadeAccentGold = Color(0xFFFFD54F)
private val ArcadeAccentPink = Color(0xFFFF4F8B)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SugarArcadeScreen(
    securitySettings: VaultSecuritySettings,
    isMonetizationEnabled: Boolean,
    isPremiumUnlocked: Boolean,
    onSaveCandyProgress: (score: Int, level: Int, carriedMoves: Int) -> Unit,
    onSavePlatformerProgress: (score: Int, level: Int) -> Unit,
    onSaveRoadRashProgress: (score: Int, level: Int) -> Unit,
    onSelectGameMode: (ArcadeGameMode) -> Unit,
    onOpenPremiumOffer: () -> Unit,
    onOpenSecretVault: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var showRulesDialog by remember { mutableStateOf(false) }
    var restartSignal by remember { mutableIntStateOf(0) }
    val activeMode = securitySettings.selectedGameMode

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(ArcadeScreenBg, Color(0xFF1F1147), Color(0xFF120A2A))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp)
                .align(Alignment.Center)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top Bar: Long-press "Sugar Pop" to unlock Secret Vault + optional Go Pro chip (Release only) + Help/Restart
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.13f),
                    modifier = Modifier
                        .border(
                            1.5.dp,
                            Brush.horizontalGradient(listOf(ArcadeAccentPink, ArcadeAccentGold)),
                            RoundedCornerShape(50)
                        )
                        .clip(RoundedCornerShape(50))
                        .combinedClickable(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onOpenSecretVault()
                            }
                        )
                        .testTag("sugar_pop_secret_trigger")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Sugar Pop Logo",
                            tint = ArcadeAccentGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Sugar Pop",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isMonetizationEnabled && !isPremiumUnlocked) {
                        Surface(
                            onClick = onOpenPremiumOffer,
                            shape = RoundedCornerShape(50),
                            color = ArcadeAccentGold.copy(alpha = 0.2f),
                            modifier = Modifier
                                .border(1.dp, ArcadeAccentGold.copy(alpha = 0.65f), RoundedCornerShape(50))
                                .padding(end = 2.dp)
                                .testTag("arcade_go_pro_chip")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WorkspacePremium,
                                    contentDescription = "Upgrade to Premium",
                                    tint = ArcadeAccentGold,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "₹50 Pro",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ArcadeAccentGold,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { showRulesDialog = true },
                        modifier = Modifier.testTag("game_help_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.HelpOutline,
                            contentDescription = "How to Play",
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    IconButton(
                        onClick = { restartSignal++ },
                        modifier = Modifier.testTag("game_restart_btn")
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Restart Level",
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            // 3-Game Switcher Pill (2.5D Run | Match-3 | Road Rush)
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.35f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArcadeModeChip(
                        selected = activeMode == ArcadeGameMode.PLATFORMER,
                        label = "2.5D Run",
                        icon = Icons.Rounded.DirectionsRun,
                        tag = "arcade_switch_platformer",
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectGameMode(ArcadeGameMode.PLATFORMER) }
                    )
                    ArcadeModeChip(
                        selected = activeMode == ArcadeGameMode.MATCH3,
                        label = "Match-3",
                        icon = Icons.Rounded.GridView,
                        tag = "arcade_switch_match3",
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectGameMode(ArcadeGameMode.MATCH3) }
                    )
                    ArcadeModeChip(
                        selected = activeMode == ArcadeGameMode.BIKE_RACE,
                        label = "Road Rush",
                        icon = Icons.Rounded.TwoWheeler,
                        tag = "arcade_switch_roadrash",
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectGameMode(ArcadeGameMode.BIKE_RACE) }
                    )
                }
            }

            // First-launch-only Vault Setup Notice
            AnimatedVisibility(visible = !securitySettings.hasPinConfigured) {
                Surface(
                    onClick = onOpenSecretVault,
                    color = Color.Black.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ArcadeAccentGold.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .testTag("first_launch_vault_setup_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = ArcadeAccentGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tap to Set Secret Photo Vault PIN (or Restore Backup)",
                                style = MaterialTheme.typography.titleSmall,
                                color = ArcadeAccentGold
                            )
                            Text(
                                text = "After setup, long-press \"Sugar Pop\" above anytime to open your hidden vault.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            // Active Game Viewport
            AnimatedContent(
                targetState = activeMode,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)))
                        .togetherWith(fadeOut(tween(160)) + scaleOut(targetScale = 0.98f))
                },
                label = "arcadeGameModeSwitch"
            ) { mode ->
                when (mode) {
                    ArcadeGameMode.PLATFORMER -> {
                        PlatformerGameContent(
                            initialLevel = securitySettings.platformerLevel,
                            highScore = securitySettings.platformerHighScore,
                            restartSignal = restartSignal,
                            isExternalDialogOpen = showRulesDialog,
                            onSaveProgress = onSavePlatformerProgress
                        )
                    }
                    ArcadeGameMode.MATCH3 -> {
                        CandyMatchGameContent(
                            initialLevel = securitySettings.candyLevel,
                            carriedMoves = securitySettings.candyCarriedMoves,
                            highScore = securitySettings.candyHighScore,
                            isPremiumUnlocked = isPremiumUnlocked,
                            restartSignal = restartSignal,
                            onOpenPremiumOffer = onOpenPremiumOffer,
                            onSaveProgress = onSaveCandyProgress
                        )
                    }
                    ArcadeGameMode.BIKE_RACE -> {
                        RoadRashGameContent(
                            initialLevel = securitySettings.roadRashLevel,
                            highScore = securitySettings.roadRashHighScore,
                            restartSignal = restartSignal,
                            isExternalDialogOpen = showRulesDialog,
                            onSaveProgress = onSaveRoadRashProgress
                        )
                    }
                }
            }
        }
    }

    if (showRulesDialog) {
        AlertDialog(
            onDismissRequest = { showRulesDialog = false },
            title = {
                Text(
                    when (activeMode) {
                        ArcadeGameMode.PLATFORMER -> "Sugar Pop — 2.5D Run"
                        ArcadeGameMode.MATCH3 -> "Sugar Pop — Match-3"
                        ArcadeGameMode.BIKE_RACE -> "Sugar Pop — Road Rush 2.5D"
                    }
                )
            },
            text = {
                Text(
                    when (activeMode) {
                        ArcadeGameMode.PLATFORMER ->
                            "• Hold ◀ / ▶ to run and hold DASH (⚡) for fast long jumps.\n" +
                                "• Tap JUMP for short hops or hold JUMP for full-height leaps.\n" +
                                "• Bonk ? blocks for Coins, Heart Berries, and Rainbow Stars.\n" +
                                "• Every 5th level is a HARD challenge!\n\n" +
                                "Pro Tip: Long-press the \"Sugar Pop\" badge to open your Private Vault."
                        ArcadeGameMode.MATCH3 ->
                            "• Match 3 candies to pop, Match 4 for Striped, T/L-shape for Wrapped (pops twice!), and Match 5 for Universal Magic Ball.\n" +
                                "• Swap any two special candies together (Striped+Wrapped, Magic Ball+Striped, Wrapped+Wrapped, etc.) for mega blasts!\n" +
                                "• Premium Pass & Debug builds spawn a Universal Magic Ball on every shuffle.\n" +
                                "• Any unused moves carry forward into your next level.\n" +
                                "• Every 5th level is a HARD level.\n\n" +
                                "Pro Tip: Long-press the \"Sugar Pop\" badge to open your Private Vault."
                        ArcadeGameMode.BIKE_RACE ->
                            "• Steer by dragging directly on the highway or holding LEFT / RIGHT pads.\n" +
                                "• Tap ◀ HIT or HIT ▶ when alongside rival bikers to throw punches & side-kicks for +600 KO points & Nitro!\n" +
                                "• Hold NITRO (⚡) for 280+ km/h wheelies & watch your twin cockpit dials and Rival HP meter.\n" +
                                "• Every 5th race is a HARD championship!\n\n" +
                                "Pro Tip: Long-press the \"Sugar Pop\" badge to open your Private Vault."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { showRulesDialog = false }) { Text("Got It") }
            }
        )
    }
}

@Composable
private fun ArcadeModeChip(
    selected: Boolean,
    label: String,
    icon: ImageVector,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) ArcadeAccentPink else Color.Transparent,
        animationSpec = tween(180),
        label = "modeChipBg"
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.02f else 0.97f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "modeChipScale"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp)
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = if (selected) 1f else 0.78f),
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = if (selected) 1f else 0.8f),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
