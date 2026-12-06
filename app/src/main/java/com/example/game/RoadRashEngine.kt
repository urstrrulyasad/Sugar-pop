package com.example.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

object RoadRashEngine {
    private const val MIN_RACE_SPEED_MPS = 14f
    private const val BASE_TOP_SPEED_MPS = 64f // ~230 km/h
    private const val NITRO_TOP_SPEED_MPS = 79f // ~284 km/h
    private const val CRASH_DURATION_SEC = 1.15f
    private const val ATTACK_DURATION_SEC = 0.30f

    private val trackNames = listOf(
        "Pacific Coast 1",
        "Redwood Switchback",
        "Midnight Neon Loop",
        "Mojave Heatwave",
        "Storm Ridge Sprint",
        "Golden Gate Dash",
        "Canyon Outlaw Run"
    )

    private val rivalNames = listOf(
        "Viper", "Axel", "Blaze", "Roxy", "Diesel", "Kobra", "Spike", "Nova"
    )

    private val rivalColors = listOf(
        0xFFFF3D71L,
        0xFF00E5FFL,
        0xFFFFB300L,
        0xFF76FF03L,
        0xFFE040FBL,
        0xFFFF6E40L,
        0xFF40C4FFL
    )

    fun stageForLevel(level: Int): RoadRashStage {
        val safe = level.coerceAtLeast(1)
        val isHard = safe % 5 == 0
        val theme = RoadRashTheme.entries[(safe - 1) % RoadRashTheme.entries.size]
        val name = trackNames[(safe - 1) % trackNames.size]
        val length = (1800f + (safe - 1) * 240f).coerceAtMost(4200f)
        val rivalCount = (5 + (safe / 3)).coerceIn(5, 8)
        val targetRank = when {
            isHard -> 1
            safe <= 2 -> 3
            else -> 2
        }
        val baseTime = (length / 41f) + if (isHard) 7f else 15f
        return RoadRashStage(
            level = safe,
            name = name,
            theme = theme,
            trackLengthMeters = length,
            timeLimitSec = baseTime,
            targetFinishRank = targetRank,
            rivalCount = rivalCount,
            isHardLevel = isHard
        )
    }

    fun curveAt(distanceMeters: Float, level: Int): Float {
        val d = distanceMeters * 0.0085f
        val seedPhase = level * 0.7f
        return (sin(d + seedPhase) * 0.65f + cos(d * 0.43f - seedPhase) * 0.45f) *
            (1f + (level.coerceAtMost(10) * 0.04f))
    }

    fun hillAt(distanceMeters: Float, level: Int): Float {
        val d = distanceMeters * 0.011f
        return sin(d + level * 0.5f) * 0.55f + cos(d * 0.35f) * 0.35f
    }

    fun createRace(level: Int): RoadRashWorldState {
        val stage = stageForLevel(level)
        val rng = Random(level * 9173 + 41)

        val rivals = (0 until stage.rivalCount).map { idx ->
            val lane = -0.68f + (idx % 4) * 0.45f
            val baseSpeed = (48f + idx * 1.9f + stage.level * 1.1f + if (stage.isHardLevel) 4f else 0f)
                .coerceAtMost(71f)
            RoadRacer(
                id = idx + 1,
                name = rivalNames[idx % rivalNames.size],
                suitColorArgb = rivalColors[idx % rivalColors.size],
                laneX = lane.coerceIn(-0.78f, 0.78f),
                targetLaneX = lane.coerceIn(-0.78f, 0.78f),
                distanceMeters = 28f + idx * 36f,
                speedMps = baseSpeed * 0.78f,
                maxSpeedMps = baseSpeed,
                hp = if (stage.isHardLevel) 115f else 85f,
                attackCooldown = 2.0f + idx * 0.5f
            )
        }

        val props = mutableListOf<RoadProp>()
        var propId = 1
        var cursor = 110f
        val stepBase = if (stage.isHardLevel) 52f else 68f
        while (cursor < stage.trackLengthMeters - 80f) {
            val roll = rng.nextFloat()
            val lane = ((rng.nextInt(5) - 2) * 0.36f).coerceIn(-0.78f, 0.78f)
            when {
                roll < 0.28f -> {
                    props += RoadProp(
                        id = propId++,
                        kind = RoadPropKind.TRAFFIC_SEDAN,
                        laneX = lane,
                        distanceMeters = cursor,
                        speedMps = 22f + rng.nextFloat() * 10f,
                        colorIndex = rng.nextInt(4)
                    )
                }
                roll < 0.42f -> {
                    props += RoadProp(
                        id = propId++,
                        kind = RoadPropKind.TRAFFIC_TRUCK,
                        laneX = if (lane < 0f) -0.55f else 0.55f,
                        distanceMeters = cursor,
                        speedMps = 18f + rng.nextFloat() * 7f,
                        colorIndex = rng.nextInt(4)
                    )
                }
                roll < 0.56f -> {
                    props += RoadProp(
                        id = propId++,
                        kind = RoadPropKind.OIL_SLICK,
                        laneX = lane,
                        distanceMeters = cursor
                    )
                }
                roll < 0.72f -> {
                    props += RoadProp(
                        id = propId++,
                        kind = RoadPropKind.NITRO_CANISTER,
                        laneX = lane,
                        distanceMeters = cursor
                    )
                }
                roll < 0.84f -> {
                    props += RoadProp(
                        id = propId++,
                        kind = RoadPropKind.BOOST_PAD,
                        laneX = lane,
                        distanceMeters = cursor
                    )
                }
                else -> {
                    props += RoadProp(
                        id = propId++,
                        kind = RoadPropKind.GOLD_COIN,
                        laneX = lane,
                        distanceMeters = cursor
                    )
                }
            }
            cursor += stepBase + rng.nextFloat() * 44f
        }

        return RoadRashWorldState(
            stage = stage,
            timeLeftSec = stage.timeLimitSec,
            rank = stage.rivalCount + 1,
            rivals = rivals,
            props = props
        )
    }

    fun step(
        state: RoadRashWorldState,
        input: RoadRashInput,
        dtRaw: Float
    ): RoadRashWorldState {
        if (state.status != RoadRashStatus.RACING) return state
        val dt = dtRaw.coerceIn(0.001f, 0.045f)

        var hp = state.playerHp
        var nitro = state.playerNitro
        var speed = state.playerSpeedMps
        var laneX = state.playerLaneX
        var lean = state.playerLean
        var dist = state.playerDistance
        var crashTimer = (state.crashTimer - dt).coerceAtLeast(0f)
        var wobbleTimer = (state.wobbleTimer - dt).coerceAtLeast(0f)
        var attackSide = state.attackSide
        var attackStyle = state.attackStyle
        var attackTimer = (state.attackTimer - dt).coerceAtLeast(0f)
        var attackHitDealt = state.attackHitDealt
        if (attackTimer <= 0f) {
            attackSide = RoadAttackSide.NONE
            attackHitDealt = false
        }
        var score = state.score
        var knockouts = state.knockouts
        var shake = (state.screenShake - dt * 24f).coerceAtLeast(0f)
        val newPopups = state.popups
            .map { it.copy(age = it.age + dt) }
            .filter { it.age < it.duration }
            .toMutableList()

        // Time countdown
        val timeLeft = (state.timeLeftSec - dt).coerceAtLeast(0f)

        // Attack triggers (Punch & Kick on either side)
        if (crashTimer <= 0f && attackTimer <= 0f) {
            when {
                input.punchLeftJustPressed -> {
                    attackSide = RoadAttackSide.LEFT
                    attackStyle = RoadAttackStyle.PUNCH
                    attackTimer = ATTACK_DURATION_SEC
                    attackHitDealt = false
                }
                input.kickLeftJustPressed -> {
                    attackSide = RoadAttackSide.LEFT
                    attackStyle = RoadAttackStyle.KICK
                    attackTimer = ATTACK_DURATION_SEC
                    attackHitDealt = false
                }
                input.kickRightJustPressed -> {
                    attackSide = RoadAttackSide.RIGHT
                    attackStyle = RoadAttackStyle.KICK
                    attackTimer = ATTACK_DURATION_SEC
                    attackHitDealt = false
                }
                input.punchRightJustPressed -> {
                    attackSide = RoadAttackSide.RIGHT
                    attackStyle = RoadAttackStyle.PUNCH
                    attackTimer = ATTACK_DURATION_SEC
                    attackHitDealt = false
                }
            }
        }

        // Player longitudinal acceleration & Nitro
        val usingNitro = crashTimer <= 0f && input.nitro && nitro > 2f && !input.brake
        if (usingNitro) {
            nitro = (nitro - dt * 26f).coerceAtLeast(0f)
        } else {
            nitro = (nitro + dt * 4.5f).coerceAtMost(100f)
        }

        val offRoad = abs(laneX) > 1.02f
        if (crashTimer > 0f) {
            speed = (speed - dt * 36f).coerceAtLeast(0f)
        } else {
            val targetMax = when {
                offRoad -> 32f
                usingNitro -> NITRO_TOP_SPEED_MPS + state.stage.level * 0.4f
                else -> BASE_TOP_SPEED_MPS + state.stage.level * 0.35f
            }
            if (input.brake) {
                speed = (speed - dt * 42f).coerceAtLeast(MIN_RACE_SPEED_MPS)
            } else if (speed < targetMax) {
                val accel = if (usingNitro) 44f else 22f
                speed = (speed + accel * dt).coerceAtMost(targetMax)
            } else {
                speed = (speed - dt * 22f).coerceAtLeast(targetMax)
            }
        }

        // Centrifugal pull on curves + steering
        val curve = curveAt(dist, state.stage.level)
        val steerInput = if (crashTimer > 0f) {
            0f
        } else if (wobbleTimer > 0f) {
            sin(wobbleTimer * 24f) * 0.85f + input.steer * 0.35f
        } else {
            input.steer.coerceIn(-1f, 1f)
        }
        val speedFactor = (speed / BASE_TOP_SPEED_MPS).coerceIn(0.35f, 1.25f)
        laneX += steerInput * dt * 1.95f * speedFactor
        laneX -= curve * speedFactor * dt * 0.32f
        laneX = laneX.coerceIn(-1.38f, 1.38f)

        val targetLean = if (crashTimer > 0f) 0f else steerInput.coerceIn(-1f, 1f)
        lean += (targetLean - lean) * (dt * 12f).coerceAtMost(1f)
        val wheelie = if (usingNitro && crashTimer <= 0f) 1f else (state.wheelieAmount - dt * 4f).coerceAtLeast(0f)

        dist += speed * dt
        score += (speed * dt * 0.45f).toInt()

        // Step traffic & pickups
        val updatedProps = state.props.map { prop ->
            if (prop.collected) return@map prop
            val movedDist = prop.distanceMeters + prop.speedMps * dt
            var updated = prop.copy(distanceMeters = movedDist)

            val dz = movedDist - dist
            val dx = prop.laneX - laneX
            when (prop.kind) {
                RoadPropKind.TRAFFIC_SEDAN, RoadPropKind.TRAFFIC_TRUCK -> {
                    val halfWidth = if (prop.kind == RoadPropKind.TRAFFIC_TRUCK) 0.29f else 0.23f
                    if (crashTimer <= 0f && abs(dz) < 3.6f && abs(dx) < halfWidth) {
                        // Crash collision with highway traffic!
                        hp = (hp - 26f).coerceAtLeast(0f)
                        crashTimer = CRASH_DURATION_SEC
                        speed *= 0.35f
                        shake = 12f
                        newPopups += RoadPopup("CRASH!", colorArgb = 0xFFFF5252L)
                        updated = updated.copy(collected = true)
                    } else if (!prop.nearMissed && dz in -4.2f..-1.5f && abs(dx) in halfWidth..(halfWidth + 0.25f)) {
                        score += 100
                        newPopups += RoadPopup("NEAR MISS +100", colorArgb = 0xFF40E0D0L)
                        updated = updated.copy(nearMissed = true)
                    }
                }
                RoadPropKind.OIL_SLICK -> {
                    if (crashTimer <= 0f && wobbleTimer <= 0f && abs(dz) < 2.6f && abs(dx) < 0.22f) {
                        wobbleTimer = 0.75f
                        speed *= 0.82f
                        shake = 5f
                        newPopups += RoadPopup("OIL SLICK!", colorArgb = 0xFFFF9100L)
                        updated = updated.copy(collected = true)
                    }
                }
                RoadPropKind.NITRO_CANISTER -> {
                    if (abs(dz) < 3.0f && abs(dx) < 0.26f) {
                        nitro = (nitro + 35f).coerceAtMost(100f)
                        score += 120
                        newPopups += RoadPopup("NITRO +35", colorArgb = 0xFF00E5FFL)
                        updated = updated.copy(collected = true)
                    }
                }
                RoadPropKind.BOOST_PAD -> {
                    if (abs(dz) < 3.2f && abs(dx) < 0.28f) {
                        speed = (speed + 18f).coerceAtMost(NITRO_TOP_SPEED_MPS)
                        nitro = (nitro + 12f).coerceAtMost(100f)
                        score += 150
                        newPopups += RoadPopup("TURBO BOOST!", colorArgb = 0xFF76FF03L)
                        updated = updated.copy(collected = true)
                    }
                }
                RoadPropKind.GOLD_COIN -> {
                    if (abs(dz) < 2.8f && abs(dx) < 0.26f) {
                        score += 150
                        newPopups += RoadPopup("+150", colorArgb = 0xFFFFD54FL)
                        updated = updated.copy(collected = true)
                    }
                }
            }
            updated
        }

        // Step rivals + Bike Combat
        val updatedRivals = state.rivals.map { rival ->
            if (rival.crashTimer > 0f) {
                val nextCrash = (rival.crashTimer - dt).coerceAtLeast(0f)
                val recoveredHp = if (nextCrash == 0f) 75f else rival.hp
                return@map rival.copy(
                    crashTimer = nextCrash,
                    hp = recoveredHp,
                    speedMps = (rival.speedMps - dt * 28f).coerceAtLeast(8f),
                    hitFlashTimer = (rival.hitFlashTimer - dt).coerceAtLeast(0f)
                )
            }

            // Rubber-banded AI speed so races stay exciting
            val leadGap = rival.distanceMeters - dist
            val rubberFactor = when {
                leadGap > 140f -> 0.84f
                leadGap < -110f -> 1.12f
                else -> 1.0f
            }
            val desiredSpeed = rival.maxSpeedMps * rubberFactor
            var rSpeed = rival.speedMps + ((desiredSpeed - rival.speedMps) * dt * 2.2f)

            // Gentle weaving + chase player slightly on hard levels
            var rLane = rival.laneX
            val targetLane = if (state.stage.isHardLevel && abs(leadGap) < 25f) {
                (laneX + if (rival.id % 2 == 0) 0.28f else -0.28f).coerceIn(-0.82f, 0.82f)
            } else {
                sin((rival.distanceMeters * 0.025f + rival.id * 1.4f)).toFloat() * 0.68f
            }
            rLane += (targetLane - rLane) * (dt * 1.4f)

            var rDist = rival.distanceMeters + rSpeed * dt
            var rHp = rival.hp
            var rCrash = 0f
            var rFlash = (rival.hitFlashTimer - dt).coerceAtLeast(0f)
            var rAtkCd = (rival.attackCooldown - dt).coerceAtLeast(0f)

            val dz = rDist - dist
            val dx = rLane - laneX

            // Player combat punch/kick check!
            if (attackSide != RoadAttackSide.NONE && !attackHitDealt && abs(dz) < 5.5f) {
                val inStrikeSide = when (attackSide) {
                    RoadAttackSide.LEFT -> dx in -0.52f..0.06f
                    RoadAttackSide.RIGHT -> dx in -0.06f..0.52f
                    RoadAttackSide.NONE -> false
                }
                if (inStrikeSide) {
                    attackHitDealt = true
                    rHp -= 45f
                    rFlash = 0.28f
                    shake = 7f
                    val pushDir = if (attackSide == RoadAttackSide.LEFT) -0.34f else 0.34f
                    rLane = (rLane + pushDir).coerceIn(-1.05f, 1.05f)
                    if (rHp <= 0f) {
                        rCrash = 2.6f
                        rSpeed *= 0.35f
                        knockouts++
                        score += 600
                        nitro = (nitro + 18f).coerceAtMost(100f)
                        newPopups += RoadPopup("${rival.name} KO! +600", colorArgb = 0xFFFFD54FL)
                    } else {
                        score += 200
                        newPopups += RoadPopup("SMASH! +200", colorArgb = 0xFFFF6E40L)
                    }
                }
            }

            // Aggressive rival bash if riding side-by-side
            if (rCrash <= 0f && crashTimer <= 0f && abs(dz) < 3.0f && abs(dx) < 0.26f && rAtkCd <= 0f) {
                hp = (hp - if (state.stage.isHardLevel) 16f else 10f).coerceAtLeast(0f)
                rAtkCd = if (state.stage.isHardLevel) 2.2f else 3.4f
                wobbleTimer = 0.4f
                shake = 6f
                newPopups += RoadPopup("${rival.name} BASHED YOU!", colorArgb = 0xFFFF5252L)
            }

            rival.copy(
                laneX = rLane,
                targetLaneX = targetLane,
                distanceMeters = rDist,
                speedMps = rSpeed,
                hp = rHp,
                crashTimer = rCrash,
                hitFlashTimer = rFlash,
                attackCooldown = rAtkCd
            )
        }

        // Compute race position (1 = ahead of everyone)
        val currentRank = 1 + updatedRivals.count { it.distanceMeters > dist }

        val finalStatus = when {
            hp <= 0f -> RoadRashStatus.CRASHED_OUT
            dist >= state.stage.trackLengthMeters -> {
                if (currentRank <= state.stage.targetFinishRank) {
                    RoadRashStatus.WON
                } else {
                    // Passed finish line below target rank
                    RoadRashStatus.TIME_UP
                }
            }
            timeLeft <= 0f -> RoadRashStatus.TIME_UP
            else -> RoadRashStatus.RACING
        }

        val finishBonus = if (finalStatus == RoadRashStatus.WON) {
            (timeLeft * 35f).toInt() + (knockouts * 250) + (state.stage.rivalCount - currentRank + 1) * 300
        } else {
            0
        }

        return state.copy(
            status = finalStatus,
            playerLaneX = laneX,
            playerLean = lean,
            playerDistance = dist.coerceAtMost(state.stage.trackLengthMeters),
            playerSpeedMps = speed,
            playerHp = hp,
            playerNitro = nitro,
            isNitroActive = usingNitro,
            wheelieAmount = wheelie,
            wobbleTimer = wobbleTimer,
            crashTimer = crashTimer,
            attackSide = attackSide,
            attackStyle = attackStyle,
            attackTimer = attackTimer,
            attackHitDealt = attackHitDealt,
            timeLeftSec = timeLeft,
            score = score + finishBonus,
            knockouts = knockouts,
            rank = currentRank,
            rivals = updatedRivals,
            props = updatedProps,
            popups = newPopups,
            screenShake = shake
        )
    }
}
