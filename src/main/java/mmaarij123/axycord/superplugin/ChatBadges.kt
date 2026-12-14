package mmaarij123.axycord.superplugin

import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.os.Handler
import android.os.Looper
import android.net.Uri
import android.util.LruCache
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.discord.R
import com.discord.api.channel.getDMRecipient
import com.discord.stores.StoreStream
import com.discord.utilities.images.MGImagesBitmap
import com.discord.widgets.channels.list.WidgetChannelsListAdapter
import com.discord.widgets.channels.list.items.ChannelListItemPrivate
import com.discord.widgets.channels.memberlist.adapter.ChannelMembersListViewHolderMember
import com.discord.widgets.user.Badge
import rx.Observable
import rx.Subscription
import rx.schedulers.Schedulers
import rx.subscriptions.CompositeSubscription
import java.util.WeakHashMap

private enum class BadgeSurface(val key: String) {
    CHAT("badgeChat"), MEMBERS("badgeMemberList"), DMS("badgeDmList")
}

internal class ChatBadges(private val plugin: SuperPlugin) {
    private data class Target(val userId: Long, val surface: BadgeSurface)
    private data class Decoration(val target: Target, val icons: List<Any>, val strip: Drawable)
    private val main = Handler(Looper.getMainLooper())
    private val chat = WeakHashMap<TextView, Target>()
    private val decorated = WeakHashMap<TextView, Decoration>()
    private val images = LruCache<String, android.graphics.Bitmap>(64)
    private val imageRequests = CompositeSubscription()
    private val pendingImages = mutableSetOf<String>()
    private val failedImages = LruCache<String, Boolean>(64)
    private val visibleRect = android.graphics.Rect()
    private val attempted = LruCache<Long, Long>(128)
    private var profileSubscription: Subscription? = null
    private var running = false
    private var generation = 0
    private var lastRequest = -2000L
    private var delayedRefresh = false
    private val refresh = Runnable {
        delayedRefresh = false
        if (running) plugin.redraw()
    }

    fun configure(enabled: Boolean) {
        if (enabled == running) return
        if (!enabled) {
            close()
            return
        }
        running = true
        profileSubscription = StoreStream.getUserProfiles().observeUserProfiles().subscribe({
            main.removeCallbacks(refresh)
            main.post(refresh)
        }, { android.util.Log.w("SuperPlugin", "Badge profile updates unavailable", it) })
    }

    fun bindChat(view: TextView?, userId: Long?) {
        if (!running || view == null) return
        if (userId == null || userId <= 0) {
            chat.remove(view)
            clear(view)
        } else {
            val target = Target(userId, BadgeSurface.CHAT)
            if (chat.put(view, target) != target) clear(view)
            if (visible(view, view.rootView)) render(view, target)
        }
    }

    fun update(root: View) {
        if (!running) return
        val current = mutableSetOf<TextView>()
        // Only attached, visible rows are considered; no pass over a server or the whole DM list.
        chat.entries.toList().forEach { (view, target) ->
            if (visible(view, root)) {
                current += view
                render(view, target)
            }
        }
        fun collect(list: RecyclerView?, targetFor: (RecyclerView.ViewHolder) -> Pair<TextView, Target>?) {
            if (list == null || !visible(list, root)) return
            for (i in 0 until list.childCount) {
                val row = list.getChildAt(i)
                if (!visible(row, root)) continue
                val holder = list.getChildViewHolder(row)
                targetFor(holder)?.let { (name, target) ->
                    current += name
                    render(name, target)
                }
            }
        }
        val members = (root.findViewById<android.view.ViewGroup>(R.id.widget_connected_list)
            ?.getChildAt(0) as? RecyclerView)
        collect(members) { holder ->
            if (holder !is ChannelMembersListViewHolderMember || holder.itemId <= 0 ||
                holder.bindingAdapterPosition == RecyclerView.NO_POSITION) return@collect null
            holder.itemView.findViewById<TextView>(R.id.username_text)
                ?.let { it to Target(holder.itemId, BadgeSurface.MEMBERS) }
        }
        val dms = root.findViewById<RecyclerView>(R.id.channels_list)
        val adapter = dms?.adapter as? WidgetChannelsListAdapter
        if (adapter != null) collect(dms) { holder ->
            val pos = holder.bindingAdapterPosition
            if (pos !in 0 until adapter.itemCount) return@collect null
            val channel = (adapter.getItem(pos) as? ChannelListItemPrivate)?.channel ?: return@collect null
            val user = channel.getDMRecipient() ?: return@collect null
            holder.itemView.findViewById<TextView>(R.id.channels_list_item_private_name)
                ?.let { it to Target(user.id, BadgeSurface.DMS) }
        }
        decorated.keys.toList().filterNot { it in current }.forEach(::clear)
    }

    private fun visible(view: View, root: View) =
        view.isAttachedToWindow && view.rootView === root && view.isShown &&
            view.getGlobalVisibleRect(visibleRect)

    private fun render(view: TextView, target: Target) {
        if (!plugin.scope.settings.getBoolean(target.surface.key, true)) {
            clear(view)
            return
        }
        val user = StoreStream.getUsers().getUsers()[target.userId]
        if (user == null || user.isBot) {
            clear(view)
            return
        }
        val profiles = StoreStream.getUserProfiles()
        val profile = profiles.getUserProfile(user.id, null)
        if (profile.user.id <= 0 && view.isAttachedToWindow && view.isShown) maybeFetch(user.id)
        val icons = Badge.getBadgesForUser(user, profile, true, false, view.context)
            .distinctBy { it.badgeId ?: it.iconUrl ?: it.icon }.take(4)
        val old = decorated[view]
        val original = view.compoundDrawablesRelative
        // Some native names have end artwork; leave it intact rather than replacing it.
        if (original[2] != null && original[2] !== old?.strip) {
            clear(view)
            return
        }
        val ready = icons.mapNotNull { badge ->
            val url = badge.iconUrl?.takeIf(::badgeIconUrlAllowed)
            when {
                url != null -> if (images.get(url) != null) url else {
                    loadIcon(url)
                    null
                }
                badge.icon != 0 -> badge.icon
                else -> null
            }
        }
        if (ready.isEmpty()) {
            clear(view)
            return
        }
        if (old?.target == target && old.icons == ready && old.strip === original[2]) return
        val art = ready.mapNotNull { icon ->
            when (icon) {
                is String -> images.get(icon)?.let { BitmapDrawable(view.resources, it) }
                is Int -> view.context.getDrawable(icon)
                else -> null
            }
        }
        val strip = badgeStrip(art, view.dp(13), view.dp(3))
        view.setCompoundDrawablesRelative(original[0], original[1], strip, original[3])
        decorated[view] = Decoration(target, ready, strip)
    }

    private fun maybeFetch(userId: Long) {
        val now = android.os.SystemClock.elapsedRealtime()
        val last = attempted.get(userId)
        if (last != null && now - last < 120_000L) return
        if (now - lastRequest < 1_500L) {
            if (!delayedRefresh) {
                delayedRefresh = true
                main.postDelayed(refresh, 1_500L - (now - lastRequest))
            }
            return
        }
        attempted.put(userId, now)
        lastRequest = now
        StoreStream.getUserProfiles().fetchProfileIfMissing(userId)
    }

    private fun loadIcon(url: String) {
        if (failedImages.get(url) == true || pendingImages.size >= 12 || !pendingImages.add(url)) return
        val currentGeneration = generation
        fun complete(bitmap: android.graphics.Bitmap?) {
            main.post {
                if (generation != currentGeneration) return@post
                pendingImages.remove(url)
                if (bitmap == null) failedImages.put(url, true) else images.put(url, bitmap)
                main.post(refresh)
            }
        }
        val subscription = rx.subscriptions.SerialSubscription()
        imageRequests.add(subscription)
        subscription.set(Observable.defer { MGImagesBitmap.getBitmap(url, true) }
            .subscribeOn(Schedulers.io()).doAfterTerminate { imageRequests.remove(subscription) }
            .subscribe({ complete(it) }, { complete(null) }))
    }

    private fun clear(view: TextView) {
        val old = decorated.remove(view) ?: return
        val drawables = view.compoundDrawablesRelative
        if (drawables[2] === old.strip) {
            view.setCompoundDrawablesRelative(drawables[0], drawables[1], null, drawables[3])
        }
    }

    fun clearViews() {
        decorated.keys.toList().forEach(::clear)
    }

    fun close() {
        running = false
        generation++
        main.removeCallbacks(refresh)
        profileSubscription?.unsubscribe()
        profileSubscription = null
        imageRequests.clear()
        pendingImages.clear()
        failedImages.evictAll()
        delayedRefresh = false
        images.evictAll()
        attempted.evictAll()
        clearViews()
        chat.clear()
    }
}

internal fun badgeIconUrlAllowed(url: String): Boolean = Uri.parse(url).let {
    it.scheme == "https" && it.host in setOf("cdn.discordapp.com", "media.discordapp.net") &&
        it.userInfo == null && (it.port == -1 || it.port == 443)
}

internal fun badgeStrip(art: List<Drawable>, size: Int, gap: Int): LayerDrawable =
    LayerDrawable(art.toTypedArray()).apply {
        for (i in art.indices) {
            setLayerWidth(i, size)
            setLayerHeight(i, size)
            setLayerGravity(i, android.view.Gravity.START)
            setLayerInsetStart(i, gap + i * (size + gap))
        }
        setBounds(0, 0, art.size * (size + gap), size)
    }
