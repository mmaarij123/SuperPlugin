package mmaarij123.axycord.superplugin

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.discord.api.presence.ClientStatus
import com.discord.rtcconnection.RtcConnection
import com.discord.stores.StoreStream
import com.discord.stores.UserSettings
import mmaarij.axycord.plugins.api.PluginScope
import rx.Observable
import rx.Subscription
import java.util.concurrent.TimeUnit

internal enum class VoicePresence(val key: String, val title: String, val default: ClientStatus) {
    CONNECTED("voiceStatusConnected", "In voice", ClientStatus.ONLINE),
    MUTED("voiceStatusMuted", "Microphone muted", ClientStatus.IDLE),
    DEAFENED("voiceStatusDeafened", "Deafened", ClientStatus.DND),
    DISCONNECTED("voiceStatusDisconnected", "Left voice", ClientStatus.ONLINE)
}

internal val automaticStatuses = listOf(ClientStatus.ONLINE, ClientStatus.IDLE, ClientStatus.DND)

internal fun voicePresence(connected: Boolean, muted: Boolean, deafened: Boolean) = when {
    !connected -> VoicePresence.DISCONNECTED
    deafened -> VoicePresence.DEAFENED
    muted -> VoicePresence.MUTED
    else -> VoicePresence.CONNECTED
}

internal data class VoiceStatusFrame(val account: Long, val presence: VoicePresence)

internal fun automaticStatus(
    event: VoiceStatusFrame,
    live: VoiceStatusFrame?,
    current: ClientStatus?,
    target: ClientStatus,
): ClientStatus? = target.takeIf {
    live == event && event.account > 0L && current in automaticStatuses &&
        target in automaticStatuses && target != current
}

internal fun VoicePresence.target(scope: PluginScope): ClientStatus {
    val saved = scope.settings.getString(key, default.name)
    return automaticStatuses.firstOrNull { it.name == saved } ?: default
}

internal val ClientStatus.statusLabel: String get() = when (this) {
    ClientStatus.ONLINE -> "Online"
    ClientStatus.IDLE -> "Idle"
    ClientStatus.DND -> "Do Not Disturb"
    else -> name
}

internal class AutoSwitchStatus {
    private val main = Handler(Looper.getMainLooper())
    private var subscription: Subscription? = null
    @Volatile private var live: VoiceStatusFrame? = null
    @Volatile private var allowed = false
    private var generation = 0

    fun start(scope: PluginScope) {
        if (subscription != null) return
        val instance = generation
        val media = StoreStream.getMediaSettings()
        val states = Observable.combineLatest(
            StoreStream.getRtcConnection().getConnectionState(),
            media.isSelfMuted(), media.isSelfDeafened(),
        ) { rtc, mute, deaf -> voicePresence(rtc.state == RtcConnection.State.RtcConnected, mute, deaf) }
        subscription = Observable.combineLatest(
            StoreStream.getUsers().observeMeId().distinctUntilChanged(),
            StoreStream.getGatewayConnection().getConnected(),
            UserSettings.status.observe().map { it in automaticStatuses }.distinctUntilChanged(),
        ) { account, connected, visible -> account.takeIf { connected && visible && it > 0L } ?: 0L }
            .distinctUntilChanged()
            .switchMap { account ->
                allowed = account > 0L
                live = null
                if (!allowed) Observable.empty<VoiceStatusFrame>() else states
                    .distinctUntilChanged()
                    .doOnNext { live = VoiceStatusFrame(account, it) }
                    .debounce(1500, TimeUnit.MILLISECONDS)
                    .distinctUntilChanged()
                    .scan(Pair<VoicePresence?, VoicePresence?>(null, null)) { prior, next -> prior.second to next }
                    .filter { (prior, next) -> next != null && (prior != null || next != VoicePresence.DISCONNECTED) }
                    .map { VoiceStatusFrame(account, requireNotNull(it.second)) }
            }
            .subscribe({ event ->
                main.post {
                    if (generation != instance || !allowed || live != event) return@post
                    val current = UserSettings.status.get()
                    automaticStatus(event, live, current, event.presence.target(scope))?.let(UserSettings.status::set)
                }
            }, { Log.w("SuperPlugin", "Voice status automation unavailable", it) })
    }

    fun close() {
        generation++
        allowed = false
        live = null
        subscription?.unsubscribe()
        subscription = null
        main.removeCallbacksAndMessages(null)
    }
}
