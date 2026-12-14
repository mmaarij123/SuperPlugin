package mmaarij123.axycord.superplugin

import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import mmaarij.axycord.plugins.api.*
import org.json.JSONObject
import java.net.URI

internal fun SuperPlugin.readRpc() = runCatching { JSONObject(scope.settings.getString("presence", "{}")) }
    .getOrDefault(JSONObject())

private fun JSONObject.value(key: String) = optString(key).trim().ifEmpty { null }

internal fun JSONObject.activity(): PluginActivity {
    val title = requireNotNull(value("name")) { "Enter an activity name." }
    require(title.length <= 128) { "Use up to 128 characters for the activity name." }
    fun link(key: String): String? = value(key)?.also { url ->
        val uri = runCatching { URI(url) }.getOrNull()
        require(uri?.scheme == "https" && uri.host != null && uri.userInfo == null) { "Enter a valid HTTPS link." }
    }
    return pluginActivity(title) {
        type = PluginActivityType.valueOf(optString("type", "PLAYING"))
        applicationId = value("app")?.let {
            requireNotNull(it.toLongOrNull()?.takeIf { id -> id > 0 }) { "Enter a numeric application ID." }
        }
        details = value("details")
        state = value("state")
        detailsUrl = link("detailsUrl")
        stateUrl = link("stateUrl")
        largeImage = value("large")
        smallImage = value("small")
        largeText = value("largeText")
        smallText = value("smallText")
        largeUrl = link("largeUrl")
        smallUrl = link("smallUrl")
        for (text in listOfNotNull(details, state, largeText, smallText)) {
            require(text.length in 2..128) { "Use 2–128 characters per line or tooltip." }
        }
        for (image in listOfNotNull(largeImage, smallImage)) {
            require(applicationId != null) { "Images need an application ID." }
            require(image.length <= 300 && ("://" !in image || image.startsWith("https://"))) {
                "Use an asset key or an HTTPS image URL up to 300 characters."
            }
        }
        if (optBoolean("elapsed")) startTimestampMs = System.currentTimeMillis()
        for (index in 1..2) {
            val text = value("button$index")
            val url = link("url$index")
            if (text != null || url != null) {
                require(text != null && url != null && text.length <= 32 && url.length <= 512) {
                    "Button $index needs a label up to 32 characters and an HTTPS link."
                }
                button(text, url)
            }
        }
    }
}

internal fun SuperPlugin.editRpc(saved: () -> Unit) {
    val data = readRpc()
    scope.dialogs.page("Custom RPC", "SuperPlugin") { context ->
        context.column().apply {
            background = rounded(BASE, 18)
            pad(16, 16)
            addView(context.label("Your presence", 22, WHITE, 2))
            addView(context.label("Visible to others when activity sharing is on. Only the name is required.").apply { pad(0, 10) })
            var type = PluginActivityType.entries.firstOrNull { it.name == data.optString("type") } ?: PluginActivityType.PLAYING
            fun typeName() = type.name.lowercase().replaceFirstChar { it.uppercase() }
            addView(context.action("Activity · ${typeName()}") {
                type = PluginActivityType.entries[(type.ordinal + 1) % PluginActivityType.entries.size]
                it.text = "Activity · ${typeName()}"
            })
            val fields = linkedMapOf<String, EditText>()
            fun entry(key: String, title: String, hint: String = "") {
                fields[key] = field(title, data.optString(key), hint)
            }
            entry("name", "Activity name", "Minecraft")
            entry("details", "Details", "Building a city")
            entry("state", "State", "Creative mode")
            val elapsed = context.toggle("Show elapsed time", data.optBoolean("elapsed")).apply {
                text = "Show elapsed time"
                typeface = context.font(1)
                setTextColor(WHITE)
            }
            addView(elapsed)
            entry("app", "Application ID", "Required for images")
            fields.getValue("app").inputType = InputType.TYPE_CLASS_NUMBER
            entry("large", "Large image", "Asset key or HTTPS link")
            entry("small", "Small image", "Asset key or HTTPS link")
            for (i in 1..2) {
                entry("button$i", "Button $i label")
                entry("url$i", "Button $i link", "https://")
            }
            val advanced = context.column().apply { visibility = android.view.View.GONE }
            addView(context.action("Image tooltips and links") {
                advanced.visibility = if (advanced.visibility == 0) android.view.View.GONE else android.view.View.VISIBLE
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
            addView(advanced)
            for ((key, name) in listOf("large" to "Large image", "small" to "Small image", "details" to "Details", "state" to "State")) {
                if (key == "large" || key == "small") fields[key+"Text"] = advanced.field("$name tooltip", data.optString(key+"Text"))
                fields[key+"Url"] = advanced.field("$name link", data.optString(key+"Url"))
            }
            val status = context.label("", 14, MINT, 1).apply {
                accessibilityLiveRegion = android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE
                pad(0, 10)
            }
            addView(status)
            addView(context.action(if (active(Feature.RPC)) "Save changes" else "Save and enable") {
                val next = JSONObject().put("type", type.name).put("elapsed", elapsed.isChecked)
                fields.forEach { (key, input) -> next.put(key, input.text.toString().trim()) }
                try {
                    val activity = next.activity()
                    scope.activities.setActivity(activity)
                    scope.settings.putString("presence", next.toString())
                    enableSavedRpc()
                    saved()
                    status.setTextColor(MINT)
                    status.text = "Presence saved and enabled."
                    it.text = "Save changes"
                } catch (e: IllegalArgumentException) {
                    status.setTextColor(0xffffa9b2.toInt())
                    status.text = e.message
                }
            })
        }
    }
}
