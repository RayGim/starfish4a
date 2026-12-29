package mobi.pocketcad.starfish4a.utils

import mobi.pocketcad.starfish4a.repository.LogType
import mobi.pocketcad.starfish4a.repository.LoggerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.util.Date

suspend fun <T> withIO(block: suspend CoroutineScope.() -> T) = withContext(Dispatchers.IO, block)

internal fun formatProcessFailureSummary(output: String, exitCode: Int): String {
    val uselessWarnings = listOf(
        "proot warning: can't sanitize binding \"/data/data/mobi.pocketcad.starfish4a/files/serialpipe\": No such file or directory",
        "proot warning: can't sanitize binding \"/data/user/0/mobi.pocketcad.starfish4a/files/serialpipe\": No such file or directory",
        "WARNING: linker: ./root/bin/proot: unused DT entry:"
    )
    val cleanedLines = uselessWarnings
        .fold(output) { curr, warning -> curr.replace(warning, "") }
        .lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    val errorLines = cleanedLines.filter { line ->
        line.startsWith("ERROR:", ignoreCase = true) ||
            line.contains("error:", ignoreCase = true) ||
            line.contains("fatal:", ignoreCase = true)
    }

    val summaryLines = if (errorLines.isNotEmpty()) {
        buildList {
            add(errorLines.last())
            val trailingLine = cleanedLines.lastOrNull()
            if (trailingLine != null && trailingLine != errorLines.last()) {
                add(trailingLine)
            }
        }
    } else {
        cleanedLines.takeLast(2)
    }

    val summary = summaryLines.joinToString("\n") { it.take(160) }
    return if (summary.isNotEmpty()) {
        "Process exited with error code $exitCode.\n$summary"
    } else {
        "Process exited with error code $exitCode."
    }
}

fun Process.waitAndPrintOutput(
    logger: LoggerRepository,
    type: LogType = LogType.BOOTSTRAP
): String {
    val outputBuilder = StringBuilder()
    inputStream.reader().forEachLine { line ->
        logger.log(this, type) { line }
        if (outputBuilder.isNotEmpty()) {
            outputBuilder.append('\n')
        }
        outputBuilder.append(line)
    }

    val outputStr = outputBuilder.toString()
    val exitCode = waitFor()
    if (exitCode != 0) {
        throw RuntimeException(formatProcessFailureSummary(outputStr, exitCode))
    }

    return outputStr
}

fun Process.getOutputAsString(): String {
    val log = StringBuilder()
    var line: String?
    while (inputStream.bufferedReader().readLine().also { line = it } != null) {
        log.append(line + "\n")
    }

    return log.toString()
}

fun Process.setPassword(password: String) {
    outputStream.bufferedWriter().apply {
        write("$password\n")
        flush()
        write("$password\n")
        flush()
    }
}

fun Process.isRunning(): Boolean {
    try {
        exitValue()
    } catch (_: Throwable) {
        return true
    }
    return false
}

/**
 * retryOperation will retry the operation until it succeeds or the maxRetries is reached
 * It does not retry if the operation takes less than minSeconds, to avoid retrying operations that fail instantly.
 * @param logger the logger to use
 * @param maxRetries the maximum number of retries
 * @param minSeconds the minimum time the operation needs to run to be retried
 */
fun retryOperation(
    logger: LoggerRepository,
    maxRetries: Int = 2,
    minSeconds: Int = 6,
    op: () -> Unit
) {
    var timesLeft = maxRetries

    while (true) {
        var started = Date()
        try {

            op()
            return
        } catch (e: java.lang.Exception) {
            timesLeft--
            var now = Date()
            // Don't wanna use Duration.between because it's not available on API 24
            if (now.time - started.time < minSeconds * 1000) {
                throw e
            }
            if (timesLeft <= 0) {
                throw e
            }
            logger.log { "An error has occurred:$e" }
            logger.log { "Retries left: $timesLeft/$maxRetries" }
        }
    }
}