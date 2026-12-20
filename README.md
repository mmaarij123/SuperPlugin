# SuperPlugin 4.4

One installed Android plugin for [Axycord](https://github.com/Axycord/Axycord), maintained by Maarij. Plugin switches default to off. Chat filters use Axycord's existing preferences.

## Install

The Android package and plugin ID are both **mmaarij123.axycord.superplugin**. If you installed the original build before the package change, uninstall that copy first. Android treats the two package names as separate apps.

Open **Axycord Settings → Plugins → Browse Plugins** and search for **SuperPlugin**, or install the [signed APK](https://github.com/mmaarij123/SuperPlugin/releases/download/v4.4/SuperPlugin-4.4.apk) from this repository. Approve the signing certificate in Plugins, enable SuperPlugin and open its settings. It has no launcher icon. Requires Android 6 or newer and Axycord plugin API 3.

Tap the [SuperPlugin icon](assets/superplugin.svg) beside Search in User Settings to open the same settings. Turn a feature on to reveal its gear if it has options. Tap the gear to open just that feature’s options. The settings follow Axycord’s current theme and font. Drawer counters use the current theme without painting over the panel background.

## Settings

Features are grouped into **Profile & Appearance**, **Servers**, **Chat & Media**,
**Voice**, and **Chat Safety**. **No Blocked Messages** and **Hide Ignored Messages** are at
the bottom of the main screen under Chat Safety. They still use the same Axycord
preferences; updating doesn't reset either one. Older hosts without a separate
ignored-message preference only show No Blocked Messages.

## Features

| Switch | How to use it |
| --- | --- |
| Custom RPC | Tap the gear. Tap the activity button to cycle between playing, listening, watching and competing. Enter a name and optionally details, state, elapsed time, two images, tooltips, links and two buttons. Images need an application ID. **Save changes** shares the activity according to your activity privacy settings. Switching RPC off clears it. **Reset to default** clears the saved presence and resets the form. |
| Force Owner Crown | Marks the owner in message headers and shows the member list crown where the host hides it. |
| Staff Tag | Shows **Owner**, **Admin**, or **Staff** beside usernames in server chat and member lists using existing server permissions. |
| Better NSFW Tag | Adds a visible **NSFW** label in the channel list. It does not change age checks or access. |
| Member Count | Open a server’s member drawer or long-press its icon and tap **Member Count**. Online reflects the visible channel’s member groups when available, otherwise the server estimate. A dash means the count is unavailable. |
| Mention Avatars | Adds avatars and role icons inline to matching mentions while keeping the original text and click targets. Unknown users and roles without an image keep their text. |
| Show Badges in Chat | Shows up to four existing Discord profile badges beside names in chat, member lists and one-to-one DMs. Use the gear to choose where they appear. Only visible rows are checked, using the host profile cache and rate-limited lookups for missing profiles. |
| Server Info | Open the server profile sheet and tap **Server Info** just below **Mark As Read** to see the server banner (when set), icon, name, bio and counts above the existing details. Tap the owner's @mention to open their profile. Dates, boosts, verification and cached friends, blocked and ignored users stay below. |
| Server List Indicators | Open the server drawer. Tap **Sidebar** in settings to cycle between both counts, online friends only and servers only. |
| Font Changer | Search for a Google Fonts family under **Main font** or **Code block font**, then tap a result to apply it. Both fields accept any family. Clear the search and use **Restore default** to reset one choice. Turning the feature off restores both defaults and keeps your choices for next time. |
| Blur NSFW | Covers inline media rendered in regular chat message rows, including age-restricted parent channels. Standalone gallery or media viewer screens are not covered. Tap once to reveal, then tap again for the native preview. Android 12+ blurs; earlier supported versions use an opaque cover. Native spoiler rules still apply. |
| No Blocked Messages | Use the inline switches under **Chat Safety** to set the native message filters independently. This hides groups in chat without deleting history or changing relationships. |
| Voice Join & Leave Sounds | Under **Voice**, enable local Discord-style cues when you or someone else joins or leaves your current call. The clips are bundled for offline use. SuperPlugin starts its own cue and leaves the built-in sound alone if playback fails to start. Each listener must enable the feature on their own device; it adds no audio to the call. |
| Auto Switch Status | Use the gear to choose one of **Online**, **Idle**, or **Do Not Disturb** for joining voice, leaving voice, muting your mic, or deafening. It never changes **Offline** or **Invisible**. Status is updated through Axycord's existing account settings. |
| Voice Message Downloader | Open its gear to select a writable folder. Long-press a voice note and tap **Save Audio** just below **Copy Message Link**. It saves the original file without converting it. |
| Mention Guard | Prompts for confirmation before sending a guild message with @everyone or @here. Cancel keeps the draft. Mentions inside code and escaped text are ignored. |

These are native Android implementations of the features referenced in [NOTICE.md](NOTICE.md). Desktop RPC profile switching, streaming and party controls are outside this release. The drawers, server sheet, toolbar and code spans use Axycord internals. The main font applies to native text views, including new chat rows. Chat authors with native display names or styles keep their native font. Password fields, images, custom canvas text and embedded web pages retain their own rendering. Changes to Axycord internals may require an update.

## Updates and privacy

On Axycord 5.3+, go to **Settings → Updates → Check for updates**. Older versions can still use **Browse Plugins** or install the signed APK. The plugin no longer has a separate updater. For a newer compatible version from the same signer, confirm the download and then approve the Android installer. Axycord verifies the APK size, SHA-256, package and certificate. If Android requests install access for Axycord, grant it and check again. Restart Axycord after installing an update.

The APK requests no additional Android permissions. Enabled plugins run in Axycord’s process. Settings stay in the host’s plugin preferences. RPC shares the fields you save with Discord. Images load through the host image pipeline. Server and friend details use local host stores. Font Changer loads Google's font directory on first search. It filters names locally and requests the selected family from the [Google Fonts CSS API](https://developers.google.com/fonts/docs/getting_started) and fonts.gstatic.com. Saved fonts load from local storage on restart. There is no separate telemetry or backend.

## Build

Use JDK 21, Android SDK platform 37.0, build-tools 36.0.0 and the included Gradle wrapper.

~~~sh
./gradlew testDebugUnitTest lintDebug assembleDebug
~~~

On Windows use gradlew.bat. Tests exercise the settings view with an Android test layout standing in for the host switch XML, category order, inline filter toggles, gear visibility, toolbar placement, Server Info header fallbacks and owner taps, server row order, font search and restoration, drawer cleanup, presence validation, mention parsing, native badge selection, voice membership transitions, cue deduplication and removal of the standalone updater. A live account and device are needed to validate badge rendering in live chats and drawers, voice cue timing, remote presence and the Android installer end to end.

For a signed release, configure the ignored keystore.properties using the example, then run **assembleRelease**. Updates must use the original signing key and a higher versionCode. Publish the APK under a versioned tag and update its pinned metadata in [third-party.json](https://github.com/Axycord/Axycord-Plugins/blob/main/third-party.json). The catalog workflow verifies the release before publication.

Original SuperPlugin code is licensed under AGPL-3.0-only. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md) for provenance and separate terms.
