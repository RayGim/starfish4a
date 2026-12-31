package mobi.pocketcad.starfish4a.service

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.asLiveData
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.repository.*
import mobi.pocketcad.starfish4a.serial.VirtualSerialDriver
import mobi.pocketcad.starfish4a.serial.id
import mobi.pocketcad.starfish4a.ui.MainActivity
import mobi.pocketcad.starfish4a.utils.DeviceStatusServer
import mobi.pocketcad.starfish4a.utils.PrinterAlertEvent
import mobi.pocketcad.starfish4a.utils.PrinterDisconnectReason
import mobi.pocketcad.starfish4a.utils.TimelapseExportWatcher
import mobi.pocketcad.starfish4a.viewmodel.InstallationViewModel
import kotlinx.coroutines.*
import org.koin.android.ext.android.inject
import java.io.File


// OctoprintService handles foreground service that OctoPrintManager resides in
class OctoPrintService : LifecycleService() {
    private val handlerRepository: OctoPrintHandlerRepository by inject()
    private val bootstrapRepository: BootstrapRepository by inject()
    private val fifoEventRepository: FIFOEventRepository by inject()
    private val extensionsRepository: ExtensionsRepository by inject()
    private val timelapseExportWatcher: TimelapseExportWatcher by inject()
    private val deviceStatusServer: DeviceStatusServer by inject()

    private val scope = CoroutineScope(Dispatchers.IO)
    private val notificationManager by lazy { getSystemService(NOTIFICATION_SERVICE) as NotificationManager }
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    @Volatile
    private var isDestroyed = false

    companion object {
        // Constants
        const val LOG_TAG = "Octo4a_Service"

        const val NOTIFICATION_ID = 1
        const val ALERT_NOTIFICATION_ID = 3
        const val CHANNEL_ID = "octo4a_notification_channel"
        const val ALERT_CHANNEL_ID = "octo4a_printer_alerts_channel"

        const val ACTION_REFRESH_NOTIFICATION = "mobi.pocketcad.starfish4a.REFRESH_NOTIFICATION"
        const val BROADCAST_SERVICE_RECEIVE_ACTION = "mobi.pocketcad.starfish4a.service_receive_event"
        const val BROADCAST_SERVICE_USB_GOT_ACCESS = "mobi.pocketcad.starfish4a.usb_access_received"
        const val EVENT_USB_ATTACHED = "android.hardware.usb.action.USB_DEVICE_ATTACHED"
        const val EVENT_USB_DETACHED = "android.hardware.usb.action.USB_DEVICE_DETACHED"
        const val EXTRA_EVENTDATA = "EXTRA_EVENTDATA"

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    val virtualSerialDriver: VirtualSerialDriver by inject()

    // Prepares intent filter for broadcast receiver
    private val intentFilter by lazy {
        val filter = IntentFilter()
        filter.addAction(BROADCAST_SERVICE_RECEIVE_ACTION)
        filter.addAction(BROADCAST_SERVICE_USB_GOT_ACCESS)
        filter.addAction(EVENT_USB_ATTACHED)
        filter.addAction(EVENT_USB_DETACHED)

        filter
    }

    private val notificationBuilder by lazy {
        val notificationIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("OctoPrint")
            .setContentText("...")
            .setVibrate(null)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setSmallIcon(R.drawable.ic_print_24px)
            .setContentIntent(pendingIntent)
    }

    private fun statusTextFor(status: ServerStatus): String = when (status) {
        ServerStatus.Running -> resources.getString(R.string.notification_status_running)
        ServerStatus.Stopped, ServerStatus.ShuttingDown -> resources.getString(R.string.notification_status_stopped)
        ServerStatus.DownloadingBootstrap, ServerStatus.ExtractingBootstrap -> resources.getString(R.string.notification_status_installing)
        else -> resources.getString(R.string.notification_status_starting)
    }

    private fun updateNotificationStatus(status: String) {
        if (isDestroyed) return
        createNotificationChannel()
        notificationBuilder.setContentText(status)
        notificationManager.notify(NOTIFICATION_ID, notificationBuilder.build())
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

    private val broadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            when (intent?.action) {
                EVENT_USB_ATTACHED -> {
                    virtualSerialDriver.updateDevicesList(BROADCAST_SERVICE_USB_GOT_ACCESS)
                    verifyPtyRunning()
                }

                EVENT_USB_DETACHED -> {
                    val detachedDevice = extractUsbDevice(intent)
                    val stillAttached = virtualSerialDriver.onUsbDeviceDetached(detachedDevice)
                    if (!stillAttached) {
                        handlerRepository.usbDetached()
                    }
                }

                BROADCAST_SERVICE_USB_GOT_ACCESS -> {
                    virtualSerialDriver.handlePermissionResult(intent)
                    verifyPtyRunning()
                }
            }
        }
    }

    override fun onCreate() {
        isRunning = true
        createNotificationChannel()
        ContextCompat.registerReceiver(
            this,
            broadcastReceiver,
            intentFilter,
            ContextCompat.RECEIVER_EXPORTED
        )
        bootstrapRepository.ensureHomeDirectory()

        scope.launch {
            deviceStatusServer.startServer()
            virtualSerialDriver.initializeVSP()
            virtualSerialDriver.handlePtyThread()
            handlerRepository.beginInstallation()
        }

        scope.launch {
            while (isActive) {
                timelapseExportWatcher.scanAndExportOnce()
                delay(15_000L)
            }
        }

        handlerRepository.serverState.asLiveData().observe(this) {
            if (isDestroyed) return@observe
            if (it != ServerStatus.ShuttingDown && it != ServerStatus.Stopped) {
                verifyPtyRunning()
            }
            updateNotificationStatus(statusTextFor(it))
        }
        var lastNotifiedAlertId = -1L
        handlerRepository.printerAlertEvent.asLiveData().observe(this) { event ->
            if (isDestroyed) return@observe
            if (event != null && event.id != lastNotifiedAlertId) {
                lastNotifiedAlertId = event.id
                postPrinterAlertNotification(event)
            }
        }
        fifoEventRepository.eventState.observe(this) {
            when (it.eventType) {
                "stopServer" -> handlerRepository.stopOctoPrint()
                "restartServer" -> scope.launch {
                    handlerRepository.restartOctoPrint()
                }
            }
        }
        super.onCreate()
    }

    private fun postPrinterAlertNotification(event: PrinterAlertEvent) {
        createNotificationChannel()
        val (titleRes, messageRes) = when (event) {
            is PrinterAlertEvent.PrintFinished ->
                R.string.printer_alert_print_finished_title to R.string.printer_alert_print_finished_message

            is PrinterAlertEvent.PrinterDisconnected -> {
                val msg = when (event.reason) {
                    PrinterDisconnectReason.USB_DETACHED -> R.string.printer_alert_disconnected_usb_message
                    PrinterDisconnectReason.SERIAL_ERROR -> R.string.printer_alert_disconnected_error_message
                    PrinterDisconnectReason.SERIAL_OFFLINE -> R.string.printer_alert_disconnected_serial_message
                }
                R.string.printer_alert_disconnected_title to msg
            }
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            ALERT_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_print_24px)
            .setContentTitle(getString(titleRes))
            .setContentText(getString(messageRes))
            .setStyle(NotificationCompat.BigTextStyle().bigText(getString(messageRes)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        try {
            notificationManager.notify(ALERT_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notification permission disabled on Android 13+; MainActivity dialog still displays.
        }
    }

    fun verifyPtyRunning() {
        val ptyFile = File(filesDir, "serialpipe")
        if (!ptyFile.exists()) {
            virtualSerialDriver.initializeVSP()
            virtualSerialDriver.handlePtyThread()
        }
    }

    override fun onDestroy() {
        isDestroyed = true
        isRunning = false
        // Stop lifecycle observers before triggering shutdown state changes so notifications are not re-posted
        super.onDestroy()
        handlerRepository.stopOctoPrint()
        handlerRepository.stopSSH()
        extensionsRepository.stopAllExtensions()
        deviceStatusServer.stopServer()
        try {
            unregisterReceiver(broadcastReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver was already unregistered
        }
        virtualSerialDriver.closeSerialConnection(clearSelectedDevice = true)
        virtualSerialDriver.stopPtyThread()
        scope.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        notificationManager.cancel(NOTIFICATION_ID)
        notificationManager.cancel(ALERT_NOTIFICATION_ID)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (!isDestroyed) {
            startForegroundNotification()
        }
        return START_STICKY
    }

    private fun startForegroundNotification() {
        createNotificationChannel()
        notificationBuilder.setContentText(statusTextFor(handlerRepository.serverState.value))
        val notification = notificationBuilder.build()
        try {
            notificationManager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notification permission not yet granted on Android 13+; startForeground still runs.
        }
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            } else {
                0
            }
        )
    }

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.server_notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val alertChannel = NotificationChannel(
                ALERT_CHANNEL_ID,
                getString(R.string.printer_alert_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
            manager.createNotificationChannel(alertChannel)
        }
    }
}