package mmaarij123.axycord.superplugin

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
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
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

internal fun SuperPlugin.settingsView(context: Context) = context.column().apply {
    setPadding(dp(16), 0, dp(16), dp(24))
    val switches = group()
    val controls = Feature.entries.associateWith { feature ->
        val toggle = switches.toggle(feature.title, active(feature), feature.hint)
        toggle.setOnCheckedChangeListener { _, checked ->
            if (checked == active(feature)) return@setOnCheckedChangeListener
            if (feature == Feature.RPC && checked && readRpc().optString("name").isBlank()) {
                toggle.isChecked = false
                editRpc { toggle.isChecked = active(feature) }
            } else if (!change(feature, checked)) toggle.isChecked = active(feature)
        }
        toggle
    }
    group("Customize").apply {
        addView(context.action("Edit presence", R.drawable.ic_controller_24dp) {
            editRpc { controls.getValue(Feature.RPC).isChecked = active(Feature.RPC) }
        })
        var mode = Indicators.entries.getOrNull(scope.settings.getString("mode").toIntOrNull() ?: 0) ?: Indicators.BOTH
        addView(context.action("Sidebar · ${mode.label}", R.drawable.ic_channels_24dp) {
            mode = Indicators.entries[(mode.ordinal + 1) % Indicators.entries.size]
            it.text = "Sidebar · ${mode.label}"
            scope.settings.putString("mode", mode.ordinal.toString())
            if (active(Feature.LIST)) refreshPanels()
        })
    }
    group("Updates").addView(updateButton(context))
}
