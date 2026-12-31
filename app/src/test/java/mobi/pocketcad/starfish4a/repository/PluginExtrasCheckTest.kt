package mobi.pocketcad.starfish4a.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PluginExtrasCheckTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun missingDirectoryReportsAllBinariesNotInstalled() {
        val missingDir = File(tempFolder.root, "does-not-exist")
        val status = OctoPrintHandlerRepositoryImpl.checkPluginExtraBinaries(missingDir)

        assertEquals(OctoPrintHandlerRepositoryImpl.PLUGIN_EXTRA_BINARIES.toSet(), status.keys)
        assertTrue(status.values.none { it })
    }

    @Test
    fun partialInstallIsNotConsideredComplete() {
        val binDir = tempFolder.newFolder("usr", "bin")
        File(binDir, "g++").createNewFile()

        val status = OctoPrintHandlerRepositoryImpl.checkPluginExtraBinaries(binDir)

        assertEquals(true, status["g++"])
        assertEquals(false, status["ffmpeg"])
        assertEquals(false, status["make"])
        assertEquals(false, status["cmake"])
        assertFalse(status.values.all { it })
    }

    @Test
    fun fullInstallReportsAllBinariesInstalled() {
        val binDir = tempFolder.newFolder("usr", "bin")
        OctoPrintHandlerRepositoryImpl.PLUGIN_EXTRA_BINARIES.forEach { binary ->
            File(binDir, binary).createNewFile()
        }

        val status = OctoPrintHandlerRepositoryImpl.checkPluginExtraBinaries(binDir)

        assertTrue(status.values.all { it })
    }

    @Test
    fun hostOctoPrintInstallationCheckRequiresEntrypointAndOctoPrintBinary() {
        val prefixDir = tempFolder.newFolder("bootstrap")
        assertFalse(OctoPrintHandlerRepositoryImpl.hasHostOctoPrintInstallation(prefixDir))

        File(prefixDir, "entrypoint.sh").createNewFile()
        assertFalse(OctoPrintHandlerRepositoryImpl.hasHostOctoPrintInstallation(prefixDir))

        val venvBinDir = File(prefixDir, "bootstrap/home/octoprint/octoprint-venv/bin")
        assertTrue(venvBinDir.mkdirs())
        File(venvBinDir, "octoprint").createNewFile()

        assertTrue(OctoPrintHandlerRepositoryImpl.hasHostOctoPrintInstallation(prefixDir))
    }
}
