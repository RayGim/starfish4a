package mobi.pocketcad.starfish4a.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenBrightnessHelperTest {

    @Test
    fun isValidPercent_validatesBounds() {
        assertFalse(ScreenBrightnessHelper.isValidPercent(ScreenBrightnessHelper.UNSET))
        assertFalse(ScreenBrightnessHelper.isValidPercent(0))
        assertTrue(ScreenBrightnessHelper.isValidPercent(1))
        assertTrue(ScreenBrightnessHelper.isValidPercent(70))
        assertTrue(ScreenBrightnessHelper.isValidPercent(100))
        assertFalse(ScreenBrightnessHelper.isValidPercent(101))
    }

    @Test
    fun percentToWindowBrightness_clampsAndScales() {
        assertEquals(0.01f, ScreenBrightnessHelper.percentToWindowBrightness(0), 0.0001f)
        assertEquals(0.01f, ScreenBrightnessHelper.percentToWindowBrightness(1), 0.0001f)
        assertEquals(0.70f, ScreenBrightnessHelper.percentToWindowBrightness(70), 0.0001f)
        assertEquals(1.0f, ScreenBrightnessHelper.percentToWindowBrightness(100), 0.0001f)
        assertEquals(1.0f, ScreenBrightnessHelper.percentToWindowBrightness(150), 0.0001f)
    }

    @Test
    fun systemBrightnessToPercent_handlesStandardAndExtendedScales() {
        assertEquals(1, ScreenBrightnessHelper.systemBrightnessToPercent(0))
        assertEquals(50, ScreenBrightnessHelper.systemBrightnessToPercent(128))
        assertEquals(100, ScreenBrightnessHelper.systemBrightnessToPercent(255))
        assertEquals(50, ScreenBrightnessHelper.systemBrightnessToPercent(2048, 4095))
        assertEquals(100, ScreenBrightnessHelper.systemBrightnessToPercent(4095, 4095))
        assertEquals(ScreenBrightnessHelper.DEFAULT_PERCENT, ScreenBrightnessHelper.systemBrightnessToPercent(-1))
    }
}
