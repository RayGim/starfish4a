package mobi.pocketcad.starfish4a.ui.fragments

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.Intent.FLAG_ACTIVITY_NEW_TASK
import android.content.IntentFilter
import android.content.ServiceConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.camera.core.Preview
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.isGone
import androidx.fragment.app.Fragment
import androidx.lifecycle.asLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import mobi.pocketcad.starfish4a.Octo4aApplication
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.camera.CameraService
import mobi.pocketcad.starfish4a.repository.GithubRelease
import mobi.pocketcad.starfish4a.repository.LoggerRepository
import mobi.pocketcad.starfish4a.repository.ServerStatus
import mobi.pocketcad.starfish4a.serial.VirtualSerialDriver
import mobi.pocketcad.starfish4a.ui.InitialActivity
import mobi.pocketcad.starfish4a.ui.WebinterfaceActivity
import mobi.pocketcad.starfish4a.ui.showAppUpdateDialog
import mobi.pocketcad.starfish4a.ui.showServerAliasDialog
import mobi.pocketcad.starfish4a.ui.views.StatusView
import mobi.pocketcad.starfish4a.ui.views.UsbDeviceView
import mobi.pocketcad.starfish4a.utils.BatteryChargeState
import mobi.pocketcad.starfish4a.utils.BatteryInfo
import mobi.pocketcad.starfish4a.utils.PrinterAliasHelper
import mobi.pocketcad.starfish4a.utils.ScreenBrightnessHelper
import mobi.pocketcad.starfish4a.utils.preferences.MainPreferences
import mobi.pocketcad.starfish4a.utils.ManualLifecycleOwner
import mobi.pocketcad.starfish4a.viewmodel.IPAddress
import mobi.pocketcad.starfish4a.viewmodel.IPAddressType
import mobi.pocketcad.starfish4a.viewmodel.NetworkStatusViewModel
import mobi.pocketcad.starfish4a.viewmodel.StatusViewModel
import mobi.pocketcad.starfish4a.viewmodel.UpdateCheckResult
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.sharedViewModel
import java.util.Locale
import kotlin.math.roundToInt


class ServerFragment : Fragment() {
    class PreviewViewModel : ViewModel() {
        var visible: Boolean = false
        var preview: Preview? = null
        var lifecycle: ManualLifecycleOwner? = null
    }

    private val statusViewModel: StatusViewModel by sharedViewModel()
    private val networkStatusViewModel: NetworkStatusViewModel by sharedViewModel()
    private var _cameraService: CameraService? = null
    private lateinit var _previewViewModel: PreviewViewModel // needed to handle screen rotation while preview window up
    private val vspDriver: VirtualSerialDriver by inject()
    private val mainPreferences: MainPreferences by inject()
    private val logger: LoggerRepository by inject()
    private var batteryStatusView: StatusView? = null
    private var brightnessSlider: Slider? = null
    private var brightnessValueText: TextView? = null
    private var batteryReceiverRegistered = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            BatteryInfo.fromIntent(intent)?.let { updateBatteryCard(it) }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_server, container, false)
    }

    override fun onStart() {
        super.onStart()
        networkStatusViewModel.scanIPAddresses()
        val stickyIntent = ContextCompat.registerReceiver(
            requireContext(),
            batteryReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        batteryReceiverRegistered = true
        BatteryInfo.fromIntent(stickyIntent)?.let { updateBatteryCard(it) }
        syncBrightnessControl()
    }

    override fun onStop() {
        super.onStop()
        if (batteryReceiverRegistered) {
            try {
                requireContext().unregisterReceiver(batteryReceiver)
            } catch (_: IllegalArgumentException) {
            }
            batteryReceiverRegistered = false
        }
    }

    override fun onDestroyView() {
        batteryStatusView = null
        brightnessSlider = null
        brightnessValueText = null
        super.onDestroyView()
    }

    private fun syncBrightnessControl() {
        val slider = brightnessSlider ?: return
        val valueText = brightnessValueText ?: return
        if (!isAdded) return
        val savedPercent = mainPreferences.screenBrightnessPercent
        val currentPercent = if (ScreenBrightnessHelper.isValidPercent(savedPercent)) {
            ScreenBrightnessHelper.applyToWindow(activity?.window, savedPercent)
            savedPercent
        } else {
            ScreenBrightnessHelper.getSystemBrightnessPercent(requireContext())
        }
        val clamped = ScreenBrightnessHelper.clampPercent(currentPercent)
        if (slider.value.roundToInt() != clamped) {
            slider.value = clamped.toFloat()
        }
        valueText.text = getString(R.string.screen_brightness_percent, clamped)
    }

    private fun updateBatteryCard(info: BatteryInfo) {
        val card = batteryStatusView ?: return
        if (!isAdded) return
        val tempText = String.format(Locale.getDefault(), "%.1f°C", info.temperatureC)
        val chargeStateText = when (info.chargeState) {
            BatteryChargeState.CHARGING -> getString(R.string.battery_state_charging)
            BatteryChargeState.FULL -> getString(R.string.battery_state_full)
            BatteryChargeState.DISCHARGING -> getString(R.string.battery_state_discharging)
        }

        if (info.isOverheating) {
            card.setIconCircleColor(android.R.color.holo_red_dark)
            card.setTextColors(android.R.color.holo_red_dark, android.R.color.holo_red_dark)
            card.title = getString(R.string.battery_overheat_title, tempText)
            card.subtitle = getString(R.string.battery_overheat_subtitle, info.percentage, chargeStateText)
        } else {
            val circleColor = if (info.percentage <= 20 && info.chargeState == BatteryChargeState.DISCHARGING) {
                R.color.warningDarkColor
            } else {
                R.color.iconGreen
            }
            card.setIconCircleColor(circleColor)
            card.setTextColors(R.color.primaryTextColor, R.color.primaryTextColor)
            card.title = getString(R.string.battery_status_title, info.percentage)
            card.subtitle = getString(R.string.battery_status_subtitle, tempText, chargeStateText)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val usbDevicesList = view.findViewById<LinearLayout>(R.id.usbDevicesList)
        val connectionStatus = view.findViewById<StatusView>(R.id.connectionStatus)
        val camServerStatus = view.findViewById<StatusView>(R.id.camServerStatus)
        val serverStatus = view.findViewById<StatusView>(R.id.serverStatus)
        val serverAliasRow = view.findViewById<View>(R.id.serverAliasRow)
        val serverAliasValueText = view.findViewById<TextView>(R.id.serverAliasValueText)
        batteryStatusView = view.findViewById(R.id.batteryStatus)
        val octoprintVersionText = view.findViewById<TextView>(R.id.octoprintVersionText)
        brightnessSlider = view.findViewById(R.id.brightnessSlider)
        brightnessValueText = view.findViewById(R.id.brightnessValueText)

        statusViewModel.serverAlias.observe(viewLifecycleOwner) { alias ->
            serverAliasValueText.text = alias
        }

        serverAliasRow.setOnClickListener {
            val suggestedUsb = PrinterAliasHelper.extractSuggestedUsbName(
                vspDriver.connectedDevices.value
                    .sortedByDescending { it.isSelected }
                    .map { it.device.productName }
            )
            showServerAliasDialog(
                context = requireContext(),
                currentCustomAlias = mainPreferences.serverAlias,
                defaultDeviceName = statusViewModel.getDefaultDeviceAlias(),
                suggestedUsbName = suggestedUsb
            ) { newAlias ->
                statusViewModel.updateServerAlias(newAlias)
                val effective = PrinterAliasHelper.resolveEffectiveAlias(
                    customAlias = newAlias,
                    defaultName = statusViewModel.getDefaultDeviceAlias()
                )
                Toast.makeText(
                    requireContext(),
                    getString(R.string.server_alias_saved_toast, effective),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        brightnessSlider?.addOnChangeListener { _, value, fromUser ->
            val percent = ScreenBrightnessHelper.clampPercent(value.roundToInt())
            brightnessValueText?.text = getString(R.string.screen_brightness_percent, percent)
            if (fromUser) {
                mainPreferences.screenBrightnessPercent = percent
                ScreenBrightnessHelper.applyToWindow(activity?.window, percent)
            }
        }
        syncBrightnessControl()

        statusViewModel.octoPrintVersion.observe(viewLifecycleOwner) { version ->
            octoprintVersionText.text = if (version.isNullOrBlank()) {
                getString(R.string.octoprint_version_detecting)
            } else {
                getString(R.string.octoprint_version_label, version)
            }
        }

        statusViewModel.updateAvailable.observe(viewLifecycleOwner) {
            logger.log(this) { "Update available" }
            showUpdateDialog(it)
        }

        _previewViewModel = ViewModelProvider(this).get(PreviewViewModel::class.java)
        if (_previewViewModel.visible) {
            showPreviewDialog()
        }

        vspDriver.connectedDevices.asLiveData().observe(viewLifecycleOwner) { devices ->
            usbDevicesList.removeAllViews()
            devices.forEach {
                val usbDeviceView = UsbDeviceView(requireContext(), vspDriver)
                usbDevicesList.addView(usbDeviceView)
                usbDeviceView.setUsbDevice(it)
            }
        }

        statusViewModel.usbStatus.observe(viewLifecycleOwner) {
            if (it.isAttached) {
                connectionStatus.title = getString(R.string.connection_connected)
                connectionStatus.subtitle = it.port
            } else {
                connectionStatus.title = getString(R.string.connection_not_connected)
                connectionStatus.subtitle = getString(R.string.connection_otg_cable)
            }
        }

        camServerStatus.setOnClickListener {
            if (statusViewModel.cameraStatus.value == true) {
                showPreviewDialog()
            }
        }

        serverStatus.setOnClickListener {
            if (statusViewModel.serverStatus.value == ServerStatus.Running) {
                openWebInterface()
            }
        }

        statusViewModel.cameraStatus.observe(viewLifecycleOwner) {
            if (it) {
                camServerStatus.title = getString(R.string.camserver_running)
                camServerStatus.subtitle = getString(R.string.camserver_status_tap)
            } else {
                camServerStatus.title = getString(R.string.camserver_disabled)
                camServerStatus.subtitle = getString(R.string.camserver_enable)
            }
        }

        statusViewModel.serverStatus.observe(viewLifecycleOwner) {
            when (it) {
                ServerStatus.Running -> {
                    serverStatus.setDrawableAndColor(
                        R.drawable.ic_stop_24px,
                        android.R.color.holo_red_light
                    )
                    serverStatus.title = resources.getString(R.string.status_running)
                    serverStatus.onActionClicked = {
                        statusViewModel.stopServer()
                    }
//                    serverStatus.subtitle = statusViewModel.getServerAddress()
                    serverStatus.showIpAddresses = true
                }

                ServerStatus.BootingUp -> {
                    serverStatus.title = resources.getString(R.string.status_starting)
                    serverStatus.subtitle = resources.getString(R.string.status_starting_subtitle)
                    serverStatus.showIpAddresses = false
                }

                ServerStatus.ShuttingDown -> {
                    serverStatus.title = resources.getString(R.string.status_shutting_down)
                    serverStatus.subtitle =
                        resources.getString(R.string.status_shutting_down_subtitle)
                    serverStatus.showIpAddresses = false
                }

                ServerStatus.Stopped -> {
                    serverStatus.setDrawableAndColor(
                        R.drawable.ic_play_arrow_24px,
                        R.color.iconGreen
                    )
                    serverStatus.title = resources.getString(R.string.status_stopped)
                    serverStatus.subtitle = resources.getString(R.string.status_stopped_start)
                    serverStatus.onActionClicked = {
                        statusViewModel.startServer()
                    }
                    serverStatus.showIpAddresses = false
                }

                ServerStatus.Corrupted -> {
                    serverStatus.setDrawableAndColor(
                        R.drawable.ic_baseline_heart_broken_24,
                        android.R.color.holo_red_light
                    )
                    serverStatus.title = getString(R.string.installation_corrupt)
                    serverStatus.subtitle = getString(R.string.tap_to_reinstall)
                    serverStatus.onActionClicked = {
                        clearDataAndRestartApp()
                    }
                    serverStatus.showIpAddresses = false
                }

                else -> {}
            }
            serverStatus.findViewById<ProgressBar>(R.id.actionProgressbar).isGone = !it.progress
            serverStatus.findViewById<ImageButton>(R.id.actionButton).isGone = it.progress
            when (it) {
                ServerStatus.Running -> serverStatus.setOnClickListener {
                    openWebInterface()
                }
                ServerStatus.Corrupted -> serverStatus.setOnClickListener {
                    clearDataAndRestartApp()
                }
                else -> serverStatus.setOnClickListener(null)
            }
        }

        networkStatusViewModel.ipAddresses.observe(viewLifecycleOwner) {
            Log.d("ServerFragment", "IP addresses: ${it.joinToString(", ") { it.address }} }}")
            serverStatus.ipAddresses = it.map { it.copy(port = "5000") }.toTypedArray()
            val hasNoLocalNetwork = it.isEmpty() || it.all { it.type == IPAddressType.Cellular }
            if (hasNoLocalNetwork) {
                serverStatus.warning = getString(R.string.no_local_network)
            } else {
                serverStatus.warning = ""
            }
        }

        // Fetch autoupdater
        statusViewModel.checkUpdateAvailable()
    }


    private fun showUpdateDialog(update: UpdateCheckResult.UpdateAvailable) {
        if (update.release.tagName != mainPreferences.updateDismissed) {
            showAppUpdateDialog(update) {
                mainPreferences.updateDismissed = update.release.tagName
            }
        }
    }

    private fun openWebInterface() {
        startActivity(Intent(context, WebinterfaceActivity::class.java))
    }

    private fun showPreviewDialog() {
        logger.log(this) { "showPreviewDialog" }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            CameraPreviewDialogFragment().show(childFragmentManager, "CameraPreviewDialogFragment")
        } else {
            Toast.makeText(context, getString(R.string.api_too_low), Toast.LENGTH_LONG).show()
        }
    }

    private fun clearDataAndRestartApp() {
        val builder = AlertDialog.Builder(context)
        builder.apply {
            setTitle(getString(R.string.reinstall_dialog_title))
            setMessage(R.string.app_will_restart_to_clear)
            setNegativeButton(getString(R.string.reinstall_dialog_dismiss)) { dialog, id ->

            }
            setPositiveButton(getString(R.string.reinstall_dialog_continue)) { dialog, id ->
                try {
                    val activityManager =
                        requireActivity().getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                    // clearing app data
                    if (Build.VERSION_CODES.KITKAT <= Build.VERSION.SDK_INT) {
                        activityManager.clearApplicationUserData()
                    } else {
                        val packageName = requireActivity().applicationContext.packageName
                        val runtime = Runtime.getRuntime();
                        runtime.exec("pm clear $packageName");
                    }

                    // restart the app
                    val intent = Intent(context, InitialActivity::class.java)
                    intent.addFlags(FLAG_ACTIVITY_NEW_TASK)
                    requireActivity().startActivity(intent)

                    Runtime.getRuntime().exit(0)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
        val dialog = builder.create()
        dialog.show()

    }
}