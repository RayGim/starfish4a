package mobi.pocketcad.starfish4a.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrinterAlertTrackerTest {

    @Test
    fun finishingToOperational_emitsPrintFinished() {
        val tracker = PrinterAlertTracker(clockMs = { 1_000L })

        val event = tracker.onOctoPrintLogLine(
            """2026-12-28 00:10:00,123 - octoprint.plugins.serial_connector.serial_comm - INFO - Changing monitoring state from "Finishing" to "Operational""""
        )

        assertTrue(event is PrinterAlertEvent.PrintFinished)
        assertEquals(1_000L, event?.timestampMs)
    }

    @Test
    fun printingDirectlyToOperational_emitsPrintFinished() {
        val tracker = PrinterAlertTracker(clockMs = { 2_000L })

        val event = tracker.onOctoPrintLogLine(
            "Changing monitoring state from 'Printing' to 'Operational'"
        )

        assertTrue(event is PrinterAlertEvent.PrintFinished)
    }

    @Test
    fun localizedKoreanFinishingToOperational_emitsPrintFinished() {
        val tracker = PrinterAlertTracker(clockMs = { 2_500L })

        val event = tracker.onOctoPrintLogLine(
            """Changing monitoring state from "마무리 중" to "대기 중 (정상)""""
        )

        assertTrue(event is PrinterAlertEvent.PrintFinished)
    }

    @Test
    fun cancellingToOperational_doesNotEmitPrintFinished() {
        val tracker = PrinterAlertTracker(clockMs = { 3_000L })

        val event = tracker.onOctoPrintLogLine(
            """Changing monitoring state from "Cancelling" to "Operational""""
        )

        assertNull(event)
    }

    @Test
    fun operationalToOffline_emitsSerialOfflineDisconnect() {
        val tracker = PrinterAlertTracker(clockMs = { 4_000L })

        val event = tracker.onOctoPrintLogLine(
            """Changing monitoring state from "Operational" to "Offline""""
        )

        assertTrue(event is PrinterAlertEvent.PrinterDisconnected)
        assertEquals(
            PrinterDisconnectReason.SERIAL_OFFLINE,
            (event as PrinterAlertEvent.PrinterDisconnected).reason
        )
    }

    @Test
    fun printingToOfflineAfterError_emitsSerialErrorDisconnect() {
        val tracker = PrinterAlertTracker(clockMs = { 5_000L })

        val event = tracker.onOctoPrintLogLine(
            """Changing monitoring state from "Printing" to "Offline after error""""
        )

        assertTrue(event is PrinterAlertEvent.PrinterDisconnected)
        assertEquals(
            PrinterDisconnectReason.SERIAL_ERROR,
            (event as PrinterAlertEvent.PrinterDisconnected).reason
        )
    }

    @Test
    fun connectingToOffline_doesNotEmitDisconnect() {
        val tracker = PrinterAlertTracker(clockMs = { 6_000L })

        assertNull(
            tracker.onOctoPrintLogLine(
                """Changing monitoring state from "Connecting" to "Offline""""
            )
        )
        assertNull(
            tracker.onOctoPrintLogLine(
                """Changing monitoring state from "Detecting serial connection" to "Error""""
            )
        )
    }

    @Test
    fun usbDetached_andSubsequentSerialOffline_areDeduplicated() {
        var now = 10_000L
        val tracker = PrinterAlertTracker(clockMs = { now }, disconnectDedupWindowMs = 5_000L)

        val usbEvent = tracker.onUsbDetached(wasAttached = true)
        assertTrue(usbEvent is PrinterAlertEvent.PrinterDisconnected)
        assertEquals(
            PrinterDisconnectReason.USB_DETACHED,
            (usbEvent as PrinterAlertEvent.PrinterDisconnected).reason
        )

        // Serial log arrives 1.5s later — should be deduplicated
        now += 1_500L
        assertNull(
            tracker.onOctoPrintLogLine(
                """Changing monitoring state from "Operational" to "Offline after error""""
            )
        )

        // After dedup window passes, a new disconnect triggers again
        now += 6_000L
        val laterEvent = tracker.onOctoPrintLogLine(
            """Changing monitoring state from "Operational" to "Offline""""
        )
        assertTrue(laterEvent is PrinterAlertEvent.PrinterDisconnected)
    }

    @Test
    fun usbDetached_whenNeverAttached_returnsNull() {
        val tracker = PrinterAlertTracker(clockMs = { 10_000L })
        assertNull(tracker.onUsbDetached(wasAttached = false))
    }

    @Test
    fun suppressDisconnect_ignoresDisconnectDuringIntentionalStopOrRestart() {
        val tracker = PrinterAlertTracker(clockMs = { 10_000L })

        assertNull(
            tracker.onOctoPrintLogLine(
                """Changing monitoring state from "Operational" to "Offline"""",
                suppressDisconnect = true
            )
        )
        assertNull(
            tracker.onUsbDetached(
                wasAttached = true,
                suppressDisconnect = true
            )
        )
    }
}
