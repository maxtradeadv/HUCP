package com.shilapi.xcertplay.usbbt
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test
class PairingCodeTest {
    private fun event(code: Int) =
        ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).put(ByteArray(6)).putInt(code).array()
    @Test fun acceptsOnlySixDigitNumericComparison() {
        assertEquals(0, UsbBtPairingAgent.extractSixDigitNumber(event(0)))
        assertEquals(999999, UsbBtPairingAgent.extractSixDigitNumber(event(999999)))
        assertNull(UsbBtPairingAgent.extractSixDigitNumber(event(1000000)))
        assertNull(UsbBtPairingAgent.extractSixDigitNumber(event(-1)))
        assertNull(UsbBtPairingAgent.extractSixDigitNumber(ByteArray(9)))
    }
}
