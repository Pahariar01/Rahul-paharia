package com.example.physics

import kotlin.math.sqrt

enum class PieceType {
    WHITE, BLACK, QUEEN, STRIKER
}

data class Piece(
    val id: Int,
    val type: PieceType,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val radius: Float,
    val mass: Float,
    var pocketed: Boolean = false
) {
    fun copyPiece(): Piece {
        return Piece(id, type, x, y, vx, vy, radius, mass, pocketed)
    }
}

data class PocketEvent(
    val pieceId: Int,
    val pieceType: PieceType
)

object CarromPhysics {
    // Coordinate box: 0.0f to 500.0f
    const val BOARD_SIZE = 500f
    const val BOARD_MIN = 25f
    const val BOARD_MAX = 475f
    
    // Friction coefficient per update sub-step (powder level simulation)
    const val FRICTION_DECAY = 0.9985f
    
    // Bounciness elasticity rest values
    const val WOOD_RESTITUTION = 0.85f
    const val COIN_RESTITUTION = 0.90f
    
    // Pocket details
    const val POCKET_RADIUS = 24f
    val POCKETS = listOf(
        Pair(35f, 35f),
        Pair(465f, 35f),
        Pair(35f, 465f),
        Pair(465f, 465f)
    )

    fun createInitialPieces(): List<Piece> {
        val list = mutableListOf<Piece>()
        var idCounter = 1

        // 1. Queen at absolute center
        list.add(Piece(
            id = idCounter++,
            type = PieceType.QUEEN,
            x = 250f,
            y = 250f,
            vx = 0f,
            vy = 0f,
            radius = 12f,
            mass = 1.0f
        ))

        // 2. Inner circle: 6 coins at radius 24.5f (alternating)
        val innerRadius = 24.5f
        val innerTypes = listOf(
            PieceType.WHITE, PieceType.BLACK,
            PieceType.WHITE, PieceType.BLACK,
            PieceType.WHITE, PieceType.BLACK
        )
        for (i in 0 until 6) {
            val angleRad = Math.toRadians((i * 60.0)).toFloat()
            val px = 250f + innerRadius * kotlin.math.cos(angleRad)
            val py = 250f + innerRadius * kotlin.math.sin(angleRad)
            list.add(Piece(
                id = idCounter++,
                type = innerTypes[i],
                x = px,
                y = py,
                vx = 0f,
                vy = 0f,
                radius = 12f,
                mass = 1.0f
            ))
        }

        // 3. Outer circle: 12 coins at radius 49.0f (alternating)
        val outerRadius = 49.0f
        val outerTypes = listOf(
            PieceType.BLACK, PieceType.WHITE, PieceType.BLACK, PieceType.WHITE,
            PieceType.BLACK, PieceType.WHITE, PieceType.BLACK, PieceType.WHITE,
            PieceType.BLACK, PieceType.WHITE, PieceType.BLACK, PieceType.WHITE
        )
        for (i in 0 until 12) {
            val angleRad = Math.toRadians((i * 30.0)).toFloat()
            val px = 250f + outerRadius * kotlin.math.cos(angleRad)
            val py = 250f + outerRadius * kotlin.math.sin(angleRad)
            list.add(Piece(
                id = idCounter++,
                type = outerTypes[i],
                x = px,
                y = py,
                vx = 0f,
                vy = 0f,
                radius = 12f,
                mass = 1.0f
            ))
        }

        // 4. Striker (Heavier & Larger, ID = 99)
        // Positioned initially at center-right on bottom baseline (y = 400)
        list.add(Piece(
            id = 99,
            type = PieceType.STRIKER,
            x = 250f,
            y = 400f,
            vx = 0f,
            vy = 0f,
            radius = 17f,
            mass = 3.0f,
            pocketed = false
        ))

        return list
    }

    /**
     * Executes several physical ticks (sub-steps) for stability (prevents tunneling).
     * Modifies the list in-place and returns any pocket events that occurred.
     */
    fun performPhysicsTick(pieces: List<Piece>, subSteps: Int = 4, dt: Float = 0.015f): List<PocketEvent> {
        val pocketEvents = mutableListOf<PocketEvent>()
        val stepDt = dt / subSteps

        repeat(subSteps) {
            // 1. Position update
            for (p in pieces) {
                if (p.pocketed) continue
                p.x += p.vx * stepDt
                p.y += p.vy * stepDt
            }

            // 2. Wooden Cushion rebounds
            for (p in pieces) {
                if (p.pocketed) continue
                val minX = BOARD_MIN + p.radius
                val maxX = BOARD_MAX - p.radius
                val minY = BOARD_MIN + p.radius
                val maxY = BOARD_MAX - p.radius

                if (p.x < minX) {
                    p.x = minX
                    p.vx = -p.vx * WOOD_RESTITUTION
                } else if (p.x > maxX) {
                    p.x = maxX
                    p.vx = -p.vx * WOOD_RESTITUTION
                }

                if (p.y < minY) {
                    p.y = minY
                    p.vy = -p.vy * WOOD_RESTITUTION
                } else if (p.y > maxY) {
                    p.y = maxY
                    p.vy = -p.vy * WOOD_RESTITUTION
                }
            }

            // 3. Elastic Circle to Circle Collisions
            for (i in pieces.indices) {
                val p1 = pieces[i]
                if (p1.pocketed) continue
                for (j in i + 1 until pieces.size) {
                    val p2 = pieces[j]
                    if (p2.pocketed) continue

                    val dx = p2.x - p1.x
                    val dy = p2.y - p1.y
                    val dist = sqrt(dx * dx + dy * dy)
                    val rSum = p1.radius + p2.radius

                    if (dist < rSum && dist > 0.01f) {
                        // Position correction (push out of overlap to resolve nesting)
                        val overlap = rSum - dist
                        val pushX = (dx / dist) * overlap * 0.5f
                        val pushY = (dy / dist) * overlap * 0.5f

                        p1.x -= pushX
                        p1.y -= pushY
                        p2.x += pushX
                        p2.y += pushY

                        // Standard Elastic Clash Vectors
                        val nx = dx / dist
                        val ny = dy / dist
                        
                        val rvx = p2.vx - p1.vx
                        val rvy = p2.vy - p1.vy
                        val velAlongNormal = rvx * nx + rvy * ny

                        if (velAlongNormal < 0f) {
                            val impulse = -(1f + COIN_RESTITUTION) * velAlongNormal / ( (1f / p1.mass) + (1f / p2.mass) )
                            
                            p1.vx -= (impulse * nx) / p1.mass
                            p1.vy -= (impulse * ny) / p1.mass
                            
                            p2.vx += (impulse * nx) / p2.mass
                            p2.vy += (impulse * ny) / p2.mass
                        }
                    }
                }
            }

            // 4. Trigger pocket detection zones
            for (p in pieces) {
                if (p.pocketed) continue
                for (pocket in POCKETS) {
                    val pdx = p.x - pocket.first
                    val pdy = p.y - pocket.second
                    val dist = sqrt(pdx * pdx + pdy * pdy)
                    // Pockets are 24f radius, coin falls in if center is within 22f of pocket center.
                    if (dist < POCKET_RADIUS - 2f) {
                        p.pocketed = true
                        p.vx = 0f
                        p.vy = 0f
                        pocketEvents.add(PocketEvent(p.id, p.type))
                        break
                    }
                }
            }

            // 5. Linear and quadratic slide friction damping
            for (p in pieces) {
                if (p.pocketed) continue
                p.vx *= FRICTION_DECAY
                p.vy *= FRICTION_DECAY

                val speed = sqrt(p.vx * p.vx + p.vy * p.vy)
                if (speed < 0.10f) {
                    p.vx = 0f
                    p.vy = 0f
                }
            }
        }

        return pocketEvents
    }

    /**
     * Checks if all pieces are settled (at absolute zero speed).
     */
    fun areAllPiecesSleeping(pieces: List<Piece>): Boolean {
        for (p in pieces) {
            if (p.pocketed) continue
            if (p.vx != 0f || p.vy != 0f) {
                return false
            }
        }
        return true
    }
}
