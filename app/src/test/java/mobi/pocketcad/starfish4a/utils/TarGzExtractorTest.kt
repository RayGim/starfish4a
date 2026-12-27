package mobi.pocketcad.starfish4a.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TarGzExtractorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun extractsAllBundledAlpineMinirootfsArchives() {
        val arches = listOf("aarch64", "armv7", "x86_64")
        val assetsDir = File("src/main/assets")

        for (arch in arches) {
            val archive = File(assetsDir, "alpine-minirootfs-$arch.tgz")
            assertTrue("Missing asset: ${archive.absolutePath}", archive.isFile)

            val dest = tempFolder.newFolder("rootfs-$arch")
            val symlinks = mutableMapOf<String, String>()
            val chmods = mutableMapOf<String, Int>()

            val fakeOps = object : TarGzExtractor.FileOps {
                override fun symlink(target: String, linkPath: String) {
                    symlinks[File(linkPath).relativeTo(dest).path.replace('\\', '/')] = target
                }

                override fun link(existingPath: String, newPath: String) {
                    File(existingPath).copyTo(File(newPath), overwrite = true)
                }

                override fun chmod(path: String, mode: Int) {
                    chmods[File(path).relativeTo(dest).path.replace('\\', '/')] = mode
                }
            }

            val count = archive.inputStream().use { input ->
                TarGzExtractor.extract(input, dest, fileOps = fakeOps)
            }

            assertTrue("Expected >500 entries for $arch, got $count", count > 500)
            val releaseFile = File(dest, "etc/alpine-release")
            assertTrue("etc/alpine-release missing for $arch", releaseFile.isFile)
            assertEquals("3.21.10", releaseFile.readText().trim())
            assertTrue("bin/busybox missing for $arch", File(dest, "bin/busybox").isFile)
            assertEquals("/bin/busybox", symlinks["bin/sh"])
            assertTrue("Expected executable bit on bin/busybox", (chmods["bin/busybox"] ?: 0) and 0x49 != 0)
        }
    }
}
