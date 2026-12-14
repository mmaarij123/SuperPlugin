package mmaarij123.axycord.superplugin

import com.discord.models.guild.Guild
import com.discord.stores.StoreStream
import mmaarij.axycord.plugins.api.PluginScope
import java.text.DateFormat
import java.util.Date

internal fun stats(guild: Guild): String {
    val channel = StoreStream.getChannelsSelected().getSelectedChannel()
    val groups = if (channel?.guildId == guild.id)
        StoreStream.getChannelMembers().getChannelMemberList(guild.id, channel.id).groups else emptyList()
    val total = StoreStream.getGuildMemberCounts().getApproximateMemberCount(guild.id)
        .takeIf { it > 0 } ?: guild.memberCount.takeIf { it > 0 }
    val online = if (groups.isNotEmpty()) groups.sumOf { if (it.id == "offline") 0 else it.count }
        else guild.approximatePresenceCount.takeIf { it > 0 }
    val voice = StoreStream.getVoiceStates().get()[guild.id].orEmpty().size
    return "${online ?: "–"} online  ·  ${total ?: "–"} total  ·  $voice in voice"
}

internal fun showServer(scope: PluginScope, id: Long, brief: Boolean) {
    val guilds = StoreStream.getGuilds()
    val guild = guilds.getGuild(id) ?: return scope.dialogs.alert("Server Info", "Server data is unavailable.")
    if (brief) return scope.dialogs.alert(guild.name, stats(guild))
    val users = StoreStream.getUsers().getUsers()
    val owner = users[guild.ownerId]?.username?.let { "@$it" } ?: guild.ownerId.toString()
    val members = guilds.getMembers()[id].orEmpty()
    val social = StoreStream.getUserRelationships()
    fun names(ids: Collection<Long>) = ids.filter { it in members }.mapNotNull { users[it]?.username }
        .sorted().joinToString(", ") { "@$it" }.ifEmpty { "None in cache" }
    fun date(ms: Long) = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms))
    scope.dialogs.page("Server Info", guild.name) { context ->
        context.column().apply {
            background = rounded(BASE, 18)
            pad(18, 16)
            addView(context.label(guild.name, 23, WHITE, 2))
            guild.description?.let { addView(context.label(it, 14)) }
            addView(context.label(stats(guild), 14, MINT, 1).apply { pad(0, 8) })
            fun pair(key: String, value: String) {
                addView(context.label(key, 13, LILAC, 1).apply { setPadding(0, dp(13), 0, dp(3)) })
                addView(context.label(value, 15, WHITE).apply { setTextIsSelectable(true) })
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
            pair("Friends in cache", names(social.getRelationships().filterValues { it == 1 }.keys))
            pair("Blocked in cache", names(social.getRelationships().filterValues { it == 2 }.keys))
            pair("Ignored in cache", names(social.getIgnoredUserIds()))
        }
    }
}
