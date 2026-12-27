package mobi.pocketcad.starfish4a.ui.fragments

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.repository.BootstrapRepository
import mobi.pocketcad.starfish4a.ui.showAppUpdateDialog
import mobi.pocketcad.starfish4a.ui.views.StatusView
import mobi.pocketcad.starfish4a.viewmodel.StatusViewModel
import mobi.pocketcad.starfish4a.viewmodel.UpdateCheckResult
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.sharedViewModel

class AboutFragment : Fragment() {
    companion object {
        private const val STARFISH4A_GITHUB_URL = "https://github.com/RayGim/starfish4a"
        private const val POCKETCAD_EXPLORER_URL =
            "https://play.google.com/store/apps/details?id=mobi.pocketcad.explorer"
        private const val MAINTAINER_DONATE_URL = "https://paypal.me/raygim"
        private const val ORIGINAL_OCTO4A_URL = "https://github.com/feelfreelinux/octo4a"
    }

    private val bootstrapRepository: BootstrapRepository by inject()
    private val statusViewModel: StatusViewModel by sharedViewModel()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_about, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val pInfo = requireContext().packageManager.getPackageInfo(requireContext().packageName, 0)
        val version = pInfo.versionName
        val bootstrapVersion = bootstrapRepository.bootstrapVersion
        val appVersionText = view.findViewById<TextView>(R.id.appVersionText)
        val checkUpdateButton = view.findViewById<StatusView>(R.id.checkUpdateButton)

        appVersionText.text = "Starfish4a $version • $bootstrapVersion"
        statusViewModel.octoPrintVersion.observe(viewLifecycleOwner) { octoVersion ->
            appVersionText.text = if (octoVersion.isNullOrBlank()) {
                "Starfish4a $version • $bootstrapVersion"
            } else {
                "Starfish4a $version • OctoPrint $octoVersion • $bootstrapVersion"
            }
        }

        checkUpdateButton.setOnClickListener {
            checkUpdateButton.isEnabled = false
            checkUpdateButton.subtitle = getString(R.string.about_checking_updates)
            statusViewModel.checkUpdateManually { result ->
                if (!isAdded) return@checkUpdateManually
                checkUpdateButton.isEnabled = true
                checkUpdateButton.subtitle = getString(R.string.about_check_update_subtitle)
                when (result) {
                    is UpdateCheckResult.UpdateAvailable -> showAppUpdateDialog(result)
                    is UpdateCheckResult.UpToDate -> {
                        Toast.makeText(
                            requireContext(),
                            getString(R.string.update_up_to_date, result.currentVersion),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    UpdateCheckResult.Error -> {
                        Toast.makeText(
                            requireContext(),
                            getString(R.string.update_check_failed),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }

        view.findViewById<View>(R.id.starfishProjectButton).setOnClickListener {
            openWebsite(STARFISH4A_GITHUB_URL)
        }

        view.findViewById<View>(R.id.pocketCadButton).setOnClickListener {
            openWebsite(POCKETCAD_EXPLORER_URL)
        }

        view.findViewById<View>(R.id.donateButton).setOnClickListener {
            openWebsite(MAINTAINER_DONATE_URL)
        }

        view.findViewById<View>(R.id.originalProjectButton).setOnClickListener {
            openWebsite(ORIGINAL_OCTO4A_URL)
        }
    }

    fun openWebsite(url: String) {
        val i = Intent(Intent.ACTION_VIEW)
        i.data = Uri.parse(url)
        startActivity(i)
    }
}
