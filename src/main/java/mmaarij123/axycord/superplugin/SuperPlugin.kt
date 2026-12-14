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

internal enum class Feature(val title: String, val hint: String) {
    RPC("Custom RPC", "Set a rich presence on your profile"),
    CROWN("Force Owner Crown", "Mark the owner in chat and the member list"),
    MEMBERS("Member Count", "See online, total and voice counts"),
    MENTIONS("Mention Avatars", "Show faces and role icons in mentions"),
    INFO("Server Info", "Long-press a server for details"),
    LIST("Server List Indicators", "Track friends and servers in the sidebar")
}

class SuperPlugin : AxycordPlugin {
    internal lateinit var scope: PluginScope
    internal var updateJob: rx.Subscription? = null
    internal fun enableSavedRpc() {
        enabled.add(Feature.RPC)
        scope.settings.putBoolean(Feature.RPC.name, true)
    }

    private val messages = Messages()
    private val panels = Panels()
    private var decorator: PluginRegistration? = null
    private var info: PluginRegistration? = null
    private var counts: PluginRegistration? = null
    private val enabled = mutableSetOf<Feature>()

    override val settingsPage = PluginSettingsPage { context, _ -> settingsView(context) }

    override fun start(scope: PluginScope): Completable = Completable.fromAction {
        this.scope = scope
        scope.runOnMainThread {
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
                if (on) scope.activities.setActivity(readRpc().activity()) else scope.activities.clearActivity()
            } catch (e: IllegalArgumentException) {
                Toast.makeText(scope.applicationContext, e.message, Toast.LENGTH_LONG).show()
                scope.settings.putBoolean(feature.name, false)
                return false
            }
        }
        if (on) enabled.add(feature) else enabled.remove(feature)
        when (feature) {
            Feature.RPC -> Unit
            Feature.INFO -> {
                info?.unregister()
                info = if (on) menu("server_info", "Server Info", false) else null
            }
            Feature.MEMBERS, Feature.LIST, Feature.CROWN, Feature.MENTIONS -> {
                if (feature == Feature.MEMBERS) {
                    counts?.unregister()
                    counts = if (on) menu("member_count", "Member Count", true) else null
                }
                if (feature != Feature.MENTIONS) refreshPanels()
                if (feature == Feature.CROWN || feature == Feature.MENTIONS) {
                    messages.crown = active(Feature.CROWN)
                    messages.avatars = active(Feature.MENTIONS)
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
        }
        if (scope.settings.getBoolean(feature.name) != on) scope.settings.putBoolean(feature.name, on)
        return true
    }

    private fun menu(id: String, title: String, brief: Boolean) = scope.ui.registerContextMenuItem(
        pluginContextMenuItem(id, title, PluginContextMenuSurface.GUILD, onClick = { target ->
            target.guildId?.let { showServer(scope, it, brief) }
        })
    )

    internal fun refreshPanels() {
        panels.configure(scope, active(Feature.MEMBERS), active(Feature.LIST), active(Feature.CROWN))
    }

    override fun stop(): Completable = Completable.fromAction {
        // Axycord removes registered contributions and activities when it closes the scope.
        Handler(Looper.getMainLooper()).post {
            updateJob?.unsubscribe()
            panels.close()
            messages.clear()
            decorator = null
            enabled.clear()
        }
    }
}
