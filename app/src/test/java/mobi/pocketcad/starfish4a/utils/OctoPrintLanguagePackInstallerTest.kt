package mobi.pocketcad.starfish4a.utils

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class OctoPrintLanguagePackInstallerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun bundledAssets_areValidGettextMoAndMetaYaml() {
        val projectAssetsDir = resolveAssetsDir()
        val metaFile = File(projectAssetsDir, OctoPrintLanguagePackInstaller.ASSET_KO_META)
        val moFile = File(projectAssetsDir, OctoPrintLanguagePackInstaller.ASSET_KO_MO)

        assertTrue("Bundled meta.yaml should exist at ${metaFile.absolutePath}", metaFile.isFile)
        assertTrue("Bundled messages.mo should exist at ${moFile.absolutePath}", moFile.isFile)
        assertTrue(OctoPrintLanguagePackInstaller.isBundledStarfish4aPack(metaFile))

        val moBytes = moFile.readBytes()
        assertTrue("messages.mo should not be empty", moBytes.size > 28)

        val buf = ByteBuffer.wrap(moBytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.int.toLong() and 0xFFFFFFFFL
        val revision = buf.int
        val count = buf.int
        val origTableOffset = buf.int
        val transTableOffset = buf.int

        assertEquals(0x950412DEL, magic)
        assertEquals(0, revision)
        assertTrue("Expected at least 500 entries, got $count", count >= 500)

        val catalog = mutableMapOf<String, String>()
        for (i in 0 until count) {
            val origLen = buf.getInt(origTableOffset + i * 8)
            val origOff = buf.getInt(origTableOffset + i * 8 + 4)
            val transLen = buf.getInt(transTableOffset + i * 8)
            val transOff = buf.getInt(transTableOffset + i * 8 + 4)
            val key = String(moBytes, origOff, origLen, Charsets.UTF_8)
            val value = String(moBytes, transOff, transLen, Charsets.UTF_8)
            catalog[key] = value
        }

        assertTrue(catalog[""]?.contains("charset=UTF-8") == true)
        assertEquals("설정 마법사", catalog["Setup Wizard"])
        assertEquals("대기 중 (정상)", catalog["Operational"])
        assertEquals("타임랩스 설정", catalog["Timelapse Configuration"])
        assertEquals("계정 만들기", catalog["Create Account"])
    }

    @Test
    fun installOrUpdateKoreanPack_installsFreshPack() {
        val baseDir = tempFolder.newFolder("octoprint_fresh")
        val metaBytes = "author: \"Starfish4a\"\nlast_update: 2026-12-27 00:00:00\n".toByteArray()
        val moBytes = byteArrayOf(1, 2, 3, 4, 5)

        val result = OctoPrintLanguagePackInstaller.installOrUpdateKoreanPack(
            octoPrintBaseDir = baseDir,
            installedVersion = 0,
            openMeta = { ByteArrayInputStream(metaBytes) },
            openMo = { ByteArrayInputStream(moBytes) }
        )

        assertEquals(OctoPrintLanguagePackInstaller.InstallResult.INSTALLED, result)
        assertArrayEquals(metaBytes, File(baseDir, "translations/ko/meta.yaml").readBytes())
        assertArrayEquals(moBytes, File(baseDir, "translations/ko/LC_MESSAGES/messages.mo").readBytes())
    }

    @Test
    fun installOrUpdateKoreanPack_updatesOlderStarfish4aPack() {
        val baseDir = tempFolder.newFolder("octoprint_upgrade")
        val lcDir = File(baseDir, "translations/ko/LC_MESSAGES").apply { mkdirs() }
        File(baseDir, "translations/ko/meta.yaml").writeText("author: \"Starfish4a\"\n")
        File(lcDir, "messages.mo").writeBytes(byteArrayOf(9, 9, 9))

        val newMeta = "author: \"Starfish4a\"\nlast_update: 2026-12-27 00:00:00\n".toByteArray()
        val newMo = byteArrayOf(1, 2, 3, 4)

        val result = OctoPrintLanguagePackInstaller.installOrUpdateKoreanPack(
            octoPrintBaseDir = baseDir,
            installedVersion = 0,
            openMeta = { ByteArrayInputStream(newMeta) },
            openMo = { ByteArrayInputStream(newMo) }
        )

        assertEquals(OctoPrintLanguagePackInstaller.InstallResult.UPDATED, result)
        assertArrayEquals(newMo, File(lcDir, "messages.mo").readBytes())
    }

    @Test
    fun installOrUpdateKoreanPack_skipsCustomUserPack() {
        val baseDir = tempFolder.newFolder("octoprint_custom")
        val lcDir = File(baseDir, "translations/ko/LC_MESSAGES").apply { mkdirs() }
        val customMeta = "author: \"Community Translator\"\n"
        val customMo = byteArrayOf(42, 43, 44)
        File(baseDir, "translations/ko/meta.yaml").writeText(customMeta)
        File(lcDir, "messages.mo").writeBytes(customMo)

        val result = OctoPrintLanguagePackInstaller.installOrUpdateKoreanPack(
            octoPrintBaseDir = baseDir,
            installedVersion = 0,
            openMeta = { ByteArrayInputStream("author: \"Starfish4a\"\n".toByteArray()) },
            openMo = { ByteArrayInputStream(byteArrayOf(1, 2, 3)) }
        )

        assertEquals(OctoPrintLanguagePackInstaller.InstallResult.SKIPPED_CUSTOM_PACK, result)
        assertEquals(customMeta, File(baseDir, "translations/ko/meta.yaml").readText())
        assertArrayEquals(customMo, File(lcDir, "messages.mo").readBytes())
    }

    @Test
    fun installOrUpdateKoreanPack_respectsUserDeletion() {
        val baseDir = tempFolder.newFolder("octoprint_deleted")

        val result = OctoPrintLanguagePackInstaller.installOrUpdateKoreanPack(
            octoPrintBaseDir = baseDir,
            installedVersion = OctoPrintLanguagePackInstaller.BUNDLED_KO_PACK_VERSION,
            openMeta = { ByteArrayInputStream("author: \"Starfish4a\"\n".toByteArray()) },
            openMo = { ByteArrayInputStream(byteArrayOf(1, 2, 3)) }
        )

        assertEquals(OctoPrintLanguagePackInstaller.InstallResult.SKIPPED_USER_REMOVED, result)
        assertFalse(File(baseDir, "translations/ko/meta.yaml").exists())
    }

    @Test
    fun installOrUpdateKoreanPack_noopWhenAlreadyUpToDate() {
        val baseDir = tempFolder.newFolder("octoprint_current")
        val lcDir = File(baseDir, "translations/ko/LC_MESSAGES").apply { mkdirs() }
        File(baseDir, "translations/ko/meta.yaml").writeText("author: \"Starfish4a\"\n")
        File(lcDir, "messages.mo").writeBytes(byteArrayOf(7, 8, 9))

        val result = OctoPrintLanguagePackInstaller.installOrUpdateKoreanPack(
            octoPrintBaseDir = baseDir,
            installedVersion = OctoPrintLanguagePackInstaller.BUNDLED_KO_PACK_VERSION,
            openMeta = { ByteArrayInputStream("author: \"Starfish4a\"\n".toByteArray()) },
            openMo = { ByteArrayInputStream(byteArrayOf(1, 2, 3)) }
        )

        assertEquals(OctoPrintLanguagePackInstaller.InstallResult.ALREADY_UP_TO_DATE, result)
        assertArrayEquals(byteArrayOf(7, 8, 9), File(lcDir, "messages.mo").readBytes())
    }

    private fun resolveAssetsDir(): File {
        val direct = File("src/main/assets")
        if (direct.isDirectory) return direct
        val fromRoot = File("app/src/main/assets")
        if (fromRoot.isDirectory) return fromRoot
        return direct
    }
}
