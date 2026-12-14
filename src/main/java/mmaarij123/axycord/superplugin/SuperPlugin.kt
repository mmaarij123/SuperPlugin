package mmaarij123.axycord.superplugin

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import mmaarij.axycord.plugins.api.*
import rx.Completable

class SuperPluginDiscoveryService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}

internal enum class Feature(val title: String, val hint: String? = null) {
    RPC("Custom RPC", "Set a rich presence on your profile"),
    CROWN("Force Owner Crown"),
    MEMBERS("Member Count"),
    MENTIONS("Mention Avatars"),
    INFO("Server Info", "Open server details below Mark As Read"),
    LIST("Server List Indicators", "Show online friends and servers in the sidebar"),
    FONTS("Font Changer", "Choose Google Fonts for the app and code blocks"), VOICE_AUDIO("Voice Message Downloader", "Save voice notes to a folder you choose"), GUARD("Mention Guard", "Confirm before sending @everyone or @here")
}

class SuperPlugin : AxycordPlugin {
    internal lateinit var scope: PluginScope
    internal var updateJob: rx.Subscription? = null
    internal val fonts = FontChanger(this)
    internal val voice = VoiceAudio(this)
    internal val guard = MentionGuard(this)
    private val messages = Messages()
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
        if (feature == Feature.FONTS) fonts.configure(active(feature))
        if (feature == Feature.INFO || feature == Feature.VOICE_AUDIO || feature == Feature.GUARD) panels.updateSheets()
        if (feature == Feature.GUARD && !active(feature)) guard.close()
        if (feature == Feature.MEMBERS || feature == Feature.LIST || feature == Feature.CROWN) {
            panels.configure(scope, active(Feature.MEMBERS), active(Feature.LIST),
                active(Feature.CROWN) && settings.getBoolean("memberCrown", true))
        }
        if (feature == Feature.CROWN || feature == Feature.MENTIONS) {
            messages.crown = active(Feature.CROWN) && settings.getBoolean("chatCrown", true)
            messages.avatars = active(Feature.MENTIONS)
            messages.roles = settings.getBoolean("roleIcons", true)
            if (!messages.avatars) messages.clear()
            if (messages.crown || messages.avatars) {
                if (decorator == null) decorator = scope.ui.registerMessageDecorator(
                    pluginMessageDecorator("superplugin", messages::decorate)
                )
            } else {
                decorator?.unregister()
                decorator = null
            }
            scope.ui.refreshMessages()
        }
    }

    internal fun redraw() = panels.redraw()

    override fun stop(): Completable = Completable.fromAction {
        // Axycord removes registered contributions and activities when it closes the scope.
        Handler(Looper.getMainLooper()).post {
            updateJob?.unsubscribe()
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
