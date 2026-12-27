package mobi.pocketcad.starfish4a.utils

import java.util.concurrent.atomic.AtomicLong

enum class PrinterDisconnectReason {
    SERIAL_OFFLINE,
    SERIAL_ERROR,
    USB_DETACHED,
}

sealed class PrinterAlertEvent {
    abstract val id: Long
    abstract val timestampMs: Long

    data class PrintFinished(
        override val id: Long,
        override val timestampMs: Long,
    ) : PrinterAlertEvent()

    data class PrinterDisconnected(
        override val id: Long,
        override val timestampMs: Long,
        val reason: PrinterDisconnectReason,
    ) : PrinterAlertEvent()
}

/**
 * Tracks OctoPrint stdout monitoring state transitions and Android USB detach events
 * to emit deduplicated print-finished and printer-disconnected alert events.
 */
class PrinterAlertTracker(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val disconnectDedupWindowMs: Long = 5_000L,
) {
    companion object {
        private val STATE_CHANGE_REGEX = Regex(
            """Changing monitoring state from ["']([^"']+)["'] to ["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )

        private val OPERATIONAL_STATES = setOf(
            "operational",
            "대기 중 (정상)",
        )

        private val FINISHING_OR_PRINTING_STATES = setOf(
            "finishing",
            "printing",
            "printing from sd",
            "마무리 중",
            "출력 중",
            "sd 카드에서 출력 중",
        )

        private val CONNECTED_STATES = setOf(
            "operational",
            "starting",
            "starting print from sd",
            "starting to send file to sd",
            "printing",
            "printing from sd",
            "pausing",
            "paused",
            "resuming",
            "cancelling",
            "finishing",
            "transferring file to printer",
            "transferring file to sd",
            "sending file to sd",
            "대기 중 (정상)",
            "시작 중",
            "sd 카드 출력 시작 중",
            "sd 카드로 파일 전송 시작 중",
            "출력 중",
            "sd 카드에서 출력 중",
            "일시정지 중",
            "일시정지됨",
            "재개 중",
            "취소 중",
            "마무리 중",
            "프린터로 파일 전송 중",
            "sd 카드로 파일 전송 중",
        )

        fun parseMonitoringStateTransition(logLine: String): Pair<String, String>? {
            val match = STATE_CHANGE_REGEX.find(logLine) ?: return null
            val from = match.groupValues.getOrNull(1)?.trim().orEmpty()
            val to = match.groupValues.getOrNull(2)?.trim().orEmpty()
            if (from.isEmpty() || to.isEmpty()) return null
            return from to to
        }

        private fun isOfflineOrErrorState(normalizedState: String): Boolean {
            return normalizedState == "offline" ||
                normalizedState.startsWith("offline ") ||
                normalizedState.startsWith("offline:") ||
                normalizedState.startsWith("offline(") ||
                normalizedState == "closed" ||
                normalizedState.startsWith("closed ") ||
                normalizedState == "error" ||
                normalizedState.startsWith("error:") ||
                normalizedState.startsWith("오프라인") ||
                normalizedState.startsWith("오류")
        }

        private fun isErrorDisconnectState(normalizedState: String): Boolean {
            return normalizedState.contains("error") || normalizedState.contains("오류")
        }
    }

    private val nextId = AtomicLong(1L)
    @Volatile
    private var lastDisconnectAtMs: Long = Long.MIN_VALUE

    @Synchronized
    fun onOctoPrintLogLine(
        logLine: String,
        suppressDisconnect: Boolean = false,
    ): PrinterAlertEvent? {
        val (fromRaw, toRaw) = parseMonitoringStateTransition(logLine) ?: return null
        val from = fromRaw.lowercase()
        val to = toRaw.lowercase()

        if (from in FINISHING_OR_PRINTING_STATES && to in OPERATIONAL_STATES) {
            val now = clockMs()
            return PrinterAlertEvent.PrintFinished(
                id = nextId.getAndIncrement(),
                timestampMs = now,
            )
        }

        if (!suppressDisconnect && from in CONNECTED_STATES && isOfflineOrErrorState(to)) {
            val now = clockMs()
            if (isWithinDedupWindow(now)) return null
            lastDisconnectAtMs = now
            val reason = if (isErrorDisconnectState(to)) {
                PrinterDisconnectReason.SERIAL_ERROR
            } else {
                PrinterDisconnectReason.SERIAL_OFFLINE
            }
            return PrinterAlertEvent.PrinterDisconnected(
                id = nextId.getAndIncrement(),
                timestampMs = now,
                reason = reason,
            )
        }

        return null
    }

    @Synchronized
    fun onUsbDetached(
        wasAttached: Boolean,
        suppressDisconnect: Boolean = false,
    ): PrinterAlertEvent? {
        if (!wasAttached || suppressDisconnect) return null
        val now = clockMs()
        if (isWithinDedupWindow(now)) return null
        lastDisconnectAtMs = now
        return PrinterAlertEvent.PrinterDisconnected(
            id = nextId.getAndIncrement(),
            timestampMs = now,
            reason = PrinterDisconnectReason.USB_DETACHED,
        )
    }

    @Synchronized
    fun reset() {
        lastDisconnectAtMs = Long.MIN_VALUE
    }

    private fun isWithinDedupWindow(nowMs: Long): Boolean {
        val prev = lastDisconnectAtMs
        return prev != Long.MIN_VALUE && (nowMs - prev) < disconnectDedupWindowMs
    }
}
