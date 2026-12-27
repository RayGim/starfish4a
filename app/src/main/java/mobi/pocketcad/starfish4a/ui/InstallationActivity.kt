package mobi.pocketcad.starfish4a.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.service.OctoPrintService
import mobi.pocketcad.starfish4a.repository.ServerStatus
import mobi.pocketcad.starfish4a.repository.getInstallationProgress
import mobi.pocketcad.starfish4a.ui.fragments.TerminalSheetDialog
import mobi.pocketcad.starfish4a.ui.views.InstallationProgressItem
import mobi.pocketcad.starfish4a.utils.getArchString
import mobi.pocketcad.starfish4a.viewmodel.InstallationViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel

class InstallationActivity : AppCompatActivity() {
    private val installationViewModel: InstallationViewModel by viewModel()
    private lateinit var progressTextView: TextView
    private lateinit var errorContentsTextView: TextView
    private lateinit var bootstrapItem: InstallationProgressItem
    private lateinit var extractingItem: InstallationProgressItem
    private lateinit var bootingOctoprintItem: InstallationProgressItem
    private lateinit var installationCompleteItem: InstallationProgressItem
    private lateinit var continueButton: MaterialButton
    private lateinit var logsButton: ImageView
    private lateinit var seeLogsButton: MaterialButton
    private lateinit var clearDataAndRestart: MaterialButton
    private lateinit var progressList: LinearLayout
    private lateinit var errorWrapper: LinearLayout
    private lateinit var mainInstallationLayout: ConstraintLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        supportActionBar?.hide()

        setContentView(R.layout.activity_installation_progress)
        progressTextView = findViewById(R.id.progressTextView)
        errorContentsTextView = findViewById(R.id.errorContentsTextView)
        bootstrapItem = findViewById(R.id.bootstrapItem)
        extractingItem = findViewById(R.id.extractingItem)
        bootingOctoprintItem = findViewById(R.id.bootingOctoprintItem)
        installationCompleteItem = findViewById(R.id.installationCompleteItem)
        continueButton = findViewById(R.id.continueButton)
        logsButton = findViewById(R.id.logsButton)
        seeLogsButton = findViewById(R.id.seeLogsButton)
        clearDataAndRestart = findViewById(R.id.clearDataAndRestart)
        progressList = findViewById(R.id.progressList)
        errorWrapper = findViewById(R.id.errorWrapper)
        mainInstallationLayout = findViewById(R.id.mainInstallationLayout)

        window.setFlags(
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        )

        continueButton.isEnabled = false
        continueButton.alpha = 0.4f

        installationViewModel.serverStatus.observe(this) {
            if(it == ServerStatus.InstallationError) {
                progressTextView.text = getString(R.string.installation_fatal_error)
                progressTextView.textSize = 32.0f
            } else {
                progressTextView.text = "${it.getInstallationProgress()}%"
            }
            setItemsState(it)
            val isReady = it == ServerStatus.Running
            continueButton.isEnabled = isReady
            continueButton.alpha = if (isReady) 1.0f else 0.4f
        }

        installationViewModel.installErrorDescription.observe(this) {
            errorContentsTextView.text = it
        }

        installationViewModel.bootstrapDownloadProgress.observe(this) {
            bootstrapItem.statusText = resources.getString(R.string.installation_step_downloading, "$it%")
        }

        continueButton.setOnClickListener {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            finish()
        }

        logsButton.setOnClickListener {
            val logsFragment = TerminalSheetDialog()
            logsFragment.show(supportFragmentManager, logsFragment.tag)
        }
        seeLogsButton.setOnClickListener {
            val logsFragment = TerminalSheetDialog()
            logsFragment.show(supportFragmentManager, logsFragment.tag)
        }
        clearDataAndRestart.setOnClickListener{
            try {
                val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                // clearing app data
                if (Build.VERSION_CODES.KITKAT <= Build.VERSION.SDK_INT) {
                    activityManager.clearApplicationUserData()
                } else {
                    val packageName = applicationContext.packageName
                    val runtime = Runtime.getRuntime();
                    runtime.exec("pm clear $packageName");
                }


                Runtime.getRuntime().exit(0)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun setItemsState(status: ServerStatus) {
        if(status == ServerStatus.InstallationError) {
            progressList.visibility = View.GONE
            errorWrapper.visibility = View.VISIBLE
            mainInstallationLayout.background = ContextCompat.getDrawable(this, R.drawable.red_gradient)
        } else {
            progressList.visibility = View.VISIBLE
            errorWrapper.visibility = View.GONE
            mainInstallationLayout.background = ContextCompat.getDrawable(this, R.drawable.green_gradient)
        }
        bootstrapItem.setStatus(status, ServerStatus.DownloadingBootstrap)
        extractingItem.setStatus(status, ServerStatus.ExtractingBootstrap)
        bootingOctoprintItem.setStatus(status, ServerStatus.BootingUp)
        installationCompleteItem.setStatus(status, ServerStatus.Running)
    }

    private fun InstallationProgressItem.setStatus(currentStatus: ServerStatus, requiredStatus: ServerStatus) {
        status = requiredStatus
        isLoading = currentStatus.value <= requiredStatus.value
        if (currentStatus.value < requiredStatus.value) {
            setUpcoming()
        }

        if (currentStatus == ServerStatus.Running) {
            isLoading = false
        }
    }
}