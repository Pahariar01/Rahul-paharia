package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.MatchRecord
import com.example.data.MatchRepository
import com.example.physics.CarromPhysics
import com.example.physics.Piece
import com.example.physics.PieceType
import com.example.physics.PocketEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class GameState {
    INTRO_MENU,
    SETUP_STRIKER,
    AIMING,
    PHYSICS_RUNNING,
    GAME_OVER
}

data class CarromUiState(
    val gameState: GameState = GameState.INTRO_MENU,
    val gameMode: String = "Player vs AI", // "Player vs AI", "Player vs Player", "Free Pool"
    val aiDifficulty: String = "Medium", // "Easy", "Medium", "Hard"
    val pieces: List<Piece> = emptyList(),
    val activePlayer: Int = 1, // 1 for Player 1 (White), 2 for Player 2 (Black) or AI (Black)
    val player1Score: Int = 0,
    val player2Score: Int = 0,
    val queenPocketedBy: Int = 0, // 1 or 2, 0 otherwise
    val queenCoverNeeded: Boolean = false,
    val notification: String = "Choose a category and start playing!",
    val isAiTurn: Boolean = false,
    val aiTargetX: Float? = null,
    val aiTargetY: Float? = null,
    val strikerSliderX: Float = 250f, // 80f to 420f
    val sliderEnabled: Boolean = true,
    val totalShots: Int = 0,
    val statsList: List<MatchRecord> = emptyList()
)

class CarromViewModel(application: Application) : AndroidViewModel(application) {
    
    private val database = AppDatabase.getDatabase(application)
    private val repository = MatchRepository(database.matchDao())

    private val _uiState = MutableStateFlow(CarromUiState())
    val uiState: StateFlow<CarromUiState> = _uiState.asStateFlow()

    private var physicsJob: Job? = null
    private var gameTimeStart: Long = 0

    init {
        // Load past match records
        viewModelScope.launch {
            repository.allMatches.collect { records ->
                _uiState.value = _uiState.value.copy(statsList = records)
            }
        }
    }

    fun selectGameMode(mode: String) {
        _uiState.value = _uiState.value.copy(gameMode = mode)
    }

    fun selectDifficulty(difficulty: String) {
        _uiState.value = _uiState.value.copy(aiDifficulty = difficulty)
    }

    fun startNewGame() {
        gameTimeStart = System.currentTimeMillis()
        val initialPieces = CarromPhysics.createInitialPieces()
        
        _uiState.value = _uiState.value.copy(
            gameState = GameState.SETUP_STRIKER,
            pieces = initialPieces,
            activePlayer = 1,
            player1Score = 0,
            player2Score = 0,
            queenPocketedBy = 0,
            queenCoverNeeded = false,
            notification = "Game started! Player 1 (White), adjust striker and aim.",
            isAiTurn = false,
            strikerSliderX = 250f,
            sliderEnabled = true,
            totalShots = 0
        )
        
        resetStrikerForTurn()
    }

    fun exitToMenu() {
        physicsJob?.cancel()
        _uiState.value = _uiState.value.copy(gameState = GameState.INTRO_MENU)
    }

    fun clearStats() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    /**
     * Updates striker x position as player moves baseline slider
     */
    fun updateStrikerPosition(x: Float, isAiCall: Boolean = false) {
        if (_uiState.value.gameState != GameState.SETUP_STRIKER && _uiState.value.gameState != GameState.AIMING) return
        if (!isAiCall && _uiState.value.isAiTurn) return

        val clampedX = x.coerceIn(80f, 420f)
        val updatedPieces = _uiState.value.pieces.map { piece ->
            if (piece.type == PieceType.STRIKER) {
                val baselineY = if (_uiState.value.activePlayer == 1) 400f else 100f
                piece.copy(x = clampedX, y = baselineY, vx = 0f, vy = 0f, pocketed = false)
            } else {
                piece
            }
        }
        _uiState.value = _uiState.value.copy(
            strikerSliderX = clampedX,
            pieces = updatedPieces
        )
    }

    /**
     * Proceeds to AIMING state when user touches the striker directly or locks positioning
     */
    fun setAimingState(aiming: Boolean) {
        val currentState = _uiState.value.gameState
        if (aiming && currentState == GameState.SETUP_STRIKER) {
            _uiState.value = _uiState.value.copy(gameState = GameState.AIMING)
        } else if (!aiming && currentState == GameState.AIMING) {
            _uiState.value = _uiState.value.copy(gameState = GameState.SETUP_STRIKER)
        }
    }

    /**
     * Strikes the striker with computed speeds
     */
    fun fireStriker(vx: Float, vy: Float) {
        if (_uiState.value.gameState != GameState.AIMING && _uiState.value.gameState != GameState.SETUP_STRIKER) return
        
        // Setup pieces with the initial velocity
        val updatedPieces = _uiState.value.pieces.map { piece ->
            if (piece.type == PieceType.STRIKER) {
                piece.copy(vx = vx, vy = vy, pocketed = false)
            } else {
                piece
            }
        }

        _uiState.value = _uiState.value.copy(
            pieces = updatedPieces,
            gameState = GameState.PHYSICS_RUNNING,
            sliderEnabled = false,
            totalShots = _uiState.value.totalShots + 1,
            notification = "Striker shot fired! Calculating physics..."
        )

        runPhysicsLoop()
    }

    /**
     * Executes asynchronous physics simulation steps inside standard coroutines until everything stops.
     */
    private fun runPhysicsLoop() {
        physicsJob?.cancel()
        physicsJob = viewModelScope.launch {
            val piecesToSimulate = _uiState.value.pieces.map { it.copyPiece() }
            val accumulatedPocketEvents = mutableListOf<PocketEvent>()

            var loops = 0
            // Run physics for up to 300 steps (or frame duration) to avoid infinite movement bugs
            while (loops < 400) {
                val events = CarromPhysics.performPhysicsTick(piecesToSimulate, subSteps = 6, dt = 0.016f)
                accumulatedPocketEvents.addAll(events)
                
                // Emitting intermediate positions back to UI for high-fidelity fluid motion!
                _uiState.value = _uiState.value.copy(
                    pieces = piecesToSimulate.map { it.copyPiece() }
                )
                
                if (CarromPhysics.areAllPiecesSleeping(piecesToSimulate)) {
                    break
                }
                delay(12) // (~60-80 FPS render speed)
                loops++
            }

            // Bring to complete sudden stop
            piecesToSimulate.forEach {
                it.vx = 0f
                it.vy = 0f
            }
            _uiState.value = _uiState.value.copy(
                pieces = piecesToSimulate.map { it.copyPiece() }
            )

            resolveTurn(accumulatedPocketEvents)
        }
    }

    /**
     * Analyzes turn results, scores, fouls, Queen-cover obligations and alternates turns.
     */
    private fun resolveTurn(events: List<PocketEvent>) {
        val currState = _uiState.value
        val currentPlayer = currState.activePlayer

        var p1ScoreDelta = 0
        var p2ScoreDelta = 0
        var whitePocketed = 0
        var blackPocketed = 0
        var queenPocketed = false
        var strikerPocketed = false

        for (e in events) {
            when (e.pieceType) {
                PieceType.WHITE -> {
                    p1ScoreDelta += 1
                    whitePocketed += 1
                }
                PieceType.BLACK -> {
                    p2ScoreDelta += 1
                    blackPocketed += 1
                }
                PieceType.QUEEN -> {
                    queenPocketed = true
                }
                PieceType.STRIKER -> {
                    strikerPocketed = true
                }
            }
        }

        // Target determinations
        val mainActiveTargetHits = if (currentPlayer == 1) whitePocketed else blackPocketed
        val opponentTargetHits = if (currentPlayer == 1) blackPocketed else whitePocketed

        var nextPlayer = currentPlayer
        var nextQueenCoverNeeded = currState.queenCoverNeeded
        var nextQueenPocketedBy = currState.queenPocketedBy
        var msg = ""

        var updatedPieces = currState.pieces.map { it.copyPiece() }

        // Rule Check 1: Striker Pocketed (FOUL)
        if (strikerPocketed) {
            msg = "Foul! Striker pocketed. "
            // Penalty: Return a previously pocketed coin of the active player to center
            val userColorType = if (currentPlayer == 1) PieceType.WHITE else PieceType.BLACK
            val pocketedCoin = updatedPieces.firstOrNull { it.type == userColorType && it.pocketed }
            if (pocketedCoin != null) {
                pocketedCoin.pocketed = false
                pocketedCoin.x = 250f + ((-15..15).random())
                pocketedCoin.y = 250f + ((-15..15).random())
                msg += "Penalty: Coin returned to center. "
                if (currentPlayer == 1) p1ScoreDelta -= 1 else p2ScoreDelta -= 1
            }
            
            // If Queen was in pocketed-but-not-covered state, and we foul, Queen returns as well!
            if (currState.queenCoverNeeded && currState.queenPocketedBy == currentPlayer) {
                val queen = updatedPieces.firstOrNull { it.type == PieceType.QUEEN }
                if (queen != null) {
                    queen.pocketed = false
                    queen.x = 250f
                    queen.y = 250f
                }
                nextQueenCoverNeeded = false
                nextQueenPocketedBy = 0
                msg += "Queen returned to center. "
            }

            // Foul always swaps turn, except in Free Pool
            if (currState.gameMode != "Free Pool") {
                nextPlayer = if (currentPlayer == 1) 2 else 1
            }
        } else {
            // Rule Check 2: Queen events
            if (queenPocketed) {
                nextQueenCoverNeeded = true
                nextQueenPocketedBy = currentPlayer
                msg = "Queen Pocketed by Player $currentPlayer! Must COVER on the next shot."
                nextPlayer = currentPlayer // gets another turn to attempt cover
            } else if (currState.queenCoverNeeded && currState.queenPocketedBy == currentPlayer) {
                // Active player was in the process of covering
                if (mainActiveTargetHits > 0) {
                    // Successful Cover!
                    nextQueenCoverNeeded = false
                    nextQueenPocketedBy = 0
                    if (currentPlayer == 1) p1ScoreDelta += 3 else p2ScoreDelta += 3
                    msg = "Queen COVERED! Awesome! (+3 Pts). "
                    nextPlayer = currentPlayer // keep turn
                } else {
                    // Failed to cover! Queen is returned to center
                    val queen = updatedPieces.firstOrNull { it.type == PieceType.QUEEN }
                    if (queen != null) {
                        queen.pocketed = false
                        queen.x = 250f
                        queen.y = 250f
                    }
                    nextQueenCoverNeeded = false
                    nextQueenPocketedBy = 0
                    msg = "Failed to cover Queen! Returned to center. "
                    nextPlayer = if (currentPlayer == 1) 2 else 1
                }
            } else {
                // Rule Check 3: Standard target hits
                if (currState.gameMode == "Free Pool") {
                    msg = "Shot complete! Practice mode."
                } else {
                    if (mainActiveTargetHits > 0) {
                        // Success! Active player pocketed their own color, they retain their turn!
                        msg = "Player $currentPlayer pocketed target coin! Extra Turn."
                        nextPlayer = currentPlayer
                    } else if (opponentTargetHits > 0) {
                        // Pocketed opponent's coin, swap turn but point counts
                        msg = "Oops! Pocketed opponent's coin. Handing turn over."
                        nextPlayer = if (currentPlayer == 1) 2 else 1
                    } else {
                        // Empty shot, swap turn
                        msg = "No coins pocketed. Turning turn over."
                        nextPlayer = if (currentPlayer == 1) 2 else 1
                    }
                }
            }
        }

        // Score summation (clamped at 0 to avoid negative score displays)
        val finalP1Score = (currState.player1Score + p1ScoreDelta).coerceAtLeast(0)
        val finalP2Score = (currState.player2Score + p2ScoreDelta).coerceAtLeast(0)

        // Rule Check 4: Check Game Over conditions
        // Standard Carrom counts: 9 White coins total, 9 Black coins total.
        val whiteLeft = updatedPieces.count { it.type == PieceType.WHITE && !it.pocketed }
        val blackLeft = updatedPieces.count { it.type == PieceType.BLACK && !it.pocketed }
        val queenOnBoard = updatedPieces.any { it.type == PieceType.QUEEN && !it.pocketed }

        val isGameOver = (currState.gameMode != "Free Pool") &&
                (whiteLeft == 0 || blackLeft == 0 || (whiteLeft == 0 && blackLeft == 0 && !queenOnBoard))

        if (isGameOver) {
            // Determine winner
            val winnerName = if (finalP1Score > finalP2Score) {
                "Player 1"
            } else if (finalP2Score > finalP1Score) {
                if (currState.gameMode == "Player vs AI") "AI" else "Player 2"
            } else {
                "Tie"
            }

            _uiState.value = currState.copy(
                pieces = updatedPieces,
                player1Score = finalP1Score,
                player2Score = finalP2Score,
                gameState = GameState.GAME_OVER,
                notification = "GAME OVER!! Winner: $winnerName! (Final: $finalP1Score to $finalP2Score)"
            )

            // Save match details to SQLite Room Database
            saveMatchStats(winnerName, finalP1Score, finalP2Score)
        } else {
            // Regular play state update
            _uiState.value = currState.copy(
                pieces = updatedPieces,
                player1Score = finalP1Score,
                player2Score = finalP2Score,
                activePlayer = nextPlayer,
                queenCoverNeeded = nextQueenCoverNeeded,
                queenPocketedBy = nextQueenPocketedBy,
                gameState = GameState.SETUP_STRIKER,
                sliderEnabled = true,
                notification = msg
            )

            resetStrikerForTurn()

            // AI Shoot Sequence Trigger
            if (nextPlayer == 2 && currState.gameMode == "Player vs AI" && !isGameOver) {
                triggerAiTurn()
            }
        }
    }

    /**
     * Resets striker to appropriate position and zeroes out velocities
     */
    private fun resetStrikerForTurn() {
        val nextPlayer = _uiState.value.activePlayer
        val baselineY = if (nextPlayer == 1) 400f else 100f
        
        val updatedPieces = _uiState.value.pieces.map { piece ->
            if (piece.type == PieceType.STRIKER) {
                piece.copy(x = 250f, y = baselineY, vx = 0f, vy = 0f, pocketed = false)
            } else {
                piece
            }
        }
        _uiState.value = _uiState.value.copy(
            strikerSliderX = 250f,
            pieces = updatedPieces
        )
    }

    /**
     * Executes AI target scouting, horizontal sliding, and angle/force striking with random skill-based error.
     */
    private fun triggerAiTurn() {
        android.util.Log.d("AI_TURN", "triggerAiTurn called! ActivePlayer = ${_uiState.value.activePlayer}, GameState = ${_uiState.value.gameState}")
        _uiState.value = _uiState.value.copy(
            isAiTurn = true,
            notification = "AI is thinking and aiming..."
        )

        viewModelScope.launch {
            delay(1500) // Simulate cognitive thinking delay

            val currPieces = _uiState.value.pieces
            val difficulty = _uiState.value.aiDifficulty

            // AI's target is BLACK coins.
            val targetCoins = currPieces.filter { it.type == PieceType.BLACK && !it.pocketed }
            
            // Fallback targets if no target coins are active
            val fallbackCoins = currPieces.filter { !it.pocketed && it.type != PieceType.STRIKER }

            val chosenTarget = targetCoins.randomOrNull() ?: fallbackCoins.randomOrNull()

            if (chosenTarget == null) {
                // No target coin remaining, just random fire
                android.util.Log.d("AI_TURN", "chosenTarget is null, executing backup random fire")
                _uiState.value = _uiState.value.copy(
                    gameState = GameState.AIMING,
                    isAiTurn = false
                )
                fireStriker(0f, 15f)
                return@launch
            }

            // Calculate striking horizontal slide location and aiming angle
            val targetX = chosenTarget.x
            val targetY = chosenTarget.y
            val aiBaselineY = 100f // Top baseline

            // Slide AI striker close to target horizontally and set target coordinates
            val aiSliderX = targetX.coerceIn(100f, 400f)
            android.util.Log.d("AI_TURN", "Chosen target coin at ($targetX, $targetY). Sliding striker to $aiSliderX")
            
            _uiState.value = _uiState.value.copy(
                aiTargetX = targetX,
                aiTargetY = targetY
            )
            updateStrikerPosition(aiSliderX, isAiCall = true)

            delay(1200) // Simulate alignment pause and aiming lock

            // Calculate vector from striker to target
            val dx = targetX - aiSliderX
            val dy = targetY - aiBaselineY
            val dist = sqrt(dx * dx + dy * dy)
            val baseAngle = atan2(dy, dx)

            // Inject difficulty-specific error tolerances
            var angleError = 0f
            var forceVariance = 1.0f

            when (difficulty) {
                "Easy" -> {
                    angleError = ((-25..25).random() / 180f) * 3.14159f
                    forceVariance = (45..95).random() / 100f
                }
                "Medium" -> {
                    angleError = ((-9..9).random() / 180f) * 3.14159f
                    forceVariance = (75..110).random() / 100f
                }
                "Hard" -> {
                    angleError = ((-1..1).random() / 180f) * 3.14159f
                    forceVariance = (95..120).random() / 100f
                }
            }

            val finalAngle = baseAngle + angleError
            // Calculate striking force based on distance with a realistic profile that slides beautifully
            val strikingSpeed = (dist * 0.50f).coerceIn(45f, 125f) * forceVariance

            val finalVx = strikingSpeed * cos(finalAngle)
            val finalVy = strikingSpeed * sin(finalAngle)

            android.util.Log.d("AI_TURN", "Firing AI shot! Vx: $finalVx, Vy: $finalVy")

            // Engage direct fire and clear target coordinates
            _uiState.value = _uiState.value.copy(
                gameState = GameState.AIMING,
                isAiTurn = false,
                aiTargetX = null,
                aiTargetY = null
            )
            
            fireStriker(finalVx, finalVy)
        }
    }

    /**
     * Persists completed match records into local Room database.
     */
    private fun saveMatchStats(winner: String, keyScore1: Int, keyScore2: Int) {
        viewModelScope.launch {
            val gameSecs = ((System.currentTimeMillis() - gameTimeStart) / 1000).toInt()
            val finalModeStr = if (_uiState.value.gameMode == "Player vs AI") {
                "Player vs AI (${_uiState.value.aiDifficulty})"
            } else {
                _uiState.value.gameMode
            }

            repository.insertMatch(
                MatchRecord(
                    gameMode = finalModeStr,
                    player1Score = keyScore1,
                    player2Score = keyScore2,
                    winner = winner,
                    durationSeconds = gameSecs
                )
            )
        }
    }
}
