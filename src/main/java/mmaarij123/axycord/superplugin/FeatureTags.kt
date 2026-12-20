package mmaarij123.axycord.superplugin

import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.discord.R
import com.discord.api.permission.Permission
import com.discord.stores.StoreStream
import com.discord.widgets.channels.list.WidgetChannelsListAdapter
import com.discord.widgets.channels.list.items.ChannelListItemStageVoiceChannel
import com.discord.widgets.channels.list.items.ChannelListItemTextChannel
import com.discord.widgets.channels.list.items.ChannelListItemVoiceChannel
import com.discord.widgets.channels.memberlist.adapter.ChannelMembersListViewHolderMember
import java.util.WeakHashMap

private const val STAFF_PERMISSIONS = Permission.MANAGE_GUILD or Permission.MANAGE_CHANNELS or
    Permission.MANAGE_ROLES or Permission.MANAGE_MESSAGES or Permission.MODERATE_MEMBERS or
    Permission.KICK_MEMBERS or Permission.BAN_MEMBERS or Permission.MANAGE_THREADS

internal fun staffLabel(author: Long, owner: Long, permissions: Long): String? = when {
    author <= 0L || owner <= 0L -> null
    author == owner -> "OWNER"
    permissions and Permission.ADMINISTRATOR != 0L -> "ADMIN"
    permissions and STAFF_PERMISSIONS != 0L -> "STAFF"
    else -> null
}

internal fun guildStaffLabel(guildId: Long, user: Long): String? {
    val guilds = StoreStream.getGuilds()
    val owner = guilds.getGuild(guildId)?.ownerId ?: return null
    if (owner == user) return staffLabel(user, owner, 0L)
    val roles = guilds.getRoles()[guildId] ?: return null
    val member = guilds.getMember(guildId, user) ?: return null
    val permissions = member.getRoles().fold(roles[guildId]?.permissions ?: 0L) { mask, role ->
        mask or (roles[role]?.permissions ?: 0L)
    }
    return staffLabel(user, owner, permissions)
}

private class FeatureTag(val label: String, val prefix: Boolean)

internal fun TextView.applyFeatureTag(label: String?, prefix: Boolean = false) {
    val old = text as? Spanned
    val markers = old?.getSpans(0, old.length, FeatureTag::class.java).orEmpty()
    if (markers.size == 1 && markers[0].label == label && markers[0].prefix == prefix) return
    if (markers.isEmpty() && label == null) return
    val result = SpannableStringBuilder(text)
    for (marker in markers.sortedByDescending { result.getSpanStart(it) }) {
        val start = result.getSpanStart(marker)
        val end = result.getSpanEnd(marker)
        if (start >= 0 && end > start) result.delete(start, end)
        result.removeSpan(marker)
    }
    if (label != null && result.isNotEmpty()) {
        val tag = if (prefix) "$label  " else "  $label"
        val start = if (prefix) 0 else result.length
        result.insert(start, tag)
        val end = start + tag.length
        val attr = when {
            prefix -> R.attr.colorTextDanger
            label == "NEW" -> R.attr.colorTextPositive
            else -> R.attr.colorTextNormal
        }
        for (span in listOf(FeatureTag(label, prefix), ForegroundColorSpan(context.color(attr)),
                            RelativeSizeSpan(0.78f), StyleSpan(android.graphics.Typeface.BOLD))) {
            result.setSpan(span, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
    text = result
}

internal class DrawerTags(private val plugin: SuperPlugin) {
    private val previous = WeakHashMap<TextView, Unit>()

    fun update(root: View) {
        if (!plugin.active(Feature.STAFF_TAG) && !plugin.active(Feature.NSFW_TAG)) {
            clear()
            return
        }
        val visible = mutableSetOf<TextView>()
        fun decorate(view: TextView?, tag: String?, prefix: Boolean = false) {
            if (view == null) return
            visible.add(view)
            view.applyFeatureTag(tag, prefix)
            if (tag != null) previous[view] = Unit else previous.remove(view)
        }
        if (plugin.active(Feature.STAFF_TAG)) {
            val list = root.findViewById<ViewGroup>(R.id.widget_connected_list)?.getChildAt(0) as? RecyclerView
            val guild = StoreStream.getChannelsSelected().getSelectedChannel()?.guildId ?: 0L
            if (guild > 0L && list?.isShown == true) for (i in 0 until list.childCount) {
                val row = list.getChildAt(i)
                val holder = list.getChildViewHolder(row) as? ChannelMembersListViewHolderMember ?: continue
                if (holder.bindingAdapterPosition == RecyclerView.NO_POSITION) continue
                decorate(row.findViewById(R.id.username_text), guildStaffLabel(guild, holder.itemId))
            }
        }
        if (plugin.active(Feature.NSFW_TAG)) {
            val list = root.findViewById<RecyclerView>(R.id.channels_list)
            val adapter = list?.adapter as? WidgetChannelsListAdapter
            if (list?.isShown == true && adapter != null) for (i in 0 until list.childCount) {
                val row = list.getChildAt(i)
                val position = list.getChildViewHolder(row).bindingAdapterPosition
                if (position !in 0 until adapter.itemCount) continue
                val item = adapter.getItem(position)
                val (name, restricted) = when (item) {
                    is ChannelListItemTextChannel -> R.id.channels_item_channel_name to item.channel.nsfw
                    is ChannelListItemVoiceChannel -> R.id.channels_item_voice_channel_name to item.isNsfw
                    is ChannelListItemStageVoiceChannel -> R.id.stage_channel_item_voice_channel_name to item.channel.nsfw
                    else -> continue
                }
                decorate(row.findViewById(name), if (restricted) "NSFW" else null, prefix = true)
            }
        }
        for (view in previous.keys.toList()) if (view !in visible) {
            view.applyFeatureTag(null)
            previous.remove(view)
        }
    }

    fun clear() {
        previous.keys.toList().forEach { it.applyFeatureTag(null) }
        previous.clear()
    }
}
