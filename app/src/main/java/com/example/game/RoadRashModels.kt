package com.example.game

enum class RoadRashTheme {
    SUNSET_COAST,
    REDWOOD_CANYON,
    NEON_HIGHWAY,
    DESERT_HEAT,
    STORM_RIDGE
}

enum class RoadRashStatus {
    RACING,
    WON,
    CRASHED_OUT,
    TIME_UP
}

enum class RoadAttackSide {
    NONE,
    LEFT,
    RIGHT
}

enum class RoadAttackStyle {
    PUNCH,
    KICK
}

enum class RoadPropKind {
    TRAFFIC_SEDAN,
    TRAFFIC_TRUCK,
    OIL_SLICK,
    NITRO_CANISTER,
    GOLD_COIN,
    BOOST_PAD
}

data class RoadRashStage(
    val level: Int,
    val name: String,
    val theme: RoadRashTheme,
    val trackLengthMeters: Float,
    val timeLimitSec: Float,
    val targetFinishRank: Int,
    val rivalCount: Int,
    val isHardLevel: Boolean
)

data class RoadRacer(
    val id: Int,
    val name: String,
    val suitColorArgb: Long,
    val laneX: Float,
    val targetLaneX: Float,
    val distanceMeters: Float,
    val speedMps: Float,
    val maxSpeedMps: Float,
    val hp: Float,
    val crashTimer: Float = 0f,
    val hitFlashTimer: Float = 0f,
    val attackCooldown: Float = 2.5f
)

data class RoadProp(
    val id: Int,
    val kind: RoadPropKind,
    val laneX: Float,
    val distanceMeters: Float,
    val speedMps: Float = 0f,
    val colorIndex: Int = 0,
    val collected: Boolean = false,
    val nearMissed: Boolean = false
)

data class RoadParticle(
    var worldOffsetX: Float,
    var yOffset: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    val maxLife: Float,
    val colorArgb: Long
)

data class RoadPopup(
    val text: String,
    var age: Float = 0f,
    val duration: Float = 0.85f,
    val colorArgb: Long = 0xFFFFD54FL
)

data class RoadRashInput(
    val steer: Float = 0f,
    val brake: Boolean = false,
    val nitro: Boolean = false,
    val punchLeftJustPressed: Boolean = false,
    val kickRightJustPressed: Boolean = false,
    val punchRightJustPressed: Boolean = false,
    val kickLeftJustPressed: Boolean = false
)

data class RoadRashWorldState(
    val stage: RoadRashStage,
    val status: RoadRashStatus = RoadRashStatus.RACING,
    val playerLaneX: Float = 0f,
    val playerLean: Float = 0f,
    val playerDistance: Float = 0f,
    val playerSpeedMps: Float = 22f,
    val playerHp: Float = 100f,
    val playerNitro: Float = 65f,
    val isNitroActive: Boolean = false,
    val wheelieAmount: Float = 0f,
    val wobbleTimer: Float = 0f,
    val crashTimer: Float = 0f,
    val attackSide: RoadAttackSide = RoadAttackSide.NONE,
    val attackStyle: RoadAttackStyle = RoadAttackStyle.PUNCH,
    val attackTimer: Float = 0f,
    val attackHitDealt: Boolean = false,
    val timeLeftSec: Float = 65f,
    val score: Int = 0,
    val knockouts: Int = 0,
    val rank: Int = 6,
    val rivals: List<RoadRacer> = emptyList(),
    val props: List<RoadProp> = emptyList(),
    val popups: List<RoadPopup> = emptyList(),
    val screenShake: Float = 0f
)
