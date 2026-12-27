package mobi.pocketcad.starfish4a.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryAndQrHelperTest {

    @Test
    fun detectsBatteryOverheatingAt45DegreesOrHigher() {
        assertFalse(BatteryInfo(47, 31.5f, BatteryChargeState.CHARGING).isOverheating)
        assertFalse(BatteryInfo(47, 44.9f, BatteryChargeState.CHARGING).isOverheating)
        assertTrue(BatteryInfo(47, 45.0f, BatteryChargeState.CHARGING).isOverheating)
        assertTrue(BatteryInfo(47, 48.2f, BatteryChargeState.DISCHARGING).isOverheating)
    }

    @Test
    fun buildsHttpUrlsForIpv4AndIpv6() {
        assertEquals(
            "http://192.168.0.4:5000",
            QrCodeHelper.buildHttpUrl("192.168.0.4", "5000")
        )
        assertEquals(
            "http://[2001:db8::1]:5000",
            QrCodeHelper.buildHttpUrl("2001:db8::1", "5000")
        )
        assertEquals(
            "http://192.168.0.4",
            QrCodeHelper.buildHttpUrl("192.168.0.4", "")
        )
    }
}
