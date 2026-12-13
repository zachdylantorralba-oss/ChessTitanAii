package com.chesstitan.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

/** Runs the bundled Stockfish UCI executable as a local Android process. */
class StockfishEngine(private val context: Context) {
    private var process: Process? = null
    private var reader: BufferedReader? = null
    private var writer: BufferedWriter? = null

    data class Result(
        val bestMove: String,
        val centipawns: Int?,
        val mate: Int?,
        val principalVariation: String
    )

    suspend fun start() = withContext(Dispatchers.IO) {
        if (process?.isAlive == true) return@withContext
        // Packaged as a standalone executable in jniLibs so Android extracts it
        // into nativeLibraryDir, rather than trying to execute a writable filesDir file.
        val engineFile = File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")
        check(engineFile.exists() && engineFile.length() > 100_000) {
            "Stockfish binary is missing. Build with the provided Android workflow to package it."
        }
        if (!engineFile.canExecute()) engineFile.setExecutable(true, false)
        check(engineFile.canExecute()) { "Stockfish executable permission is unavailable." }
        process = ProcessBuilder(engineFile.absolutePath)
            .directory(context.filesDir)
            .redirectErrorStream(true)
            .start()
        reader = BufferedReader(InputStreamReader(process!!.inputStream))
        writer = BufferedWriter(OutputStreamWriter(process!!.outputStream))
        send("uci")
        readUntil("uciok")
        send("setoption name Threads value 2")
        send("setoption name Hash value 128")
        send("isready")
        readUntil("readyok")
    }

    suspend fun analyze(fen: String, depth: Int, moves: List<String> = emptyList()): Result =
        withContext(Dispatchers.IO) {
            check(process?.isAlive == true) { "Stockfish is not running." }
            send("stop")
            val moveText = if (moves.isEmpty()) "" else " moves ${moves.joinToString(" ")}"
            send("position fen $fen$moveText")
            send("go depth ${depth.coerceIn(8, 30)}")
            var cp: Int? = null
            var mate: Int? = null
            var pv = ""
            var best = ""
            while (true) {
                val line = reader?.readLine() ?: error("Stockfish stopped unexpectedly.")
                if (line.startsWith("info ")) {
                    Regex("score cp (-?\\d+)").find(line)?.let {
                        cp = it.groupValues[1].toIntOrNull(); mate = null
                    }
                    Regex("score mate (-?\\d+)").find(line)?.let {
                        mate = it.groupValues[1].toIntOrNull(); cp = null
                    }
                    Regex("\\bpv (.+)$").find(line)?.let { pv = it.groupValues[1] }
                }
                if (line.startsWith("bestmove ")) {
                    best = line.split(Regex("\\s+" )).getOrNull(1).orEmpty()
                    break
                }
            }
            Result(best, cp, mate, pv)
        }

    private fun send(command: String) {
        writer?.apply { write(command); newLine(); flush() }
    }

    private fun readUntil(token: String) {
        while (true) {
            val line = reader?.readLine() ?: error("Stockfish did not respond.")
            if (line.trim() == token) return
        }
    }

    fun close() {
        try { send("quit") } catch (_: Exception) { }
        process?.destroy()
        process = null
        reader = null
        writer = null
    }
}
