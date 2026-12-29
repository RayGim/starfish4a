package mobi.pocketcad.starfish4a.viewmodel

import android.app.Application
import android.content.pm.PackageInfo
import androidx.lifecycle.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mobi.pocketcad.starfish4a.Octo4aApplication
import mobi.pocketcad.starfish4a.repository.GithubRelease
import mobi.pocketcad.starfish4a.repository.GithubRepository
import mobi.pocketcad.starfish4a.repository.OctoPrintHandlerRepository
import mobi.pocketcad.starfish4a.utils.SemVer
import mobi.pocketcad.starfish4a.utils.ipAddress
import mobi.pocketcad.starfish4a.utils.withIO

sealed class UpdateCheckResult {
    data class UpdateAvailable(
        val release: GithubRelease,
        val apkDownloadUrl: String
    ) : UpdateCheckResult()

    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    object Error : UpdateCheckResult()
}

class StatusViewModel(
    context: Application,
    private val octoPrintHandlerRepository: OctoPrintHandlerRepository,
    private val githubRepository: GithubRepository
) : AndroidViewModel(context) {
    val serverStatus = octoPrintHandlerRepository.serverState.asLiveData()
    val serverAlias = octoPrintHandlerRepository.serverAlias.asLiveData()
    val octoPrintVersion = octoPrintHandlerRepository.octoPrintVersion.asLiveData()
    val usbStatus = octoPrintHandlerRepository.usbDeviceStatus.asLiveData()
    val cameraStatus = octoPrintHandlerRepository.cameraServerStatus.asLiveData()
    val updateAvailable = MutableLiveData<UpdateCheckResult.UpdateAvailable>()

    fun updateServerAlias(rawAlias: String?) {
        octoPrintHandlerRepository.updateServerAlias(rawAlias)
    }

    fun getDefaultDeviceAlias(): String =
        octoPrintHandlerRepository.getDefaultDeviceAlias()

    fun hasCustomServerAlias(): Boolean =
        octoPrintHandlerRepository.hasCustomServerAlias()

    fun startServer() {
        octoPrintHandlerRepository.startOctoPrint()
    }

    fun checkUpdateAvailable() {
        viewModelScope.launch {
            val result = withIO { fetchUpdateCheckResult() }
            if (result is UpdateCheckResult.UpdateAvailable) {
                updateAvailable.postValue(result)
            }
        }
    }

    fun checkUpdateManually(onResult: (UpdateCheckResult) -> Unit) {
        viewModelScope.launch {
            val result = withIO { fetchUpdateCheckResult() }
            withContext(Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    private suspend fun fetchUpdateCheckResult(): UpdateCheckResult {
        return try {
            val app = getApplication<Octo4aApplication>()
            val pInfo: PackageInfo = app.packageManager.getPackageInfo(app.packageName, 0)
            val version = pInfo.versionName?.trimStart('v', 'V') ?: return UpdateCheckResult.Error

            val newestRelease = githubRepository.getNewestRelease("RayGim/starfish4a")
            val latestTag = newestRelease.tagName.trimStart('v', 'V')
            if (SemVer.parse(version) < SemVer.parse(latestTag)) {
                val apkAsset = newestRelease.assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true)
                }
                if (apkAsset != null) {
                    val downloadUrl = apkAsset.browserDownloadUrl.ifBlank { newestRelease.htmlUrl }
                    return UpdateCheckResult.UpdateAvailable(newestRelease, downloadUrl)
                }
            }
            UpdateCheckResult.UpToDate(version)
        } catch (e: Exception) {
            e.printStackTrace()
            UpdateCheckResult.Error
        }
    }

    private fun getServerPort(): String {
        return octoPrintHandlerRepository.getConfigValue("server.port")
    }

    fun getServerAddress(): String {
        return "${getApplication<Octo4aApplication>().applicationContext.ipAddress}:5000"
    }

    fun stopServer() {
        octoPrintHandlerRepository.stopOctoPrint()
    }
}
