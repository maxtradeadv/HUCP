package local.headunit.diplay

import com.shilapi.xcertplay.usbbt.LinkKeyStore
import java.net.Inet4Address
import java.net.InetAddress
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class HuConnectionTest {
    private fun ap(name: String, address: String = "192.168.43.1", prefix: Int = 24) =
        HybridNetwork.ApCandidate(name, InetAddress.getByName(address) as Inet4Address, prefix)

    @Test fun legacyFallbackNeverChoosesAnUnverifiedClientOrAmbiguousInterface() {
        val wifi = ap("wlan0")
        assertEquals(wifi, HybridNetwork.legacyHuGateway(listOf(wifi, ap("rndis0")))?.candidate)
        assertNull(HybridNetwork.legacyHuGateway(listOf(ap("p2p0"), ap("usb0"), ap("eth0"))))
        assertNull(HybridNetwork.legacyHuGateway(listOf(ap("wlan0", "192.168.43.9"))))
        assertNull(HybridNetwork.legacyHuGateway(listOf(ap("wlan0", prefix = 16))))
        assertNull(HybridNetwork.legacyHuGateway(listOf(wifi, ap("ap0"))))
    }

    @Test fun pairListIsScopedAndDoesNotDisplayFullAddresses() {
        val adapter = "02:22:33:44:55:66"
        val peer = "02:AB:CD:EF:12:34"
        val entry = "lk_" + adapter + "_" + peer
        assertEquals("iPhone • 12:34   /   USB • 55:66", LinkKeyStore.parsePair(entry)?.label())
        assertNull(LinkKeyStore.parsePair("legacy_btstack_resolved_" + entry))
        assertNull(LinkKeyStore.parsePair("lk_" + adapter + "_00:00:00:00:00:00"))
        assertNull(LinkKeyStore.parsePair(entry + "_other"))
    }

    @Test fun onlyAuthenticationStatusSixMeansMissingKey() {
        val event = JSONObject().put("stage","authentication_complete").put("commandStatus",6)
        assertTrue(HuConnectionReport.summarize("USB_BT_HCI",event).contains("kunci pasangan"))
        event.put("stage","link_closed")
        assertFalse(HuConnectionReport.summarize("USB_BT_HCI",event).contains("kunci pasangan"))
    }

    @Test fun reportDistinguishesMfiFromBluetoothAndDoesNotDumpDetails() {
        val event = JSONObject().put("stage","mfi_unavailable").put("message","private detail")
        val text = HuConnectionReport.summarize("HU_WIRELESS_PHASE",event)
        assertTrue(text.contains("MFi"))
        assertFalse(text.contains("private detail"))
    }

    @Test fun distinguishesProbeFromAirplayWithoutExposingCredentials() {
        val detail = JSONObject().put("stage","http_200").put("passphrase","private")
        assertEquals("Tes jaringan • http_200", HuConnectionReport.summarize("HYBRID_PATH_PROBE",detail))
        assertEquals("AirPlay • TCP masuk", HuConnectionReport.summarize("HYBRID_AIRPLAY_ACCEPT",detail))
        val end = detail.put("carPlayStartSessionsSent",4).put("airplayTcpAccepted",false)
        val summary = HuConnectionReport.summarize("HYBRID_CONTROL_END",end)
        assertTrue(summary.contains("undangan 4"))
        assertTrue(summary.contains("TCP AirPlay tidak"))
        assertFalse(summary.contains("private"))
    }
}
