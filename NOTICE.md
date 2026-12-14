# Source provenance

This template is adapted from https://github.com/microcord/plugin-template at
commit `13af5561efa57aefc773ba8bee429bd901328028`.

The imported snapshot contains no standalone LICENSE file. This repository does
not assign a new license to that inherited template code. Gradle wrapper files
retain their original Apache-2.0 copyright and license headers.

Axycord-specific adaptation is maintained by Maarij. The separately distributed
Axycord host and SDK retain AGPL-3.0-only; their source and license are available at
https://github.com/Axycord/Axycord.

## SuperPlugin

Original Kotlin implementation by Maarij for Axycord, distributed under AGPL-3.0-only.
Based on the Axycord Plugin Template at fbe702c. The template notices above remain in effect.

Feature references from the Vencord project by Vendicated and contributors (GPL-3.0):
[CustomRPC](https://github.com/Vendicated/Vencord/tree/main/src/plugins/customRPC),
[ForceOwnerCrown](https://github.com/Vendicated/Vencord/tree/main/src/plugins/forceOwnerCrown),
[MemberCount](https://github.com/Vendicated/Vencord/tree/main/src/plugins/memberCount),
[MentionAvatars](https://github.com/Vendicated/Vencord/tree/main/src/plugins/mentionAvatars),
[ServerInfo](https://github.com/Vendicated/Vencord/tree/main/src/plugins/serverInfo) and
[ServerListIndicators](https://github.com/Vendicated/Vencord/tree/main/src/plugins/serverListIndicators),
[BlurNSFW](https://github.com/Vendicated/Vencord/tree/main/src/plugins/blurNsfw), and
[NoBlockedMessages](https://github.com/Vendicated/Vencord/tree/main/src/plugins/noBlockedMessages).
No Vencord TypeScript, CSS, artwork or desktop runtime is bundled.

[ShowBadgesInChat](https://github.com/mwittrien/BetterDiscordAddons/blob/5c5f63ffe8b5d395b037d68126a49c5c4ecd3cf7/Plugins/ShowBadgesInChat/ShowBadgesInChat.plugin.js) by DevilBro was a feature reference. No BetterDiscord code, styles, or assets are bundled.


## Voice sounds

The bundled short Discord join and leave clips were sourced from the
[user-provided join reference](https://www.youtube.com/watch?v=W8svHrWMC1c) and
[user-provided leave reference](https://www.youtube.com/watch?v=AY7LPwk3lE4).
Leading and trailing silence was trimmed. The sound assets are not original
SuperPlugin code and are not covered by its Kotlin source license.
