package mobi.pocketcad.starfish4a.utils

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PublicExportManager(private val context: Context) {
    companion object {
        const val EXPORT_SUBFOLDER = "Starfish4a"
        const val DISPLAY_FOLDER_PATH = "Download/$EXPORT_SUBFOLDER"

        fun guessMimeType(fileName: String): String {
            return when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
                "mp4" -> "video/mp4"
                "mpg", "mpeg" -> "video/mpeg"
                "mkv" -> "video/x-matroska"
                "avi" -> "video/x-msvideo"
                "webm" -> "video/webm"
                "txt", "log" -> "text/plain"
                "zip" -> "application/zip"
                "gcode", "gco", "g" -> "text/plain"
                else -> "application/octet-stream"
            }
        }

        fun buildLogFileName(now: Date = Date()): String {
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(now)
            return "starfish4a-log-$stamp.txt"
        }
    }

    /**
     * Copies [sourceFile] into public `Download/Starfish4a/` and returns the exported file name
     * on success, or null if export fails.
     */
    fun exportFile(sourceFile: File, mimeType: String = guessMimeType(sourceFile.name)): String? {
        if (!sourceFile.isFile || !sourceFile.canRead() || sourceFile.length() <= 0L) {
            return null
        }
        return FileInputStream(sourceFile).use { input ->
            exportStream(sourceFile.name, mimeType, input)
        }
    }

    /**
     * Saves plain log text into public `Download/Starfish4a/starfish4a-log-yyyyMMdd-HHmmss.txt`.
     */
    fun exportLogText(logContent: String, fileName: String = buildLogFileName()): String? {
        val bytes = logContent.toByteArray(Charsets.UTF_8)
        return bytes.inputStream().use { input ->
            exportStream(fileName, "text/plain", input)
        }
    }

    private fun exportStream(fileName: String, mimeType: String, input: InputStream): String? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportViaMediaStore(fileName, mimeType, input)
        } else {
            exportLegacy(fileName, mimeType, input)
        }
    }

    private fun exportViaMediaStore(fileName: String, mimeType: String, input: InputStream): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$EXPORT_SUBFOLDER"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { output ->
                input.copyTo(output)
                output.flush()
            } ?: throw IllegalStateException("Unable to open output stream for $uri")

            val completed = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, completed, null, null)
            fileName
        } catch (e: Exception) {
            try {
                resolver.delete(uri, null, null)
            } catch (_: Exception) {
            }
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun exportLegacy(fileName: String, mimeType: String, input: InputStream): String? {
        return try {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val targetDir = File(downloadsDir, EXPORT_SUBFOLDER)
            if (!targetDir.exists() && !targetDir.mkdirs()) {
                return null
            }
            val destFile = resolveUniqueFile(targetDir, fileName)
            val tempFile = File(targetDir, ".${destFile.name}.part")
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
                output.flush()
            }
            if (!tempFile.renameTo(destFile)) {
                tempFile.delete()
                return null
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destFile.absolutePath),
                arrayOf(mimeType),
                null
            )
            destFile.name
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveUniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dotIndex = fileName.lastIndexOf('.')
        val base = if (dotIndex > 0) fileName.substring(0, dotIndex) else fileName
        val ext = if (dotIndex > 0) fileName.substring(dotIndex) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($counter)$ext")
            counter++
        }
        return candidate
    }
}
