package mobi.pocketcad.starfish4a.ui

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.BaseAdapter
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.button.MaterialButton
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.LayoutRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import mobi.pocketcad.starfish4a.Octo4aApplication
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.camera.CameraEnumerationRepository
import mobi.pocketcad.starfish4a.camera.CameraService
import mobi.pocketcad.starfish4a.camera.LegacyCameraService
import mobi.pocketcad.starfish4a.repository.BootstrapRepository
import mobi.pocketcad.starfish4a.repository.GithubRelease
import mobi.pocketcad.starfish4a.service.OctoPrintService
import mobi.pocketcad.starfish4a.utils.getOutputAsString
import mobi.pocketcad.starfish4a.utils.isServiceRunning
import mobi.pocketcad.starfish4a.utils.preferences.MainPreferences
import mobi.pocketcad.starfish4a.utils.waitAndPrintOutput
import mobi.pocketcad.starfish4a.viewmodel.BootstrapItem
import mobi.pocketcad.starfish4a.viewmodel.InstallationViewModel
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import java.io.File

class BootstrapSpinnerAdapter(context: Context, @LayoutRes private val layoutResource: Int, private val releases: List<BootstrapItem>):
    ArrayAdapter<BootstrapItem>(context, layoutResource, releases) {
    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        return createViewFromResource(position, convertView, parent)
    }

    override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup?): View {
        return createViewFromResource(position, convertView, parent)
    }

    private fun createViewFromResource(position: Int, convertView: View?, parent: ViewGroup?): View{
        val view = convertView ?: LayoutInflater.from(context).inflate(layoutResource, parent, false)
        val release = releases[position]
        view.findViewById<TextView>(R.id.octoprintVersion).text = release.title

        val bootstrapVersionText = when {
            release.recommended -> context.getString(R.string.bootstrap_version_recommended, release.bootstrapVersion)
            release.prerelease -> context.getString(R.string.bootstrap_version_prerelease, release.bootstrapVersion)
            else -> release.bootstrapVersion
        }
        view.findViewById<TextView>(R.id.bootstrapVersion).text = bootstrapVersionText
        return view
    }
}
class InitialActivity: AppCompatActivity() {
    private val bootstrapRepository: BootstrapRepository by inject()
    private val prefs: MainPreferences by inject()
    private val cameraEnumerationRepository: CameraEnumerationRepository by inject()
    private val installationViewModel: InstallationViewModel by viewModel()
    private val spinnerArrayAdapter: BootstrapSpinnerAdapter by lazy { BootstrapSpinnerAdapter(this, R.layout.bootstrap_spinner_view, mutableListOf()) }
    private lateinit var bootstrapVersionSpinner: Spinner
    private lateinit var installButton: MaterialButton

    // Storage permission request (not required on Android 10+ for app-specific storage)
    private val hasStoragePermission: Boolean
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            true
        } else {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }

    // Detects legacy (<1.0.0) release bootstrap
    private val pre1LegacyBootstrapInstalled by lazy { File(filesDir, "home").exists() }
    private val legacyBootstrapInstalled by lazy { File(filesDir, "bootstrap/add-user.sh").exists() }

    private val requestStoragePermission =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { isGranted ->
            if (isGranted.values.all { it }) {
                startApp()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Prevent duplicate launch when opened from APK installer "Open" then launcher icon
        if (!isTaskRoot &&
            intent?.hasCategory(Intent.CATEGORY_LAUNCHER) == true &&
            intent?.action == Intent.ACTION_MAIN
        ) {
            finish()
            return
        }

        if (prefs.currentRelease.isNullOrBlank()) {
            prefs.currentRelease = "1.0.1"
        }

        // Fast-path straight to MainActivity when already installed to avoid flashing landing UI
        if (!legacyBootstrapInstalled &&
            !pre1LegacyBootstrapInstalled &&
            bootstrapRepository.isBootstrapInstalled &&
            hasStoragePermission
        ) {
            startApp()
            return
        }

        supportActionBar?.hide()
        setContentView(R.layout.activity_landing)

        bootstrapVersionSpinner = findViewById(R.id.bootstrapVersionSpinner)
        installButton = findViewById(R.id.installButton)

        installationViewModel.bootstrapReleases.observe(this) {
            updateBootstrapSpinnerItems(it)
        }

        // Setup spinner's adapter
        spinnerArrayAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        bootstrapVersionSpinner.adapter = spinnerArrayAdapter
        bootstrapVersionSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener{
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                installationViewModel.selectBootstrapRelease(spinnerArrayAdapter.getItem(position)!!)
            }
        }

        if (legacyBootstrapInstalled) {
            showLegacyBootstrapDialog()
        } else if (pre1LegacyBootstrapInstalled) {
            showPre1LegacyBootstrapDialog()
        } else {
            prepareBootstrap()
        }
    }

    private fun updateBootstrapSpinnerItems(releases: List<BootstrapItem>) {
        spinnerArrayAdapter.clear()
        spinnerArrayAdapter.addAll(releases)
        spinnerArrayAdapter.notifyDataSetChanged()

        val recommendedItem = releases.indexOfFirst { it.recommended }

        if (recommendedItem > -1) {
            bootstrapVersionSpinner.setSelection(recommendedItem)
        }
    }

    private fun prepareBootstrap() {
        if (bootstrapRepository.isBootstrapInstalled) {
            checkWritePermissionAndRun()
            if (isFinishing) return
        }

        cameraEnumerationRepository.enumerateCameras()
        installButton.setOnClickListener {
            if (legacyBootstrapInstalled) {
                showLegacyBootstrapDialog()
            } else if (!isNetworkConnected()) {
                Toast.makeText(this, getString(R.string.missing_network), Toast.LENGTH_LONG).show()
            } else {
                checkWritePermissionAndRun()
            }
        }

        installationViewModel.fetchBootstrapReleases()
    }

    private fun checkWritePermissionAndRun() {
        if (!hasStoragePermission) {
            requestStoragePermission.launch(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE))
            Toast.makeText(this, getString(R.string.missing_write_permission), Toast.LENGTH_LONG).show()
        }
        else {
            startApp()
        }
    }

    private fun startApp() {
        if (!bootstrapRepository.isBootstrapInstalled) {
            if (!bootstrapRepository.isBootstrapInstallItemSelected) {
                Toast.makeText(this, getString(R.string.bootstrap_not_selected), Toast.LENGTH_LONG).show()
            } else {
                startOctoService()
                val intent = Intent(this, InstallationActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                startActivity(intent)
                finish()
            }
        } else {
            startOctoService()
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun isNetworkConnected(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return cm.activeNetworkInfo?.isConnected == true
    }

    private fun startOctoService() {
        if (!isServiceRunning(OctoPrintService::class.java)) {
            val intent = Intent(this, OctoPrintService::class.java)
            startService(intent)
        }
    }
    private fun showLegacyBootstrapDialog() {
        val alertDialog: AlertDialog? = this.let {
            val builder = AlertDialog.Builder(it)
            builder.apply {
                setTitle(R.string.legacy_bootstrap)
                setMessage(R.string.legacy_bootstrap_msg)
                setNeutralButton(android.R.string.cancel) { dialog, id ->
                }

                setPositiveButton(R.string.clear_and_install) { dialog, id ->
                    // Remove all bootstrap-related data
                    bootstrapRepository.runCommand("cd .. && rm -rf *", prooted = false).getOutputAsString()
                    prepareBootstrap()
                }

            }

            builder.create()
        }

        alertDialog?.show()
    }

    private fun showPre1LegacyBootstrapDialog() {
        val alertDialog: AlertDialog? = this.let {
            val builder = AlertDialog.Builder(it)
            builder.apply {
                setTitle(R.string.legacy_bootstrap)
                setMessage(R.string.legacy_bootstrap_msg)
                setNeutralButton(android.R.string.cancel) { dialog, id ->
                }

                setPositiveButton(R.string.clear_and_install) { dialog, id ->
                    val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                    // clearing app data
                    if (Build.VERSION_CODES.KITKAT <= Build.VERSION.SDK_INT) {
                        activityManager.clearApplicationUserData()
                    } else {
                        val packageName = applicationContext.packageName
                        val runtime = Runtime.getRuntime();
                        runtime.exec("pm clear $packageName");
                    }

                    prepareBootstrap()
                }

            }

            builder.create()
        }

        alertDialog?.show()
    }
}