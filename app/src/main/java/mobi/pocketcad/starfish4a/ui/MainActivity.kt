package mobi.pocketcad.starfish4a.ui

import android.app.AlertDialog
import android.app.NotificationManager
import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.asLiveData
import androidx.navigation.findNavController
import androidx.navigation.ui.setupWithNavController
import com.google.android.material.bottomnavigation.BottomNavigationView
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.camera.CameraService
import mobi.pocketcad.starfish4a.camera.LegacyCameraService
import mobi.pocketcad.starfish4a.repository.LoggerRepository
import mobi.pocketcad.starfish4a.repository.OctoPrintHandlerRepository
import mobi.pocketcad.starfish4a.serial.VirtualSerialDriver
import mobi.pocketcad.starfish4a.serial.id
import mobi.pocketcad.starfish4a.service.OctoPrintService
import mobi.pocketcad.starfish4a.ui.fragments.TerminalSheetDialog
import mobi.pocketcad.starfish4a.utils.PrinterAlertEvent
import mobi.pocketcad.starfish4a.utils.PrinterDisconnectReason
import mobi.pocketcad.starfish4a.utils.preferences.MainPreferences
import mobi.pocketcad.starfish4a.utils.isServiceRunning
import org.koin.android.ext.android.inject

class MainActivity : AppCompatActivity() {
    private val logger: LoggerRepository by inject()
    private val vsp: VirtualSerialDriver by inject()
    private val octoPrintHandlerRepository: OctoPrintHandlerRepository by inject()
    private val mainPreferences: MainPreferences by inject()
    private val pm  by lazy { getSystemService(Context.POWER_SERVICE) as PowerManager }
    private val prefs: MainPreferences by inject()
    private var activePrinterAlertDialog: AlertDialog? = null
    private var lastShownAlertEventId: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        setSupportActionBar(findViewById<Toolbar>(R.id.my_toolbar))
        supportActionBar?.setDisplayShowTitleEnabled(false)
        findViewById<BottomNavigationView>(R.id.bottomNavigationBar).setupWithNavController(findNavController(R.id.navHost))
        vsp.updateDevicesList(OctoPrintService.BROADCAST_SERVICE_USB_GOT_ACCESS)

        // Required for acquiring wakelock
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !pm.isIgnoringBatteryOptimizations(packageName) && mainPreferences.warnDisableBatteryOptimization) {
            showBatteryOptimizationDialog()
        }

        startCameraServerIfNeeded()
        setupBackPressHandler()
        observePrinterAlerts()
    }

    override fun onResume() {
        super.onResume()
        if (OctoPrintService.isRunning && NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            try {
                startService(
                    Intent(this, OctoPrintService::class.java).apply {
                        action = OctoPrintService.ACTION_REFRESH_NOTIFICATION
                    }
                )
            } catch (_: Exception) {
                // Ignore if service refresh cannot be delivered right now
            }
        }
    }

    private fun observePrinterAlerts() {
        octoPrintHandlerRepository.printerAlertEvent.asLiveData().observe(this) { event ->
            if (event == null || event.id == lastShownAlertEventId || isFinishing || isDestroyed) {
                return@observe
            }
            lastShownAlertEventId = event.id
            showPrinterAlertDialog(event)
        }
    }

    private fun showPrinterAlertDialog(event: PrinterAlertEvent) {
        activePrinterAlertDialog?.dismiss()
        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(OctoPrintService.ALERT_NOTIFICATION_ID)

        val builder = AlertDialog.Builder(this)
        when (event) {
            is PrinterAlertEvent.PrintFinished -> {
                builder
                    .setTitle(R.string.printer_alert_print_finished_title)
                    .setMessage(R.string.printer_alert_print_finished_message)
            }

            is PrinterAlertEvent.PrinterDisconnected -> {
                val messageRes = when (event.reason) {
                    PrinterDisconnectReason.USB_DETACHED -> R.string.printer_alert_disconnected_usb_message
                    PrinterDisconnectReason.SERIAL_ERROR -> R.string.printer_alert_disconnected_error_message
                    PrinterDisconnectReason.SERIAL_OFFLINE -> R.string.printer_alert_disconnected_serial_message
                }
                builder
                    .setTitle(R.string.printer_alert_disconnected_title)
                    .setMessage(messageRes)
                    .setNeutralButton(R.string.printer_alert_action_view_logs) { _, _ ->
                        octoPrintHandlerRepository.consumePrinterAlertEvent(event.id)
                        val logsFragment = TerminalSheetDialog()
                        logsFragment.show(supportFragmentManager, logsFragment.tag)
                    }
            }
        }

        val dialog = builder
            .setPositiveButton(R.string.printer_alert_action_ok) { _, _ ->
                octoPrintHandlerRepository.consumePrinterAlertEvent(event.id)
            }
            .setOnDismissListener {
                octoPrintHandlerRepository.consumePrinterAlertEvent(event.id)
            }
            .create()
        activePrinterAlertDialog = dialog
        dialog.show()
    }

    override fun onDestroy() {
        activePrinterAlertDialog?.setOnDismissListener(null)
        activePrinterAlertDialog?.dismiss()
        activePrinterAlertDialog = null
        super.onDestroy()
    }

    private fun setupBackPressHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val navController = findNavController(R.id.navHost)
                if (navController.currentDestination?.id != R.id.serverNav) {
                    val bottomNavigationBar = findViewById<BottomNavigationView>(R.id.bottomNavigationBar)
                    bottomNavigationBar.selectedItemId = R.id.serverNav
                    if (navController.currentDestination?.id != R.id.serverNav &&
                        !navController.popBackStack(R.id.serverNav, false)
                    ) {
                        navController.navigate(R.id.serverNav)
                    }
                } else {
                    showExitDialog()
                }
            }
        })
    }

    private fun showExitDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.exit_dialog_title)
            .setMessage(R.string.exit_dialog_message)
            .setPositiveButton(R.string.exit_action_background) { _, _ ->
                moveTaskToBack(true)
            }
            .setNegativeButton(R.string.exit_action_finish) { _, _ ->
                shutdownAndFinish()
            }
            .setNeutralButton(R.string.exit_action_cancel, null)
            .show()
    }

    private fun shutdownAndFinish() {
        stopService(Intent(this, CameraService::class.java))
        stopService(Intent(this, LegacyCameraService::class.java))
        stopService(Intent(this, OctoPrintService::class.java))
        finishAndRemoveTask()
    }

    private val cameraServerRunning by lazy {
        isServiceRunning(CameraService::class.java) || isServiceRunning(
            LegacyCameraService::class.java
        )
    }
    private fun startCameraServerIfNeeded() {
        if (!cameraServerRunning && prefs.enableCameraServer) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                val intent = Intent(this, CameraService::class.java)
                startService(intent)
            } else {
                val intent = Intent(this, LegacyCameraService::class.java)
                startService(intent)
            }
        }
    }

    private fun showBatteryOptimizationDialog() {
        val uiModeManager: UiModeManager = getSystemService(UI_MODE_SERVICE) as UiModeManager

        val alertDialog: AlertDialog? = this.let {
            val builder = AlertDialog.Builder(it)
            builder.apply {
                setTitle(R.string.disable_battery_optimization)
                setMessage(R.string.disable_battery_optimization_msg)
                setNegativeButton(R.string.action_never_ask_again) { dialog, id ->
                    mainPreferences.warnDisableBatteryOptimization = false
                }
                setNeutralButton(R.string.action_later) { dialog, id ->
                    // User cancelled the dialog
                }

                if (uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_NORMAL) {
                    setPositiveButton(R.string.action_open_settings) { dialog, id ->
                        val whitelist = Intent()
                        whitelist.action = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                        whitelist.data = Uri.parse("package:$packageName")
                        whitelist.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        try {
                            startActivity(whitelist)
                        } catch (e: ActivityNotFoundException) {
                            logger.log(this) { "failed to open battery optimization dialog" }
                            Toast.makeText(this@MainActivity, getString(R.string.optimization_settings_error), Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }

            // Create the AlertDialog
            builder.create()
        }
        alertDialog?.show()
    }

    // @TODO: refactor to non deprecated api
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == VirtualSerialDriver.usbPermissionRequestCode) {
            vsp.updateDevicesList(OctoPrintService.BROADCAST_SERVICE_USB_GOT_ACCESS)
            vsp.connectedDevices.value.firstOrNull { it.id() == data.toString() }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.main_appbar, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when(item.itemId) {
            R.id.action_show_logs -> {
                val logsFragment = TerminalSheetDialog()
                logsFragment.show(supportFragmentManager, logsFragment.tag)
            }
        }
        return true
    }
}