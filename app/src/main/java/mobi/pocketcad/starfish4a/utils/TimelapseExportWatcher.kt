package mobi.pocketcad.starfish4a.utils

import android.content.Context
import mobi.pocketcad.starfish4a.repository.LoggerRepository
import mobi.pocketcad.starfish4a.utils.preferences.MainPreferences
import java.io.File
import java.util.Locale

class TimelapseExportWatcher(
    private val context: Context,
    private val preferences: MainPreferences,
    private val logger: LoggerRepository,
    private val exportManager: PublicExportManager = PublicExportManager(context)
) {
    companion object {
        private const val MARKER_FILE_NAME = ".starfish4a_exported"
        private val VIDEO_EXTENSIONS = setOf("mp4", "mpg", "mpeg", "mkv", "avi", "webm")

        fun isExportableTimelapse(fileName: String): Boolean {
            if (fileName.startsWith(".")) return false
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
            return ext in VIDEO_EXTENSIONS
        }

        fun buildFingerprint(fileName: String, size: Long, lastModified: Long): String {
            return "$fileName:$size:$lastModified"
        }
    }

    private data class PendingSnapshot(val size: Long, val lastModified: Long)

    private val timelapseDir: File by lazy {
        val base = (context.getExternalFilesDir(null) ?: context.filesDir).absolutePath
        File("$base/.octoprint/timelapse")
    }
    private val markerFile: File by lazy { File(timelapseDir, MARKER_FILE_NAME) }
    private val pendingCandidates = mutableMapOf<String, PendingSnapshot>()

    /**
     * Scans the OctoPrint timelapse directory once and exports any newly finished video file
     * whose size and mtime have remained stable across two consecutive scans.
     */
    fun scanAndExportOnce() {
        if (!preferences.exportTimelapseToDownloads) {
            return
        }
        if (!timelapseDir.isDirectory) {
            return
        }

        val exportedSet = loadExportedFingerprints()
        val currentFiles = timelapseDir.listFiles()
            ?.filter { it.isFile && isExportableTimelapse(it.name) && it.length() > 0L }
            .orEmpty()

        val activeNames = currentFiles.map { it.name }.toSet()
        pendingCandidates.keys.retainAll(activeNames)

        var exportedAny = false
        for (file in currentFiles) {
            val size = file.length()
            val mtime = file.lastModified()
            val fingerprint = buildFingerprint(file.name, size, mtime)
            if (fingerprint in exportedSet) {
                pendingCandidates.remove(file.name)
                continue
            }

            val previous = pendingCandidates[file.name]
            if (previous == null || previous.size != size || previous.lastModified != mtime) {
                // Wait for the next scan to confirm ffmpeg has completely finished writing.
                pendingCandidates[file.name] = PendingSnapshot(size, mtime)
                continue
            }

            // Stable across two consecutive scans -> safe to export!
            val exportedName = exportManager.exportFile(file)
            if (exportedName != null) {
                exportedSet.add(fingerprint)
                pendingCandidates.remove(file.name)
                exportedAny = true
                logger.log(this) {
                    "Exported timelapse to ${PublicExportManager.DISPLAY_FOLDER_PATH}/$exportedName"
                }
            }
        }

        if (exportedAny) {
            saveExportedFingerprints(exportedSet)
        }
    }

    private fun loadExportedFingerprints(): MutableSet<String> {
        if (!markerFile.isFile) return mutableSetOf()
        return try {
            markerFile.readLines(Charsets.UTF_8)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toMutableSet()
        } catch (_: Exception) {
            mutableSetOf()
        }
    }

    private fun saveExportedFingerprints(entries: Set<String>) {
        try {
            markerFile.writeText(entries.joinToString("\n") + "\n", Charsets.UTF_8)
        } catch (e: Exception) {
            logger.log(this) { "Failed to persist exported timelapse marker: $e" }
        }
    }
}
