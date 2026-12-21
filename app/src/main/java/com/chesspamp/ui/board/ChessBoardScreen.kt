package com.chesspamp.ui.board

import android.annotation.SuppressLint
import android.webkit.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import com.chesspamp.engine.*
import com.github.bhlangonijr.chesslib.*
import com.github.bhlangonijr.chesslib.move.Move

@Composable
fun ChessBoardScreen() {
    val context = LocalContext.current
    val engine = remember { StockfishEngine(context) }
    val topLines by engine.topLines.collectAsState()
    val engineStatus by engine.engineStatus.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    val board = remember { Board() }
    var boardVersion by remember { mutableIntStateOf(0) }
    var selectedSquare by remember { mutableStateOf<Square?>(null) }
    var legalTargets by remember { mutableStateOf<Set<Square>>(emptySet<Square>()) }
    var gameStatusText by remember { mutableStateOf("Ход белых") }

    DisposableEffect(Unit) {
        engine.start()
        engine.analyzePosition(board.fen, board.sideToMove == Side.WHITE)
        onDispose { engine.shutdown() }
    }

    fun refreshGameState() {
        boardVersion++
        selectedSquare = null
        legalTargets = emptySet<Square>()
        gameStatusText = when {
            board.isMated -> if (board.sideToMove == Side.WHITE) "Мат! Победили чёрные" else "Мат! Победили белые"
            board.isDraw -> "Ничья"
            board.isKingAttacked -> if (board.sideToMove == Side.WHITE) "Шах белым!" else "Шах чёрным!"
            else -> if (board.sideToMove == Side.WHITE) "Ход белых" else "Ход чёрных"
        }
        if (!board.isMated && !board.isDraw) engine.analyzePosition(board.fen, board.sideToMove == Side.WHITE)
        else engine.stopAnalysis()
    }

    fun makeMove(move: Move) {
        if (board.legalMoves().contains(move)) { board.doMove(move); refreshGameState() }
    }

    fun tryMakeUciMove(uci: String) {
        if (uci.length >= 4) {
            val from = Square.fromValue(uci.substring(0, 2).uppercase())
            val to = Square.fromValue(uci.substring(2, 4).uppercase())
            val promo = if (uci.length == 5) when (uci[4].lowercaseChar()) {
                'q' -> if (board.sideToMove == Side.WHITE) Piece.WHITE_QUEEN else Piece.BLACK_QUEEN
                'r' -> if (board.sideToMove == Side.WHITE) Piece.WHITE_ROOK else Piece.BLACK_ROOK
                'b' -> if (board.sideToMove == Side.WHITE) Piece.WHITE_BISHOP else Piece.BLACK_BISHOP
                'n' -> if (board.sideToMove == Side.WHITE) Piece.WHITE_KNIGHT else Piece.BLACK_KNIGHT
                else -> Piece.NONE
            } else Piece.NONE
            makeMove(Move(from, to, promo))
        }
    }

    Scaffold(
        containerColor = Color(0xFF121417),
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF1B1F24)) {
                NavigationBarItem(selected = selectedTab == 0, onClick = { selectedTab = 0 }, icon = { Text("♟", fontSize = 20.sp) }, label = { Text("Доска + Stockfish") })
                NavigationBarItem(selected = selectedTab == 1, onClick = { selectedTab = 1 }, icon = { Icon(Icons.Default.Language, null) }, label = { Text("Chess.com") })
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (selectedTab == 0) {
                Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("ChessPamp AI", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text(engineStatus, color = Color(0xFF81C784), fontSize = 12.sp)
                        }
                        Surface(color = Color(0xFF262B33), shape = RoundedCornerShape(8.dp)) {
                            Text(gameStatusText, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                    val best = topLines.firstOrNull()?.moveUci ?: ""
                    val hFrom = if (best.length >= 2) best.substring(0, 2).uppercase() else ""
                    val hTo = if (best.length >= 4) best.substring(2, 4).uppercase() else ""
                    key(boardVersion) {
                        ChessGrid(board, selectedSquare, legalTargets, hFrom, hTo) { sq ->
                            if (selectedSquare != null && legalTargets.contains(sq)) {
                                val p = board.getPiece(selectedSquare)
                                val isP = (p == Piece.WHITE_PAWN && sq.rank == Rank.RANK_8) || (p == Piece.BLACK_PAWN && sq.rank == Rank.RANK_1)
                                val pr = when { isP && board.sideToMove == Side.WHITE -> Piece.WHITE_QUEEN; isP && board.sideToMove == Side.BLACK -> Piece.BLACK_QUEEN; else -> Piece.NONE }
                                makeMove(Move(selectedSquare, sq, pr))
                            } else {
                                val p = board.getPiece(sq)
                                if (p != Piece.NONE && p.pieceSide == board.sideToMove) {
                                    selectedSquare = sq
                                    legalTargets = board.legalMoves().filter { it.from == sq }.map { it.to }.toSet()
                                } else { selectedSquare = null; legalTargets = emptySet<Square>() }
                            }
                        }
                    }
                    EngineAnalysisCard(topLines) { tryMakeUciMove(it.moveUci) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { if (board.backup.isNotEmpty()) { board.undoMove(); refreshGameState() } }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2C323B))) {
                            Icon(Icons.Default.Undo, null); Spacer(Modifier.width(6.dp)); Text("Отменить ход")
                        }
                        Button(onClick = { board.loadFromFen(Constants.startStandardFENPosition); refreshGameState() }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF388E3C))) {
                            Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Новая партия")
                        }
                    }
                }
            } else { ChessComWebView() }
        }
    }
}

@Composable
private fun ChessGrid(board: Board, selectedSquare: Square?, legalTargets: Set<Square>, hintFrom: String, hintTo: String, onSquareClick: (Square) -> Unit) {
    val ranks = listOf(Rank.RANK_8, Rank.RANK_7, Rank.RANK_6, Rank.RANK_5, Rank.RANK_4, Rank.RANK_3, Rank.RANK_2, Rank.RANK_1)
    val files = listOf(File.FILE_A, File.FILE_B, File.FILE_C, File.FILE_D, File.FILE_E, File.FILE_F, File.FILE_G, File.FILE_H)
    Column(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(8.dp)).border(2.dp, Color(0xFF2E343D), RoundedCornerShape(8.dp))) {
        ranks.forEachIndexed { rIdx, rank ->
            Row(Modifier.weight(1f).fillMaxWidth()) {
                files.forEachIndexed { fIdx, file ->
                    val sq = Square.encode(rank, file)
                    val isLight = (rIdx + fIdx) % 2 == 0
                    val bgColor = when {
                        sq == selectedSquare -> Color(0xFF64B5F6)
                        sq.name == hintFrom || sq.name == hintTo -> if (isLight) Color(0xFFAED581) else Color(0xFF7CB342)
                        isLight -> Color(0xFFDEE3E6)
                        else -> Color(0xFF5D738A)
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().background(bgColor).clickable { onSquareClick(sq) }, contentAlignment = Alignment.Center) {
                        val piece = board.getPiece(sq)
                        if (piece != Piece.NONE) {
                            Text(pieceToUnicode(piece), fontSize = 30.sp, color = if (piece.pieceSide == Side.WHITE) Color.White else Color(0xFF111111), textAlign = TextAlign.Center)
                        }
                        if (legalTargets.contains(sq)) Box(Modifier.size(14.dp).clip(CircleShape).background(Color(0x881B5E20)))
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineAnalysisCard(lines: List<EngineLine>, onLineClick: (EngineLine) -> Unit) {
    Surface(color = Color(0xFF1B1F24), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp)) {
            Text("Топ-3 хода Stockfish (нажмите, чтобы сделать ход):", color = Color(0xFFB0BEC5), fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            if (lines.isEmpty()) Text("Идёт расчёт позиции...", color = Color.Gray, fontSize = 13.sp)
            else lines.take(3).forEach { line ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { onLineClick(line) }.padding(vertical = 4.dp, horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = if (line.scoreText.startsWith("-")) Color(0xFF37474F) else Color(0xFF2E7D32), shape = RoundedCornerShape(4.dp)) {
                        Text(line.scoreText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Spacer(Modifier.width(8.dp)); Text("${line.rank}. ${line.moveUci}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.width(8.dp)); Text(line.pv, color = Color(0xFF90A4AE), fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ChessComWebView() {
    AndroidView(Modifier.fillMaxSize(), factory = { ctx ->
        WebView(ctx).apply {
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.databaseEnabled = true
            CookieManager.getInstance().setAcceptCookie(true)
            webViewClient = WebViewClient(); webChromeClient = WebChromeClient()
            loadUrl("https://chess.com")
        }
    })
}

private fun pieceToUnicode(piece: Piece): String = when (piece) {
    Piece.WHITE_KING -> "♔"; Piece.WHITE_QUEEN -> "♕"; Piece.WHITE_ROOK -> "♖"; Piece.WHITE_BISHOP -> "♗"; Piece.WHITE_KNIGHT -> "♘"; Piece.WHITE_PAWN -> "♙"
    Piece.BLACK_KING -> "♚"; Piece.BLACK_QUEEN -> "♛"; Piece.BLACK_ROOK -> "♜"; Piece.BLACK_BISHOP -> "♝"; Piece.BLACK_KNIGHT -> "♞"; Piece.BLACK_PAWN -> "♟"
    else -> ""
}
