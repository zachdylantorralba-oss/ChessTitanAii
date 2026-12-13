package com.chesstitan.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ChessTitanApp() }
    }
}

private val initialBoard = listOf(
    "♜","♞","♝","♛","♚","♝","♞","♜",
    "♟","♟","♟","♟","♟","♟","♟","♟",
    "","","","","","","","",
    "","","","","","","","",
    "","","","","","","","",
    "","","","","","","","",
    "♙","♙","♙","♙","♙","♙","♙","♙",
    "♖","♘","♗","♕","♔","♗","♘","♖"
)
private const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
private val pieceGlyph = mapOf('k' to "♚", 'q' to "♛", 'r' to "♜", 'b' to "♝", 'n' to "♞", 'p' to "♟",
    'K' to "♔", 'Q' to "♕", 'R' to "♖", 'B' to "♗", 'N' to "♘", 'P' to "♙")

private fun squareName(index: Int): String = "${"abcdefgh"[index % 8]}${8 - index / 8}"
private fun squareIndex(square: String): Int {
    if (square.length < 2 || square[0] !in 'a'..'h' || square[1] !in '1'..'8') return -1
    return (8 - square[1].digitToInt()) * 8 + (square[0] - 'a')
}
private fun parseFenBoard(fen: String): List<String> {
    val placement = fen.trim().split(Regex("\\s+" )).first()
    val ranks = placement.split("/")
    require(ranks.size == 8) { "FEN must contain eight ranks." }
    val out = mutableListOf<String>()
    ranks.forEach { rank ->
        var count = 0
        rank.forEach { ch ->
            if (ch in '1'..'8') repeat(ch.digitToInt()) { out.add(""); count++ }
            else {
                require(ch in pieceGlyph) { "Invalid FEN piece: $ch" }
                out.add(pieceGlyph[ch]!!); count++
            }
        }
        require(count == 8) { "Each FEN rank must contain eight squares." }
    }
    require(out.size == 64) { "Invalid FEN board." }
    return out
}
private fun uciFrom(move: String): Int = if (move.length >= 4) squareIndex(move.substring(0, 2)) else -1
private fun uciTo(move: String): Int = if (move.length >= 4) squareIndex(move.substring(2, 4)) else -1
private fun pieceName(piece: String): String = when (piece) {
    "♙" -> "White pawn"; "♘" -> "White knight"; "♗" -> "White bishop"
    "♖" -> "White rook"; "♕" -> "White queen"; "♔" -> "White king"
    "♟" -> "Black pawn"; "♞" -> "Black knight"; "♝" -> "Black bishop"
    "♜" -> "Black rook"; "♛" -> "Black queen"; "♚" -> "Black king"
    else -> "Empty square"
}
private fun evalText(cp: Int?, mate: Int?): String = when {
    mate != null -> "Mate in $mate"
    cp != null -> String.format("%+.2f", cp / 100.0) + " pawns"
    else -> "—"
}

@Composable
fun ChessTitanApp() {
    val context = LocalContext.current
    val engine = remember { StockfishEngine(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var board by remember { mutableStateOf(initialBoard) }
    var selectedFrom by remember { mutableIntStateOf(-1) }
    var selectedTo by remember { mutableIntStateOf(-1) }
    var arrowFrom by remember { mutableIntStateOf(-1) }
    var arrowTo by remember { mutableIntStateOf(-1) }
    var fen by remember { mutableStateOf(START_FEN) }
    var status by remember { mutableStateOf("Starting Stockfish…") }
    var analysis by remember { mutableStateOf("Loading local chess engine…") }
    var bestMove by remember { mutableStateOf("—") }
    var evaluation by remember { mutableStateOf("—") }
    var pv by remember { mutableStateOf("—") }
    var classification by remember { mutableStateOf("NOT ANALYZED") }
    var depth by remember { mutableIntStateOf(18) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(engine) {
        try {
            engine.start()
            status = "Stockfish ready • Local analysis enabled"
            analysis = "Engine ready. Load a FEN or analyze the starting position."
        } catch (e: Exception) {
            status = "Engine unavailable: ${e.message ?: "unknown error"}"
            analysis = "The app build must include the Stockfish Android executable."
        }
    }
    DisposableEffect(engine) { onDispose { engine.close() } }

    fun analyzePosition() {
        scope.launch {
            busy = true
            try {
                val result = engine.analyze(fen, depth)
                bestMove = result.bestMove
                evaluation = evalText(result.centipawns, result.mate)
                pv = result.principalVariation.ifBlank { "No variation returned" }
                arrowFrom = uciFrom(result.bestMove)
                arrowTo = uciTo(result.bestMove)
                classification = "BEST MOVE"
                analysis = "Stockfish searched to depth $depth. The red arrow shows its top recommendation."
                status = "Analysis complete • ${result.bestMove}"
            } catch (e: Exception) {
                status = "Analysis failed: ${e.message ?: "invalid position or engine error"}"
            } finally { busy = false }
        }
    }

    fun analyzeSelectedMove() {
        if (selectedFrom < 0 || selectedTo < 0) {
            status = "Select a piece's from-square and to-square first."
            return
        }
        val uci = squareName(selectedFrom) + squareName(selectedTo)
        scope.launch {
            busy = true
            try {
                val before = engine.analyze(fen, depth)
                val after = engine.analyze(fen, depth, listOf(uci))
                val best = before.bestMove
                bestMove = best
                evaluation = evalText(before.centipawns, before.mate)
                pv = before.principalVariation.ifBlank { "No variation returned" }
                arrowFrom = uciFrom(best)
                arrowTo = uciTo(best)
                val rating = MoveClassifier.classify(
                    fen = fen,
                    playedMove = uci,
                    bestMove = best,
                    beforeCp = before.centipawns,
                    beforeMate = before.mate,
                    afterCp = after.centipawns,
                    afterMate = after.mate,
                    replyPv = after.principalVariation
                )
                classification = rating.label
                analysis = "${pieceName(board[selectedFrom])}: ${squareName(selectedFrom)} → ${squareName(selectedTo)}. ${rating.explanation} " +
                    "Best move: $best. Candidate line: ${after.principalVariation.ifBlank { "not available" }}"
                status = "Move checked against Stockfish's best line."
            } catch (e: Exception) {
                status = "Move analysis failed: ${e.message ?: "the selected move may be illegal"}"
            } finally { busy = false }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF10151D)) {
            Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("CHESS TITAN", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                        Text("STOCKFISH ANALYSIS • ANDROID", color = Color(0xFF9AA8B8), fontSize = 10.sp)
                    }
                    Surface(color = if (status.contains("ready", true)) Color(0xFF173B32) else Color(0xFF493A1E), shape = RoundedCornerShape(20.dp)) {
                        Text(if (status.contains("ready", true)) "ENGINE READY" else "ENGINE STATUS",
                            Modifier.padding(horizontal = 9.dp, vertical = 6.dp), color = Color(0xFF80E0B3), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text("WHITE AT BOTTOM  •  RED ARROW = STOCKFISH BEST MOVE", color = Color(0xFFB8C5D4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                    Column(Modifier.fillMaxSize()) {
                        for (rank in 0..7) Row(Modifier.fillMaxWidth().weight(1f)) {
                            for (file in 0..7) {
                                val idx = rank * 8 + file
                                val light = (rank + file) % 2 == 0
                                val isFrom = selectedFrom == idx || arrowFrom == idx
                                val isTo = selectedTo == idx || arrowTo == idx
                                Box(Modifier.weight(1f).fillMaxHeight().background(
                                    when { selectedFrom == idx -> Color(0xFFE7C65A); selectedTo == idx -> Color(0xFFE88B83)
                                        arrowFrom == idx || arrowTo == idx -> Color(0xFFB94A4A)
                                        light -> Color(0xFFE8DCC6); else -> Color(0xFF789477) }
                                ).clickable {
                                    if (selectedFrom < 0 || selectedTo >= 0) {
                                        selectedFrom = idx; selectedTo = -1
                                        status = "Selected ${squareName(idx)}. Tap the destination square."
                                    } else if (idx == selectedFrom) {
                                        selectedFrom = -1; selectedTo = -1
                                    } else {
                                        selectedTo = idx
                                        status = "Selected move ${squareName(selectedFrom)}${squareName(idx)}. Tap Analyze selected move."
                                    }
                                }, contentAlignment = Alignment.Center) {
                                    Text(board[idx], fontSize = 30.sp,
                                        color = if (board[idx] in listOf("♙","♘","♗","♖","♕","♔")) Color.White else Color(0xFF171717))
                                }
                            }
                        }
                    }
                    Canvas(Modifier.fillMaxSize()) {
                        if (arrowFrom >= 0 && arrowTo >= 0) {
                            val start = Offset((arrowFrom % 8 + .5f) * size.width / 8f, (arrowFrom / 8 + .5f) * size.height / 8f)
                            val end = Offset((arrowTo % 8 + .5f) * size.width / 8f, (arrowTo / 8 + .5f) * size.height / 8f)
                            val angle = atan2(end.y - start.y, end.x - start.x)
                            val headLength = size.width / 17f
                            val left = Offset(end.x - headLength * cos(angle - .55f), end.y - headLength * sin(angle - .55f))
                            val right = Offset(end.x - headLength * cos(angle + .55f), end.y - headLength * sin(angle + .55f))
                            drawLine(Color(0xFFE32636), start, end, strokeWidth = size.width / 48f, cap = StrokeCap.Round)
                            val head = Path().apply { moveTo(end.x, end.y); lineTo(left.x, left.y); lineTo(right.x, right.y); close() }
                            drawPath(head, Color(0xFFE32636))
                        }
                    }
                }
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2430))) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("ENGINE ANALYSIS", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text("DEPTH $depth", color = Color(0xFF86B7FF), fontSize = 11.sp)
                        }
                        Slider(value = depth.toFloat(), onValueChange = { depth = it.toInt() }, valueRange = 8f..24f, steps = 15)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(classification, color = Color(0xFFFFD36A), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text("Eval: $evaluation", color = Color(0xFF80E0B3), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text("Best move: $bestMove", color = Color.White, fontSize = 13.sp)
                        Text("Principal variation: $pv", color = Color(0xFFCAD4DF), fontSize = 11.sp)
                        Text(analysis, color = Color(0xFFCAD4DF), fontSize = 11.sp)
                        Text("Ratings are engine-based estimates. BRILLIANT requires a sound non-pawn sacrifice supported by the engine line; labels are not identical to Chess.com.",
                            color = Color(0xFF8797AA), fontSize = 9.sp)
                    }
                }
                OutlinedTextField(value = fen, onValueChange = { fen = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Position FEN") }, singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF86B7FF), unfocusedBorderColor = Color(0xFF526174),
                        focusedLabelColor = Color(0xFF86B7FF), unfocusedLabelColor = Color(0xFF9AA8B8)))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !busy, onClick = { analyzePosition() }) { Text(if (busy) "Analyzing…" else "Analyze position") }
                    OutlinedButton(enabled = !busy, onClick = { analyzeSelectedMove() }) { Text("Analyze move") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !busy, onClick = {
                        try { board = parseFenBoard(fen); selectedFrom = -1; selectedTo = -1; arrowFrom = -1; arrowTo = -1; status = "FEN loaded." }
                        catch (e: Exception) { status = "FEN error: ${e.message}" }
                    }) { Text("Load FEN") }
                    OutlinedButton(enabled = !busy, onClick = {
                        fen = START_FEN; board = initialBoard; selectedFrom = -1; selectedTo = -1; arrowFrom = -1; arrowTo = -1
                        bestMove = "—"; evaluation = "—"; pv = "—"; classification = "NOT ANALYZED"; status = "Starting position restored."
                    }) { Text("Reset") }
                }
                Text(status, color = Color(0xFF9AA8B8), fontSize = 11.sp)
                Text("Stockfish is local. Deep analysis uses CPU and may warm the phone or use battery.", color = Color(0xFF647386), fontSize = 9.sp)
            }
        }
    }
}
