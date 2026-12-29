package mobi.pocketcad.starfish4a.utils

import android.content.Context
import android.os.Build
import android.provider.Settings
import java.nio.charset.StandardCharsets

object PrinterAliasHelper {
    const val MAX_MDNS_NAME_BYTES = 63
    const val FALLBACK_NAME = "Starfish4a"

    private val GENERIC_USB_PATTERNS = listOf(
        Regex("""(?i)^usb[\s._-]*2?\.?0?[\s._-]*(to[\s._-]*)?ser(ial)?!?$"""),
        Regex("""(?i)^usb[\s._-]*serial.*$"""),
        Regex("""(?i)^ch34[01].*$"""),
        Regex("""(?i)^cp210\w*.*$"""),
        Regex("""(?i)^ft232\w*.*$"""),
        Regex("""(?i)^ftdi.*$"""),
        Regex("""(?i)^pl2303.*$"""),
        Regex("""(?i)^prolific.*$"""),
        Regex("""(?i)^usb[\s._-]*uart.*$"""),
        Regex("""(?i)^uart[\s._-]*bridge.*$"""),
        Regex("""(?i)^serial[\s._-]*(converter|adapter|port|device).*$"""),
        Regex("""(?i)^generic[\s._-]*serial.*$""")
    )

    fun utf8ByteLength(text: String): Int =
        text.toByteArray(StandardCharsets.UTF_8).size

    fun sanitizeAlias(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val cleaned = buildString(raw.length) {
            for (ch in raw) {
                when {
                    ch.isWhitespace() -> append(' ')
                    ch.code >= 0x20 && ch.code != 0x7F -> append(ch)
                }
            }
        }.replace(Regex("""\s+"""), " ").trim()
        return truncateUtf8Bytes(cleaned, MAX_MDNS_NAME_BYTES)
    }

    fun truncateUtf8Bytes(input: String, maxBytes: Int = MAX_MDNS_NAME_BYTES): String {
        if (maxBytes <= 0 || input.isEmpty()) return ""
        if (utf8ByteLength(input) <= maxBytes) return input

        val result = StringBuilder()
        var usedBytes = 0
        var i = 0
        while (i < input.length) {
            val codePoint = input.codePointAt(i)
            val charCount = Character.charCount(codePoint)
            val chunk = input.substring(i, i + charCount)
            val chunkBytes = chunk.toByteArray(StandardCharsets.UTF_8).size
            if (usedBytes + chunkBytes > maxBytes) break
            result.append(chunk)
            usedBytes += chunkBytes
            i += charCount
        }
        return result.toString().trimEnd()
    }

    fun resolveEffectiveAlias(customAlias: String?, defaultName: String): String {
        val custom = sanitizeAlias(customAlias)
        if (custom.isNotEmpty()) return custom
        val fallback = sanitizeAlias(defaultName)
        return fallback.ifEmpty { FALLBACK_NAME }
    }

    fun defaultDeviceName(context: Context): String {
        val globalDeviceName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            try {
                Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        val candidates = listOf(globalDeviceName, Build.MODEL, FALLBACK_NAME)
        for (candidate in candidates) {
            val sanitized = sanitizeAlias(candidate)
            if (sanitized.isNotEmpty()) return sanitized
        }
        return FALLBACK_NAME
    }

    fun isMeaningfulUsbProductName(productName: String?): Boolean {
        val sanitized = sanitizeAlias(productName)
        if (sanitized.length < 3) return false
        return GENERIC_USB_PATTERNS.none { it.matches(sanitized) }
    }

    fun extractSuggestedUsbName(productNames: Iterable<String?>): String? {
        for (name in productNames) {
            val sanitized = sanitizeAlias(name)
            if (isMeaningfulUsbProductName(sanitized)) {
                return sanitized
            }
        }
        return null
    }
}
