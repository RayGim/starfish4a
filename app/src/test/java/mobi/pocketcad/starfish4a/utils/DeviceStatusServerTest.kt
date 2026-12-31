package mobi.pocketcad.starfish4a.utils

import android.os.BatteryManager
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

class DeviceStatusServerTest {

    private val gson = Gson()

    @Test
    fun powerSourceFromPlugged_mapsAllKnownSources() {
        assertEquals(BatteryPowerSource.NONE, BatteryInfo.powerSourceFromPlugged(0))
        assertEquals(
            BatteryPowerSource.AC,
            BatteryInfo.powerSourceFromPlugged(BatteryManager.BATTERY_PLUGGED_AC)
        )
        assertEquals(
            BatteryPowerSource.USB,
            BatteryInfo.powerSourceFromPlugged(BatteryManager.BATTERY_PLUGGED_USB)
        )
        assertEquals(
            BatteryPowerSource.WIRELESS,
            BatteryInfo.powerSourceFromPlugged(BatteryManager.BATTERY_PLUGGED_WIRELESS)
        )
        assertEquals(BatteryPowerSource.DOCK, BatteryInfo.powerSourceFromPlugged(8))
        assertEquals(BatteryPowerSource.UNKNOWN, BatteryInfo.powerSourceFromPlugged(16))
    }

    @Test
    fun buildPayload_roundsTemperatureAndIncludesAllTelemetryFields() {
        val battery = BatteryInfo(
            percentage = 95,
            temperatureC = 32.400002f,
            chargeState = BatteryChargeState.CHARGING,
            powerSource = BatteryPowerSource.WIRELESS
        )
        val payload = DeviceStatusServer.buildPayload(
            version = "0.0.6",
            alias = "SM-G950N",
            serverStatus = "Running",
            octoPrintVersion = "2.0.3",
            usbConnected = true,
            cameraRunning = true,
            batteryInfo = battery
        )

        val json = DeviceStatusServer.toJson(payload)
        val parsed = gson.fromJson(json, DeviceStatusPayload::class.java)

        assertEquals("Starfish4a", parsed.app)
        assertEquals("0.0.6", parsed.version)
        assertEquals("SM-G950N", parsed.alias)
        assertEquals("Running", parsed.serverStatus)
        assertEquals("2.0.3", parsed.octoPrintVersion)
        assertTrue(parsed.usbConnected)
        assertTrue(parsed.cameraRunning)
        assertEquals(95, parsed.battery?.percentage)
        assertEquals(32.4, parsed.battery?.temperatureC ?: 0.0, 0.0001)
        assertEquals("CHARGING", parsed.battery?.chargeState)
        assertEquals("WIRELESS", parsed.battery?.powerSource)
        assertFalse(parsed.battery?.isOverheating ?: true)
    }

    @Test
    fun buildPayload_handlesNullBatteryInfo() {
        val payload = DeviceStatusServer.buildPayload(
            version = "0.0.6",
            alias = "TestPhone",
            serverStatus = "Stopped",
            octoPrintVersion = "",
            usbConnected = false,
            cameraRunning = false,
            batteryInfo = null
        )

        assertNull(payload.battery)
    }

    @Test
    fun httpEndpoint_servesJsonOnStatusPathsAndHandlesCorsAndErrors() {
        val sampleJson = DeviceStatusServer.toJson(
            DeviceStatusServer.buildPayload(
                version = "0.0.6",
                alias = "SilverLady8",
                serverStatus = "Running",
                octoPrintVersion = "2.0.3",
                usbConnected = true,
                cameraRunning = false,
                batteryInfo = BatteryInfo(
                    percentage = 82,
                    temperatureC = 45.2f,
                    chargeState = BatteryChargeState.CHARGING,
                    powerSource = BatteryPowerSource.WIRELESS
                )
            )
        )
        val endpoint = DeviceStatusServer.HttpEndpoint(0) { sampleJson }
        endpoint.start()
        try {
            val port = endpoint.listeningPort

            for (path in listOf("/status", "/api/status", "/")) {
                val conn = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                assertEquals(200, conn.responseCode)
                assertTrue(conn.contentType.startsWith("application/json"))
                assertEquals("*", conn.getHeaderField("Access-Control-Allow-Origin"))
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val parsed = gson.fromJson(body, DeviceStatusPayload::class.java)
                assertEquals("Starfish4a", parsed.app)
                assertEquals(82, parsed.battery?.percentage)
                assertTrue(parsed.battery?.isOverheating == true)
                conn.disconnect()
            }

            val notFoundConn = URL("http://127.0.0.1:$port/unknown").openConnection() as HttpURLConnection
            notFoundConn.requestMethod = "GET"
            assertEquals(404, notFoundConn.responseCode)
            notFoundConn.disconnect()

            val postConn = URL("http://127.0.0.1:$port/status").openConnection() as HttpURLConnection
            postConn.requestMethod = "POST"
            assertEquals(405, postConn.responseCode)
            postConn.disconnect()

            val optionsConn = URL("http://127.0.0.1:$port/status").openConnection() as HttpURLConnection
            optionsConn.requestMethod = "OPTIONS"
            assertEquals(204, optionsConn.responseCode)
            assertEquals("*", optionsConn.getHeaderField("Access-Control-Allow-Origin"))
            optionsConn.disconnect()
        } finally {
            endpoint.stop()
        }
    }
}
