package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.audio.CarromMusicManager
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MatchRecord
import com.example.physics.CarromPhysics
import com.example.physics.Piece
import com.example.physics.PieceType
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.min
import kotlin.math.sqrt

// Color Constants
val BoardFeltColor = Color(0xFFDFD1B8) // Beige felt texture color
val WoodenBorderColor = Color(0xFF3B1E08) // Dark deep walnut
val GoldAccentColor = Color(0xFFD4AF37) // Golden border guides
val IvoryCoinColor = Color(0xFFFFFFFF) // Player 1 (White)
val CharcoalCoinColor = Color(0xFF1E1E1E) // Player 2 / AI (Black)
val RubyQueenColor = Color(0xFFD32F2F) // Ruby Red Queen
val HeavyStrikerColor = Color(0xFFFF9800) // Striker highlighting orange-bronze

@Composable
fun CarromGameScreen(
    viewModel: CarromViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0F0E0D)) // Full screen luxurious solid black-dark felt vibe
            .statusBarsPadding()
            .navigationBarsPadding()
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center
        ) {
            when (uiState.gameState) {
                GameState.INTRO_MENU -> IntroLobbyScreen(
                    uiState = uiState,
                    onModeSelected = viewModel::selectGameMode,
                    onDifficultySelected = viewModel::selectDifficulty,
                    onStartGame = viewModel::startNewGame,
                    onClearStats = viewModel::clearStats
                )
                GameState.SETUP_STRIKER,
                GameState.AIMING,
                GameState.PHYSICS_RUNNING -> CarromActivePlayground(
                    uiState = uiState,
                    onStrikerPosChanged = viewModel::updateStrikerPosition,
                    onSetAimingState = viewModel::setAimingState,
                    onTriggerStrike = viewModel::fireStriker,
                    onExitToMenu = viewModel::exitToMenu
                )
                GameState.GAME_OVER -> GameOverOverlay(
                    uiState = uiState,
                    onRestart = viewModel::startNewGame,
                    onExitToMenu = viewModel::exitToMenu
                )
            }
        }
    }
}

@Composable
fun IntroLobbyScreen(
    uiState: CarromUiState,
    onModeSelected: (String) -> Unit,
    onDifficultySelected: (String) -> Unit,
    onStartGame: () -> Unit,
    onClearStats: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        
        // Polished Title
        Card(
            shape = AnimatedContentTransitionScope.SlideDirection.Up.let { RoundedCornerShape(24.dp) },
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1B18)),
            modifier = Modifier
                .shadow(16.dp, RoundedCornerShape(24.dp))
                .border(2.dp, GoldAccentColor, RoundedCornerShape(24.dp))
                .padding(4.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow, 
                        contentDescription = null, 
                        tint = GoldAccentColor,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "OFFLINE CARROM",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        letterSpacing = 2.sp
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Hyper-Realistic Physics Board Game",
                    fontSize = 12.sp,
                    color = Color.LightGray,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Grid-breaking visual parameters Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("lobby_menu_card"),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141211)),
            shape = RoundedCornerShape(16.dp)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Game Mode Selector
                item {
                    Text(
                        text = "SELECT GAME MODE",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = GoldAccentColor,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Start
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Player vs AI", "Player vs Player", "Free Pool").forEach { mode ->
                            val selected = uiState.gameMode == mode
                            Button(
                                onClick = { onModeSelected(mode) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mode_${mode.lowercase().replace(" ", "_")}_btn"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selected) GoldAccentColor else Color(0xFF2B2623),
                                    contentColor = if (selected) Color.Black else Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = mode,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // AI Difficulty Selection
                if (uiState.gameMode == "Player vs AI") {
                    item {
                        Text(
                            text = "AI DIFFICULTY",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = GoldAccentColor,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Start
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Easy", "Medium", "Hard").forEach { diff ->
                                val selected = uiState.aiDifficulty == diff
                                Button(
                                    onClick = { onDifficultySelected(diff) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("diff_${diff.lowercase()}_btn"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selected) Color(0xFFFF9800) else Color(0xFF2B2623),
                                        contentColor = if (selected) Color.Black else Color.White
                                    )
                                ) {
                                    Text(
                                        text = diff,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Local Music & BGM player
                item {
                    LocalMusicControllerSection()
                }

                // Launch Game Button
                item {
                    Button(
                        onClick = onStartGame,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("play_pvp_btn")
                            .shadow(8.dp, RoundedCornerShape(12.dp)),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF4CAF50),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "START MATCH",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                }

                // Stats Section
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "MATCH STATS HISTORY",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = GoldAccentColor
                        )
                        if (uiState.statsList.isNotEmpty()) {
                            IconButton(
                                onClick = onClearStats,
                                modifier = Modifier
                                    .size(28.dp)
                                    .testTag("stats_clear_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete, 
                                    contentDescription = "Clear stats", 
                                    tint = Color.Red,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }

                if (uiState.statsList.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1B19)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.List,
                                    contentDescription = null,
                                    tint = Color.Gray,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "No games recorded yet. Play a match to register statistics!",
                                    color = Color.Gray,
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(uiState.statsList) { record ->
                        MatchRecordRow(record = record)
                    }
                }
            }
        }
    }
}

@Composable
fun MatchRecordRow(record: MatchRecord) {
    val dateStr = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(record.timestamp))
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1B19)),
        border = BorderStroke(1.dp, Color(0xFF2C2724))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = record.gameMode,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Text(
                    text = dateStr,
                    color = Color.Gray,
                    fontSize = 10.sp
                )
            }
            Text(
                text = "${record.player1Score} - ${record.player2Score}",
                color = GoldAccentColor,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (record.winner == "Player 1") Color(0xFF1B5E20) else Color(0xFFB71C1C)
                ),
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    text = if (record.winner == "Player 1") "WIN" else "LOSE",
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun CarromActivePlayground(
    uiState: CarromUiState,
    onStrikerPosChanged: (Float) -> Unit,
    onSetAimingState: (Boolean) -> Unit,
    onTriggerStrike: (Float, Float) -> Unit,
    onExitToMenu: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current

    // Calculate maximum available square space
    val screenWidth = configuration.screenWidthDp
    val screenHeight = configuration.screenHeightDp
    val boardDim = min(screenWidth, screenHeight - 220).coerceIn(240, 480)

    // Touch positions in Canvas pixels tracking
    var isDragging by remember { mutableStateOf(false) }
    var dragStartOffset by remember { mutableStateOf(Offset.Zero) }
    var dragCurrentOffset by remember { mutableStateOf(Offset.Zero) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0D0C))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Upper Controls Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onExitToMenu) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Exit", tint = Color.LightGray)
            }
            
            Text(
                text = if (uiState.gameMode == "Free Pool") "PRACTICE" else "MODE: ${uiState.gameMode}",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = GoldAccentColor
            )

            IconButton(onClick = { /* Help context dialog */ }) {
                Icon(Icons.Default.Info, contentDescription = "Rules", tint = Color.LightGray)
            }
        }

        // Standard stats summary card (White vs Black)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1917)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Player 1 Details
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Player 1 (White)", color = Color.White, fontSize = 11.sp)
                    Text("${uiState.player1Score}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = GoldAccentColor)
                }
                
                // Turn Status / Alert Indicators
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (uiState.activePlayer == 1) Color(0xFF1B5E20) else Color(0xFFB71C1C)
                    )
                ) {
                    Text(
                        text = if (uiState.isAiTurn) "AI AIMING..." else "P${uiState.activePlayer} TURN",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                // Player 2 or AI details
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val p2Label = if (uiState.gameMode == "Player vs AI") "AI (Black)" else "Player 2 (Black)"
                    Text(p2Label, color = Color.White, fontSize = 11.sp)
                    Text("${uiState.player2Score}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = GoldAccentColor)
                }
            }
        }

        // Notification Prompt Scrollbar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = uiState.notification,
                color = if (uiState.notification.contains("Foul") || uiState.notification.contains("Failed")) Color.Red else Color.LightGray,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Medium
            )
        }

        // THE PHYSICAL CARROM BOARD CANVAS LAYER
        Box(
            modifier = Modifier
                .size(boardDim.dp)
                .background(WoodenBorderColor, RoundedCornerShape(16.dp))
                .border(6.dp, WoodenBorderColor, RoundedCornerShape(16.dp))
                .shadow(12.dp, RoundedCornerShape(16.dp))
                .pointerInput(boardDim, uiState.gameState, uiState.isAiTurn) {
                    if (uiState.gameState == GameState.PHYSICS_RUNNING || uiState.isAiTurn) return@pointerInput

                    detectDragGestures(
                        onDragStart = { startOffset ->
                            // Convert click bounds
                            val sizePx = density.run { boardDim.dp.toPx() }
                            val bx = (startOffset.x / sizePx) * 500f
                            val by = (startOffset.y / sizePx) * 500f

                            // Find striker
                            val striker = uiState.pieces.firstOrNull { it.type == PieceType.STRIKER }
                            if (striker != null && !striker.pocketed) {
                                val dx = bx - striker.x
                                val dy = by - striker.y
                                val touchDist = sqrt(dx * dx + dy * dy)

                                // Check click accuracy: user clicked near striker
                                if (touchDist <= striker.radius * 2.5f) {
                                    isDragging = true
                                    onSetAimingState(true)
                                    dragStartOffset = startOffset
                                    dragCurrentOffset = startOffset
                                }
                            }
                        },
                        onDrag = { change, dragAmount ->
                            if (isDragging) {
                                change.consume()
                                dragCurrentOffset += dragAmount
                            }
                        },
                        onDragEnd = {
                            if (isDragging) {
                                isDragging = false
                                onSetAimingState(false)

                                val sizePx = density.run { boardDim.dp.toPx() }
                                
                                // Drag catapult mathematical vector
                                val dragDx = dragCurrentOffset.x - dragStartOffset.x
                                val dragDy = dragCurrentOffset.y - dragStartOffset.y
                                val dragDist = sqrt(dragDx * dragDx + dragDy * dragDy)

                                if (dragDist > 16f) {
                                    // Scale catapult strike pull factors
                                    // Reverse firing catapult shot angle
                                    val fvx = -dragDx * 0.45f
                                    val fvy = -dragDy * 0.45f
                                    onTriggerStrike(fvx, fvy)
                                }
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                            onSetAimingState(false)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            // Internal felt bounds
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp) // Wood Border Thickness Representation
                    .clip(RoundedCornerShape(6.dp))
                    .background(BoardFeltColor)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val wPx = size.width
                    val hPx = size.height
                    
                    // Ratio from canvas resolution to 500 physics space units
                    val toPxX = { bx: Float -> (bx / 500f) * wPx }
                    val toPxY = { by: Float -> (by / 500f) * hPx }
                    val toPxLen = { len: Float -> (len / 500f) * wPx }

                    // 1. Draw Board Concentric design circles (Felt ornaments)
                    drawCircle(
                        color = Color(0x1F3B1E08),
                        radius = toPxLen(42f),
                        center = Offset(toPxX(250f), toPxY(250f)),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = Color(0x2F3B1E08),
                        radius = toPxLen(15f),
                        center = Offset(toPxX(250f), toPxY(250f)),
                        style = Stroke(width = 1.dp.toPx())
                    )

                    // Diagonal corner lines
                    val corners = listOf(
                        Pair(20f, 20f), Pair(480f, 20f),
                        Pair(20f, 480f), Pair(480f, 480f)
                    )
                    corners.forEach { c ->
                        drawLine(
                            color = Color(0x2F3B1E08),
                            start = Offset(toPxX(250f), toPxY(250f)),
                            end = Offset(toPxX(c.first), toPxY(c.second)),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 5f), 0f)
                        )
                    }

                    // 2. Draw baselines (Top & Bottom)
                    // Bottom baseline y = 400
                    drawLine(
                        color = Color(0x3B3B1E08),
                        start = Offset(toPxX(80f), toPxY(400f)),
                        end = Offset(toPxX(420f), toPxY(400f)),
                        strokeWidth = 2.dp.toPx()
                    )
                    // Top baseline y = 100
                    drawLine(
                        color = Color(0x3B3B1E08),
                        start = Offset(toPxX(80f), toPxY(100f)),
                        end = Offset(toPxX(420f), toPxY(100f)),
                        strokeWidth = 2.dp.toPx()
                    )

                    // Draw baseline circular caps
                    listOf(80f, 420f).forEach { bx ->
                        drawCircle(
                            color = RubyQueenColor.copy(alpha = 0.6f),
                            radius = toPxLen(7f),
                            center = Offset(toPxX(bx), toPxY(400f))
                        )
                        drawCircle(
                            color = RubyQueenColor.copy(alpha = 0.6f),
                            radius = toPxLen(7f),
                            center = Offset(toPxX(bx), toPxY(100f))
                        )
                    }

                    // 3. Draw deep black holes representing 4 corner pockets
                    CarromPhysics.POCKETS.forEach { p ->
                        // Pocket background shadow circle
                        drawCircle(
                            color = Color(0xFF0F0F0F),
                            radius = toPxLen(CarromPhysics.POCKET_RADIUS),
                            center = Offset(toPxX(p.first), toPxY(p.second))
                        )
                        // Thin metal golden pocket ring
                        drawCircle(
                            color = GoldAccentColor.copy(alpha = 0.8f),
                            radius = toPxLen(CarromPhysics.POCKET_RADIUS),
                            center = Offset(toPxX(p.first), toPxY(p.second)),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }

                    // 4. Draw Active Carrom Coins & Men On Board
                    uiState.pieces.forEach { piece ->
                        if (!piece.pocketed) {
                            val px = toPxX(piece.x)
                            val py = toPxY(piece.y)
                            val r = toPxLen(piece.radius)

                            // Select color specifications
                            val primaryBrush = when (piece.type) {
                                PieceType.WHITE -> Brush.radialGradient(
                                    listOf(Color(0xFFFFFFFF), Color(0xFFEBE0D0)),
                                    center = Offset(px, py),
                                    radius = r
                                )
                                PieceType.BLACK -> Brush.radialGradient(
                                    listOf(Color(0xFF323232), Color(0xFF111111)),
                                    center = Offset(px, py),
                                    radius = r
                                )
                                PieceType.QUEEN -> Brush.radialGradient(
                                    listOf(Color(0xFFFF5252), Color(0xFFB71C1C)),
                                    center = Offset(px, py),
                                    radius = r
                                )
                                PieceType.STRIKER -> Brush.radialGradient(
                                    listOf(Color(0xFFFFD54F), Color(0xFFFF8F00), Color(0xFFD84315)),
                                    center = Offset(px, py),
                                    radius = r
                                )
                            }

                            // Ripple shadow underlay
                            drawCircle(
                                color = Color(0x3F000000),
                                radius = r + 2f,
                                center = Offset(px + 1.5f, py + 1.5f)
                            )

                            // Main piece body
                            drawCircle(
                                brush = primaryBrush,
                                radius = r,
                                center = Offset(px, py)
                            )

                            // Inner concentric lines adding 3D plastic depth
                            drawCircle(
                                color = if (piece.type == PieceType.STRIKER) Color.White.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.2f),
                                radius = r * 0.6f,
                                center = Offset(px, py),
                                style = Stroke(width = 1.dp.toPx())
                            )
                            if (piece.type == PieceType.STRIKER) {
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.4f),
                                    radius = r * 0.3f,
                                    center = Offset(px, py),
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                            }
                        }
                    }

                    // 5. Draw Aim Line catapult indicator (if player is dragging)
                    if (isDragging && uiState.gameState == GameState.AIMING) {
                        val striker = uiState.pieces.firstOrNull { it.type == PieceType.STRIKER }
                        if (striker != null) {
                            val spx = toPxX(striker.x)
                            val spy = toPxY(striker.y)

                            // Vector from start down offsets to live drag offsets
                            val pullDx = dragCurrentOffset.x - dragStartOffset.x
                            val pullDy = dragCurrentOffset.y - dragStartOffset.y
                            val pullLen = sqrt(pullDx * pullDx + pullDy * pullDy)

                            if (pullLen > 10f) {
                                // Catapult aiming shoots in the OPPOSITE trajectory direction
                                val targetSpx = spx - pullDx
                                val targetSpy = spy - pullDy

                                // Dotted gold catapult line
                                drawLine(
                                    color = HeavyStrikerColor,
                                    start = Offset(spx, spy),
                                    end = Offset(targetSpx, targetSpy),
                                    strokeWidth = 3.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(15f, 10f), 0f)
                                )

                                // Catapult circle at target end
                                drawCircle(
                                    color = HeavyStrikerColor.copy(alpha = 0.8f),
                                    radius = toPxLen(7f),
                                    center = Offset(targetSpx, targetSpy)
                                )

                                // Pull direction pointer
                                drawLine(
                                    color = Color.White.copy(alpha = 0.4f),
                                    start = Offset(spx, spy),
                                    end = Offset(dragCurrentOffset.x, dragCurrentOffset.y),
                                    strokeWidth = 1.5.dp.toPx()
                                )
                            }
                        }
                    }

                    // 6. Draw AI Aim Line visual laser guide (if AI is aiming and has a target)
                    if (uiState.isAiTurn && uiState.aiTargetX != null && uiState.aiTargetY != null) {
                        val striker = uiState.pieces.firstOrNull { it.type == PieceType.STRIKER }
                        if (striker != null) {
                            val spx = toPxX(striker.x)
                            val spy = toPxY(striker.y)
                            val tpx = toPxX(uiState.aiTargetX)
                            val tpy = toPxY(uiState.aiTargetY)

                            // Draw structured gold laser/dotted style thread targeting line
                            drawLine(
                                color = HeavyStrikerColor,
                                start = Offset(spx, spy),
                                end = Offset(tpx, tpy),
                                strokeWidth = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                            )

                            // Draw outer focusing ring on target coin
                            drawCircle(
                                color = HeavyStrikerColor.copy(alpha = 0.6f),
                                radius = toPxLen(12f) + 4.dp.toPx(),
                                center = Offset(tpx, tpy),
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                        }
                    }
                }
            }
        }

        // BOTTOM STRIKER SLIDER CONTROLLER
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp, horizontal = 12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141211))
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (uiState.gameState == GameState.AIMING) "DRAG AND RELEASE ON THE STRIKER TO SHOT!" else "1. SLIDE STRIKER TO POSITION ON THE LINE:",
                    fontSize = 11.sp,
                    color = if (uiState.gameState == GameState.AIMING) HeavyStrikerColor else Color.LightGray,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                
                Slider(
                    value = uiState.strikerSliderX,
                    onValueChange = onStrikerPosChanged,
                    valueRange = 80f..420f,
                    enabled = uiState.sliderEnabled && !uiState.isAiTurn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("striker_baseline_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = HeavyStrikerColor,
                        activeTrackColor = GoldAccentColor,
                        inactiveTrackColor = Color.DarkGray
                    )
                )
            }
        }
    }
}

@Composable
fun GameOverOverlay(
    uiState: CarromUiState,
    onRestart: () -> Unit,
    onExitToMenu: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
            .border(2.dp, GoldAccentColor, RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1715)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = null,
                tint = GoldAccentColor,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            
            Text(
                text = "MATCH COMPLETED",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = uiState.notification,
                fontSize = 14.sp,
                color = Color.LightGray,
                textAlign = TextAlign.Center
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Button(
                    onClick = onRestart,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                ) {
                    Text("PLAY AGAIN")
                }
                
                Button(
                    onClick = onExitToMenu,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                ) {
                    Text("LOBBY")
                }
            }
        }
    }
}

@Composable
fun LocalMusicControllerSection() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isPlaying by CarromMusicManager.isPlaying.collectAsStateWithLifecycle()
    val trackName by CarromMusicManager.currentTrackName.collectAsStateWithLifecycle()
    val volume by CarromMusicManager.streamVolume.collectAsStateWithLifecycle()

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            CarromMusicManager.playLocalFile(context, uri)
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1816)),
        border = BorderStroke(1.dp, Color(0xFF352E2A))
    ) {
        Column(
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CUSTOM BGM AUDIO PLAYER",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GoldAccentColor,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Playing: $trackName",
                        fontSize = 11.sp,
                        color = Color.White,
                        maxLines = 1
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Play / Pause Button
                    IconButton(
                        onClick = { CarromMusicManager.togglePlayPause(context) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Text(
                            text = if (isPlaying) "⏸" else "▶",
                            fontSize = 18.sp,
                            color = GoldAccentColor
                        )
                    }

                    // Reset to synth music button
                    IconButton(
                        onClick = { CarromMusicManager.playSynthesizerLoop() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Text(
                            text = "🎵",
                            fontSize = 18.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { filePickerLauncher.launch("audio/*") },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF38302B),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1.2f),
                    contentPadding = PaddingValues(vertical = 6.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("📁", fontSize = 14.sp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pick Device BGM File", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.weight(0.8f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (volume > 0.5f) "🔊" else if (volume > 0f) "🔉" else "🔇",
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Slider(
                        value = volume,
                        onValueChange = { CarromMusicManager.setVolume(it) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = GoldAccentColor,
                            activeTrackColor = GoldAccentColor,
                            inactiveTrackColor = Color(0xFF352F2C)
                        )
                    )
                }
            }
        }
    }
}
