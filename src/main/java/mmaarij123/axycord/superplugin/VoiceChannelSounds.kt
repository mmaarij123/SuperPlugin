package mmaarij123.axycord.superplugin

import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.discord.api.channel.shouldPlayJoinLeaveSounds
import com.discord.rtcconnection.RtcConnection
import com.discord.stores.StoreStream
import com.discord.utilities.media.AppSound
import com.discord.utilities.media.AppSoundManager
import mmaarij.axycord.plugins.api.PluginScope
import rx.Observable
import rx.Subscription

internal enum class VoiceCue(val asset: String) {
    JOIN("vc_join"), LEAVE("vc_leave")
}

/** A null peers set means RTC is still connecting or resyncing, not that everyone left. */
internal data class VoiceSoundFrame(val channel: Long, val peers: Set<Long>?)

internal fun voiceCues(previous: VoiceSoundFrame?, current: VoiceSoundFrame): List<VoiceCue> {
    if (previous == null) return emptyList()
    if (previous.channel != current.channel) return buildList {
        if (previous.channel > 0L) add(VoiceCue.LEAVE)
        if (current.channel > 0L) add(VoiceCue.JOIN)
    }
    val oldPeers = previous.peers ?: return emptyList()
    val peers = current.peers ?: return emptyList()
    return buildList {
        if (oldPeers.any { it !in peers }) add(VoiceCue.LEAVE)
        if (peers.any { it !in oldPeers }) add(VoiceCue.JOIN)
    }
}

internal class VoiceChannelSounds {
    private val main = Handler(Looper.getMainLooper())
    private var subscription: Subscription? = null
    private var pool: SoundPool? = null
    private val loaded = mutableMapOf<VoiceCue, Int>()
    private val ready = mutableSetOf<Int>()
    private val lastCue = mutableMapOf<VoiceCue, Long>()
    private var frame: VoiceSoundFrame? = null
    private var viewer = 0L
    private var generation = 0

    fun start(scope: PluginScope) {
        if (pool != null) return
        val context = scope.resources.context ?: return
        val audio = SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build())
            .build()
        pool = audio
        audio.setOnLoadCompleteListener { owner, id, status ->
            if (pool === owner && status == 0) ready.add(id)
        }
        VoiceCue.entries.forEach { cue ->
            val id = context.resources.getIdentifier(cue.asset, "raw", context.packageName)
            if (id != 0) {
                runCatching { context.resources.openRawResourceFd(id).use { audio.load(it, 1) } }
                    .onSuccess { loaded[cue] = it }
                    .onFailure { Log.w("SuperPlugin", "Could not load voice sound", it) }
            }
        }

        val current = generation
        val channels = StoreStream.getVoiceChannelSelected().observeSelectedChannel()
            .map { it?.takeIf { channel -> channel.shouldPlayJoinLeaveSounds() }?.id ?: 0L }
            .distinctUntilChanged()
        val connection = StoreStream.getRtcConnection().getConnectionState()
        subscription = StoreStream.getUsers().observeMeId().distinctUntilChanged().switchMap { account ->
            if (account <= 0L) Observable.just(account to VoiceSoundFrame(0L, null))
            else channels.switchMap { channel ->
                val waiting = VoiceSoundFrame(channel, null)
                if (channel == 0L) Observable.just(account to waiting)
                else Observable.combineLatest(
                    connection,
                    StoreStream.getVoiceParticipants().get(channel),
                ) { rtc, users ->
                    val peers = if (rtc.state == RtcConnection.State.RtcConnected &&
                        rtc.metadata?.channelId == channel) {
                        users.values.filter { it.isConnected && it.user.id != account }.map { it.user.id }.toSet()
                    } else null
                    account to VoiceSoundFrame(channel, peers)
                }.startWith(account to waiting)
            }
        }.distinctUntilChanged().subscribe({ (account, state) ->
            main.post {
                if (current == generation) {
                    if (viewer != account) {
                        viewer = account
                        frame = null
                    }
                    val cues = voiceCues(frame, state)
                    frame = state
                    if (account > 0L) cues.forEach { enqueue(it, current, account) }
                }
            }
        }, { Log.w("SuperPlugin", "Voice channel sounds unavailable", it) })
    }

    private fun enqueue(cue: VoiceCue, generation: Int, account: Long) {
        // The stock clips match the references. Give native playback first chance to avoid echoes.
        main.postDelayed({
            if (this.generation != generation || viewer != account) return@postDelayed
            val sample = loaded[cue]?.takeIf { it in ready } ?: return@postDelayed
            val sound = if (cue == VoiceCue.JOIN) AppSound.SOUND_USER_JOINED else AppSound.SOUND_USER_LEFT
            if (runCatching { AppSoundManager.Provider.get().isPlaying(sound) }.getOrDefault(false)) return@postDelayed

            val now = SystemClock.elapsedRealtime()
            if (lastCue[cue]?.let { now - it < 300L } == true) return@postDelayed
            lastCue[cue] = now
            pool?.play(sample, 1f, 1f, 1, 0, 1f)
        }, 120L)
    }

    fun close() {
        generation++
        subscription?.unsubscribe()
        subscription = null
        main.removeCallbacksAndMessages(null)
        pool?.release()
        pool = null
        loaded.clear()
        ready.clear()
        lastCue.clear()
        frame = null
        viewer = 0L
    }
}
