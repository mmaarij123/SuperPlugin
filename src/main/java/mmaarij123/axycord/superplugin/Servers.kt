package mmaarij123.axycord.superplugin

import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.fragment.app.FragmentActivity
import com.discord.R
import com.discord.models.guild.Guild
import com.discord.stores.StoreStream
import com.discord.utilities.icon.IconUtils
import com.discord.widgets.user.usersheet.WidgetUserSheet
import mmaarij.axycord.plugins.api.PluginScope
import java.text.DateFormat
import java.util.Date

internal fun stats(guild: Guild, showOnline: Boolean = true, showVoice: Boolean = true): String {
    val channel = StoreStream.getChannelsSelected().getSelectedChannel()
    val groups = if (channel?.guildId == guild.id)
        StoreStream.getChannelMembers().getChannelMemberList(guild.id, channel.id).groups else emptyList()
    val total = StoreStream.getGuildMemberCounts().getApproximateMemberCount(guild.id)
        .takeIf { it > 0 } ?: guild.memberCount.takeIf { it > 0 }
    val online = if (groups.isNotEmpty()) groups.sumOf { if (it.id == "offline") 0 else it.count }
        else guild.approximatePresenceCount.takeIf { it > 0 }
    val voice = StoreStream.getVoiceStates().get()[guild.id].orEmpty().size
    return listOfNotNull(
        if (showOnline) "${online ?: "–"} online" else null,
        "${total ?: "–"} total",
        if (showVoice) "$voice in voice" else null
    ).joinToString("  ·  ")
}

internal fun showServer(scope: PluginScope, id: Long, brief: Boolean) {
    val guilds = StoreStream.getGuilds()
    val guild = guilds.getGuild(id) ?: return scope.dialogs.alert("Server Info", "Server data is unavailable.")
    if (brief) return scope.dialogs.alert(guild.name, stats(guild,
        scope.settings.getBoolean("online", true), scope.settings.getBoolean("voice", true)))
    val users = StoreStream.getUsers().getUsers()
    val owner = users[guild.ownerId]?.username
    val members = guilds.getMembers()[id].orEmpty()
    val social = StoreStream.getUserRelationships()
    fun names(ids: Collection<Long>) = ids.filter { it in members }.mapNotNull { users[it]?.username }
        .sorted().joinToString(", ") { "@$it" }.ifEmpty { "None in cache" }
    fun date(ms: Long) = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms))
    scope.dialogs.page("Server Info", "") { context ->
        context.column().apply {
            addView(context.serverHeader(
                guild.name,
                guild.description,
                guild.banner?.takeIf(String::isNotBlank)?.let { IconUtils.getBannerForGuild(guild) },
                IconUtils.getForGuild(guild, size = 80),
                stats(guild),
            ) { image, url -> IconUtils.setIcon(image, url) }, -1, -2)

            val info = context.column()
            group("Server details").addView(info)
            info.pad(16, 14)
            fun caption(key: String) = context.label(key, 14, R.attr.colorHeaderSecondary, 1)
                .apply { setPadding(0, dp(13), 0, dp(3)) }
            fun pair(key: String, value: String) {
                info.addView(caption(key))
                info.addView(context.label(value, 16, R.attr.colorTextNormal).apply { setTextIsSelectable(true) })
            }
            pair("Server ID", id.toString())
            info.addView(caption("Owner"))
            info.addView(context.ownerMention(owner, guild.ownerId) {
                val manager = context.fragmentActivity()?.supportFragmentManager
                if (manager != null && !manager.isStateSaved) {
                    WidgetUserSheet.show(manager, guild.ownerId, guildId = id)
                }
            }, -1, -2)
            pair("Created", date((id ushr 22) + 1420070400000L))
            guilds.getGuildsJoinedAt()[id]?.takeIf { it > 0 }?.let { pair("You joined", date(it)) }
            val channels = StoreStream.getChannels().getChannelsForGuild(id).values
            pair("Channels and roles", "${channels.count { it.type != 4 }} channels · ${guilds.getRoles()[id].orEmpty().size} roles")
            pair("Boosts", "Level ${guild.premiumTier} · ${guild.premiumSubscriptionCount} boosts")
            pair("Emoji and stickers", "${guild.emojis.size} emoji · ${guild.stickers.size} stickers")
            pair("Verification", guild.verificationLevel.name.lowercase().replace('_', ' '))
            guild.preferredLocale?.let { pair("Language", it) }
            guild.vanityUrlCode?.let { pair("Vanity invite", "discord.gg/$it") }
            if (scope.settings.getBoolean("contacts", true)) {
                pair("Friends in cache", names(social.getRelationships().filterValues { it == 1 }.keys))
                pair("Blocked in cache", names(social.getRelationships().filterValues { it == 2 }.keys))
                pair("Ignored in cache", names(social.getIgnoredUserIds()))
            }
        }
    }
}

private tailrec fun Context.fragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.fragmentActivity()
    else -> null
}

internal fun Context.ownerMention(username: String?, ownerId: Long, onTap: () -> Unit) =
    label("@" + (username?.takeIf(String::isNotBlank) ?: ownerId), 16, R.attr.colorTextLink, 1).apply {
        minHeight = dp(48)
        gravity = Gravity.CENTER_VERTICAL
        background = RippleDrawable(ColorStateList.valueOf(context.color(R.attr.colorBackgroundModifierSelected)),
            null, GradientDrawable().apply { setColor(-1) })
        setOnClickListener { onTap() }
        isFocusable = true
    }

internal fun Context.serverHeader(
    name: String,
    description: String?,
    bannerUrl: String?,
    iconUrl: String?,
    counts: String,
    load: (ImageView, String) -> Unit,
): LinearLayout = column().apply {
    val hasBanner = !bannerUrl.isNullOrBlank()
    val outerColor = context.color(R.attr.colorBackgroundPrimary)
    val tileColor = context.color(R.attr.colorBackgroundModifierSelected)
    fun tile(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }
    val artwork = FrameLayout(context)
    addView(artwork, -1, -2)
    if (hasBanner) {
        val banner = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = tile(tileColor, 16)
            clipToOutline = true
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        artwork.addView(banner, FrameLayout.LayoutParams(-1, dp(148)))
        load(banner, requireNotNull(bannerUrl))
    }
    val icon = FrameLayout(context).apply {
        background = tile(outerColor, 20)
        clipToOutline = true
        pad(4, 4)
        importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    artwork.addView(icon, FrameLayout.LayoutParams(dp(76), dp(76), Gravity.START or Gravity.TOP).apply {
        topMargin = if (hasBanner) dp(124) else 0
        marginStart = if (hasBanner) dp(12) else 0
    })
    val iconFace = FrameLayout(context).apply {
        background = tile(tileColor, 16)
        clipToOutline = true
    }
    icon.addView(iconFace, -1, -1)
    if (iconUrl.isNullOrBlank()) {
        iconFace.addView(context.label(name.trim().take(1).uppercase(), 23, R.attr.colorHeaderPrimary, 2).apply {
            gravity = Gravity.CENTER
        }, -1, -1)
    } else {
        val image = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        iconFace.addView(image, -1, -1)
        load(image, iconUrl)
    }
    addView(context.label(name, 28, R.attr.colorHeaderPrimary, 2).apply {
        setPadding(0, dp(10), 0, 0)
        ViewCompat.setAccessibilityHeading(this, true)
    }, -1, -2)
    description?.takeIf(String::isNotBlank)?.let {
        addView(context.label(it, 16, R.attr.colorTextNormal).apply { setPadding(0, dp(5), 0, 0) }, -1, -2)
    }
    addView(context.label(counts, 15, R.attr.colorHeaderSecondary, 1).apply {
        setPadding(0, dp(12), 0, dp(5))
    }, -1, -2)
}
