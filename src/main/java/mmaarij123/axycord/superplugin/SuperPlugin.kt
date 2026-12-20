package mmaarij123.axycord.superplugin

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import com.discord.stores.StoreStream
import mmaarij.axycord.plugins.api.*
import rx.Completable

internal const val PACKAGE_ID = "mmaarij123.axycord.superplugin"

class SuperPluginDiscoveryService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}

internal enum class Feature(val title: String, val hint: String? = null, val isNew: Boolean = false) {
    RPC("Custom RPC", "Set a rich presence on your profile"),
    CROWN("Force Owner Crown"),
    STAFF_TAG("Staff Tag", "Label server owners, admins and staff in chat and member lists", true),
    NSFW_TAG("Better NSFW Tag", "Show a clear NSFW label in the channel list", true),
    AUTO_STATUS("Auto Switch Status", "Change your status on voice join, leave, mute or deafen. Skips Offline and Invisible.", true),
    MEMBERS("Member Count"),
    MENTIONS("Mention Avatars"),
    BADGES("Show Badges in Chat", "Show profile badges beside names in chat, members and DMs"),
    VOICE_SOUNDS("Voice Join & Leave Sounds", "Play the Discord sound when someone enters or leaves your call"),
    INFO("Server Info", "Open server details below Mark As Read"),
    LIST("Server List Indicators", "Show online friends and servers in the sidebar"),
    BLUR("Blur NSFW", "Tap to reveal media in age-restricted channels"),
    FONTS("Font Changer", "Choose Google Fonts for the app and code blocks"), VOICE_AUDIO("Voice Message Downloader", "Save voice notes to a folder you choose"), GUARD("Mention Guard", "Confirm before sending @everyone or @here")
}

class SuperPlugin : AxycordPlugin {
    internal lateinit var scope: PluginScope
    private val blur = NsfwBlur()
    internal val fonts = FontChanger(this)
    internal val voice = VoiceAudio(this)
    private val voiceSounds = VoiceChannelSounds()
    private val autoStatus = AutoSwitchStatus()
    private val staffViews = java.util.WeakHashMap<android.widget.TextView, Unit>()
    internal val guard = MentionGuard(this)
    private val messages = Messages()
    internal val badges = ChatBadges(this)
    private val panels = Panels(this)
    private var decorator: PluginRegistration? = null
    private var counts: PluginRegistration? = null
    private val enabled = mutableSetOf<Feature>()

    override val settingsPage = PluginSettingsPage { context, _ -> settingsView(context) }

    override fun start(scope: PluginScope): Completable = Completable.fromAction {
        this.scope = scope
        scope.runOnMainThread {
            panels.start(scope, it)
            for (feature in Feature.entries) {
                if (scope.settings.getBoolean(feature.name)) change(feature, true)
            }
        }
    }

    internal fun active(feature: Feature) = feature in enabled

    internal fun change(feature: Feature, on: Boolean): Boolean {
        if (on == active(feature)) return true
        if (feature == Feature.RPC) {
            try {
                if (!on) scope.activities.clearActivity()
                else if (readRpc().optString("name").isNotBlank()) scope.activities.setActivity(readRpc().activity())
            } catch (e: IllegalArgumentException) {
                Toast.makeText(scope.applicationContext, e.message, Toast.LENGTH_LONG).show()
                scope.settings.putBoolean(feature.name, false)
                return false
            }
        }
        if (on) enabled.add(feature) else enabled.remove(feature)
        if (feature == Feature.MEMBERS) {
            counts?.unregister()
            counts = if (on) scope.ui.registerContextMenuItem(
                pluginContextMenuItem("member_count", "Member Count", PluginContextMenuSurface.GUILD, onClick = { target ->
                    target.guildId?.let { showServer(scope, it, true) }
                })
            ) else null
        }
        refresh(feature)
        if (scope.settings.getBoolean(feature.name) != on) scope.settings.putBoolean(feature.name, on)
        return true
    }

    internal fun refresh(feature: Feature) {
        val settings = scope.settings
        if (feature == Feature.VOICE_SOUNDS) {
            if (active(feature)) voiceSounds.start(scope) else voiceSounds.close()
        }
        if (feature == Feature.AUTO_STATUS) {
            if (active(feature)) autoStatus.start(scope) else autoStatus.close()
        }
        if (feature == Feature.STAFF_TAG || feature == Feature.NSFW_TAG) {
            if (!active(Feature.STAFF_TAG)) clearStaffViews()
            panels.redraw()
        }
        if (feature == Feature.FONTS) fonts.configure(active(feature))
        if (feature == Feature.INFO || feature == Feature.VOICE_AUDIO || feature == Feature.GUARD) panels.updateSheets()
        if (feature == Feature.GUARD && !active(feature)) guard.close()
        if (feature == Feature.MEMBERS || feature == Feature.LIST || feature == Feature.CROWN) {
            panels.configure(scope, active(Feature.MEMBERS), active(Feature.LIST),
                active(Feature.CROWN) && settings.getBoolean("memberCrown", true))
        }
        if (feature == Feature.BADGES) {
            badges.configure(active(feature))
            panels.redraw()
        }
        if (feature == Feature.CROWN || feature == Feature.MENTIONS || feature == Feature.BLUR || feature == Feature.FONTS || feature == Feature.BADGES || feature == Feature.STAFF_TAG) {
            if (!active(Feature.BLUR)) blur.clear()
            messages.crown = active(Feature.CROWN) && settings.getBoolean("chatCrown", true)
            messages.avatars = active(Feature.MENTIONS)
            messages.roles = settings.getBoolean("roleIcons", true)
            if (!messages.avatars) messages.clear()
            if (messages.crown || messages.avatars || active(Feature.BLUR) || active(Feature.FONTS) || active(Feature.BADGES) || active(Feature.STAFF_TAG)) {
                if (decorator == null) decorator = scope.ui.registerMessageDecorator(
                    pluginMessageDecorator("superplugin", { views, message ->
                        messages.decorate(views, message)
                        views.author?.let { author ->
                            val tag = if (active(Feature.STAFF_TAG)) {
                                val guild = message.guildId ?: StoreStream.getChannels().getChannel(message.channelId)?.guildId
                                message.authorId?.let { user -> guild?.takeIf { it > 0L }?.let { guildStaffLabel(it, user) } }
                            } else null
                            author.applyFeatureTag(tag)
                            if (tag == null) staffViews.remove(author) else staffViews[author] = Unit
                        }
                        badges.bindChat(views.author, message.authorId)
                        if (active(Feature.BLUR)) blur.bind(views.root, message)
                        if (active(Feature.FONTS)) fonts.bindAuthor(views.author, message)
                    })
                )
            } else {
                decorator?.unregister()
                decorator = null
            }
            scope.ui.refreshMessages()
        }
    }

    private fun clearStaffViews() {
        staffViews.keys.toList().forEach { it.applyFeatureTag(null) }
        staffViews.clear()
    }

    internal fun redraw() = panels.redraw()

    override fun stop(): Completable = Completable.fromAction {
        // Axycord removes registered contributions and activities when it closes the scope.
        Handler(Looper.getMainLooper()).post {
            blur.clear()
            badges.close()
            voiceSounds.close()
            autoStatus.close()
            clearStaffViews()
            voice.close()
            guard.close()
            panels.close()
            fonts.configure(false)
            messages.clear()
            decorator = null
            enabled.clear()
        }
    }
}
