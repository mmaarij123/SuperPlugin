package mmaarij123.axycord.superplugin

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.TextView
import com.discord.R
import androidx.core.content.FileProvider
import com.discord.plugins.PluginIndex
import mmaarij.axycord.plugins.api.PLUGIN_API_LEVEL


internal const val PACKAGE_ID = "mmaarij123.axycord.superplugin"

internal fun latest(entries: List<PluginIndex.Entry>) = entries.filter {
    it.id == PACKAGE_ID && it.packageName == PACKAGE_ID && it.pluginApiMinimum <= PLUGIN_API_LEVEL
}.maxByOrNull { it.versionCode }

internal fun SuperPlugin.updateButton(context: Context): TextView {
    fun TextView.busy(label: String) {
        text = label
        isEnabled = false
    }
    fun TextView.ready(label: String) {
        text = label
        isEnabled = true
    }
    fun install(button: TextView, entry: PluginIndex.Entry) {
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            }
            button.ready("Allow installs, then check again")
            return
        }
        button.busy("Verifying update…")
        updateJob = PluginIndex.download(context.applicationContext, entry).subscribe({ file ->
            button.post {
                button.ready("Check for updates")
                if (button.isAttachedToWindow) runCatching {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    context.startActivity(Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }.onFailure { button.ready("Installer unavailable · Retry") }
            }
        }, { button.post { button.ready("Update failed · Retry") } })
    }

    return context.action("Check for updates", R.drawable.ic_refresh_white_a60_24dp) { button ->
        button.busy("Checking catalog…")
        updateJob?.unsubscribe()
        updateJob = PluginIndex.fetch().subscribe({ entries ->
            button.post {
                if (!button.isAttachedToWindow) return@post
                val entry = latest(entries)
                when {
                    entry == null -> button.ready("No compatible listing · Retry")
                    entry.versionCode <= scope.manifest.versionCode -> button.ready("Up to date · Check again")
                    PluginIndex.hasForeignSigner(context, entry) -> button.ready("Signing key mismatch · Blocked")
                    else -> {
                        button.ready("Check for updates")
                        scope.dialogs.confirm("SuperPlugin ${entry.versionName}",
                            "Download the verified APK and open Android’s installer?", "Download") {
                            install(button, entry)
                        }
                    }
                }
            }
        }, { button.post { button.ready("Catalog unavailable · Retry") } })
    }
}
