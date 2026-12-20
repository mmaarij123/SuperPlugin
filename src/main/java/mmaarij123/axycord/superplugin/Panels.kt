package mmaarij123.axycord.superplugin

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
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

internal class Panels(private val plugin: SuperPlugin) : Application.ActivityLifecycleCallbacks, ViewTreeObserver.OnGlobalLayoutListener {
    private val host = HostUi(plugin)
    private val tags = DrawerTags(plugin)
    private val updateTags = ViewTreeObserver.OnPreDrawListener {
        root?.let(tags::update)
        true
    }
    private var manager: FragmentManager? = null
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
    private val badgeScroll = ViewTreeObserver.OnScrollChangedListener { root?.let(plugin.badges::update) }
    private val scroll = object : RecyclerView.OnScrollListener() {
        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) = markOwner()
    }

    fun start(scope: PluginScope, context: android.content.Context) {
        app = scope.applicationContext as Application
        app?.registerActivityLifecycleCallbacks(this)
        if (context is Activity) onActivityResumed(context)
    }

    fun updateSheets() = host.refresh()

    fun redraw() {
        onGlobalLayout()
        updateSheets()
    }

    fun configure(scope: PluginScope, members: Boolean, servers: Boolean, crown: Boolean) {
        resetPanels()
        this.members = members
        this.servers = servers
        this.crown = crown
        if (servers) {
            val mode = Indicators.entries.getOrNull(scope.settings.getString("mode").toIntOrNull() ?: 0) ?: Indicators.BOTH
            val friends = StoreStream.getUserRelationships().observeForType(1)
            val presence = StoreStream.getPresences().observeAllPresences()
            val guilds = StoreStream.getGuilds().observeGuildIds()
            watch(Observable.combineLatest(friends, presence, guilds) { ids, statuses, servers ->
                val count = ids.keys.count { online(statuses[it]?.status) }
                listOfNotNull(
                    if (mode != Indicators.SERVERS) "$count online friends" else null,
                    if (mode != Indicators.FRIENDS) "${servers.size} servers" else null
                ).joinToString("\n")
            }) { serverText = it }
        }
        if (members || crown) {
            val online = scope.settings.getBoolean("online", true)
            val voice = scope.settings.getBoolean("voice", true)
            watch(StoreStream.getChannelsSelected().observeSelectedChannel().switchMap { channel ->
                val guildId = channel?.guildId ?: 0L
                if (guildId == 0L || channel == null) Observable.just(0L to "")
                else Observable.combineLatest(
                    StoreStream.getGuilds().observeGuild(guildId),
                    StoreStream.getGuildMemberCounts().observeApproximateMemberCount(guildId),
                    StoreStream.getChannelMembers().observeChannelMemberList(guildId, channel.id),
                    StoreStream.getVoiceStates().observe(guildId)
                ) { guild, _, _, _ ->
                    (guild?.ownerId ?: 0L) to if (members && guild != null) stats(guild, online, voice) else ""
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
        manager = (activity as? FragmentActivity)?.supportFragmentManager
        manager?.let(host::attach)
        decor.viewTreeObserver.addOnGlobalLayoutListener(this)
        decor.viewTreeObserver.addOnPreDrawListener(updateTags)
        decor.viewTreeObserver.addOnScrollChangedListener(badgeScroll)
        onGlobalLayout()
    }

    // The drawers are inflated lazily, sometimes long after the activity resumes.
    override fun onGlobalLayout() {
        val decor = root ?: return
        host.toolbar(decor)
        tags.update(decor)
        plugin.fonts.applyTo(decor)
        plugin.badges.update(decor)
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
        if (old?.list === list && old?.title == title) {
            plugin.fonts.applyTo(old.label)
            return old
        }
        old?.remove()
        return if (list != null && title.isNotEmpty()) Strip(list, title).also { plugin.fonts.applyTo(it.label) } else null
    }

    internal class Strip(val list: RecyclerView, val title: String) {
        val label = list.context.label(title, 12, R.attr.colorHeaderSecondary, 1).apply {
            gravity = if (list.id == R.id.guild_list) Gravity.CENTER else Gravity.START or Gravity.CENTER_VERTICAL
            if (list.id == R.id.guild_list) {
                val counts = android.text.SpannableStringBuilder()
                for (line in title.lines()) {
                    if (counts.isNotEmpty()) counts.append("\n")
                    val id = if (line.endsWith("servers")) R.drawable.ic_channels_24dp else R.drawable.ic_members_24dp
                    val icon = context.getDrawable(id)?.mutate() ?: continue
                    icon.setTint(currentTextColor)
                    icon.setBounds(0, 0, dp(14), dp(14))
                    counts.append(" ", android.text.style.ImageSpan(icon), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    counts.append("  ").append(line.substringBefore(" "))
                }
                text = counts
                setLineSpacing(dp(3).toFloat(), 1f)
            }
            if (list.id == R.id.guild_list) pad(2, 5) else pad(16, 8)
        }
        private val top = list.paddingTop
        private val clipped = list.clipToPadding
        private val description = list.contentDescription
        private val layout = View.OnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if (r - l != oldR - oldL) fit()
        }
        init {
            list.clipToPadding = true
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
            list.clipToPadding = clipped
            list.contentDescription = description
            list.setPadding(list.paddingLeft, top, list.paddingRight, list.paddingBottom)
        }
    }

    private fun detach() {
        root?.viewTreeObserver?.takeIf { it.isAlive }?.let {
            it.removeOnGlobalLayoutListener(this)
            it.removeOnPreDrawListener(updateTags)
            it.removeOnScrollChangedListener(badgeScroll)
        }
        plugin.badges.clearViews()
        tags.clear()
        root = null
        host.detach(manager)
        manager = null
        removeStrips()
    }

    private fun removeStrips() {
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
        detach()
        resetPanels()
    }

    private fun resetPanels() {
        generation++
        subscriptions.clear()
        removeStrips()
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
