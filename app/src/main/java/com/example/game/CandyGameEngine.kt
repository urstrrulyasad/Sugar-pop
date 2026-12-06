package com.example.game

import kotlin.math.abs
import kotlin.random.Random

enum class CandyType {
    STRAWBERRY,
    LEMON,
    BLUEBERRY,
    GRAPE,
    MINT,
    ORANGE
}

enum class CandySpecial {
    NONE,
    STRIPED_H,
    STRIPED_V,
    WRAPPED,
    COLOR_BOMB
}

data class GridPos(val row: Int, val col: Int)

data class CandyCell(
    val id: Long,
    val type: CandyType,
    val special: CandySpecial = CandySpecial.NONE
)

data class CandyLevelConfig(
    val level: Int,
    val worldName: String,
    val targetScore: Int,
    val maxMoves: Int,
    val isHardLevel: Boolean = false
)

data class MatchResolutionStep(
    val clearedPositions: Set<GridPos>,
    val pointsEarned: Int,
    val spawnedSpecials: Map<GridPos, CandyCell>,
    val nextBoardAfterClearAndDrop: List<List<CandyCell>>,
    val pendingWrappedPulses: Set<GridPos> = emptySet(),
    val comboBannerText: String? = null
)

object CandyGameEngine {
    const val BOARD_SIZE = 8
    private var idSeq = 1L

    private fun nextId(): Long = idSeq++

    private val worldNames = listOf(
        "Sugar Meadow",
        "Lemonade Lagoon",
        "Berry Kingdom",
        "Mint Glacier",
        "Tangerine Canyon",
        "Caramel Citadel",
        "Starlight Galaxy"
    )

    fun levelConfig(level: Int): CandyLevelConfig {
        val safeLevel = level.coerceAtLeast(1)
        val worldName = worldNames[(safeLevel - 1) % worldNames.size]
        val isHardLevel = safeLevel % 5 == 0
        val baseTarget = 1000 + (safeLevel - 1) * 750
        val targetScore = if (isHardLevel) {
            ((baseTarget * 1.35f).toInt() / 50) * 50
        } else {
            baseTarget
        }
        val maxMoves = if (isHardLevel) {
            (17 - (safeLevel / 15)).coerceIn(14, 17)
        } else {
            (20 + (safeLevel % 5)).coerceIn(19, 25)
        }
        return CandyLevelConfig(
            level = safeLevel,
            worldName = worldName,
            targetScore = targetScore,
            maxMoves = maxMoves,
            isHardLevel = isHardLevel
        )
    }

    fun createInitialBoard(): List<List<CandyCell>> {
        val types = CandyType.entries
        val grid = MutableList(BOARD_SIZE) {
            MutableList(BOARD_SIZE) {
                CandyCell(nextId(), types[Random.nextInt(types.size)])
            }
        }
        for (r in 0 until BOARD_SIZE) {
            for (c in 0 until BOARD_SIZE) {
                var candidate = types[Random.nextInt(types.size)]
                while (
                    (c >= 2 && grid[r][c - 1].type == candidate && grid[r][c - 2].type == candidate) ||
                    (r >= 2 && grid[r - 1][c].type == candidate && grid[r - 2][c].type == candidate)
                ) {
                    candidate = types[(candidate.ordinal + 1) % types.size]
                }
                grid[r][c] = CandyCell(nextId(), candidate)
            }
        }
        val immutable = grid.map { it.toList() }
        return if (hasValidMove(immutable)) immutable else shuffleBoard(immutable)
    }

    fun areAdjacent(a: GridPos, b: GridPos): Boolean {
        return abs(a.row - b.row) + abs(a.col - b.col) == 1
    }

    fun swap(board: List<List<CandyCell>>, a: GridPos, b: GridPos): List<List<CandyCell>> {
        val mutable = board.map { it.toMutableList() }
        val tmp = mutable[a.row][a.col]
        mutable[a.row][a.col] = mutable[b.row][b.col]
        mutable[b.row][b.col] = tmp
        return mutable.map { it.toList() }
    }

    fun isSpecialComboSwap(board: List<List<CandyCell>>, a: GridPos, b: GridPos): Boolean {
        val sa = board[a.row][a.col].special
        val sb = board[b.row][b.col].special
        if (sa == CandySpecial.COLOR_BOMB || sb == CandySpecial.COLOR_BOMB) return true
        return sa != CandySpecial.NONE && sb != CandySpecial.NONE
    }

    fun isColorBombSwap(board: List<List<CandyCell>>, a: GridPos, b: GridPos): Boolean {
        return board[a.row][a.col].special == CandySpecial.COLOR_BOMB ||
            board[b.row][b.col].special == CandySpecial.COLOR_BOMB
    }

    fun resolveSpecialComboSwap(
        board: List<List<CandyCell>>,
        a: GridPos,
        b: GridPos
    ): MatchResolutionStep {
        val cellA = board[a.row][a.col]
        val cellB = board[b.row][b.col]
        val specA = cellA.special
        val specB = cellB.special
        val anchor = b

        // 1. Color Bomb + Color Bomb -> Full Board Wipe
        if (specA == CandySpecial.COLOR_BOMB && specB == CandySpecial.COLOR_BOMB) {
            val all = buildSet {
                for (r in 0 until BOARD_SIZE) {
                    for (c in 0 until BOARD_SIZE) add(GridPos(r, c))
                }
            }
            val nextBoard = clearAndDrop(board, all, emptyMap())
            return MatchResolutionStep(
                clearedPositions = all,
                pointsEarned = all.size * 120,
                spawnedSpecials = emptyMap(),
                nextBoardAfterClearAndDrop = nextBoard,
                comboBannerText = "MEGA COLOR SUPERNOVA!"
            )
        }

        // 2. Color Bomb + Any Candy (Regular, Striped, or Wrapped)
        if (specA == CandySpecial.COLOR_BOMB || specB == CandySpecial.COLOR_BOMB) {
            val partner = if (specA == CandySpecial.COLOR_BOMB) cellB else cellA
            val bombPos = if (specA == CandySpecial.COLOR_BOMB) a else b
            val targetType = partner.type
            val transformedBoard = board.map { it.toMutableList() }
            val initialCleared = mutableSetOf(bombPos)

            for (r in 0 until BOARD_SIZE) {
                for (c in 0 until BOARD_SIZE) {
                    if (transformedBoard[r][c].type == targetType) {
                        val pos = GridPos(r, c)
                        initialCleared += pos
                        when (partner.special) {
                            CandySpecial.STRIPED_H, CandySpecial.STRIPED_V -> {
                                val altSpecial = if ((r + c) % 2 == 0) {
                                    CandySpecial.STRIPED_H
                                } else {
                                    CandySpecial.STRIPED_V
                                }
                                transformedBoard[r][c] = transformedBoard[r][c].copy(special = altSpecial)
                            }
                            CandySpecial.WRAPPED -> {
                                transformedBoard[r][c] = transformedBoard[r][c].copy(special = CandySpecial.WRAPPED)
                            }
                            else -> Unit
                        }
                    }
                }
            }

            val finalBoardSnapshot = transformedBoard.map { it.toList() }
            val expansion = expandSpecialClears(finalBoardSnapshot, initialCleared)
            val nextBoard = clearAndDrop(finalBoardSnapshot, expansion.cleared, emptyMap())
            val banner = when (partner.special) {
                CandySpecial.STRIPED_H, CandySpecial.STRIPED_V -> "COLOR + STRIPED FRENZY!"
                CandySpecial.WRAPPED -> "COLOR + WRAPPED STORM!"
                else -> "COLOR BLAST!"
            }
            return MatchResolutionStep(
                clearedPositions = expansion.cleared,
                pointsEarned = expansion.cleared.size * 95,
                spawnedSpecials = emptyMap(),
                nextBoardAfterClearAndDrop = nextBoard,
                pendingWrappedPulses = expansion.wrappedCenters,
                comboBannerText = banner
            )
        }

        // 3. Wrapped + Wrapped -> 5x5 double blast around anchor
        if (specA == CandySpecial.WRAPPED && specB == CandySpecial.WRAPPED) {
            val initial = buildSet {
                for (dr in -2..2) {
                    for (dc in -2..2) {
                        val rr = anchor.row + dr
                        val cc = anchor.col + dc
                        if (rr in 0 until BOARD_SIZE && cc in 0 until BOARD_SIZE) {
                            add(GridPos(rr, cc))
                        }
                    }
                }
            }
            val expansion = expandSpecialClears(board, initial, ignoreWrappedAt = setOf(a, b))
            val nextBoard = clearAndDrop(board, expansion.cleared, emptyMap())
            return MatchResolutionStep(
                clearedPositions = expansion.cleared,
                pointsEarned = expansion.cleared.size * 100,
                spawnedSpecials = emptyMap(),
                nextBoardAfterClearAndDrop = nextBoard,
                pendingWrappedPulses = setOf(anchor) + expansion.wrappedCenters,
                comboBannerText = "DOUBLE WRAPPED BLAST!"
            )
        }

        // 4. Striped + Wrapped -> Giant 3-row + 3-column Cross Blast
        if ((specA == CandySpecial.WRAPPED && (specB == CandySpecial.STRIPED_H || specB == CandySpecial.STRIPED_V)) ||
            (specB == CandySpecial.WRAPPED && (specA == CandySpecial.STRIPED_H || specA == CandySpecial.STRIPED_V))
        ) {
            val initial = mutableSetOf<GridPos>()
            for (dr in -1..1) {
                val rr = anchor.row + dr
                if (rr in 0 until BOARD_SIZE) {
                    for (c in 0 until BOARD_SIZE) initial += GridPos(rr, c)
                }
            }
            for (dc in -1..1) {
                val cc = anchor.col + dc
                if (cc in 0 until BOARD_SIZE) {
                    for (r in 0 until BOARD_SIZE) initial += GridPos(r, cc)
                }
            }
            val expansion = expandSpecialClears(board, initial, ignoreWrappedAt = setOf(a, b))
            val nextBoard = clearAndDrop(board, expansion.cleared, emptyMap())
            return MatchResolutionStep(
                clearedPositions = expansion.cleared,
                pointsEarned = expansion.cleared.size * 95,
                spawnedSpecials = emptyMap(),
                nextBoardAfterClearAndDrop = nextBoard,
                pendingWrappedPulses = expansion.wrappedCenters,
                comboBannerText = "GIANT 3×3 CROSS BLAST!"
            )
        }

        // 5. Striped + Striped -> Row + Column Cross Blast at anchor
        val initial = mutableSetOf<GridPos>()
        for (c in 0 until BOARD_SIZE) initial += GridPos(anchor.row, c)
        for (r in 0 until BOARD_SIZE) initial += GridPos(r, anchor.col)
        val expansion = expandSpecialClears(board, initial, ignoreWrappedAt = setOf(a, b))
        val nextBoard = clearAndDrop(board, expansion.cleared, emptyMap())
        return MatchResolutionStep(
            clearedPositions = expansion.cleared,
            pointsEarned = expansion.cleared.size * 90,
            spawnedSpecials = emptyMap(),
            nextBoardAfterClearAndDrop = nextBoard,
            pendingWrappedPulses = expansion.wrappedCenters,
            comboBannerText = "CROSS STRIPE BLAST!"
        )
    }

    fun resolveColorBombSwap(
        board: List<List<CandyCell>>,
        a: GridPos,
        b: GridPos
    ): MatchResolutionStep = resolveSpecialComboSwap(board, a, b)

    fun resolveMatches(
        board: List<List<CandyCell>>,
        preferredPivotA: GridPos? = null,
        preferredPivotB: GridPos? = null,
        comboMultiplier: Int = 1
    ): MatchResolutionStep? {
        val runs = findMatchRuns(board)
        if (runs.isEmpty()) return null

        val clusters = groupMatchClusters(runs)
        val matchedCells = mutableSetOf<GridPos>()
        val spawnedSpecials = mutableMapOf<GridPos, CandyCell>()

        for (cluster in clusters) {
            matchedCells += cluster.positions
            val maxH = cluster.horizontalRuns.maxOfOrNull { it.positions.size } ?: 0
            val maxV = cluster.verticalRuns.maxOfOrNull { it.positions.size } ?: 0
            val hasIntersection = cluster.horizontalRuns.isNotEmpty() && cluster.verticalRuns.isNotEmpty()

            val hSet = cluster.horizontalRuns.flatMap { it.positions }.toSet()
            val vSet = cluster.verticalRuns.flatMap { it.positions }.toSet()
            val intersections = hSet.intersect(vSet)

            val preferred = listOfNotNull(preferredPivotA, preferredPivotB)
                .firstOrNull { it in cluster.positions }

            when {
                maxH >= 5 || maxV >= 5 -> {
                    val longest = (cluster.horizontalRuns + cluster.verticalRuns)
                        .maxByOrNull { it.positions.size }!!
                    val pivot = preferred ?: longest.positions[longest.positions.size / 2]
                    spawnedSpecials[pivot] = CandyCell(
                        id = nextId(),
                        type = cluster.type,
                        special = CandySpecial.COLOR_BOMB
                    )
                }

                hasIntersection -> {
                    val pivot = preferred ?: intersections.firstOrNull() ?: cluster.positions.first()
                    spawnedSpecials[pivot] = CandyCell(
                        id = nextId(),
                        type = cluster.type,
                        special = CandySpecial.WRAPPED
                    )
                }

                maxH == 4 -> {
                    val run = cluster.horizontalRuns.first { it.positions.size == 4 }
                    val pivot = preferred ?: run.positions[1]
                    spawnedSpecials[pivot] = CandyCell(
                        id = nextId(),
                        type = cluster.type,
                        special = CandySpecial.STRIPED_V
                    )
                }

                maxV == 4 -> {
                    val run = cluster.verticalRuns.first { it.positions.size == 4 }
                    val pivot = preferred ?: run.positions[1]
                    spawnedSpecials[pivot] = CandyCell(
                        id = nextId(),
                        type = cluster.type,
                        special = CandySpecial.STRIPED_H
                    )
                }
            }
        }

        // If a newly matched cell already held a special at the exact spawn slot, we still allow the old special
        // to trigger BEFORE placing the new special, matching Candy Crush chain behavior!
        val expansion = expandSpecialClears(board, matchedCells)
        val finalCleared = expansion.cleared
        val effectiveCleared = finalCleared - spawnedSpecials.keys
        val points = (effectiveCleared.size * 60 + spawnedSpecials.size * 140) * comboMultiplier
        val nextBoard = clearAndDrop(board, finalCleared, spawnedSpecials)

        return MatchResolutionStep(
            clearedPositions = finalCleared,
            pointsEarned = points,
            spawnedSpecials = spawnedSpecials,
            nextBoardAfterClearAndDrop = nextBoard,
            pendingWrappedPulses = expansion.wrappedCenters - spawnedSpecials.keys
        )
    }

    /**
     * Triggers the authentic Candy Crush second 3x3 detonation for Wrapped candies after gravity drop.
     */
    fun resolveWrappedSecondPulse(
        board: List<List<CandyCell>>,
        pulseCenters: Set<GridPos>,
        comboMultiplier: Int = 2
    ): MatchResolutionStep? {
        if (pulseCenters.isEmpty()) return null
        val initial = mutableSetOf<GridPos>()
        for (center in pulseCenters) {
            for (dr in -1..1) {
                for (dc in -1..1) {
                    val rr = center.row + dr
                    val cc = center.col + dc
                    if (rr in 0 until BOARD_SIZE && cc in 0 until BOARD_SIZE) {
                        initial += GridPos(rr, cc)
                    }
                }
            }
        }
        val expansion = expandSpecialClears(board, initial)
        val nextBoard = clearAndDrop(board, expansion.cleared, emptyMap())
        return MatchResolutionStep(
            clearedPositions = expansion.cleared,
            pointsEarned = expansion.cleared.size * 75 * comboMultiplier,
            spawnedSpecials = emptyMap(),
            nextBoardAfterClearAndDrop = nextBoard,
            pendingWrappedPulses = expansion.wrappedCenters,
            comboBannerText = "WRAPPED SECOND POP!"
        )
    }

    fun smashSingleCell(board: List<List<CandyCell>>, target: GridPos): MatchResolutionStep {
        val expansion = expandSpecialClears(board, setOf(target))
        val nextBoard = clearAndDrop(board, expansion.cleared, emptyMap())
        return MatchResolutionStep(
            clearedPositions = expansion.cleared,
            pointsEarned = expansion.cleared.size * 80,
            spawnedSpecials = emptyMap(),
            nextBoardAfterClearAndDrop = nextBoard,
            pendingWrappedPulses = expansion.wrappedCenters
        )
    }

    fun hasValidMove(board: List<List<CandyCell>>): Boolean {
        val grid = Array(BOARD_SIZE) { r -> Array(BOARD_SIZE) { c -> board[r][c].type } }
        fun hasMatchAt(r: Int, c: Int): Boolean {
            val t = grid[r][c]
            var h = 1
            var i = c - 1
            while (i >= 0 && grid[r][i] == t) { h++; i-- }
            i = c + 1
            while (i < BOARD_SIZE && grid[r][i] == t) { h++; i++ }
            if (h >= 3) return true

            var v = 1
            var j = r - 1
            while (j >= 0 && grid[j][c] == t) { v++; j-- }
            j = r + 1
            while (j < BOARD_SIZE && grid[j][c] == t) { v++; j++ }
            return v >= 3
        }
        for (r in 0 until BOARD_SIZE) {
            for (c in 0 until BOARD_SIZE) {
                if (board[r][c].special == CandySpecial.COLOR_BOMB) return true
                if (c + 1 < BOARD_SIZE) {
                    if (board[r][c].special != CandySpecial.NONE && board[r][c + 1].special != CandySpecial.NONE) {
                        return true
                    }
                    if (grid[r][c] != grid[r][c + 1]) {
                        val tmp = grid[r][c]
                        grid[r][c] = grid[r][c + 1]
                        grid[r][c + 1] = tmp
                        val match = hasMatchAt(r, c) || hasMatchAt(r, c + 1)
                        grid[r][c + 1] = grid[r][c]
                        grid[r][c] = tmp
                        if (match) return true
                    }
                }
                if (r + 1 < BOARD_SIZE) {
                    if (board[r][c].special != CandySpecial.NONE && board[r + 1][c].special != CandySpecial.NONE) {
                        return true
                    }
                    if (grid[r][c] != grid[r + 1][c]) {
                        val tmp = grid[r][c]
                        grid[r][c] = grid[r + 1][c]
                        grid[r + 1][c] = tmp
                        val match = hasMatchAt(r, c) || hasMatchAt(r + 1, c)
                        grid[r + 1][c] = grid[r][c]
                        grid[r][c] = tmp
                        if (match) return true
                    }
                }
            }
        }
        return false
    }

    fun shuffleBoard(
        board: List<List<CandyCell>>,
        grantMagicBall: Boolean = false
    ): List<List<CandyCell>> {
        val types = CandyType.entries
        repeat(60) {
            val flat = board.flatten().shuffled().toMutableList()
            val candidate = List(BOARD_SIZE) { r ->
                List(BOARD_SIZE) { c ->
                    flat[r * BOARD_SIZE + c]
                }
            }
            if (findMatchRuns(candidate).isEmpty()) {
                val finalCandidate = if (grantMagicBall) {
                    injectUniversalMagicBall(candidate)
                } else {
                    candidate
                }
                if (hasValidMove(finalCandidate)) {
                    return finalCandidate
                }
            }
        }
        val existingSpecials = board.flatten().filter { it.special != CandySpecial.NONE }
        val fallback = MutableList(BOARD_SIZE) { r ->
            MutableList(BOARD_SIZE) { c ->
                CandyCell(nextId(), types[(r * 2 + c) % types.size])
            }
        }
        fallback[0][0] = CandyCell(nextId(), CandyType.STRAWBERRY)
        fallback[0][1] = CandyCell(nextId(), CandyType.BLUEBERRY)
        fallback[0][2] = CandyCell(nextId(), CandyType.STRAWBERRY)
        fallback[0][3] = CandyCell(nextId(), CandyType.STRAWBERRY)
        var slotIdx = 0
        for (specialCell in existingSpecials) {
            while (slotIdx < BOARD_SIZE * BOARD_SIZE) {
                val rr = slotIdx / BOARD_SIZE
                val cc = slotIdx % BOARD_SIZE
                slotIdx++
                if (rr == 0 && cc in 0..3) continue
                fallback[rr][cc] = fallback[rr][cc].copy(
                    id = specialCell.id,
                    special = specialCell.special
                )
                break
            }
        }
        val fallbackImmutable = fallback.map { it.toList() }
        return if (grantMagicBall) injectUniversalMagicBall(fallbackImmutable) else fallbackImmutable
    }

    private fun injectUniversalMagicBall(board: List<List<CandyCell>>): List<List<CandyCell>> {
        val regularCandidates = mutableListOf<GridPos>()
        val nonBombCandidates = mutableListOf<GridPos>()
        for (r in 0 until BOARD_SIZE) {
            for (c in 0 until BOARD_SIZE) {
                val special = board[r][c].special
                if (special == CandySpecial.NONE) {
                    regularCandidates += GridPos(r, c)
                }
                if (special != CandySpecial.COLOR_BOMB) {
                    nonBombCandidates += GridPos(r, c)
                }
            }
        }
        val pool = when {
            regularCandidates.isNotEmpty() -> {
                val centerPreferred = regularCandidates.filter { it.row in 1..6 && it.col in 1..6 }
                centerPreferred.ifEmpty { regularCandidates }
            }
            nonBombCandidates.isNotEmpty() -> nonBombCandidates
            else -> return board
        }
        val chosen = pool[Random.nextInt(pool.size)]
        val mutable = board.map { it.toMutableList() }
        mutable[chosen.row][chosen.col] = mutable[chosen.row][chosen.col].copy(special = CandySpecial.COLOR_BOMB)
        return mutable.map { it.toList() }
    }

    private data class MatchRun(
        val type: CandyType,
        val positions: List<GridPos>,
        val isHorizontal: Boolean
    )

    private data class MatchCluster(
        val type: CandyType,
        val positions: Set<GridPos>,
        val horizontalRuns: List<MatchRun>,
        val verticalRuns: List<MatchRun>
    )

    private data class ExpansionResult(
        val cleared: Set<GridPos>,
        val wrappedCenters: Set<GridPos>
    )

    private fun groupMatchClusters(runs: List<MatchRun>): List<MatchCluster> {
        val visited = BooleanArray(runs.size)
        val clusters = mutableListOf<MatchCluster>()

        for (i in runs.indices) {
            if (visited[i]) continue
            visited[i] = true
            val queue = ArrayDeque<Int>()
            queue.add(i)
            val componentRuns = mutableListOf<MatchRun>()
            val posSet = mutableSetOf<GridPos>()

            while (queue.isNotEmpty()) {
                val idx = queue.removeFirst()
                val run = runs[idx]
                componentRuns += run
                posSet += run.positions

                for (j in runs.indices) {
                    if (!visited[j] && runs[j].type == run.type) {
                        val sharesCell = runs[j].positions.any { it in posSet }
                        if (sharesCell) {
                            visited[j] = true
                            queue.add(j)
                        }
                    }
                }
            }

            clusters += MatchCluster(
                type = componentRuns.first().type,
                positions = posSet,
                horizontalRuns = componentRuns.filter { it.isHorizontal },
                verticalRuns = componentRuns.filter { !it.isHorizontal }
            )
        }
        return clusters
    }

    private fun findMatchRuns(board: List<List<CandyCell>>): List<MatchRun> {
        val runs = mutableListOf<MatchRun>()
        for (r in 0 until BOARD_SIZE) {
            var c = 0
            while (c < BOARD_SIZE) {
                val type = board[r][c].type
                var end = c + 1
                while (end < BOARD_SIZE && board[r][end].type == type) end++
                if (end - c >= 3) {
                    runs += MatchRun(type, (c until end).map { GridPos(r, it) }, isHorizontal = true)
                }
                c = end
            }
        }
        for (c in 0 until BOARD_SIZE) {
            var r = 0
            while (r < BOARD_SIZE) {
                val type = board[r][c].type
                var end = r + 1
                while (end < BOARD_SIZE && board[end][c].type == type) end++
                if (end - r >= 3) {
                    runs += MatchRun(type, (r until end).map { GridPos(it, c) }, isHorizontal = false)
                }
                r = end
            }
        }
        return runs
    }

    private fun expandSpecialClears(
        board: List<List<CandyCell>>,
        initial: Set<GridPos>,
        ignoreWrappedAt: Set<GridPos> = emptySet()
    ): ExpansionResult {
        val cleared = initial.toMutableSet()
        val wrappedCenters = mutableSetOf<GridPos>()
        val queue = ArrayDeque(initial)
        val processed = mutableSetOf<GridPos>()

        while (queue.isNotEmpty()) {
            val pos = queue.removeFirst()
            if (!processed.add(pos)) continue
            when (board[pos.row][pos.col].special) {
                CandySpecial.STRIPED_H -> {
                    for (col in 0 until BOARD_SIZE) {
                        val next = GridPos(pos.row, col)
                        if (cleared.add(next)) queue.add(next)
                    }
                }
                CandySpecial.STRIPED_V -> {
                    for (row in 0 until BOARD_SIZE) {
                        val next = GridPos(row, pos.col)
                        if (cleared.add(next)) queue.add(next)
                    }
                }
                CandySpecial.WRAPPED -> {
                    if (pos !in ignoreWrappedAt) {
                        wrappedCenters += pos
                    }
                    for (dr in -1..1) {
                        for (dc in -1..1) {
                            val rr = pos.row + dr
                            val cc = pos.col + dc
                            if (rr in 0 until BOARD_SIZE && cc in 0 until BOARD_SIZE) {
                                val next = GridPos(rr, cc)
                                if (cleared.add(next)) queue.add(next)
                            }
                        }
                    }
                }
                CandySpecial.COLOR_BOMB -> {
                    // When hit by a blast, clear the most abundant candy color on the board
                    val targetType = CandyType.entries.maxByOrNull { candidate ->
                        board.sumOf { row -> row.count { it.type == candidate } }
                    } ?: board[pos.row][pos.col].type
                    for (r in 0 until BOARD_SIZE) {
                        for (c in 0 until BOARD_SIZE) {
                            if (board[r][c].type == targetType) {
                                val next = GridPos(r, c)
                                if (cleared.add(next)) queue.add(next)
                            }
                        }
                    }
                }
                CandySpecial.NONE -> Unit
            }
        }
        return ExpansionResult(cleared = cleared, wrappedCenters = wrappedCenters)
    }

    private fun clearAndDrop(
        board: List<List<CandyCell>>,
        cleared: Set<GridPos>,
        spawnedSpecials: Map<GridPos, CandyCell>
    ): List<List<CandyCell>> {
        val types = CandyType.entries
        val newGrid = Array(BOARD_SIZE) { Array<CandyCell?>(BOARD_SIZE) { null } }

        for (c in 0 until BOARD_SIZE) {
            val surviving = mutableListOf<CandyCell>()
            for (r in BOARD_SIZE - 1 downTo 0) {
                val pos = GridPos(r, c)
                if (pos in spawnedSpecials) {
                    surviving += spawnedSpecials[pos]!!
                } else if (pos !in cleared) {
                    surviving += board[r][c]
                }
            }
            var writeRow = BOARD_SIZE - 1
            for (cell in surviving) {
                newGrid[writeRow][c] = cell
                writeRow--
            }
            while (writeRow >= 0) {
                newGrid[writeRow][c] = CandyCell(nextId(), types[Random.nextInt(types.size)])
                writeRow--
            }
        }
        return newGrid.map { row -> row.map { it!! } }
    }
}
