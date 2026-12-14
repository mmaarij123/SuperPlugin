package mmaarij123.axycord.superplugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceChannelSoundsTest {
    private fun frame(channel: Long, vararg peers: Long) = VoiceSoundFrame(channel, peers.toSet())

    @Test fun selfJoinLeaveAndSwitch() {
        assertEquals(listOf(VoiceCue.JOIN), voiceCues(frame(0), frame(21, 9)))
        assertEquals(listOf(VoiceCue.LEAVE), voiceCues(frame(21, 9), frame(0)))
        assertEquals(listOf(VoiceCue.LEAVE, VoiceCue.JOIN), voiceCues(frame(21, 9), frame(22, 9)))
    }

    @Test fun onlyChangesInActiveCallPlayCues() {
        assertEquals(listOf(VoiceCue.JOIN), voiceCues(frame(21, 9), frame(21, 9, 10)))
        assertEquals(listOf(VoiceCue.LEAVE), voiceCues(frame(21, 9, 10), frame(21, 9)))
        assertEquals(listOf(VoiceCue.LEAVE, VoiceCue.JOIN), voiceCues(frame(21, 9), frame(21, 10)))
        assertTrue(voiceCues(frame(21, 9), frame(21, 9)).isEmpty())
        assertTrue(voiceCues(null, frame(21, 9)).isEmpty())
    }

    @Test fun reconnectReseedsParticipantsWithoutJoinOrLeaveSounds() {
        val reconnect = VoiceSoundFrame(21, null)
        assertTrue(voiceCues(frame(21, 9), reconnect).isEmpty())
        assertTrue(voiceCues(reconnect, frame(21, 10, 11)).isEmpty())
    }

    @Test fun bothDownloadedWavAssetsArePackaged() {
        val context = RuntimeEnvironment.getApplication()
        for (cue in VoiceCue.entries) {
            val id = context.resources.getIdentifier(cue.asset, "raw", context.packageName)
            assertTrue("Missing raw audio for " + cue, id != 0)
            context.resources.openRawResource(id).use { stream ->
                val header = ByteArray(12)
                assertEquals(12, stream.read(header))
                assertEquals("RIFF", String(header, 0, 4, Charsets.US_ASCII))
                assertEquals("WAVE", String(header, 8, 4, Charsets.US_ASCII))
            }
        }
    }
}
