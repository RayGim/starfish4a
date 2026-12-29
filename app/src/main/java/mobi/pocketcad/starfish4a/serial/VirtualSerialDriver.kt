package mobi.pocketcad.starfish4a.serial

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import com.hoho.android.usbserial.driver.*
import com.hoho.android.usbserial.util.SerialInputOutputManager
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.repository.LoggerRepository
import mobi.pocketcad.starfish4a.repository.OctoPrintHandlerRepository
import mobi.pocketcad.starfish4a.service.OctoPrintService
import mobi.pocketcad.starfish4a.utils.preferences.MainPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

enum class SerialDriverClass {
    PROLIFIC,
    CDC,
    FTDI,
    CH341,
    CP21XX,
    UNKNOWN
}

data class ConnectedUsbDevice(
    val deviceName: String,
    val productId: Int,
    val vendorId: Int,
    var driverClass: SerialDriverClass,
    var isSelected: Boolean,
    val autoDetect: Boolean,
    val device: UsbDevice
)

fun ConnectedUsbDevice.createDriver(): UsbSerialDriver? {
    return when (driverClass) {
        SerialDriverClass.CP21XX -> Cp21xxSerialDriver(device)
        SerialDriverClass.FTDI -> FtdiSerialDriver(device)
        SerialDriverClass.PROLIFIC -> ProlificSerialDriver(device)
        SerialDriverClass.CH341 -> Ch34xSerialDriver(device)
        SerialDriverClass.CDC -> CdcAcmSerialDriver(device)
        SerialDriverClass.UNKNOWN -> return null
    }
}

fun ConnectedUsbDevice.id(): String {
    return vendorId.toString() + productId.toString()
}

class VirtualSerialDriver(
    val context: Context,
    private val prefs: MainPreferences,
    private val octoPrintHandler: OctoPrintHandlerRepository,
    private val logger: LoggerRepository
) : VSPListener, SerialInputOutputManager.Listener {
    val pty by lazy { VSPPty() }

    private val usbManager by lazy {
        context.getSystemService(Context.USB_SERVICE) as UsbManager
    }

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val serialLock = Any()

    private fun showToast(message: String) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        } else {
            mainHandler.post {
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    var selectedDevice: UsbSerialDriver? = null
    var port: UsbSerialPort? = null
    var connection: UsbDeviceConnection? = null
    var serialInputManager: SerialInputOutputManager? = null
    private var serialExecutor: ExecutorService? = null
    var currentBaudrate = -1
    var ptyThread: Thread? = null
    var requestedDevice: ConnectedUsbDevice? = null
    private var pendingPermissionDeviceName: String? = null
    private var pendingPermissionRequestedAtMs: Long = 0L
    private val deniedPermissionDeviceNames = mutableSetOf<String>()
    var connectedDevices = MutableStateFlow(listOf<ConnectedUsbDevice>())

    companion object {
        const val usbPermissionRequestCode = 2212
        private const val PERMISSION_REQUEST_COOLDOWN_MS = 10_000L
        private const val USER_REQUEST_COOLDOWN_MS = 1_500L
    }

    fun initializeVSP() {
        pty.setVSPListener(this)
    }

    fun handlePtyThread() {
        synchronized(serialLock) {
            if (ptyThread?.isAlive == true) return
            val filesDirPath = try {
                context.filesDir.canonicalPath
            } catch (_: IOException) {
                context.filesDir.absolutePath
            }
            ptyThread = Thread {
                pty.runPtyThread("$filesDirPath/serialpipe")
            }.apply { start() }
        }
    }

    fun stopPtyThread() {
        closeSerialConnection(clearSelectedDevice = true)
        synchronized(serialLock) {
            ptyThread?.interrupt()
            ptyThread = null
        }
    }

    /**
     * Safely stops the active SerialInputOutputManager, shuts down its executor thread,
     * and closes the USB serial port and UsbDeviceConnection.
     */
    fun closeSerialConnection(clearSelectedDevice: Boolean = false) {
        synchronized(serialLock) {
            closeSerialConnectionLocked(clearSelectedDevice)
        }
    }

    private fun closeSerialConnectionLocked(clearSelectedDevice: Boolean) {
        val manager = serialInputManager
        serialInputManager = null
        if (manager != null) {
            // Detach listener first so closing the port below does not re-enter onRunError.
            manager.listener = null
            manager.stop()
        }

        val activePort = port
        port = null
        if (activePort != null) {
            try {
                // Closing the port also interrupts blocking read() inside SerialInputOutputManager.
                activePort.close()
            } catch (e: Exception) {
                logger.log(this) { "Error closing serial port: ${e.message}" }
            }
        }

        val activeConnection = connection
        connection = null
        if (activeConnection != null) {
            try {
                activeConnection.close()
            } catch (e: Exception) {
                logger.log(this) { "Error closing USB connection: ${e.message}" }
            }
        }

        val executor = serialExecutor
        serialExecutor = null
        executor?.shutdownNow()

        currentBaudrate = -1
        if (clearSelectedDevice) {
            selectedDevice = null
        }
    }

    private val printerProber by lazy { UsbSerialProber(getCustomPrinterProber()) }

    fun tryToSelectDevice(
        device: ConnectedUsbDevice,
        allowPermissionRequest: Boolean = true,
        userInitiated: Boolean = false
    ) {
        val devices = connectedDevices.value
        if (device.driverClass != SerialDriverClass.UNKNOWN) {
            if (!usbManager.hasPermission(device.device)) {
                if (!allowPermissionRequest) {
                    return
                }
                val shouldRequest = synchronized(serialLock) {
                    val now = SystemClock.elapsedRealtime()
                    if (userInitiated) {
                        deniedPermissionDeviceNames.remove(device.deviceName)
                    } else if (device.deviceName in deniedPermissionDeviceNames) {
                        return@synchronized false
                    }
                    val cooldown = if (userInitiated) {
                        USER_REQUEST_COOLDOWN_MS
                    } else {
                        PERMISSION_REQUEST_COOLDOWN_MS
                    }
                    if (pendingPermissionDeviceName == device.deviceName &&
                        (now - pendingPermissionRequestedAtMs) < cooldown
                    ) {
                        return@synchronized false
                    }
                    pendingPermissionDeviceName = device.deviceName
                    pendingPermissionRequestedAtMs = now
                    requestedDevice = device
                    true
                }
                if (!shouldRequest) {
                    return
                }
                val intent = Intent(OctoPrintService.BROADCAST_SERVICE_USB_GOT_ACCESS).apply {
                    setPackage(context.packageName)
                }
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val mPendingIntent =
                    PendingIntent.getBroadcast(context, usbPermissionRequestCode, intent, flags)
                usbManager.requestPermission(device.device, mPendingIntent)
                logger.log(this) { "REQUESTED DEVICE (${device.deviceName})" }
                showToast(context.getString(R.string.requesting_usb_permission))
            } else {
                val newDriver = device.createDriver()
                synchronized(serialLock) {
                    val previous = selectedDevice
                    val deviceChanged = previous == null ||
                        previous.device.deviceName != device.device.deviceName ||
                        previous.javaClass != newDriver?.javaClass
                    if (deviceChanged) {
                        closeSerialConnectionLocked(clearSelectedDevice = false)
                        selectedDevice = newDriver
                    }
                    if (requestedDevice?.device?.deviceName == device.device.deviceName) {
                        requestedDevice = null
                    }
                    if (pendingPermissionDeviceName == device.deviceName) {
                        pendingPermissionDeviceName = null
                    }
                    deniedPermissionDeviceNames.remove(device.deviceName)
                }
                prefs.defaultPrinterCustomDriver = device.driverClass.name
                prefs.defaultPrinterPid = device.productId
                prefs.defaultPrinterVid = device.vendorId
                devices.forEach {
                    it.isSelected = it.deviceName == device.deviceName
                }

                connectedDevices.value = listOf()
                connectedDevices.value = devices

                octoPrintHandler.usbAttached(device.device.deviceName)
            }
        } else {
            showToast(context.getString(R.string.no_driver_selected))
        }
    }

    fun handlePermissionResult(intent: Intent?) {
        val granted = intent?.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) ?: false
        val extraDevice = extractUsbDevice(intent)
        val target = synchronized(serialLock) {
            val currentRequested = requestedDevice
            val resolved = when {
                currentRequested != null &&
                    (extraDevice == null || currentRequested.device.deviceName == extraDevice.deviceName) ->
                    currentRequested
                extraDevice != null ->
                    connectedDevices.value.firstOrNull { it.deviceName == extraDevice.deviceName }
                else -> currentRequested
            }
            if (resolved != null && pendingPermissionDeviceName == resolved.deviceName) {
                pendingPermissionDeviceName = null
            } else if (extraDevice != null && pendingPermissionDeviceName == extraDevice.deviceName) {
                pendingPermissionDeviceName = null
            }
            resolved
        } ?: return

        if (granted || usbManager.hasPermission(target.device)) {
            tryToSelectDevice(target, allowPermissionRequest = false)
        } else {
            logger.log(this) { "USB permission denied for ${target.deviceName}" }
            synchronized(serialLock) {
                deniedPermissionDeviceNames.add(target.deviceName)
                if (requestedDevice?.device?.deviceName == target.device.deviceName) {
                    requestedDevice = null
                }
            }
        }
    }

    /**
     * Cleans up any active port/thread if the detached device matches the selected printer,
     * then refreshes the device list.
     *
     * @return true if a selected USB serial device remains attached, false otherwise.
     */
    fun onUsbDeviceDetached(detachedDevice: UsbDevice?): Boolean {
        val currentUsbNames = usbManager.deviceList.keys
        synchronized(serialLock) {
            val selectedName = selectedDevice?.device?.deviceName
            val detachedMatchesSelected = selectedName != null && (
                detachedDevice == null ||
                    detachedDevice.deviceName == selectedName ||
                    selectedName !in currentUsbNames
                )
            if (detachedMatchesSelected) {
                logger.log(this) { "USB device detached ($selectedName), closing serial connection" }
                closeSerialConnectionLocked(clearSelectedDevice = true)
            }
            val requestedName = requestedDevice?.device?.deviceName
            if (requestedName != null &&
                (detachedDevice == null || detachedDevice.deviceName == requestedName || requestedName !in currentUsbNames)
            ) {
                requestedDevice = null
            }
            if (pendingPermissionDeviceName != null &&
                (detachedDevice == null || detachedDevice.deviceName == pendingPermissionDeviceName || pendingPermissionDeviceName !in currentUsbNames)
            ) {
                pendingPermissionDeviceName = null
            }
            if (detachedDevice != null) {
                deniedPermissionDeviceNames.remove(detachedDevice.deviceName)
            }
            deniedPermissionDeviceNames.retainAll(currentUsbNames)
        }

        val activePort = updateDevicesList(
            OctoPrintService.BROADCAST_SERVICE_USB_GOT_ACCESS,
            allowPermissionRequest = false
        )
        return activePort != null
    }

    fun updateDevicesList(intent: String, allowPermissionRequest: Boolean = true): String? {
        val deviceMap = usbManager.deviceList

        synchronized(serialLock) {
            val selectedName = selectedDevice?.device?.deviceName
            if (selectedName != null && selectedName !in deviceMap.keys) {
                logger.log(this) { "Selected USB device ($selectedName) disappeared, closing serial connection" }
                closeSerialConnectionLocked(clearSelectedDevice = true)
            }
            if (pendingPermissionDeviceName != null && pendingPermissionDeviceName !in deviceMap.keys) {
                pendingPermissionDeviceName = null
            }
            deniedPermissionDeviceNames.retainAll(deviceMap.keys)
        }

        val currentSelectedName = synchronized(serialLock) { selectedDevice?.device?.deviceName }

        connectedDevices.value = deviceMap.map {
            // Try to autodetect driver
            var driverClass = when (printerProber.probeDevice(it.value)) {
                is Cp21xxSerialDriver -> SerialDriverClass.CP21XX
                is FtdiSerialDriver -> SerialDriverClass.FTDI
                is ProlificSerialDriver -> SerialDriverClass.PROLIFIC
                is Ch34xSerialDriver -> SerialDriverClass.CH341
                is CdcAcmSerialDriver -> SerialDriverClass.CDC
                else -> SerialDriverClass.UNKNOWN
            }

            val autoDetected = driverClass != SerialDriverClass.UNKNOWN

            if (it.value.productId == prefs.defaultPrinterPid && it.value.vendorId == prefs.defaultPrinterVid) {
                if (!prefs.defaultPrinterCustomDriver.isNullOrBlank()) {
                    try {
                        driverClass = SerialDriverClass.valueOf(prefs.defaultPrinterCustomDriver!!)
                    } catch (_: IllegalArgumentException) {
                        // Ignore stale driver preference
                    }
                }
            }

            ConnectedUsbDevice(
                it.value.deviceName,
                it.value.productId,
                it.value.vendorId,
                driverClass,
                isSelected = it.value.deviceName == currentSelectedName,
                autoDetected,
                it.value
            )
        }

        val hasActiveSelected = synchronized(serialLock) { selectedDevice != null }
        if (!hasActiveSelected) {
            // Prefer last device over autodetected one
            val preferred = connectedDevices.value.firstOrNull {
                it.productId == prefs.defaultPrinterPid &&
                    it.vendorId == prefs.defaultPrinterVid &&
                    it.driverClass != SerialDriverClass.UNKNOWN
            }
            if (preferred != null) {
                tryToSelectDevice(
                    preferred,
                    allowPermissionRequest = allowPermissionRequest,
                    userInitiated = false
                )
            } else {
                // Use automatically detected one as second choice
                connectedDevices.value.firstOrNull { it.driverClass != SerialDriverClass.UNKNOWN }?.apply {
                    tryToSelectDevice(
                        this,
                        allowPermissionRequest = allowPermissionRequest,
                        userInitiated = false
                    )
                }
            }
        }

        return synchronized(serialLock) { selectedDevice?.device?.deviceName }
    }

    override fun onDataReceived(data: SerialData?) {
        if (data == null) return
        try {
            synchronized(serialLock) {
                val resolvedBaudrate = pty.getBaudrate(data.baudrate)
                logger.log(this) { resolvedBaudrate.toString() }
                val newConnectionRequired = (
                    (data.isStartPacket || currentBaudrate != data.baudrate) &&
                        selectedDevice != null
                    )
                if (newConnectionRequired || port?.isOpen != true) {
                    if (selectedDevice == null) {
                        // Never trigger interactive USB permission prompts or Toasts from
                        // background OctoPrint serial polling; only bind if already permitted.
                        updateDevicesList(
                            OctoPrintService.BROADCAST_SERVICE_USB_GOT_ACCESS,
                            allowPermissionRequest = false
                        )
                        if (selectedDevice == null) return
                    }

                    val activeDriver = selectedDevice ?: return
                    closeSerialConnectionLocked(clearSelectedDevice = false)

                    val openedConnection = usbManager.openDevice(activeDriver.device)
                    if (openedConnection == null) {
                        logger.log(this) {
                            "Failed to open USB device ${activeDriver.device.deviceName} (detached or permission missing)"
                        }
                        return
                    }

                    val openedPort = activeDriver.ports.firstOrNull()
                    if (openedPort == null) {
                        openedConnection.close()
                        logger.log(this) { "No serial ports exposed on ${activeDriver.device.deviceName}" }
                        return
                    }

                    try {
                        openedPort.open(openedConnection)
                        // @TODO get it from flags
                        openedPort.setParameters(
                            resolvedBaudrate,
                            8,
                            UsbSerialPort.STOPBITS_1,
                            UsbSerialPort.PARITY_NONE
                        )
                        if (newConnectionRequired) {
                            openedPort.dtr = true
                            openedPort.rts = true
                        }
                    } catch (e: Exception) {
                        try {
                            openedPort.close()
                        } catch (_: Exception) {
                        }
                        try {
                            openedConnection.close()
                        } catch (_: Exception) {
                        }
                        throw e
                    }

                    connection = openedConnection
                    port = openedPort
                    currentBaudrate = data.baudrate

                    val ioManager = SerialInputOutputManager(openedPort, null)
                    ioManager.listener = object : SerialInputOutputManager.Listener {
                        override fun onNewData(incoming: ByteArray) {
                            this@VirtualSerialDriver.onNewData(incoming)
                        }

                        override fun onRunError(e: Exception?) {
                            handleReaderError(ioManager, e)
                        }
                    }
                    val executor = Executors.newSingleThreadExecutor()
                    serialInputManager = ioManager
                    serialExecutor = executor
                    executor.submit(ioManager)
                }

                if (data.data.size > 1) {
                    try {
                        port?.write(data.serialData, 5000)
                    } catch (e: Exception) {
                        logger.log(this) { "Serial write failed (${e.message}), closing serial connection" }
                        closeSerialConnectionLocked(clearSelectedDevice = false)
                    }
                }
            }
        } catch (e: Exception) {
            logger.log(this) { "Exception during write ${e.message}" }
            closeSerialConnection(clearSelectedDevice = false)
        }
    }

    private fun handleReaderError(source: SerialInputOutputManager, e: Exception?) {
        synchronized(serialLock) {
            if (serialInputManager !== source) return
            logger.log(this) { "Serial read error (${e?.message}), closing serial connection" }
            closeSerialConnectionLocked(clearSelectedDevice = false)
        }
    }

    override fun onNewData(data: ByteArray) {
        pty.writeData(data)
    }

    override fun onRunError(e: Exception?) {
        logger.log(this) { "Serial read error (${e?.message}), closing serial connection" }
        closeSerialConnection(clearSelectedDevice = false)
    }

    @Suppress("DEPRECATION")
    private fun extractUsbDevice(intent: Intent?): UsbDevice? {
        if (intent == null) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }
    }
}