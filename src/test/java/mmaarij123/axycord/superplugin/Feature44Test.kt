package mmaarij123.axycord.superplugin

import android.widget.TextView
import com.discord.api.permission.Permission
import com.discord.api.presence.ClientStatus
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Feature44Test {
    @Test fun staffLabelsFollowGuildPermissionsAndOwnerPrecedence() {
        assertEquals("OWNER", staffLabel(20, 20, Permission.ADMINISTRATOR))
        assertEquals("ADMIN", staffLabel(20, 21, Permission.ADMINISTRATOR or Permission.MANAGE_MESSAGES))
        assertEquals("STAFF", staffLabel(20, 21, Permission.MODERATE_MEMBERS))
        assertNull(staffLabel(20, 21, Permission.VIEW_CHANNEL))
        assertNull(staffLabel(20, 0, Permission.ADMINISTRATOR))
    }

    @Test fun rowTagDoesNotDuplicateAndClearsAfterRebindOrDisable() {
        val label = TextView(RuntimeEnvironment.getApplication()).apply { text = "lounge" }
        label.applyFeatureTag("NSFW", prefix = true)
        label.applyFeatureTag("NSFW", prefix = true)
        assertEquals("NSFW  lounge", label.text.toString())
        label.applyFeatureTag(null)
        assertEquals("lounge", label.text.toString())
        label.text = "Maarij"
        label.applyFeatureTag("ADMIN")
        label.applyFeatureTag("OWNER")
        assertEquals("Maarij  OWNER", label.text.toString())
        label.text = "Another user"
        label.applyFeatureTag(null)
        assertEquals("Another user", label.text.toString())
    }

    @Test fun voiceStatePrioritizesDeafenThenMute() {
        assertEquals(VoicePresence.DISCONNECTED, voicePresence(false, true, true))
        assertEquals(VoicePresence.DEAFENED, voicePresence(true, true, true))
        assertEquals(VoicePresence.MUTED, voicePresence(true, true, false))
        assertEquals(VoicePresence.CONNECTED, voicePresence(true, false, false))
    }

    @Test fun statusUpdatesRequireAnEligibleLiveAccountAndStatus() {
        val frame = VoiceStatusFrame(20, VoicePresence.MUTED)
        for (source in automaticStatuses) {
            val target = automaticStatuses.first { it != source }
            assertEquals(target, automaticStatus(frame, frame, source, target))
            assertNull(automaticStatus(frame, frame, source, source))
        }
        for (excluded in ClientStatus.entries.filterNot { it in automaticStatuses } + listOf(null)) {
            assertNull(automaticStatus(frame, frame, excluded, ClientStatus.ONLINE))
        }
        assertNull(automaticStatus(frame, frame, ClientStatus.IDLE, ClientStatus.INVISIBLE))
        assertNull(automaticStatus(frame, frame.copy(account = 21), ClientStatus.ONLINE, ClientStatus.IDLE))
        assertNull(automaticStatus(frame, null, ClientStatus.ONLINE, ClientStatus.IDLE))
    }
}