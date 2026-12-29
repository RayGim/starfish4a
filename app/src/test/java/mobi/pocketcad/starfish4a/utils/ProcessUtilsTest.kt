package mobi.pocketcad.starfish4a.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcessUtilsTest {

    @Test
    fun formatProcessFailureSummary_surfacesApkErrorAndTrailingSummary() {
        val output = listOf(
            "fetch https://dl-cdn.alpinelinux.org/alpine/v3.21/main/aarch64/APKINDEX.tar.gz",
            "(22/97) Installing binutils (2.43.1-r3)",
            "ERROR: Failed to set ownership on usr/bin/.apk.1234: No such file or directory",
            "ERROR: Failed to preserve modification time on usr/bin/.apk.1234: No such file or directory",
            "(97/97) Installing zlib-dev (1.4-r0)",
            "2 errors; 370 MiB in 111 packages"
        ).joinToString("\n")

        val summary = formatProcessFailureSummary(output, 2)

        assertTrue(summary.startsWith("Process exited with error code 2.\n"))
        assertTrue(summary.contains("ERROR: Failed to preserve modification time on usr/bin/.apk.1234"))
        assertTrue(summary.contains("2 errors; 370 MiB in 111 packages"))
        assertFalse(summary.contains("[fetch https://"))
    }

    @Test
    fun formatProcessFailureSummary_stripsKnownProotWarningsAndFallsBackToLastTwoLines() {
        val output = listOf(
            "proot warning: can't sanitize binding \"/data/data/mobi.pocketcad.starfish4a/files/serialpipe\": No such file or directory",
            "step 1 ok",
            "step 2 failed",
            "aborting"
        ).joinToString("\n")

        val summary = formatProcessFailureSummary(output, 1)

        assertEquals(
            "Process exited with error code 1.\nstep 2 failed\naborting",
            summary
        )
    }

    @Test
    fun formatProcessFailureSummary_handlesEmptyOutput() {
        assertEquals(
            "Process exited with error code 127.",
            formatProcessFailureSummary("   \n\n  ", 127)
        )
    }
}
