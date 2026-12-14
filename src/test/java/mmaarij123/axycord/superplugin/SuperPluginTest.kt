package mmaarij123.axycord.superplugin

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
            "getManifest" -> pluginManifest(PACKAGE_ID, "SuperPlugin", "1.0", 2) { axycordVersionMinimum = 3; axycordVersionMaximumExclusive = 4 }
            "getSettings" -> settings
            "getUi" -> ui
            "getApplicationContext" -> app
            else -> error(name)
        } }
        val screen = plugin.settingsView(app)
        fun views(v: View): List<View> = listOf(v) + if (v is ViewGroup)
            (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()
        val toggles = views(screen).filterIsInstance<Switch>()
        assertEquals(6, toggles.size)
        assertTrue(toggles.none { it.isChecked })
        toggles[3].performClick()
        toggles[4].performClick()
        assertTrue(plugin.active(Feature.MENTIONS))
        assertTrue(plugin.active(Feature.INFO))
        assertTrue(views(screen).filterIsInstance<TextView>().any { it.text == "Check for updates" })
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
