package mmaarij123.axycord.superplugin

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.recyclerview.widget.RecyclerView
import com.discord.R
import com.discord.api.presence.ClientStatus
import com.discord.stores.StoreStream
import mmaarij.axycord.plugins.api.PluginScope
import rx.Observable
import rx.subscriptions.CompositeSubscription

internal enum class Indicators(val label: String) {
    BOTH("Both counts"), FRIENDS("Online friends"), SERVERS("Servers")
}

internal fun online(status: ClientStatus?) =
    status == ClientStatus.ONLINE || status == ClientStatus.IDLE || status == ClientStatus.DND

internal class Panels : Application.ActivityLifecycleCallbacks, ViewTreeObserver.OnGlobalLayoutListener {
    private var app: Application? = null
    private var root: View? = null
    private var members = false
    private var servers = false
    private var crown = false
    private var memberStrip: Strip? = null
    private var serverStrip: Strip? = null
    private val subscriptions = CompositeSubscription()
    private var generation = 0
    private var memberText = ""
    private var serverText = ""
    private var ownerId = 0L
    private var forced: View? = null
    private var memberList: RecyclerView? = null
    private val scroll = object : RecyclerView.OnScrollListener() {
        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) = markOwner()
    }

    fun configure(scope: PluginScope, members: Boolean, servers: Boolean, crown: Boolean) {
        close()
        this.members = members
        this.servers = servers
        this.crown = crown
        if (!members && !servers && !crown) return
        app = scope.applicationContext as Application
        app?.registerActivityLifecycleCallbacks(this)
        scope.runOnMainThread { if (it is Activity && app != null) onActivityResumed(it) }

        if (servers) {
            val mode = Indicators.entries.getOrNull(scope.settings.getString("mode").toIntOrNull() ?: 0) ?: Indicators.BOTH
            val friends = StoreStream.getUserRelationships().observeForType(1)
            val presence = StoreStream.getPresences().observeAllPresences()
            val guilds = StoreStream.getGuilds().observeGuildIds()
            watch(Observable.combineLatest(friends, presence, guilds) { ids, statuses, servers ->
                val count = ids.keys.count { online(statuses[it]?.status) }
                listOfNotNull(
                    if (mode != Indicators.SERVERS) "$count online" else null,
                    if (mode != Indicators.FRIENDS) "${servers.size} servers" else null
                ).joinToString("\n")
            }) { serverText = it }
        }
        if (members || crown) {
            watch(StoreStream.getChannelsSelected().observeSelectedChannel().switchMap { channel ->
                val guildId = channel?.guildId ?: 0L
                if (guildId == 0L || channel == null) Observable.just(0L to "")
                else Observable.combineLatest(
                    StoreStream.getGuilds().observeGuild(guildId),
                    StoreStream.getGuildMemberCounts().observeApproximateMemberCount(guildId),
                    StoreStream.getChannelMembers().observeChannelMemberList(guildId, channel.id),
                    StoreStream.getVoiceStates().observe(guildId)
                ) { guild, _, _, _ ->
                    (guild?.ownerId ?: 0L) to if (members && guild != null) stats(guild) else ""
                }
            }) { (owner, text) ->
                ownerId = owner
                memberText = text
            }
        }
    }

    private fun <T> watch(source: Observable<T>, apply: (T) -> Unit) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val instance = generation
        subscriptions.add(source.distinctUntilChanged().subscribe({ value ->
            main.post {
                if (generation == instance && app != null) {
                    apply(value)
                    onGlobalLayout()
                }
            }
        }, { android.util.Log.w("SuperPlugin", "Panel data unavailable", it) }))
    }

    override fun onActivityResumed(activity: Activity) {
        val decor = activity.window.decorView
        if (root === decor) return
        detach()
        root = decor
        decor.viewTreeObserver.addOnGlobalLayoutListener(this)
        onGlobalLayout()
    }

    // The drawers are inflated lazily, sometimes long after the activity resumes.
    override fun onGlobalLayout() {
        val decor = root ?: return
        if (servers) {
            val list = serverStrip?.list?.takeIf { it.isAttachedToWindow }
                ?: decor.findViewById<View>(R.id.guild_list) as? RecyclerView
            serverStrip = strip(serverStrip, list, serverText)
        }
        if (members || crown) {
            val list = memberList?.takeIf { it.isAttachedToWindow }
                ?: (decor.findViewById<ViewGroup>(R.id.widget_connected_list)?.getChildAt(0) as? RecyclerView)
            if (list !== memberList) {
                memberList?.removeOnScrollListener(scroll)
                memberList = list
                if (crown) list?.addOnScrollListener(scroll)
            }
            if (members) memberStrip = strip(memberStrip, list, memberText)
            if (crown) markOwner()
        }
    }

    private fun markOwner() {
        val icon = memberList?.takeIf { ownerId > 0 }?.findViewHolderForItemId(ownerId)
            ?.itemView?.findViewById<View>(R.id.channel_members_list_item_group_owner_indicator)
        if (forced !== icon) {
            restoreCrown()
        }
        if (icon?.visibility == View.GONE) {
            forced = icon
            icon.visibility = View.VISIBLE
        }
    }

    private fun restoreCrown() {
        forced?.visibility = View.GONE
        forced = null
    }

    private fun strip(old: Strip?, list: RecyclerView?, title: String): Strip? {
        if (old?.list === list && old?.label?.text == title) return old
        old?.remove()
        return if (list != null && title.isNotEmpty()) Strip(list, title) else null
    }

    private class Strip(val list: RecyclerView, title: String) {
        val label = list.context.label(title, if ('\n' in title || list.id == R.id.guild_list) 11 else 12, MINT, 1).apply {
            gravity = Gravity.CENTER
            setBackgroundColor(BASE)
            setPadding(dp(2), dp(6), dp(2), dp(6))
        }
        private val top = list.paddingTop
        private val description = list.contentDescription
        private val layout = View.OnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if (r - l != oldR - oldL) fit()
        }
        init {
            list.overlay.add(label)
            list.contentDescription = title
            list.addOnLayoutChangeListener(layout)
            fit()
        }
        private fun fit() {
            if (list.width <= 0) return
            label.measure(View.MeasureSpec.makeMeasureSpec(list.width, View.MeasureSpec.EXACTLY), 0)
            label.layout(0, top, list.width, top + label.measuredHeight)
            list.setPadding(list.paddingLeft, top + label.measuredHeight, list.paddingRight, list.paddingBottom)
        }
        fun remove() {
            list.removeOnLayoutChangeListener(layout)
            list.overlay.remove(label)
            list.contentDescription = description
            list.setPadding(list.paddingLeft, top, list.paddingRight, list.paddingBottom)
        }
    }

    private fun detach() {
        root?.viewTreeObserver?.takeIf { it.isAlive }?.removeOnGlobalLayoutListener(this)
        root = null
        memberStrip?.remove()
        memberStrip = null
        serverStrip?.remove()
        serverStrip = null
        memberList?.removeOnScrollListener(scroll)
        memberList = null
        restoreCrown()
    }

    fun close() {
        app?.unregisterActivityLifecycleCallbacks(this)
        app = null
        generation++
        subscriptions.clear()
        detach()
        memberText = ""
        serverText = ""
        ownerId = 0L
    }

    override fun onActivityPaused(activity: Activity) { if (root === activity.window.decorView) detach() }
    override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
}
