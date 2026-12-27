package mobi.pocketcad.starfish4a.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OctoPrintVersionParserTest {

    @Test
    fun parsesStandardClickVersionOutput() {
        val output = "octoprint, version 2.0.3\n"
        assertEquals("2.0.3", OctoPrintHandlerRepositoryImpl.parseOctoPrintVersion(output))
    }

    @Test
    fun parsesVersionWithProotWarningsAndPrereleaseSuffix() {
        val output = """
            proot warning: can't sanitize binding "/data/data/mobi.pocketcad.starfish4a/files/serialpipe"
            octoprint, version 2.0.4rc1
        """.trimIndent()
        assertEquals("2.0.4rc1", OctoPrintHandlerRepositoryImpl.parseOctoPrintVersion(output))
    }

    @Test
    fun returnsNullForBlankOrInvalidOutput() {
        assertNull(OctoPrintHandlerRepositoryImpl.parseOctoPrintVersion(""))
        assertNull(OctoPrintHandlerRepositoryImpl.parseOctoPrintVersion("command not found"))
    }
}
