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

}
