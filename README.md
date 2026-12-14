# SuperPlugin 1.0.1

One installed Android plugin for [Axycord](https://github.com/Axycord/Axycord), maintained by Maarij. All six switches start off and remember their settings independently.

## Install

The Android package and plugin ID are both **mmaarij123.axycord.superplugin**. If you installed the original build before the package change, uninstall that copy first. Android treats the two package names as separate apps.

Open **Axycord Settings → Plugins → Browse Plugins** and search for **SuperPlugin**, or install the [signed APK](https://github.com/mmaarij123/SuperPlugin/releases/download/v1.0.1/SuperPlugin-1.0.1.apk) from this repository. Approve the signing certificate in Plugins, enable SuperPlugin and open its settings. It has no launcher icon. Requires Android 6 or newer and Axycord plugin API 3.

The settings use Axycord’s native groups, switch rows, navigation icons and active Discord font. Drawer counters use the current theme without painting over the panel background.

## Features

| Switch | How to use it |
| --- | --- |
| Custom RPC | Tap **Edit presence**. Tap the activity button to cycle between playing, listening, watching and competing. Enter a name and optionally details, state, elapsed time, two images, tooltips, links and two buttons. Images need an application ID. **Save and enable** shares the activity according to your activity privacy settings. Switching RPC off clears it. |
| Force Owner Crown | Marks the owner in message headers and shows the member list crown where the host hides it. |
| Member Count | Open a server’s member drawer or long-press its icon and tap **Member Count**. Online reflects the visible channel’s member groups when available, otherwise the server estimate. A dash means the count is unavailable. |
| Mention Avatars | Adds avatars and role icons inline to matching mentions while keeping the original text and click targets. Unknown users and roles without an image keep their text. |
| Server Info | Long-press a server icon and choose **Server Info** for ownership, dates, counts, boosts, verification and cached friends, blocked and ignored users. |
| Server List Indicators | Open the server drawer. Tap **Sidebar** in settings to cycle between both counts, online friends only and servers only. |

These are native Android implementations of the features referenced in [NOTICE.md](NOTICE.md). Desktop RPC profile switching, streaming and party controls are outside this release. The two drawer integrations rely on Axycord view IDs. Changes to Axycord internals may require an update.

## Updates and privacy

Tap **Check for updates** to query the [Axycord catalog](https://github.com/Axycord/Axycord-Plugins). For a newer compatible version from the same signer, confirm the download and then approve the Android installer. Axycord verifies the APK size, SHA-256, package and certificate. If Android requests install access for Axycord, grant it and check again. Restart Axycord after installing an update.

The APK requests no additional Android permissions. Enabled plugins run in Axycord’s process. Settings stay in the host’s plugin preferences. RPC shares the fields you save with Discord. Images load through the host image pipeline. Server and friend details use local host stores. The update check contacts the catalog CDN and downloads only after confirmation. There is no separate telemetry or backend.

## Build

Use JDK 21, Android SDK platform 37.0, build-tools 36.0.0 and the included Gradle wrapper.

~~~sh
./gradlew testDebugUnitTest lintDebug assembleDebug
~~~

On Windows use gradlew.bat. Tests exercise the settings view with an Android test layout standing in for the host switch XML, drawer cleanup, presence validation, mention parsing and update selection. A live account and device are needed to validate the two drawers, remote presence and the Android installer end to end.

For a signed release, configure the ignored keystore.properties using the example, then run **assembleRelease**. Updates must use the original signing key and a higher versionCode. Publish the APK under a versioned tag and update its pinned metadata in [third-party.json](https://github.com/Axycord/Axycord-Plugins/blob/main/third-party.json). The catalog workflow verifies the release before publication.

Original SuperPlugin code is licensed under AGPL-3.0-only. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md) for provenance and separate terms.
