import com.shilapi.xcertplay.usbbt.UsbBtIdentity
import java.io.File

fun main() {
    val identity = UsbBtIdentity("DiPlay-HU")
    val response = identity.extendedInquiryResponse()
    check(response.size <= 240)
    File("app/src/main/assets/diplay_eir").writeBytes(response)
}
