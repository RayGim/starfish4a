package mobi.pocketcad.starfish4a.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicExportManagerTest {

    @Test
    fun guessesCommonMimeTypes() {
        assertEquals("video/mp4", PublicExportManager.guessMimeType("benchy_20261227.mp4"))
        assertEquals("video/mp4", PublicExportManager.guessMimeType("BENCHY.MP4"))
        assertEquals("text/plain", PublicExportManager.guessMimeType("starfish4a-log.txt"))
        assertEquals("application/zip", PublicExportManager.guessMimeType("backup.zip"))
        assertEquals("application/octet-stream", PublicExportManager.guessMimeType("unknown.bin"))
    }

    @Test
    fun filtersExportableTimelapseVideos() {
        assertTrue(TimelapseExportWatcher.isExportableTimelapse("print_001.mp4"))
        assertTrue(TimelapseExportWatcher.isExportableTimelapse("print_001.MKV"))
        assertFalse(TimelapseExportWatcher.isExportableTimelapse(".starfish4a_exported"))
        assertFalse(TimelapseExportWatcher.isExportableTimelapse(".tmp_render.mp4"))
        assertFalse(TimelapseExportWatcher.isExportableTimelapse("frame_001.jpg"))
        assertFalse(TimelapseExportWatcher.isExportableTimelapse("metadata.json"))
    }

    @Test
    fun buildsExpectedLogFileNameAndFingerprint() {
        val logName = PublicExportManager.buildLogFileName()
        assertTrue(logName.startsWith("starfish4a-log-"))
        assertTrue(logName.endsWith(".txt"))
        assertEquals(
            "demo.mp4:1024:1700000000",
            TimelapseExportWatcher.buildFingerprint("demo.mp4", 1024L, 1700000000L)
        )
    }
}
