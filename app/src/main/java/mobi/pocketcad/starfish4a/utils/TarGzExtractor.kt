package mobi.pocketcad.starfish4a.utils

import android.system.Os
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream

/**
 * Pure Kotlin POSIX/USTAR/GNU/PAX .tar.gz extractor with symlink, hardlink, and mode support.
 * Avoids relying on /system/bin/tar, which may be missing or lack gzip support on Android 7-9 devices.
 */
object TarGzExtractor {

    interface FileOps {
        fun symlink(target: String, linkPath: String)
        fun link(existingPath: String, newPath: String)
        fun chmod(path: String, mode: Int)
    }

    object AndroidFileOps : FileOps {
        override fun symlink(target: String, linkPath: String) {
            Os.symlink(target, linkPath)
        }

        override fun link(existingPath: String, newPath: String) {
            Os.link(existingPath, newPath)
        }

        override fun chmod(path: String, mode: Int) {
            Os.chmod(path, mode)
        }
    }

    private const val BLOCK_SIZE = 512

    @Throws(IOException::class)
    fun extract(
        inputStream: InputStream,
        destDir: File,
        fileOps: FileOps = AndroidFileOps,
        onEntryExtracted: ((Int) -> Unit)? = null
    ): Int {
        if (!destDir.exists() && !destDir.mkdirs()) {
            throw IOException("Failed to create destination directory: ${destDir.absolutePath}")
        }
        val destCanonical = destDir.canonicalPath
        val header = ByteArray(BLOCK_SIZE)
        val buffer = ByteArray(16 * 1024)
        var pendingLongName: String? = null
        var pendingLongLink: String? = null
        var pendingPaxPath: String? = null
        var pendingPaxLinkPath: String? = null
        var pendingPaxSize: Long? = null
        var extractedCount = 0

        GZIPInputStream(BufferedInputStream(inputStream, 32 * 1024)).use { tarIn ->
            while (true) {
                val bytesRead = readFully(tarIn, header, BLOCK_SIZE)
                if (bytesRead <= 0 || isZeroBlock(header)) {
                    break
                }
                if (bytesRead < BLOCK_SIZE) {
                    throw IOException("Truncated tar header ($bytesRead bytes)")
                }

                val typeFlag = header[156].toInt().toChar()
                val rawName = readTarString(header, 0, 100)
                val prefix = readTarString(header, 345, 155)
                val ustarName = if (prefix.isNotEmpty()) "$prefix/$rawName" else rawName
                val rawLinkName = readTarString(header, 157, 100)
                val mode = parseOctal(header, 100, 8).toInt() and 0xFFF
                val headerSize = parseOctal(header, 124, 12)
                val size = pendingPaxSize ?: headerSize

                // Handle GNU long name / long link and PAX extended headers
                if (typeFlag == 'L') {
                    pendingLongName = readPayloadString(tarIn, size)
                    skipPadding(tarIn, size)
                    continue
                }
                if (typeFlag == 'K') {
                    pendingLongLink = readPayloadString(tarIn, size)
                    skipPadding(tarIn, size)
                    continue
                }
                if (typeFlag == 'x' || typeFlag == 'g') {
                    val pax = parsePaxHeaders(readPayloadBytes(tarIn, size))
                    if (typeFlag == 'x') {
                        pendingPaxPath = pax["path"]
                        pendingPaxLinkPath = pax["linkpath"]
                        pendingPaxSize = pax["size"]?.toLongOrNull()
                    }
                    skipPadding(tarIn, size)
                    continue
                }

                val entryName = (pendingPaxPath ?: pendingLongName ?: ustarName)
                    .trimStart('/')
                    .removePrefix("./")
                val linkName = pendingPaxLinkPath ?: pendingLongLink ?: rawLinkName

                pendingLongName = null
                pendingLongLink = null
                pendingPaxPath = null
                pendingPaxLinkPath = null
                pendingPaxSize = null

                if (entryName.isEmpty() || entryName == ".") {
                    skipBytes(tarIn, size)
                    skipPadding(tarIn, size)
                    continue
                }

                val outFile = File(destDir, entryName)
                val outCanonicalParent = (outFile.parentFile ?: destDir).canonicalPath
                if (outCanonicalParent != destCanonical &&
                    !outCanonicalParent.startsWith(destCanonical + File.separator)
                ) {
                    throw IOException("Blocked path traversal entry in tar archive: $entryName")
                }

                when (typeFlag) {
                    '5' -> { // Directory
                        if (!outFile.exists() && !outFile.mkdirs()) {
                            throw IOException("Unable to create directory: ${outFile.absolutePath}")
                        }
                        if (mode != 0) {
                            runCatching { fileOps.chmod(outFile.absolutePath, mode) }
                        }
                        skipBytes(tarIn, size)
                    }

                    '2' -> { // Symlink
                        outFile.parentFile?.mkdirs()
                        if (outFile.exists()) outFile.delete()
                        fileOps.symlink(linkName, outFile.absolutePath)
                        skipBytes(tarIn, size)
                    }

                    '1' -> { // Hardlink
                        outFile.parentFile?.mkdirs()
                        if (outFile.exists()) outFile.delete()
                        val targetFile = File(destDir, linkName.trimStart('/').removePrefix("./"))
                        fileOps.link(targetFile.absolutePath, outFile.absolutePath)
                        skipBytes(tarIn, size)
                    }

                    '0', '\u0000' -> { // Regular file
                        outFile.parentFile?.mkdirs()
                        if (outFile.exists()) outFile.delete()
                        FileOutputStream(outFile).use { fos ->
                            var remaining = size
                            while (remaining > 0) {
                                val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                                val n = tarIn.read(buffer, 0, toRead)
                                if (n < 0) {
                                    throw IOException("Unexpected EOF while extracting $entryName")
                                }
                                fos.write(buffer, 0, n)
                                remaining -= n
                            }
                        }
                        if (mode != 0) {
                            runCatching { fileOps.chmod(outFile.absolutePath, mode) }
                        }
                    }

                    else -> {
                        // Skip unsupported special entries (FIFOs, devices, etc.)
                        skipBytes(tarIn, size)
                    }
                }

                skipPadding(tarIn, size)
                extractedCount++
                onEntryExtracted?.invoke(extractedCount)
            }
        }
        return extractedCount
    }

    private fun isZeroBlock(block: ByteArray): Boolean {
        for (b in block) {
            if (b.toInt() != 0) return false
        }
        return true
    }

    private fun readTarString(buf: ByteArray, offset: Int, length: Int): String {
        var end = offset
        val max = offset + length
        while (end < max && buf[end].toInt() != 0) {
            end++
        }
        return String(buf, offset, end - offset, Charsets.UTF_8)
    }

    private fun parseOctal(buf: ByteArray, offset: Int, length: Int): Long {
        // Handle GNU base-256 binary encoding if high bit is set
        if ((buf[offset].toInt() and 0x80) != 0) {
            var value = (buf[offset].toInt() and 0x7F).toLong()
            for (i in 1 until length) {
                value = (value shl 8) or (buf[offset + i].toInt() and 0xFF).toLong()
            }
            return value
        }
        var result = 0L
        var i = offset
        val end = offset + length
        while (i < end && (buf[i] == ' '.code.toByte() || buf[i].toInt() == 0)) {
            i++
        }
        while (i < end) {
            val c = buf[i].toInt()
            if (c == 0 || c == ' '.code) break
            if (c in '0'.code..'7'.code) {
                result = (result shl 3) + (c - '0'.code)
            }
            i++
        }
        return result
    }

    private fun readFully(input: InputStream, dst: ByteArray, length: Int): Int {
        var total = 0
        while (total < length) {
            val n = input.read(dst, total, length - total)
            if (n < 0) return if (total == 0) -1 else total
            total += n
        }
        return total
    }

    private fun readPayloadBytes(input: InputStream, size: Long): ByteArray {
        val bytes = ByteArray(size.toInt())
        val n = readFully(input, bytes, bytes.size)
        if (n < bytes.size) throw IOException("Truncated tar payload")
        return bytes
    }

    private fun readPayloadString(input: InputStream, size: Long): String {
        val bytes = readPayloadBytes(input, size)
        var end = bytes.size
        while (end > 0 && bytes[end - 1].toInt() == 0) end--
        return String(bytes, 0, end, Charsets.UTF_8)
    }

    private fun parsePaxHeaders(bytes: ByteArray): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val text = String(bytes, Charsets.UTF_8)
        var pos = 0
        while (pos < text.length) {
            val spaceIdx = text.indexOf(' ', pos)
            if (spaceIdx < 0) break
            val recLen = text.substring(pos, spaceIdx).toIntOrNull() ?: break
            val recEnd = (pos + recLen).coerceAtMost(text.length)
            val record = text.substring(spaceIdx + 1, recEnd).trimEnd('\n')
            val eqIdx = record.indexOf('=')
            if (eqIdx > 0) {
                map[record.substring(0, eqIdx)] = record.substring(eqIdx + 1)
            }
            pos = recEnd
        }
        return map
    }

    private fun skipBytes(input: InputStream, count: Long) {
        var remaining = count
        val scratch = ByteArray(4096)
        while (remaining > 0) {
            val n = input.read(scratch, 0, minOf(remaining, scratch.size.toLong()).toInt())
            if (n < 0) break
            remaining -= n
        }
    }

    private fun skipPadding(input: InputStream, size: Long) {
        val rem = (size % BLOCK_SIZE).toInt()
        if (rem != 0) {
            skipBytes(input, (BLOCK_SIZE - rem).toLong())
        }
    }
}
