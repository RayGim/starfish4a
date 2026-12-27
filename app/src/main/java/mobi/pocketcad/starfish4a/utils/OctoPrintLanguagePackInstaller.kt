package mobi.pocketcad.starfish4a.utils

import android.content.Context
import mobi.pocketcad.starfish4a.utils.preferences.MainPreferences
import java.io.File
import java.io.InputStream

object OctoPrintLanguagePackInstaller {
    const val BUNDLED_KO_PACK_VERSION = 1
    const val BUNDLED_AUTHOR = "Starfish4a"
    const val ASSET_KO_META = "octoprint_translations/ko/meta.yaml"
    const val ASSET_KO_MO = "octoprint_translations/ko/LC_MESSAGES/messages.mo"

    enum class InstallResult {
        INSTALLED,
        UPDATED,
        ALREADY_UP_TO_DATE,
        SKIPPED_CUSTOM_PACK,
        SKIPPED_USER_REMOVED,
    }

    fun ensureInstalled(
        context: Context,
        octoPrintBaseDir: File,
        preferences: MainPreferences,
        onLog: (String) -> Unit = {}
    ): InstallResult {
        return try {
            val result = installOrUpdateKoreanPack(
                octoPrintBaseDir = octoPrintBaseDir,
                installedVersion = preferences.installedOctoPrintKoPackVersion,
                openMeta = { context.assets.open(ASSET_KO_META) },
                openMo = { context.assets.open(ASSET_KO_MO) }
            )
            if (result == InstallResult.INSTALLED || result == InstallResult.UPDATED) {
                preferences.installedOctoPrintKoPackVersion = BUNDLED_KO_PACK_VERSION
                onLog("OctoPrint Korean language pack $result (v$BUNDLED_KO_PACK_VERSION)")
            }
            result
        } catch (e: Exception) {
            onLog("Failed to install bundled OctoPrint Korean language pack: $e")
            InstallResult.ALREADY_UP_TO_DATE
        }
    }

    fun installOrUpdateKoreanPack(
        octoPrintBaseDir: File,
        installedVersion: Int,
        openMeta: () -> InputStream,
        openMo: () -> InputStream
    ): InstallResult {
        val koDir = File(octoPrintBaseDir, "translations/ko")
        val lcMessagesDir = File(koDir, "LC_MESSAGES")
        val metaFile = File(koDir, "meta.yaml")
        val moFile = File(lcMessagesDir, "messages.mo")

        val hasExistingPack = metaFile.isFile && moFile.isFile
        if (hasExistingPack) {
            if (!isBundledStarfish4aPack(metaFile)) {
                return InstallResult.SKIPPED_CUSTOM_PACK
            }
            if (installedVersion >= BUNDLED_KO_PACK_VERSION) {
                return InstallResult.ALREADY_UP_TO_DATE
            }
            writePackFiles(lcMessagesDir, metaFile, moFile, openMeta, openMo)
            return InstallResult.UPDATED
        }

        if (installedVersion >= BUNDLED_KO_PACK_VERSION) {
            return InstallResult.SKIPPED_USER_REMOVED
        }

        writePackFiles(lcMessagesDir, metaFile, moFile, openMeta, openMo)
        return InstallResult.INSTALLED
    }

    internal fun isBundledStarfish4aPack(metaFile: File): Boolean {
        return try {
            val text = metaFile.readText(Charsets.UTF_8)
            val authorLine = text.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.startsWith("author:") }
                ?: return false
            val authorValue = authorLine.substringAfter("author:").trim().trim('"', '\'')
            authorValue == BUNDLED_AUTHOR
        } catch (_: Exception) {
            false
        }
    }

    private fun writePackFiles(
        lcMessagesDir: File,
        metaFile: File,
        moFile: File,
        openMeta: () -> InputStream,
        openMo: () -> InputStream
    ) {
        if (!lcMessagesDir.exists() && !lcMessagesDir.mkdirs()) {
            throw IllegalStateException("Failed to create ${lcMessagesDir.absolutePath}")
        }
        copyStreamToFile(openMeta, metaFile)
        copyStreamToFile(openMo, moFile)
    }

    private fun copyStreamToFile(openStream: () -> InputStream, targetFile: File) {
        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        openStream().use { input ->
            tmpFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        if (targetFile.exists() && !targetFile.delete()) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        } else if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        }
    }
}
