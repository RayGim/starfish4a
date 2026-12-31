package mobi.pocketcad.starfish4a.utils

import android.content.Context
import com.google.gson.Gson
import fi.iki.elonen.NanoHTTPD
import mobi.pocketcad.starfish4a.repository.LoggerRepository
import mobi.pocketcad.starfish4a.repository.OctoPrintHandlerRepository
import kotlin.math.roundToInt

data class BatteryStatusPayload(
    val percentage: Int,
    val temperatureC: Double,
    val chargeState: String,
    val powerSource: String,
    val isOverheating: Boolean
)

data class DeviceStatusPayload(
    val app: String = APP_NAME,
    val version: String,
    val alias: String,
    val serverStatus: String,
    val octoPrintVersion: String,
    val usbConnected: Boolean,
    val cameraRunning: Boolean,
    val battery: BatteryStatusPayload?
) {
    companion object {
        const val APP_NAME = "Starfish4a"
    }
}

/**
 * Lightweight local HTTP JSON endpoint (default port 5002) exposing Starfish4a host telemetry
 * (battery level, temperature, charging/wireless state, alias, USB/camera status) for companion
 * apps such as PocketCAD Explorer, even when the camera MJPEG server (:5001) is disabled.
 */
class DeviceStatusServer(
    private val context: Context,
    private val octoPrintHandler: OctoPrintHandlerRepository,
    private val logger: LoggerRepository,
    val port: Int = DEFAULT_PORT
) {
    companion object {
        const val DEFAULT_PORT = 5002
        const val STATUS_PATH = "/status"
        const val API_STATUS_PATH = "/api/status"
        private const val MIME_JSON = "application/json; charset=utf-8"

        private val gson = Gson()

        fun buildPayload(
            version: String,
            alias: String,
            serverStatus: String,
            octoPrintVersion: String,
            usbConnected: Boolean,
            cameraRunning: Boolean,
            batteryInfo: BatteryInfo?
        ): DeviceStatusPayload {
            val batteryPayload = batteryInfo?.let { info ->
                BatteryStatusPayload(
                    percentage = info.percentage,
                    temperatureC = (info.temperatureC * 10f).roundToInt() / 10.0,
                    chargeState = info.chargeState.name,
                    powerSource = info.powerSource.name,
                    isOverheating = info.isOverheating
                )
            }
            return DeviceStatusPayload(
                app = DeviceStatusPayload.APP_NAME,
                version = version,
                alias = alias,
                serverStatus = serverStatus,
                octoPrintVersion = octoPrintVersion,
                usbConnected = usbConnected,
                cameraRunning = cameraRunning,
                battery = batteryPayload
            )
        }

        fun toJson(payload: DeviceStatusPayload): String = gson.toJson(payload)
    }

    private val lock = Any()
    private var server: HttpEndpoint? = null

    private val appVersion: String by lazy {
        try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    fun startServer() {
        synchronized(lock) {
            if (server?.isAlive == true) return
            val endpoint = HttpEndpoint(port) { buildCurrentStatusJson() }
            try {
                endpoint.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
                server = endpoint
                logger.log(this) { "Device status HTTP server listening on port $port ($STATUS_PATH)" }
            } catch (e: Exception) {
                logger.log(this) { "Failed to start device status server on port $port: ${e.message}" }
                try {
                    endpoint.stop()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun stopServer() {
        synchronized(lock) {
            val active = server ?: return
            server = null
            try {
                active.stop()
                logger.log(this) { "Device status HTTP server stopped" }
            } catch (e: Exception) {
                logger.log(this) { "Error stopping device status server: ${e.message}" }
            }
        }
    }

    private fun buildCurrentStatusJson(): String {
        val payload = buildPayload(
            version = appVersion,
            alias = octoPrintHandler.serverAlias.value,
            serverStatus = octoPrintHandler.serverState.value.name,
            octoPrintVersion = octoPrintHandler.octoPrintVersion.value,
            usbConnected = octoPrintHandler.usbDeviceStatus.value.isAttached,
            cameraRunning = octoPrintHandler.cameraServerStatus.value,
            batteryInfo = BatteryInfo.readCurrent(context)
        )
        return toJson(payload)
    }

    internal class HttpEndpoint(
        port: Int,
        private val statusJsonProvider: () -> String
    ) : NanoHTTPD(port) {

        override fun serve(session: IHTTPSession?): Response {
            val method = session?.method
            val uri = session?.uri?.trimEnd('/').orEmpty()

            if (method == Method.OPTIONS) {
                return newFixedLengthResponse(Response.Status.NO_CONTENT, MIME_PLAINTEXT, "").apply {
                    addCorsHeaders(this)
                }
            }

            if (method != Method.GET && method != Method.HEAD) {
                return newFixedLengthResponse(
                    Response.Status.METHOD_NOT_ALLOWED,
                    MIME_PLAINTEXT,
                    "Method Not Allowed"
                ).apply {
                    addCorsHeaders(this)
                }
            }

            return when (uri) {
                STATUS_PATH, API_STATUS_PATH, "" -> {
                    val body = statusJsonProvider()
                    newFixedLengthResponse(Response.Status.OK, MIME_JSON, body).apply {
                        addCorsHeaders(this)
                        addHeader("Cache-Control", "no-store")
                    }
                }
                else -> {
                    newFixedLengthResponse(
                        Response.Status.NOT_FOUND,
                        MIME_PLAINTEXT,
                        "Not Found"
                    ).apply {
                        addCorsHeaders(this)
                    }
                }
            }
        }

        private fun addCorsHeaders(response: Response) {
            response.addHeader("Access-Control-Allow-Origin", "*")
            response.addHeader("Access-Control-Allow-Methods", "GET, HEAD, OPTIONS")
            response.addHeader("Access-Control-Allow-Headers", "Content-Type")
        }
    }
}
