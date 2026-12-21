package com.chesspamp.engine
import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.*
import java.util.Locale

data class EngineLine(val rank: Int, val moveUci: String, val scoreText: String, val pv: String)

class StockfishEngine(private val context: Context) {
    private var process: Process? = null
    private var writer: OutputStreamWriter? = null
    private var reader: BufferedReader? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var readJob: Job? = null
    private val _topLines = MutableStateFlow<List<EngineLine>>(emptyList())
    val topLines: StateFlow<List<EngineLine>> = _topLines
    private val _engineStatus = MutableStateFlow("Запуск Stockfish...")
    val engineStatus: StateFlow<String> = _engineStatus
    private val currentLinesMap = mutableMapOf<Int, EngineLine>()
    private var isWhiteTurn = true

    fun start(): Boolean = try {
        val stockfishFile = File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")
        if (!stockfishFile.exists()) {
            _engineStatus.value = "Ошибка: libstockfish.so не найден"
            false
        } else {
            stockfishFile.setExecutable(true)
            process = ProcessBuilder(stockfishFile.absolutePath).redirectErrorStream(true).start()
            writer = OutputStreamWriter(process!!.outputStream)
            reader = BufferedReader(InputStreamReader(process!!.inputStream))
            readJob = scope.launch {
                while (isActive) {
                    val line = reader?.readLine() ?: break
                    parseUciLine(line)
                }
            }
            sendCommand("uci")
            sendCommand("setoption name Threads value 2")
            sendCommand("setoption name Hash value 64")
            sendCommand("setoption name MultiPV value 3")
            sendCommand("isready")
            _engineStatus.value = "Stockfish NNUE готов"
            true
        }
    } catch (e: Exception) {
        _engineStatus.value = "Ошибка: ${e.message}"
        false
    }

    private fun parseUciLine(line: String) {
        if (line.startsWith("id name ")) _engineStatus.value = line.removePrefix("id name ").trim()
        if (line.startsWith("info ") && line.contains(" pv ") && line.contains(" multipv ")) {
            val t = line.split(" ")
            val mIdx = t.indexOf("multipv"); val sIdx = t.indexOf("score"); val pIdx = t.indexOf("pv")
            if (mIdx != -1 && sIdx != -1 && pIdx != -1 && pIdx + 1 < t.size) {
                val rank = t[mIdx + 1].toIntOrNull() ?: return
                val raw = t[sIdx + 2].toIntOrNull() ?: 0
                val adj = if (isWhiteTurn) raw else -raw
                val score = when (t[sIdx + 1]) {
                    "cp" -> String.format(Locale.US, "%+.2f", adj / 100.0)
                    "mate" -> if (adj > 0) "#$adj" else "-#${-adj}"
                    else -> "0.00"
                }
                val pv = t.subList(pIdx + 1, minOf(pIdx + 6, t.size)).joinToString(" ")
                synchronized(currentLinesMap) {
                    currentLinesMap[rank] = EngineLine(rank, t[pIdx + 1], score, pv)
                    _topLines.value = currentLinesMap.values.sortedBy { it.rank }
                }
            }
        }
    }

    fun analyzePosition(fen: String, whiteToMove: Boolean, depth: Int = 16) {
        isWhiteTurn = whiteToMove
        synchronized(currentLinesMap) { currentLinesMap.clear(); _topLines.value = emptyList() }
        sendCommand("stop"); sendCommand("position fen $fen"); sendCommand("go depth $depth")
    }

    fun stopAnalysis() = sendCommand("stop")
    private fun sendCommand(cmd: String) { try { writer?.write("$cmd\n"); writer?.flush() } catch (_: Exception) {} }
    fun shutdown() { sendCommand("quit"); readJob?.cancel(); process?.destroy() }
}
