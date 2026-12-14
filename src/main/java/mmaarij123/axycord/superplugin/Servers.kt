package mmaarij123.axycord.superplugin

import com.discord.R
import com.discord.models.guild.Guild
import com.discord.stores.StoreStream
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
    val owner = users[guild.ownerId]?.username?.let { "@$it" } ?: guild.ownerId.toString()
    val members = guilds.getMembers()[id].orEmpty()
    val social = StoreStream.getUserRelationships()
    fun names(ids: Collection<Long>) = ids.filter { it in members }.mapNotNull { users[it]?.username }
        .sorted().joinToString(", ") { "@$it" }.ifEmpty { "None in cache" }
    fun date(ms: Long) = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms))
    scope.dialogs.page("Server Info", guild.name) { context ->
        context.column().apply {
            val info = context.column()
            group().addView(info)
            info.pad(16, 14)
            info.addView(context.label(guild.name, 20, R.attr.colorHeaderPrimary, 2))
            guild.description?.let { info.addView(context.label(it, 14)) }
            info.addView(context.label(stats(guild), 15, R.attr.colorHeaderSecondary, 1).apply { pad(0, 8) })
            fun pair(key: String, value: String) {
                info.addView(context.label(key, 14, R.attr.colorHeaderSecondary, 1).apply { setPadding(0, dp(13), 0, dp(3)) })
                info.addView(context.label(value, 16, R.attr.colorTextNormal).apply { setTextIsSelectable(true) })
            }
            pair("Server ID", id.toString())
            pair("Owner", owner)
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
