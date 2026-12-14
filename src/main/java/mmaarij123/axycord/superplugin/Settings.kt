package mmaarij123.axycord.superplugin

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.core.content.res.ResourcesCompat
import com.discord.R

internal val BASE = 0xff181d31.toInt()
internal val PANEL = 0xff242a43.toInt()
internal val WHITE = 0xfff4f6ff.toInt()
internal val MINT = 0xff69e4cf.toInt()
internal val LILAC = 0xffb5bfff.toInt()
internal val MUTED = 0xffb9c2da.toInt()
internal fun View.dp(n: Int) = (n * resources.displayMetrics.density + 0.5f).toInt()
internal fun View.pad(x: Int, y: Int) = setPadding(dp(x), dp(y), dp(x), dp(y))
internal fun View.rounded(color: Int, radius: Int) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = dp(radius).toFloat()
}

internal fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
internal fun Context.font(weight: Int): Typeface {
    val (attr, fallback) = when (weight) {
        2 -> R.attr.font_primary_bold to R.font.whitney_bold
        1 -> R.attr.font_primary_semibold to R.font.whitney_semibold
        else -> R.attr.font_primary_normal to R.font.whitney_medium
    }
    val value = TypedValue()
    val id = if (theme.resolveAttribute(attr, value, true) && value.resourceId != 0) value.resourceId else fallback
    return runCatching { ResourcesCompat.getFont(this, id) }.getOrNull()
        ?: Typeface.defaultFromStyle(if (weight == 0) Typeface.NORMAL else Typeface.BOLD)
}

internal fun Context.label(title: String, size: Int = 14, color: Int = MUTED, weight: Int = 0) =
    TextView(this).apply {
        text = title
        textSize = size.toFloat()
        setTextColor(color)
        typeface = font(weight)
    }

internal fun Context.action(title: String, onTap: (Button) -> Unit) = Button(this).apply {
    text = title
    textSize = 14f
    isAllCaps = false
    typeface = font(1)
    minHeight = dp(48)
    setTextColor(LILAC)
    background = android.graphics.drawable.RippleDrawable(
        ColorStateList.valueOf(0x33ffffff), rounded(0xff303855.toInt(), 12), null)
    setOnClickListener { onTap(this) }
}

internal fun Context.toggle(title: String, checked: Boolean) = Switch(this).apply {
    contentDescription = title
    minHeight = dp(48)
    minWidth = dp(48)
    isChecked = checked
    val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
    trackTintList = ColorStateList(states, intArrayOf(0xff297972.toInt(), 0xff545d78.toInt()))
    thumbTintList = ColorStateList(states, intArrayOf(MINT, 0xffd4d9ea.toInt()))
}

internal fun LinearLayout.field(title: String, value: String, hintText: String = ""): EditText {
    val caption = context.label(title, 13, LILAC, 1).apply { setPadding(0, dp(12), 0, dp(5)) }
    addView(caption)
    return EditText(context).apply {
        id = View.generateViewId()
        caption.labelFor = id
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        isSingleLine = true
        typeface = context.font(0)
        textSize = 15f
        setTextColor(WHITE)
        setHintTextColor(MUTED)
        background = rounded(PANEL, 10)
        minHeight = dp(48)
        pad(12, 8)
        hint = hintText
        setText(value)
        this@field.addView(this)
    }
}

internal fun SuperPlugin.settingsView(context: Context) = context.column().apply {
    pad(12, 8)
    val board = context.column().apply { background = rounded(BASE, 22); pad(12, 12) }
    addView(board)
    val counter = context.label("", 14, MINT, 1)
    fun recount() { counter.text = "${Feature.entries.count { active(it) }} of 6 enabled" }
    recount()
    board.addView(LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        pad(8, 12)
        addView(object : View(context) {
            private val ink = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = BASE }
            private val bolt = android.graphics.Path().apply {
                moveTo(24f, 6f)
                lineTo(9f, 23f)
                lineTo(18f, 23f)
                lineTo(15f, 34f)
                lineTo(31f, 16f)
                lineTo(22f, 16f)
                close()
            }
            override fun onDraw(canvas: android.graphics.Canvas) {
                canvas.scale(width / 40f, height / 40f)
                canvas.drawPath(bolt, ink)
            }
        }.apply { background = rounded(MINT, 13) }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(12) })
        addView(context.column().apply {
            addView(context.label("SuperPlugin", 25, WHITE, 2))
            addView(counter)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(context.label("v${scope.manifest.versionName}", 14, LILAC, 1).apply {
            background = rounded(0xff353d65.toInt(), 14)
            pad(12, 5)
        })
    })
    val items = context.column().apply { background = rounded(PANEL, 16); pad(12, 4) }
    board.addView(items)
    for (feature in Feature.entries) {
        if (feature.ordinal > 0) items.addView(View(context).apply { setBackgroundColor(0x1fffffff) }, -1, dp(1))
        val toggle = context.toggle(feature.title, active(feature))
        val line = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            pad(0, 12)
            addView(context.column().apply {
                addView(context.label(feature.title, 16, WHITE, 1))
                addView(context.label(feature.hint, 13))
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
            addView(toggle)
            setOnClickListener { toggle.performClick() }
        }
        items.addView(line)
        toggle.setOnClickListener {
            if (feature == Feature.RPC && toggle.isChecked && readRpc().optString("name").isBlank()) {
                toggle.isChecked = false
                editRpc { toggle.isChecked = active(feature); recount() }
            } else {
                if (!change(feature, toggle.isChecked)) toggle.isChecked = active(feature)
                recount()
            }
        }
        when (feature) {
            Feature.RPC -> items.addView(context.action("Edit presence") {
                editRpc { toggle.isChecked = active(feature); recount() }
            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
            Feature.LIST -> {
                var mode = Indicators.entries.getOrNull(scope.settings.getString("mode").toIntOrNull() ?: 0)
                    ?: Indicators.BOTH
                items.addView(context.action("Show · ${mode.label}") {
                    mode = Indicators.entries[(mode.ordinal + 1) % Indicators.entries.size]
                    it.text = "Show · ${mode.label}"
                    scope.settings.putString("mode", mode.ordinal.toString())
                    if (active(feature)) refreshPanels()
                }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
            }
            else -> Unit
        }
    }
    board.addView(updateButton(context), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
}
