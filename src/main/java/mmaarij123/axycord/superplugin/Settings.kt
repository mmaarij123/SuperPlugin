package mmaarij123.axycord.superplugin

import com.discord.utilities.feature.FeatureFlags
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import com.discord.R
import com.discord.widgets.chat.list.actions.MessageMenuGroup

internal fun View.dp(n: Int) = (n * resources.displayMetrics.density + 0.5f).toInt()
internal fun View.pad(x: Int, y: Int) = setPadding(dp(x), dp(y), dp(x), dp(y))
internal fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

internal fun Context.color(attr: Int): Int {
    val colors = obtainStyledAttributes(intArrayOf(attr))
    return try { colors.getColor(0, 0) } finally { colors.recycle() }
}

internal fun Context.font(weight: Int = 0): Typeface? {
    val (attr, fallback) = when (weight) {
        2 -> R.attr.font_primary_bold to R.font.whitney_bold
        1 -> R.attr.font_primary_semibold to R.font.whitney_semibold
        else -> R.attr.font_primary_normal to R.font.whitney_medium
    }
    val value = TypedValue()
    if (theme.resolveAttribute(attr, value, true) && value.resourceId != 0) {
        runCatching { ResourcesCompat.getFont(this, value.resourceId) }.getOrNull()?.let { return it }
    }
    return runCatching { ResourcesCompat.getFont(this, fallback) }.getOrNull()
}

internal fun Context.label(title: String, size: Int = 15, attr: Int = R.attr.colorHeaderSecondary, weight: Int = 0) =
    TextView(this).apply {
        text = title
        textSize = size.toFloat()
        setTextColor(context.color(attr))
        context.font(weight)?.let { typeface = it }
    }

internal fun LinearLayout.group(title: String? = null): MessageMenuGroup {
    if (title != null) addView(TextView(context, null, 0, R.style.ChannelSettings_Label).apply {
        text = title
        ViewCompat.setAccessibilityHeading(this, true)
        context.font(1)?.let { typeface = it }
        setPadding(0, dp(16), 0, dp(8))
    }, -1, -2)
    return MessageMenuGroup(context).also { addView(it, -1, -2) }
}

internal fun Context.action(title: String, icon: Int = 0, onTap: (TextView) -> Unit) =
    TextView(this, null, 0, R.style.MessageMenu_Row).apply {
        text = title
        gravity = Gravity.CENTER_VERTICAL
        layoutDirection = resources.configuration.layoutDirection
        minHeight = dp(52)
        pad(16, 12)
        isSingleLine = false
        isAllCaps = false
        textSize = 17f
        setTextColor(context.color(R.attr.colorHeaderPrimary))
        context.font()?.let { typeface = it }
        compoundDrawablePadding = dp(16)
        fun glyph(id: Int) = if (id == 0) null else context.getDrawable(id)?.mutate()?.apply {
            setTint(context.color(R.attr.colorInteractiveNormal))
        }
        setCompoundDrawablesRelativeWithIntrinsicBounds(glyph(icon), null, glyph(R.drawable.ic_menu_chevron), null)
        setOnClickListener { onTap(this) }
    }

// Inflate the exact switch row Axycord uses for its built-in plugin settings.
internal fun LinearLayout.toggle(title: String, checked: Boolean, hint: String? = null): CompoundButton {
    val row = LayoutInflater.from(context).inflate(R.layout.widget_settings_plugin_toggle, this, false)
    row.findViewById<TextView>(R.id.setting_label).apply {
        text = title
        context.font()?.let { typeface = it }
    }
    row.findViewById<TextView>(R.id.setting_subtext).apply {
        context.font()?.let { typeface = it }
        text = hint
        visibility = if (hint.isNullOrEmpty()) View.GONE else View.VISIBLE
    }
    addView(row)
    return row.findViewById<CompoundButton>(R.id.setting_button).apply { isChecked = checked }
}

internal fun LinearLayout.field(title: String, value: String, hintText: String = ""): EditText {
    val caption = context.label(title, 14, R.attr.colorHeaderSecondary, 1).apply { setPadding(0, dp(12), 0, dp(5)) }
    addView(caption)
    return EditText(context).apply {
        id = View.generateViewId()
        caption.labelFor = id
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        isSingleLine = true
        context.font()?.let { typeface = it }
        textSize = 16f
        setTextColor(context.color(R.attr.colorTextNormal))
        setHintTextColor(context.color(R.attr.colorTextMuted))
        background = GradientDrawable().apply {
            setColor(context.color(R.attr.colorBackgroundModifierSelected))
            cornerRadius = dp(10).toFloat()
        }
        minHeight = dp(48)
        pad(12, 8)
        hint = hintText
        setText(value)
        this@field.addView(this)
    }
}

internal fun Context.iconButton(label: String, onTap: () -> Unit) =
    ImageButton(this, null, android.R.attr.actionButtonStyle).apply {
        contentDescription = label
        imageTintList = android.content.res.ColorStateList.valueOf(context.color(R.attr.colorInteractiveNormal))
        setOnClickListener { onTap() }
    }

internal data class ChatFilterToggle(val checked: Boolean, val onChecked: (Boolean) -> Unit)

private fun SuperPlugin.chatFilterControls(): Pair<ChatFilterToggle, ChatFilterToggle?> {
    val blocked = ChatFilterToggle(FeatureFlags.hideBlockedMessagesEnabled()) { checked ->
        FeatureFlags.setHideBlockedMessagesEnabled(checked)
        scope.ui.refreshMessages()
    }

    // The distributed API 3 SDK predates the separate ignored-message preference.
    val ignore = FeatureFlags::class.java.methods.firstOrNull {
        it.name == "hideIgnoredMessagesEnabled" && it.parameterCount == 0
    }
    val setIgnore = FeatureFlags::class.java.methods.firstOrNull {
        it.name == "setHideIgnoredMessagesEnabled" &&
            it.parameterTypes.contentEquals(arrayOf(Boolean::class.javaPrimitiveType))
    }
    val ignored = if (ignore != null && setIgnore != null) {
        runCatching { ignore.invoke(FeatureFlags) as Boolean }.getOrNull()?.let { current ->
            ChatFilterToggle(current) { checked ->
                setIgnore.invoke(FeatureFlags, checked)
                scope.ui.refreshMessages()
            }
        }
    } else null
    return blocked to ignored
}

internal fun SuperPlugin.settingsView(
    context: Context,
    inset: Boolean = true,
    filters: Pair<ChatFilterToggle, ChatFilterToggle?> = chatFilterControls(),
) = context.column().apply {
    if (inset) setPadding(dp(16), 0, dp(16), dp(24))

    fun MessageMenuGroup.addFeature(feature: Feature) {
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        addView(row, -1, -2)
        val toggle = row.toggle(feature.title, active(feature), feature.hint)
        row.getChildAt(0).layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        if (feature.isNew) row.findViewById<TextView>(R.id.setting_label)?.applyFeatureTag("NEW")
        val hasOptions = feature !in setOf(Feature.GUARD, Feature.BLUR, Feature.VOICE_SOUNDS, Feature.STAFF_TAG, Feature.NSFW_TAG)
        if (!hasOptions) {
            toggle.setOnCheckedChangeListener { _, checked ->
                if (!change(feature, checked)) toggle.isChecked = active(feature)
            }
            return
        }
        val gear = context.iconButton("${feature.title} settings") {
            if (active(feature)) options(feature)
        }.apply {
            setImageResource(R.drawable.ic_settings_24dp)
            visibility = if (toggle.isChecked) View.VISIBLE else View.GONE
        }
        row.addView(gear, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(4) })
        toggle.setOnCheckedChangeListener { _, checked ->
            if (!change(feature, checked)) toggle.isChecked = active(feature)
            gear.visibility = if (active(feature)) View.VISIBLE else View.GONE
        }
    }

    group("Profile & Appearance").apply {
        addFeature(Feature.RPC)
        addFeature(Feature.FONTS)
    }
    group("Servers").apply {
        addFeature(Feature.CROWN)
        addFeature(Feature.STAFF_TAG)
        addFeature(Feature.NSFW_TAG)
        addFeature(Feature.MEMBERS)
        addFeature(Feature.INFO)
        addFeature(Feature.LIST)
    }
    group("Chat & Media").apply {
        addFeature(Feature.MENTIONS)
        addFeature(Feature.BADGES)
    }
    group("Voice").apply {
        addFeature(Feature.VOICE_SOUNDS)
        addFeature(Feature.AUTO_STATUS)
        addFeature(Feature.VOICE_AUDIO)
    }
    group("Chat Safety").apply {
        addFeature(Feature.BLUR)
        addFeature(Feature.GUARD)
        toggle("No Blocked Messages", filters.first.checked, "Hide blocked-message groups in chat")
            .setOnCheckedChangeListener { _, checked -> filters.first.onChecked(checked) }
        filters.second?.let { ignored ->
            toggle("Hide Ignored Messages", ignored.checked, "Hide ignored-message groups in chat")
                .setOnCheckedChangeListener { _, checked -> ignored.onChecked(checked) }
        }
    }
}

private fun SuperPlugin.options(feature: Feature) {
    if (feature == Feature.RPC) return editRpc()
    if (feature == Feature.FONTS) return fonts.open()
    scope.dialogs.page(feature.title, "SuperPlugin") { context ->
        context.column().apply {
            val rows = group()
            fun option(key: String, title: String) {
                rows.toggle(title, scope.settings.getBoolean(key, true)).setOnCheckedChangeListener { _, checked ->
                    scope.settings.putBoolean(key, checked)
                    refresh(feature)
                }
            }
            when (feature) {
                Feature.CROWN -> {
                    option("chatCrown", "Show in chat")
                    option("memberCrown", "Show in the member list")
                }
                Feature.MEMBERS -> {
                    option("online", "Show online count")
                    option("voice", "Show voice count")
                }
                Feature.BADGES -> {
                    option("badgeChat", "Show in chat")
                    option("badgeMemberList", "Show in the member list")
                    option("badgeDmList", "Show in direct messages")
                }
                Feature.MENTIONS -> option("roleIcons", "Include role icons")
                Feature.INFO -> option("contacts", "Show friends, blocked and ignored users")
                Feature.AUTO_STATUS -> {
                    for (event in VoicePresence.entries) {
                        var current = event.target(scope)
                        rows.addView(context.action("${event.title}: ${current.statusLabel}") {
                            current = automaticStatuses[(automaticStatuses.indexOf(current) + 1) % automaticStatuses.size]
                            scope.settings.putString(event.key, current.name)
                            it.text = "${event.title}: ${current.statusLabel}"
                        })
                    }
                    addView(context.label("Offline and Invisible are never changed.").apply { pad(0, 10) })
                }
                Feature.VOICE_AUDIO -> rows.addView(voice.folderButton(context))
                Feature.LIST -> {
                    var mode = Indicators.entries.getOrNull(scope.settings.getString("mode").toIntOrNull() ?: 0) ?: Indicators.BOTH
                    rows.addView(context.action("Sidebar · ${mode.label}", R.drawable.ic_channels_24dp) {
                        mode = Indicators.entries[(mode.ordinal + 1) % Indicators.entries.size]
                        it.text = "Sidebar · ${mode.label}"
                        scope.settings.putString("mode", mode.ordinal.toString())
                        refresh(feature)
                    })
                }
                else -> Unit
            }
        }
    }
}
