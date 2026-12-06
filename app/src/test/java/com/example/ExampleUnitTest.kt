package com.example

import com.example.game.CandyCell
import com.example.game.CandyGameEngine
import com.example.game.CandySpecial
import com.example.game.CandyType
import com.example.game.EnemyEntity
import com.example.game.EnemyKind
import com.example.game.EnemyState
import com.example.game.GameStatus
import com.example.game.GridPos
import com.example.game.PlatformerEngine
import com.example.game.PlatformerInput
import com.example.game.PlatformerLevels
import com.example.game.RoadRacer
import com.example.game.RoadRashEngine
import com.example.game.RoadRashInput
import com.example.game.TileKind
import com.example.game.tileKey
import com.example.monetization.UpiPaymentHelper
import com.example.monetization.UpiPaymentResult
import com.example.util.formatDuration
import com.example.util.formatFileSize
import com.example.util.formatResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    private fun alternatingBoard(): MutableList<MutableList<CandyCell>> {
        val types = CandyType.entries
        var seq = 10_000L
        return MutableList(CandyGameEngine.BOARD_SIZE) { r ->
            MutableList(CandyGameEngine.BOARD_SIZE) { c ->
                CandyCell(seq++, types[(r * 2 + c) % types.size])
            }
        }
    }

    @Test
    fun formatDuration_formatsMinutesAndHours() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("00:45", formatDuration(45_000L))
        assertEquals("02:05", formatDuration(125_000L))
        assertEquals("1:01:05", formatDuration(3_665_000L))
    }

    @Test
    fun formatFileSize_formatsReadableUnits() {
        assertEquals("512 B", formatFileSize(512L))
        assertEquals("10 KB", formatFileSize(10_240L))
        assertEquals("2.5 MB", formatFileSize(2_621_440L))
    }

    @Test
    fun formatResolution_formatsStandardLabels() {
        assertEquals("1080p (1920×1080)", formatResolution(1920, 1080))
        assertEquals("4K (3840×2160)", formatResolution(3840, 2160))
        assertEquals("Unknown", formatResolution(0, 0))
    }

    @Test
    fun platformerLevels_buildsAllTenCampaignStagesAndMasterMode() {
        for (lvl in 1..PlatformerLevels.TOTAL_CAMPAIGN_LEVELS) {
            val state = PlatformerLevels.createWorldState(lvl)
            assertTrue("Level $lvl should have ground tiles", state.tiles.isNotEmpty())
            assertTrue("Level $lvl should have enemies", state.enemies.isNotEmpty())
            assertTrue("Level $lvl should have coins", state.coins.isNotEmpty())
            assertTrue("Level $lvl goal must be ahead of spawn", state.goal.x > state.spawnX + 20f)
        }
        val master = PlatformerLevels.createWorldState(11)
        assertTrue("Master mode should scale speed multiplier", master.speedMultiplier > 1f)
    }

    @Test
    fun platformerEngine_jumpStompsEnemyAndReachesGoal() {
        var state = PlatformerLevels.createWorldState(1)
        repeat(10) {
            state = PlatformerEngine.step(state, PlatformerInput(), 0.016f)
        }
        assertTrue(state.player.onGround)
        val startY = state.player.y

        state = PlatformerEngine.step(
            state,
            PlatformerInput(jumpHeld = true, jumpJustPressed = true),
            0.016f
        )
        repeat(6) {
            state = PlatformerEngine.step(state, PlatformerInput(jumpHeld = true), 0.016f)
        }
        assertTrue("Player should rise above starting floor", state.player.y > startY + 0.5f)

        val targetEnemy = EnemyEntity(
            id = 9999,
            kind = EnemyKind.JELLY_WALKER,
            x = state.player.x,
            y = state.player.y - 0.72f,
            vx = 0f,
            vy = 0f
        )
        val stompState = state.copy(
            player = state.player.copy(vy = -6f),
            enemies = listOf(targetEnemy)
        )
        val afterStomp = PlatformerEngine.step(stompState, PlatformerInput(), 0.016f)
        assertTrue("Stomping should award points", afterStomp.score > stompState.score)
        assertEquals(EnemyState.SQUASHED, afterStomp.enemies.first().state)
        assertTrue("Stomping should bounce player upward", afterStomp.player.vy > 0f)

        val nearGoal = afterStomp.copy(
            player = afterStomp.player.copy(
                x = afterStomp.goal.x,
                y = afterStomp.goal.baseY + 2.0f
            )
        )
        val cleared = PlatformerEngine.step(nearGoal, PlatformerInput(), 0.016f)
        assertEquals(GameStatus.LEVEL_CLEAR, cleared.status)
        assertTrue(cleared.flagGrabBonus >= 500)
    }

    @Test
    fun platformerEngine_headBonkQuestionBlockAwardsCoin() {
        val base = PlatformerLevels.createWorldState(1)
        val qCol = 4
        val qRow = 5
        val customTiles = base.tiles.toMutableMap()
        customTiles[tileKey(qCol, qRow)] = base.tiles.values.first().copy(
            col = qCol,
            row = qRow,
            kind = TileKind.QUESTION_COIN
        )
        val ready = base.copy(
            tiles = customTiles,
            player = base.player.copy(x = qCol + 0.5f, y = qRow - 1.0f, vy = 8.0f, onGround = false)
        )
        val after = PlatformerEngine.step(ready, PlatformerInput(jumpHeld = true), 0.02f)
        assertEquals(1, after.coinsCollected)
        assertEquals(TileKind.USED_BLOCK, after.tiles[tileKey(qCol, qRow)]?.kind)
    }

    @Test
    fun candyGameEngine_createsPlayableBoardWithNoInitialMatches() {
        val board = CandyGameEngine.createInitialBoard()
        assertEquals(CandyGameEngine.BOARD_SIZE, board.size)
        assertNull(CandyGameEngine.resolveMatches(board))
        assertTrue(CandyGameEngine.hasValidMove(board))
    }

    @Test
    fun candyGameEngine_matchFourFiveAndTLCreateProperSpecialsAndCombos() {
        // 1. Horizontal 4-match -> STRIPED_V
        val h4 = alternatingBoard()
        for (c in 1..4) h4[2][c] = CandyCell(100L + c, CandyType.STRAWBERRY)
        val stepH4 = CandyGameEngine.resolveMatches(h4.map { it.toList() }, preferredPivotA = GridPos(2, 2))
        assertNotNull(stepH4)
        assertEquals(CandySpecial.STRIPED_V, stepH4!!.spawnedSpecials[GridPos(2, 2)]?.special)

        // 2. L/T intersection -> WRAPPED + second 3x3 pulse
        val lBoard = alternatingBoard()
        lBoard[3][2] = CandyCell(201L, CandyType.BLUEBERRY)
        lBoard[3][3] = CandyCell(202L, CandyType.BLUEBERRY)
        lBoard[3][4] = CandyCell(203L, CandyType.BLUEBERRY)
        lBoard[4][3] = CandyCell(204L, CandyType.BLUEBERRY)
        lBoard[5][3] = CandyCell(205L, CandyType.BLUEBERRY)
        val stepLT = CandyGameEngine.resolveMatches(lBoard.map { it.toList() }, preferredPivotA = GridPos(3, 3))
        assertNotNull(stepLT)
        assertEquals(CandySpecial.WRAPPED, stepLT!!.spawnedSpecials[GridPos(3, 3)]?.special)

        val pulseStep = CandyGameEngine.resolveWrappedSecondPulse(
            lBoard.map { it.toList() },
            setOf(GridPos(3, 3))
        )
        assertNotNull(pulseStep)
        assertEquals(9, pulseStep!!.clearedPositions.size)

        // 3. 5-in-a-row -> COLOR_BOMB
        val m5 = alternatingBoard()
        for (r in 1..5) m5[r][4] = CandyCell(300L + r, CandyType.LEMON)
        val step5 = CandyGameEngine.resolveMatches(m5.map { it.toList() }, preferredPivotA = GridPos(3, 4))
        assertNotNull(step5)
        assertEquals(CandySpecial.COLOR_BOMB, step5!!.spawnedSpecials[GridPos(3, 4)]?.special)

        // 4. Special + Special swaps
        val comboBoard = alternatingBoard()
        comboBoard[4][3] = CandyCell(401L, CandyType.MINT, CandySpecial.STRIPED_H)
        comboBoard[4][4] = CandyCell(402L, CandyType.GRAPE, CandySpecial.WRAPPED)
        assertTrue(CandyGameEngine.isSpecialComboSwap(comboBoard.map { it.toList() }, GridPos(4, 3), GridPos(4, 4)))
        val giantCross = CandyGameEngine.resolveSpecialComboSwap(
            comboBoard.map { it.toList() },
            GridPos(4, 3),
            GridPos(4, 4)
        )
        // 3 full rows + 3 full cols = 3*8 + 3*8 - 9 overlap = 39 cells cleared
        assertTrue("Striped+Wrapped should clear >= 39 cells", giantCross.clearedPositions.size >= 39)

        // 5. Color Bomb + Color Bomb -> entire 64-cell board wipe
        comboBoard[1][1] = CandyCell(501L, CandyType.ORANGE, CandySpecial.COLOR_BOMB)
        comboBoard[1][2] = CandyCell(502L, CandyType.LEMON, CandySpecial.COLOR_BOMB)
        val supernova = CandyGameEngine.resolveSpecialComboSwap(
            comboBoard.map { it.toList() },
            GridPos(1, 1),
            GridPos(1, 2)
        )
        assertEquals(64, supernova.clearedPositions.size)
    }

    @Test
    fun candyGameEngine_shuffleGrantsUniversalMagicBallEachTimeWhenEnabled() {
        val base = alternatingBoard().map { it.toList() }
        assertEquals(0, base.flatten().count { it.special == CandySpecial.COLOR_BOMB })

        val freeShuffle = CandyGameEngine.shuffleBoard(base, grantMagicBall = false)
        assertEquals(0, freeShuffle.flatten().count { it.special == CandySpecial.COLOR_BOMB })
        assertTrue(CandyGameEngine.hasValidMove(freeShuffle))

        val firstMagicShuffle = CandyGameEngine.shuffleBoard(base, grantMagicBall = true)
        assertEquals(1, firstMagicShuffle.flatten().count { it.special == CandySpecial.COLOR_BOMB })
        assertTrue(CandyGameEngine.hasValidMove(firstMagicShuffle))

        val secondMagicShuffle = CandyGameEngine.shuffleBoard(firstMagicShuffle, grantMagicBall = true)
        assertEquals(2, secondMagicShuffle.flatten().count { it.special == CandySpecial.COLOR_BOMB })
        assertTrue(CandyGameEngine.hasValidMove(secondMagicShuffle))
    }

    @Test
    fun roadRashEngine_combatKnockoutAndEveryFifthLevelIsHard() {
        for (lvl in 1..15) {
            val stage = RoadRashEngine.stageForLevel(lvl)
            assertEquals("RoadRash level $lvl hard flag", lvl % 5 == 0, stage.isHardLevel)
        }

        val base = RoadRashEngine.createRace(1)
        val nearbyRival = RoadRacer(
            id = 99,
            name = "Viper",
            suitColorArgb = 0xFFFF3D71L,
            laneX = 0.25f,
            targetLaneX = 0.25f,
            distanceMeters = base.playerDistance + 0.5f,
            speedMps = base.playerSpeedMps,
            maxSpeedMps = 55f,
            hp = 40f
        )
        val ready = base.copy(
            playerLaneX = 0f,
            rivals = listOf(nearbyRival)
        )
        val afterKick = RoadRashEngine.step(
            ready,
            RoadRashInput(kickRightJustPressed = true),
            0.016f
        )
        assertEquals(com.example.game.RoadAttackSide.RIGHT, afterKick.attackSide)
        assertEquals(com.example.game.RoadAttackStyle.KICK, afterKick.attackStyle)
        assertEquals(1, afterKick.knockouts)
        assertTrue(afterKick.score >= ready.score + 600)
        assertTrue(afterKick.rivals.first().crashTimer > 0f)

        val punchLeft = RoadRashEngine.step(
            ready,
            RoadRashInput(punchLeftJustPressed = true),
            0.016f
        )
        assertEquals(com.example.game.RoadAttackSide.LEFT, punchLeft.attackSide)
        assertEquals(com.example.game.RoadAttackStyle.PUNCH, punchLeft.attackStyle)
    }

    @Test
    fun upiPaymentHelper_usesRequestedUpiIdAndParsesNpciResponses() {
        assertEquals("9423235708@upi", UpiPaymentHelper.upiId)
        assertFalse(BuildConfig.MONETIZATION_ENABLED)
        assertTrue(BuildConfig.DEFAULT_PREMIUM_UNLOCKED)
        assertEquals("9423235708@upi", BuildConfig.UPI_PAYMENT_ID)

        val ok = UpiPaymentHelper.parseRawResponse(
            "txnId=TXN123&responseCode=00&Status=SUCCESS&txnRef=SPV1234&ApprovalRefNo=998877"
        )
        assertTrue(ok is UpiPaymentResult.Success)
        assertEquals("SPV1234", (ok as UpiPaymentResult.Success).txnRef)
        assertEquals("998877", ok.approvalRef)

        val pending = UpiPaymentHelper.parseRawResponse("Status=SUBMITTED")
        assertTrue(pending is UpiPaymentResult.Pending)

        val failed = UpiPaymentHelper.parseRawResponse("Status=FAILURE")
        assertTrue(failed is UpiPaymentResult.Failed)

        val canceled = UpiPaymentHelper.parseRawResponse(null, isCanceled = true)
        assertTrue(canceled is UpiPaymentResult.Cancelled)
    }

    @Test
    fun hardLevels_triggerEveryFifthLevelInBothGames() {
        for (lvl in 1..15) {
            val candyCfg = CandyGameEngine.levelConfig(lvl)
            val platformer = PlatformerLevels.createWorldState(lvl)
            val expectHard = lvl % 5 == 0
            assertEquals("Candy level $lvl hard flag", expectHard, candyCfg.isHardLevel)
            assertEquals("Platformer level $lvl hard flag", expectHard, platformer.isHardLevel)
            if (expectHard) {
                assertTrue("Hard candy level $lvl should tighten moves", candyCfg.maxMoves <= 17)
                assertEquals("Hard platformer level $lvl should start with 2 lives", 2, platformer.player.lives)
            } else {
                assertFalse(candyCfg.isHardLevel)
                assertTrue("Normal candy level $lvl should have >= 19 moves", candyCfg.maxMoves >= 19)
                assertEquals("Normal platformer level $lvl should start with 3 lives", 3, platformer.player.lives)
            }
        }
    }
}
