package mobi.pocketcad.starfish4a.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.asLiveData
import mobi.pocketcad.starfish4a.repository.BootstrapRepository
import mobi.pocketcad.starfish4a.repository.BootstrapRepositoryImpl
import mobi.pocketcad.starfish4a.repository.GithubRepository
import mobi.pocketcad.starfish4a.repository.OctoPrintHandlerRepository
import kotlinx.coroutines.flow.MutableStateFlow

data class BootstrapItem(
    val title: String,
    val bootstrapVersion: String,
    val assetUrl: String,
    val prerelease: Boolean,
    var recommended: Boolean = false
)

class InstallationViewModel(
    context: Application,
    octoPrintHandlerRepository: OctoPrintHandlerRepository,
    @Suppress("UNUSED_PARAMETER") githubRepository: GithubRepository,
    private val bootstrapRepository: BootstrapRepository
) : AndroidViewModel(context) {
    private var _bootstrapReleases = MutableStateFlow(listOf<BootstrapItem>())
    private var _selectedRelease = MutableStateFlow<BootstrapItem?>(null)

    val serverStatus = octoPrintHandlerRepository.serverState.asLiveData()
    val installErrorDescription = octoPrintHandlerRepository.installErrorDescription.asLiveData()
    val bootstrapReleases = _bootstrapReleases.asLiveData()
    val bootstrapDownloadProgress = bootstrapRepository.downloadProgressData

    fun fetchBootstrapReleases() {
        val offlineBundle = BootstrapRepositoryImpl.defaultOfflineBundle()
        _bootstrapReleases.value = listOf(offlineBundle)
        _selectedRelease.value = offlineBundle
        bootstrapRepository.selectReleaseForInstallation(offlineBundle)
    }

    fun selectBootstrapRelease(bootstrapItem: BootstrapItem) {
        _selectedRelease.value = bootstrapItem
        bootstrapRepository.selectReleaseForInstallation(bootstrapItem)
    }
}