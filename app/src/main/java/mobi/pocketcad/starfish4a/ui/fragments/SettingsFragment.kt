package mobi.pocketcad.starfish4a.ui.fragments

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.asLiveData
import androidx.preference.*
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.camera.*
import mobi.pocketcad.starfish4a.repository.OctoPrintHandlerRepository
import mobi.pocketcad.starfish4a.camera.CameraService
import mobi.pocketcad.starfish4a.repository.ExtrasStatus
import mobi.pocketcad.starfish4a.repository.LoggerRepository
import mobi.pocketcad.starfish4a.serial.VirtualSerialDriver
import mobi.pocketcad.starfish4a.ui.showServerAliasDialog
import mobi.pocketcad.starfish4a.utils.PrinterAliasHelper
import mobi.pocketcad.starfish4a.utils.isServiceRunning
import mobi.pocketcad.starfish4a.utils.preferences.MainPreferences
import kotlinx.coroutines.flow.observeOn
import org.koin.android.ext.android.inject

class SettingsFragment : PreferenceFragmentCompat() {
    private val cameraEnumerationRepository: CameraEnumerationRepository by inject()
    private val prefs: MainPreferences by inject()
    private val octoprintHandler: OctoPrintHandlerRepository by inject()
    private val vspDriver: VirtualSerialDriver by inject()
    private val logger: LoggerRepository by inject()

    // Camera permission request
    private val hasCameraPermission: Boolean
        get() = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

    // Preferences
    private val serverAliasPref by lazy { findPreference<Preference>("serverAlias") }
    private val enableCameraPref by lazy { findPreference<SwitchPreferenceCompat>("enableCameraServer") }
    private val enableSSH by lazy { findPreference<SwitchPreferenceCompat>("enableSSH") }
    private val sshPortPref by lazy { findPreference<EditTextPreference>("sshPort") }
    private val selectedCameraPref by lazy { findPreference<ListPreference>("selectedCamera") }
    private val selectedCameraResolution by lazy { findPreference<ListPreference>("selectedResolution") }
    private val selectedCameraVideoResolution by lazy { findPreference<ListPreference>("selectedVideoResolution") }
    private val sshPasswordPref by lazy { findPreference<EditTextPreference>("changeSSHPassword") }
    private val fpsLimit by lazy { findPreference<ListPreference>("fpsLimit") }
    private val flashWhenObserved by lazy { findPreference<SwitchPreferenceCompat>("flashWhenObserved") }
    private val installPluginExtras by lazy { findPreference<Preference>("installPluginExtras") }
    private val imageRotation by lazy { findPreference<ListPreference>("imageRotation") }
    private val manualAF by lazy { findPreference<SwitchPreferenceCompat>("manualAF") }

    private val requestCameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            enableCameraPref?.isChecked = isGranted
            if (isGranted) {
                cameraEnumerationRepository.enumerateCameras()
                octoprintHandler.isCameraServerRunning = true
            }
        }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.main_preferences, rootKey)

        setupSSHSettings()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        if (!hasCameraPermission) {
            enableCameraPref?.isChecked = false
            requestCameraPermission.launch(Manifest.permission.CAMERA)
        }

        cameraEnumerationRepository.enumeratedCameras.observe(viewLifecycleOwner) {
            setupCameraSettings(it)
        }

        octoprintHandler.extrasStatus.asLiveData().observe(viewLifecycleOwner) { status ->
            val statusText = when (status) {
                ExtrasStatus.Installing -> getString(R.string.extras_installing)
                ExtrasStatus.NotInstalled -> getString(R.string.extras_not_installed)
                else -> getString(R.string.extras_installed)
            }
            installPluginExtras?.summary =
                "$statusText\n${getString(R.string.extras_packages_summary)}"
        }

        installPluginExtras?.setOnPreferenceClickListener {
            when (octoprintHandler.extrasStatus.value) {
                ExtrasStatus.NotInstalled -> showInstallExtrasConfirmDialog()
                ExtrasStatus.Installed -> showInstalledExtrasDetailsDialog()
                ExtrasStatus.Installing -> {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.extras_already_installing_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            true
        }

        octoprintHandler.serverAlias.asLiveData().observe(viewLifecycleOwner) { alias ->
            serverAliasPref?.summary = if (octoprintHandler.hasCustomServerAlias()) {
                alias
            } else {
                getString(R.string.server_alias_default_badge, alias)
            }
        }

        serverAliasPref?.setOnPreferenceClickListener {
            val suggestedUsb = PrinterAliasHelper.extractSuggestedUsbName(
                vspDriver.connectedDevices.value
                    .sortedByDescending { it.isSelected }
                    .map { it.device.productName }
            )
            showServerAliasDialog(
                context = requireContext(),
                currentCustomAlias = prefs.serverAlias,
                defaultDeviceName = octoprintHandler.getDefaultDeviceAlias(),
                suggestedUsbName = suggestedUsb
            ) { newAlias ->
                octoprintHandler.updateServerAlias(newAlias)
                val effective = octoprintHandler.serverAlias.value
                Toast.makeText(
                    requireContext(),
                    getString(R.string.server_alias_saved_toast, effective),
                    Toast.LENGTH_SHORT
                ).show()
            }
            true
        }

        octoprintHandler.getExtrasStatus()
    }

    private fun showInstallExtrasConfirmDialog() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.pref_install_plugin_extras_title)
            .setMessage(R.string.extras_confirm_dialog_message)
            .setPositiveButton(R.string.extras_action_install) { _, _ ->
                octoprintHandler.installExtras()
            }
            .setNegativeButton(R.string.exit_action_cancel, null)
            .show()
    }

    private fun showInstalledExtrasDetailsDialog() {
        val statusByBinary = octoprintHandler.getInstalledExtraBinaries()
        val items = listOf(
            "ffmpeg" to R.string.extras_details_ffmpeg,
            "g++" to R.string.extras_details_gpp,
            "make" to R.string.extras_details_make,
            "cmake" to R.string.extras_details_cmake
        )
        val details = buildString {
            appendLine(getString(R.string.extras_details_header))
            appendLine()
            items.forEach { (binary, descRes) ->
                val mark = if (statusByBinary[binary] == true) "✓" else "✗"
                appendLine("$mark ${getString(descRes)}")
            }
            appendLine()
            append(getString(R.string.extras_details_ssh_note))
        }
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.pref_install_plugin_extras_title)
            .setMessage(details)
            .setPositiveButton(R.string.printer_alert_action_ok, null)
            .show()
    }

    private fun setupSSHSettings() {
        sshPortPref?.apply {
            setOnBindEditTextListener {
                it.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
            }
            summary = prefs.sshPort

            setOnPreferenceChangeListener { _, newValue ->
                val value = (newValue as String).toIntOrNull()
                if (value != null && value in 1025..65534) {
                    summary = newValue

                    // Restart SSH
                    prefs.sshPort = newValue
                    octoprintHandler.startSSH()

                    true
                } else {
                    false
                }
            }
            setDefaultValue("8022")
        }
        enableSSH?.setOnPreferenceChangeListener { _, newValue ->
            if (newValue as Boolean) {
                if (octoprintHandler.isSSHConfigured) {
                    octoprintHandler.startSSH()
                } else {
                    enableSSH?.isChecked = false
                    sshPasswordPref?.let { preferenceManager.showDialog(it) }
                }
            } else {
                octoprintHandler.stopSSH()
            }
            true
        }

        sshPasswordPref?.apply {
            summary = "*".repeat(prefs.changeSSHPassword?.length ?: 0)
            setOnBindEditTextListener {
                it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                sshPasswordPref?.summaryProvider =
                    Preference.SummaryProvider<EditTextPreference> { pref ->
                        "*".repeat(pref?.text?.length ?: 0)
                    }
            }
            setOnPreferenceChangeListener { _, newValue ->
                octoprintHandler.stopSSH()
                octoprintHandler.resetSSHPassword(newValue as String)
                octoprintHandler.startSSH()
                prefs.sshPasword = newValue
                enableSSH?.isChecked = true
                true
            }
        }
    }

    private fun setupCameraSettings(cameras: List<CameraDescription>) {
        val enableCameraPref = findPreference<SwitchPreferenceCompat>("enableCameraServer")
        if (!hasCameraPermission) {
            prefs.enableCameraServer = false
            enableCameraPref?.isChecked = false
        } else {
            initCameraConfig(cameras)
        }

        imageRotation?.setOnPreferenceChangeListener { _, value ->
            prefs.imageRotation = value as String
            stopCameraServer()
            startCameraServer()
            true
        }

        fpsLimit?.setOnPreferenceChangeListener { _, value ->
            prefs.fpsLimit = value as String
            stopCameraServer()
            startCameraServer()
            true
        }

        flashWhenObserved?.setOnPreferenceChangeListener { _, value ->
            stopCameraServer()
            startCameraServer()
            true
        }

        enableCameraPref?.setOnPreferenceChangeListener { _, newValue ->
            if (cameras.isEmpty()) {
                enableCameraPref.isChecked = false
                Toast.makeText(requireContext(), getString(R.string.no_cameras_available), Toast.LENGTH_LONG).show()
            } else {
                if (!hasCameraPermission) {
                    enableCameraPref.isChecked = false
                    requestCameraPermission.launch(Manifest.permission.CAMERA)
                } else {
                    initCameraConfig(cameras)
                    if (newValue as Boolean) {
                        startCameraServer()
                    } else {
                        stopCameraServer()
                    }
                }
            }
            true
        }
    }

    // Injects proper camera resolution configs
    private fun initCameraConfig(cameras: List<CameraDescription>) {
        if (cameras.isEmpty()) {
            return
        }
        if (prefs.selectedCamera == null) {
            // Select first back camera or use whatever camera's available
            val selectedCamera =
                cameras.firstOrNull { it.isBackFacing } ?: cameras.firstOrNull()

            // First resolution that's wider than 1000px
            val selectedResolution =
                selectedCamera?.sizes?.sortedBy { it.width }?.firstOrNull { it.width >= 1000 }
                    ?: selectedCamera?.sizes?.first()
            prefs.selectedCamera = selectedCamera?.id
            prefs.selectedResolution = selectedResolution?.readableString()
            prefs.selectedVideoResolution = selectedResolution?.readableString()
        }

        manualAF?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                prefs.manualAF = newValue as Boolean
                stopCameraServer()
                startCameraServer()
                true
            }
        }

        selectedCameraPref?.apply {
            // Set values and descriptions
            entries = cameras.map { it.describeString(requireContext()) }.toTypedArray()
            entryValues = cameras.map { it.id }.toTypedArray()

            // When camera changes, reset to default resolution
            setOnPreferenceChangeListener { _, newValue ->
                val selectedCam = cameraEnumerationRepository.cameraWithId(newValue as String)
                prefs.selectedResolution = selectedCam?.getRecommendedSize()?.readableString()
                setCameraResolutions(newValue)
                selectedCameraResolution?.value = prefs.selectedResolution
                selectedCameraVideoResolution?.value = prefs.selectedVideoResolution
                startCameraServer()
                true
            }
        }
        val currentCam = prefs.selectedCamera ?: return
        selectedCameraPref?.value = currentCam
        setCameraResolutions(currentCam)
        selectedCameraResolution?.value = prefs.selectedResolution
        selectedCameraVideoResolution?.value = prefs.selectedVideoResolution
    }

    private fun setCameraResolutions(selectedCam: String) {
        val camera = cameraEnumerationRepository.cameraWithId(selectedCam)
        selectedCameraResolution?.apply {
            entries = camera?.sizes?.map { it.readableString() }?.toTypedArray()
            entryValues = entries
            setOnPreferenceChangeListener { _, value ->
                prefs.selectedResolution = value as String
                startCameraServer()
                true
            }
        }
        selectedCameraVideoResolution?.apply {
            entries = camera?.sizes?.map { it.readableString() }?.toTypedArray()
            entryValues = entries
            setOnPreferenceChangeListener { _, value ->
                prefs.selectedVideoResolution = value as String
                startCameraServer()
                true
            }
        }
    }

    private fun startCameraServer() {
        val activityContext = requireActivity()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            val cameraServiceIntent = Intent(activityContext, CameraService::class.java)

            if (activityContext.isServiceRunning(CameraService::class.java)) {
                activityContext.stopService(cameraServiceIntent)
            }
            activityContext.startService(cameraServiceIntent)
        } else {
            val cameraServiceIntent = Intent(activityContext, LegacyCameraService::class.java)

            if (activityContext.isServiceRunning(LegacyCameraService::class.java)) {
                activityContext.stopService(cameraServiceIntent)
            }
            activityContext.startService(cameraServiceIntent)
        }
    }

    private fun stopCameraServer() {
        val activityContext = requireActivity()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            val cameraServiceIntent = Intent(activityContext, CameraService::class.java)

            if (activityContext.isServiceRunning(CameraService::class.java)) {
                activityContext.stopService(cameraServiceIntent)
            }
        } else {
            val cameraServiceIntent = Intent(activityContext, LegacyCameraService::class.java)

            if (activityContext.isServiceRunning(LegacyCameraService::class.java)) {
                activityContext.stopService(cameraServiceIntent)
            }
        }
    }
}