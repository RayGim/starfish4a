package mobi.pocketcad.starfish4a.utils

import mobi.pocketcad.starfish4a.repository.OctoPrintHandlerRepositoryImpl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrinterAliasHelperTest {

    @Test
    fun sanitizeAlias_stripsControlCharsAndCollapsesWhitespace() {
        assertEquals("Living room Ender 3", PrinterAliasHelper.sanitizeAlias("  Living   room\n\tEnder 3  "))
        assertEquals("", PrinterAliasHelper.sanitizeAlias("   \r\n\t  "))
        assertEquals("", PrinterAliasHelper.sanitizeAlias(null))
    }

    @Test
    fun truncateUtf8Bytes_respectsMultiByteCharacterBoundaries() {
        val korean = "가".repeat(25) // 25 * 3 = 75 bytes
        val truncated = PrinterAliasHelper.truncateUtf8Bytes(korean, 63)
        assertEquals(21, truncated.length)
        assertEquals(63, PrinterAliasHelper.utf8ByteLength(truncated))

        val mixed = "Ender3-" + "가".repeat(20) // 7 + 60 = 67 bytes
        val truncatedMixed = PrinterAliasHelper.truncateUtf8Bytes(mixed, 63)
        assertTrue(PrinterAliasHelper.utf8ByteLength(truncatedMixed) <= 63)
        assertEquals("Ender3-" + "가".repeat(18), truncatedMixed)
    }

    @Test
    fun resolveEffectiveAlias_fallsBackToDeviceNameAndDefault() {
        assertEquals(
            "거실 Ender 3",
            PrinterAliasHelper.resolveEffectiveAlias("거실 Ender 3", "Galaxy S10")
        )
        assertEquals(
            "Galaxy S10",
            PrinterAliasHelper.resolveEffectiveAlias("   ", "Galaxy S10")
        )
        assertEquals(
            PrinterAliasHelper.FALLBACK_NAME,
            PrinterAliasHelper.resolveEffectiveAlias("", "   ")
        )
    }

    @Test
    fun usbProductNameFilter_skipsGenericAdaptersAndKeepsPrinterNames() {
        assertFalse(PrinterAliasHelper.isMeaningfulUsbProductName("USB2.0-Serial"))
        assertFalse(PrinterAliasHelper.isMeaningfulUsbProductName("USB2.0-Ser!"))
        assertFalse(PrinterAliasHelper.isMeaningfulUsbProductName("USB Serial"))
        assertFalse(PrinterAliasHelper.isMeaningfulUsbProductName("CH340"))
        assertFalse(PrinterAliasHelper.isMeaningfulUsbProductName("CP2102 USB to UART Bridge"))
        assertFalse(PrinterAliasHelper.isMeaningfulUsbProductName("FT232R USB UART"))
        assertFalse(PrinterAliasHelper.isMeaningfulUsbProductName("PL2303"))

        assertTrue(PrinterAliasHelper.isMeaningfulUsbProductName("Original Prusa i3 MK3"))
        assertTrue(PrinterAliasHelper.isMeaningfulUsbProductName("Creality Ender-3 S1"))

        assertEquals(
            "Original Prusa i3 MK3",
            PrinterAliasHelper.extractSuggestedUsbName(
                listOf("USB2.0-Serial", null, "Original Prusa i3 MK3")
            )
        )
        assertNull(
            PrinterAliasHelper.extractSuggestedUsbName(listOf("USB Serial", "CH341"))
        )
    }

    @Test
    fun applyDiscoveryAndAliasConfig_disablesBuiltInDiscoveryAndSyncsAppearanceName() {
        val config = mutableMapOf<String, Any>(
            "plugins" to mapOf(
                "_disabled" to listOf("announcements"),
                "softwareupdate" to mapOf("octoprint_method" to "pip")
            )
        )

        val changedFirst = OctoPrintHandlerRepositoryImpl.applyDiscoveryAndAliasConfig(config, "거실 Ender 3")
        assertTrue(changedFirst)

        @Suppress("UNCHECKED_CAST")
        val plugins = config["plugins"] as Map<String, Any>
        @Suppress("UNCHECKED_CAST")
        val disabled = plugins["_disabled"] as List<String>
        assertEquals(listOf("announcements", "discovery"), disabled)

        @Suppress("UNCHECKED_CAST")
        val appearance = config["appearance"] as Map<String, Any>
        assertEquals("거실 Ender 3", appearance["name"])

        val changedSecond = OctoPrintHandlerRepositoryImpl.applyDiscoveryAndAliasConfig(config, "거실 Ender 3")
        assertFalse(changedSecond)

        val changedThird = OctoPrintHandlerRepositoryImpl.applyDiscoveryAndAliasConfig(config, "작업실 Voron")
        assertTrue(changedThird)
        @Suppress("UNCHECKED_CAST")
        val updatedAppearance = config["appearance"] as Map<String, Any>
        assertEquals("작업실 Voron", updatedAppearance["name"])
    }
}
