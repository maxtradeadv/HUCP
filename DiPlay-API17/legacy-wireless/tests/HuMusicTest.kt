package local.headunit.diplay
import com.shilapi.xcertplay.airplay.*
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject

class HuMusicTest {
    private val base = AirPlayConfig("HUPLAY","00:00:00:00:00:01","00:00:00:00:00:02","320.20",
        AirPlayDisplayConfig(1024,600), microphone=true, opusAudio=true)
    private fun checkMusic(offer: AirPlayConfig, expected: Set<Int>) {
        val info = AirPlayInfoPlist.build(offer)
        val formats = (info["audioFormats"] as List<*>).map { it as Map<*,*> }
        assertEquals(expected,formats.filter { it["audioType"]=="media" }.map { it["type"] }.toSet())
        assertEquals(103 in expected,info.containsKey("mainBufferedInfo"))
        assertTrue(formats.any { it["audioType"]=="telephony" && it.containsKey("audioInputFormats") })
        assertEquals("HUPLAY",info["name"])
    }
    @Test fun live() = checkMusic(base,setOf(100,102))
    @Test fun pcm() = checkMusic(base.copy(realtimeAac=false),setOf(100))
    @Test fun legacy() = checkMusic(base.copy(mainBufferedAudio=true),setOf(100,102,103))
    @Test fun report() {
        val event=JSONObject().put("detail","audio_started role=media codec=LPCM title=private")
        assertEquals("Audio • audio_started role=media codec=LPCM",HuConnectionReport.summarize("MEDIA",event))
        assertEquals("Audio gagal • IOException",HuConnectionReport.summarize("MEDIA",event.put("detail","audio_failed=IOException detail=private")))
    }
}
