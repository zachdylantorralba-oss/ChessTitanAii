package com.chesstitan.ai

/** Engine-assisted move labels. These are study labels, not Chess.com-identical ratings. */
internal object MoveClassifier {
    data class Rating(val label: String, val explanation: String)

    private val pieceValues = mapOf(
        'p' to 1, 'n' to 3, 'b' to 3, 'r' to 5, 'q' to 9, 'k' to 100
    )

    fun classify(
        fen: String,
        playedMove: String,
        bestMove: String,
        beforeCp: Int?,
        beforeMate: Int?,
        afterCp: Int?,
        afterMate: Int?,
        replyPv: String
    ): Rating {
        val normalizedPlayed = playedMove.lowercase()
        val normalizedBest = bestMove.lowercase()
        val isBest = normalizedPlayed == normalizedBest
        val loss = moverCentipawnLoss(beforeCp, beforeMate, afterCp, afterMate)
        val sacrifice = findSoundSacrifice(fen, normalizedPlayed, replyPv)

        // A brilliant label requires both a real non-pawn sacrifice and an engine
        // evaluation showing that the opponent's best capture does not refute it.
        if (sacrifice != null && loss != null && loss <= 30) {
            return Rating(
                "BRILLIANT CANDIDATE !!",
                "The move offers a ${sacrifice.first} and Stockfish's strongest reply captures it, " +
                    "but the evaluation stays within ${loss / 100.0} pawns of the position before the move. " +
                    "This is an engine-supported brilliant candidate; review the full variation."
            )
        }

        if (isBest) return Rating("BEST", "You found Stockfish's top move.")
        if (loss == null) return Rating("REVIEW", "Stockfish did not return a comparable numeric evaluation.")

        return when {
            loss <= 5 -> Rating("GREAT !", "A near-perfect move, only ${loss / 100.0} pawns below the engine's top choice.")
            loss <= 20 -> Rating("EXCELLENT", "A very strong move. Estimated loss: ${loss / 100.0} pawns.")
            loss <= 50 -> Rating("GOOD", "A sound move. Estimated loss: ${loss / 100.0} pawns.")
            loss <= 100 -> Rating("INACCURACY ?!", "A small but noticeable drop in evaluation: ${loss / 100.0} pawns.")
            loss <= 250 -> Rating("MISTAKE ?", "This gives up a significant advantage: ${loss / 100.0} pawns.")
            else -> Rating("BLUNDER ??", "This substantially worsens the position: ${loss / 100.0} pawns.")
        }
    }

    private fun moverCentipawnLoss(
        beforeCp: Int?, beforeMate: Int?, afterCp: Int?, afterMate: Int?
    ): Int? {
        // UCI scores are from the perspective of the side to move at each root.
        // The root side flips after the played move, so add the two root scores.
        if (beforeMate != null || afterMate != null) {
            val before = when {
                beforeMate != null && beforeMate > 0 -> 100_000
                beforeMate != null && beforeMate < 0 -> -100_000
                beforeCp != null -> beforeCp
                else -> return null
            }
            val afterFromMoverView = when {
                afterMate != null && afterMate > 0 -> -100_000
                afterMate != null && afterMate < 0 -> 100_000
                afterCp != null -> -afterCp
                else -> return null
            }
            return (before - afterFromMoverView).coerceAtLeast(0)
        }
        if (beforeCp == null || afterCp == null) return null
        return (beforeCp + afterCp).coerceAtLeast(0)
    }

    /** Returns the sacrificed piece name/value only when the opponent PV immediately captures it. */
    private fun findSoundSacrifice(fen: String, move: String, pv: String): Pair<String, Int>? {
        if (move.length < 4 || pv.isBlank()) return null
        val board = runCatching { fenBoard(fen) }.getOrNull() ?: return null
        val from = squareIndex(move.substring(0, 2))
        val to = squareIndex(move.substring(2, 4))
        if (from !in 0..63 || to !in 0..63) return null
        val movingPiece = board[from]
        val pieceType = movingPiece.lowercaseChar()
        val value = pieceValues[pieceType] ?: return null
        if (pieceType == 'p' || pieceType == 'k') return null

        val reply = pv.trim().split(Regex("\\s+")).firstOrNull()?.lowercase().orEmpty()
        if (reply.length < 4 || squareIndex(reply.substring(2, 4)) != to) return null
        val replyFrom = squareIndex(reply.substring(0, 2))
        if (replyFrom !in 0..63) return null
        val opponentPiece = board[replyFrom]
        if (opponentPiece == '.' || opponentPiece.isUpperCase() == movingPiece.isUpperCase()) return null

        val name = when (pieceType) {
            'n' -> "knight"; 'b' -> "bishop"; 'r' -> "rook"; 'q' -> "queen"; else -> "piece"
        }
        return name to value
    }

    private fun fenBoard(fen: String): CharArray {
        val ranks = fen.trim().split(Regex("\\s+")).first().split('/')
        require(ranks.size == 8)
        val board = CharArray(64) { '.' }
        ranks.forEachIndexed { row, rank ->
            var col = 0
            rank.forEach { c ->
                if (c in '1'..'8') col += c.digitToInt()
                else {
                    require(c in "prnbqkPRNBQK" && col < 8)
                    board[row * 8 + col] = c
                    col++
                }
            }
            require(col == 8)
        }
        return board
    }

    private fun squareIndex(square: String): Int {
        if (square.length != 2 || square[0] !in 'a'..'h' || square[1] !in '1'..'8') return -1
        return (8 - square[1].digitToInt()) * 8 + (square[0] - 'a')
    }
}
