package mmaarij123.axycord.superplugin

import android.content.Context
import android.content.ContextWrapper
import android.view.LayoutInflater
import android.widget.LinearLayout
import com.discord.R
import com.discord.widgets.chat.list.actions.MessageMenuGroup
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.Switch
import android.widget.TextView
import com.discord.plugins.PluginIndex
import mmaarij.axycord.plugins.api.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SuperPluginTest {
    @Test fun rpc() {
        val data = JSONObject().put("name", "Studio").put("type", "LISTENING")
            .put("button1", "Listen").put("url1", "https://example.org/listen")
        assertEquals(PluginActivityType.LISTENING, data.activity().type)
        assertEquals("Listen", data.activity().buttons.single().label)
        assertThrows(IllegalArgumentException::class.java) { data.put("large","art").activity() }
        assertEquals(123L, data.put("app", "123").activity().applicationId)
        assertThrows(IllegalArgumentException::class.java) { data.put("url1", "file:///secret").activity() }
        assertThrows(IllegalArgumentException::class.java) { JSONObject().activity() }
    }

    @Test fun identity() {
        assertEquals("mmaarij123.axycord.superplugin", PACKAGE_ID)
        assertEquals(PACKAGE_ID, SuperPlugin::class.java.packageName)
        assertEquals(PACKAGE_ID, RuntimeEnvironment.getApplication().packageName)
    }

    @Test fun catalog() {
        val next = PluginIndex.Entry(id = PACKAGE_ID, packageName = PACKAGE_ID, versionCode = 2, pluginApiMinimum = 3)
        assertEquals(next, latest(listOf(next.copy(versionCode = 1), next,
            next.copy(versionCode = 5, id = "different"), next.copy(versionCode = 3, packageName = "different"),
            next.copy(versionCode = 4, pluginApiMinimum = 99))))
        assertNull(latest(emptyList()))
    }

    @Test fun mentions() {
        val input = "Hi <@1> <@!22> <@&333> <#42> @here"
        assertEquals(listOf("1", "22", "333"), mentionPattern.findAll(input).map { it.groupValues[2] }.toList())
    }

    private inline fun <reified T> fake(crossinline call: (String, Array<out Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            call(method.name, args ?: emptyArray())
        } as T

    @Test fun countersFollowThemeAndRestoreDrawer() {
        val app = RuntimeEnvironment.getApplication()
        R.attr.colorHeaderSecondary = android.R.attr.textColorSecondary
        R.drawable.ic_members_24dp = android.R.drawable.ic_menu_myplaces
        R.drawable.ic_channels_24dp = android.R.drawable.ic_menu_sort_by_size
        val list = androidx.recyclerview.widget.RecyclerView(app).apply {
            layout(0, 0, 152, 1200)
            clipToPadding = false
            setPadding(0, 8, 0, 0)
            contentDescription = "Servers"
        }
        val member = Panels.Strip(list, "21 online · 148 total · 0 in voice")
        assertNull(member.label.background)
        assertEquals(app.color(android.R.attr.textColorSecondary), member.label.currentTextColor)
        member.remove()
        list.id = R.id.guild_list
        val sidebar = Panels.Strip(list, "21 online friends\n94 servers")
        assertNull(sidebar.label.background)
        assertEquals("21\n94", sidebar.label.text.toString().replace(" ", ""))
        assertTrue(list.paddingTop > 8)
        sidebar.remove()
        assertEquals(8, list.paddingTop)
        assertEquals("Servers", list.contentDescription)
        assertFalse(list.clipToPadding)
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun settings() {
        val app = RuntimeEnvironment.getApplication()
        val plugin = SuperPlugin()
        val state = mutableMapOf<String, Any?>()
        val settings = fake<PluginSettings> { name, args ->
            when (name) {
                "getBoolean", "getString" -> state[args[0]] ?: args[1]
                else -> state.put(args[0] as String, args[1])
            }
        }
        val ui = fake<PluginUi> { name, _ -> if (name.startsWith("register")) PluginRegistration {} else null }
        plugin.scope = fake<PluginScope> { name, _ -> when (name) {
            "getManifest" -> pluginManifest(PACKAGE_ID, "SuperPlugin", "1.0.1", 3) { axycordVersionMinimum = 3; axycordVersionMaximumExclusive = 4 }
            "getSettings" -> settings
            "getUi" -> ui
            "getApplicationContext" -> app
            else -> error(name)
        } }
        // The compile-only SDK has the host classes but no resource table.
        R.id.setting_label = View.generateViewId()
        R.id.setting_subtext = View.generateViewId()
        R.id.setting_button = View.generateViewId()
        R.attr.colorHeaderSecondary = android.R.attr.textColorSecondary
        R.attr.colorHeaderPrimary = android.R.attr.textColorPrimary
        R.attr.colorInteractiveNormal = android.R.attr.textColorSecondary
        R.attr.colorBackgroundModifierAccent = android.R.attr.colorControlHighlight
        R.style.ChannelSettings_Label = android.R.style.TextAppearance_Material_Subhead
        R.style.MessageMenu_Row = android.R.style.TextAppearance_Material_Medium
        R.drawable.message_menu_group_bg = android.R.color.darker_gray
        R.drawable.ic_controller_24dp = android.R.drawable.ic_menu_edit
        R.drawable.ic_channels_24dp = android.R.drawable.ic_menu_sort_by_size
        R.drawable.ic_menu_chevron = android.R.drawable.ic_media_next
        R.drawable.ic_refresh_white_a60_24dp = android.R.drawable.ic_popup_sync
        val host = object : ContextWrapper(app) {
            val rows = object : LayoutInflater(app) {
                override fun cloneInContext(context: Context) = LayoutInflater.from(context)
                override fun inflate(resource: Int, root: ViewGroup?, attachToRoot: Boolean): View {
                    assertEquals(R.layout.widget_settings_plugin_toggle, resource)
                    return LinearLayout(context).apply {
                        gravity = android.view.Gravity.CENTER_VERTICAL
                        pad(16, 12)
                        addView(context.column().apply {
                            addView(TextView(context).apply { id = R.id.setting_label; textSize = 16f })
                            addView(TextView(context).apply { id = R.id.setting_subtext })
                        }, LinearLayout.LayoutParams(0, -2, 1f))
                        addView(Switch(context).apply { id = R.id.setting_button })
                    }
                }
            }
            override fun getSystemService(name: String): Any? =
                if (name == Context.LAYOUT_INFLATER_SERVICE) rows else super.getSystemService(name)
        }
        val screen = plugin.settingsView(host)
        assertNull(screen.background)
        assertEquals(3, (0 until screen.childCount).count { screen.getChildAt(it) is MessageMenuGroup })
        assertEquals(host.color(android.R.attr.textColorSecondary), host.label("Members").currentTextColor)
        fun views(v: View): List<View> = listOf(v) + if (v is ViewGroup)
            (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()
        val toggles = views(screen).filterIsInstance<Switch>()
        assertEquals(6, toggles.size)
        assertTrue(toggles.none { it.isChecked })
        toggles[3].performClick()
        toggles[4].performClick()
        assertTrue(plugin.active(Feature.MENTIONS))
        assertTrue(plugin.active(Feature.INFO))
        val actions = views(screen).filterIsInstance<TextView>()
        val update = actions.single { it.text == "Check for updates" }
        assertNotNull(update.compoundDrawablesRelative[0])
        assertNotNull(update.compoundDrawablesRelative[2])
        actions.single { it.text == "Sidebar · Both counts" }.performClick()
        assertEquals("1", state["mode"])
        screen.measure(View.MeasureSpec.makeMeasureSpec(780, View.MeasureSpec.EXACTLY), 0)
        screen.layout(0, 0, 780, screen.measuredHeight)
        val bitmap = Bitmap.createBitmap(780, screen.height, Bitmap.Config.ARGB_8888)
        screen.draw(Canvas(bitmap))
        File("build").resolve("settings.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        toggles[3].performClick()
        assertEquals(false, state["MENTIONS"])
        assertEquals(true, state["INFO"])
    }
}
