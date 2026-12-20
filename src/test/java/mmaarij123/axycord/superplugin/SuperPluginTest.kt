package mmaarij123.axycord.superplugin

import android.content.Context
import android.content.ContextWrapper
import android.view.LayoutInflater
import android.widget.LinearLayout
import com.discord.R
import com.discord.widgets.chat.list.actions.MessageMenuGroup
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.widget.ImageButton
import com.discord.utilities.textprocessing.spans.BlockBackgroundSpan
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.Switch
import android.widget.TextView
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

    @Test fun serverInfoHeaderRendersBannerAndIconOrCollapsesToIconOnly() {
        val context = RuntimeEnvironment.getApplication()
        val requested = mutableListOf<String>()
        val withBanner = context.serverHeader("Example server", "The server bio", "banner", "icon", "25 online") { _, url ->
            requested += url
        }
        val artwork = withBanner.getChildAt(0) as android.widget.FrameLayout
        assertEquals(2, artwork.childCount)
        assertEquals(listOf("banner", "icon"), requested)
        assertEquals(listOf("Example server", "The server bio", "25 online"),
            (1 until withBanner.childCount).map { (withBanner.getChildAt(it) as TextView).text.toString() })

        requested.clear()
        val iconOnly = context.serverHeader("Private server", "  ", null, "icon", "2 online") { _, url ->
            requested += url
        }
        val compactArtwork = iconOnly.getChildAt(0) as android.widget.FrameLayout
        assertEquals(1, compactArtwork.childCount)
        assertEquals(0, (compactArtwork.getChildAt(0).layoutParams as android.widget.FrameLayout.LayoutParams).topMargin)
        assertEquals(listOf("icon"), requested)
        assertEquals(3, iconOnly.childCount)
        val noArtwork = context.serverHeader("No images", null, null, null, "0 online") { _, _ ->
            fail("Missing artwork must not request an image")
        }
        val fallback = (((noArtwork.getChildAt(0) as ViewGroup).getChildAt(0) as ViewGroup)
            .getChildAt(0) as ViewGroup).getChildAt(0) as TextView
        assertEquals("N", fallback.text.toString())
    }

    @Test fun serverOwnerMentionStaysClickableWhenUsernameIsNotCached() {
        val context = RuntimeEnvironment.getApplication()
        for ((username, expected) in listOf("maarij" to "@maarij", null to "@123")) {
            var taps = 0
            val owner = context.ownerMention(username, 123L) { taps++ }
            assertEquals(expected, owner.text.toString())
            assertTrue(owner.isFocusable)
            assertTrue(owner.performClick())
            assertEquals(1, taps)
        }
    }

    @Test fun badgeStripReservesSeparateSpaceWithoutChangingNameText() {
        val context = RuntimeEnvironment.getApplication()
        val label = TextView(context).apply { text = "Maarij" }
        val art = List(3) { android.graphics.drawable.ColorDrawable(0xff224466.toInt()) }
        val strip = badgeStrip(art, 26, 6)
        label.setCompoundDrawablesRelative(null, null, strip, null)
        assertEquals("Maarij", label.text.toString())
        assertEquals(96, strip.bounds.width())
        assertEquals(26, strip.bounds.height())
        assertEquals(listOf(6, 38, 70), art.indices.map(strip::getLayerInsetStart))
        assertSame(strip, label.compoundDrawablesRelative[2])
    }

    @Test fun badgeArtworkOnlyLoadsFromDiscordCdn() {
        assertTrue(badgeIconUrlAllowed("https://cdn.discordapp.com/badge-icons/staff.png"))
        assertTrue(badgeIconUrlAllowed("https://media.discordapp.net/badge-icons/nitro.png"))
        assertFalse(badgeIconUrlAllowed("http://cdn.discordapp.com/badge-icons/staff.png"))
        assertFalse(badgeIconUrlAllowed("https://cdn.discordapp.com.example.org/badge-icons/staff.png"))
        assertFalse(badgeIconUrlAllowed("https://user@cdn.discordapp.com/badge-icons/staff.png"))
        assertFalse(badgeIconUrlAllowed("https://cdn.discordapp.com:8123/badge-icons/staff.png"))
    }

    @Test fun identity() {
        assertEquals("mmaarij123.axycord.superplugin", PACKAGE_ID)
        assertEquals(PACKAGE_ID, SuperPlugin::class.java.packageName)
        assertEquals(PACKAGE_ID, RuntimeEnvironment.getApplication().packageName)
    }

    @Test fun googleFonts() {
        val items = GoogleFonts.parse("""{"familyMetadataList":[
            {"family":"Roboto Mono","fonts":{"400":{}}},
            {"family":"Roboto","fonts":{"400":{}}},
            {"family":"Buda","fonts":{"300":{}}},{}]}""")
        assertEquals(listOf("Roboto", "Roboto Mono"), GoogleFonts.search(items, " ROBOTO ").map { it.name })
        assertEquals("300", GoogleFonts.search(items, "bud").single().weight)
        assertTrue(GoogleFonts.search(items, "missing").isEmpty())
        val url = "https://fonts.gstatic.com/s/roboto/v51/abc-12.ttf"
        assertEquals(url, GoogleFonts.fontUrl("src: url($url) format('truetype');"))
        assertThrows(IllegalArgumentException::class.java) { GoogleFonts.fontUrl("url(https://evil.test/s/a.ttf)") }
    }

    @Test fun separateFontsRestoreAndPreserveCode() {
        val context = RuntimeEnvironment.getApplication()
        val body = TextView(context)
        val original = body.typeface
        val block = BlockBackgroundSpan(0,0,1,1,0)
        body.text = SpannableString("msg code").apply {
            setSpan(block, 4, 8, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val fonts = FontViews()
        fonts.main = Typeface.SERIF
        fonts.code = Typeface.MONOSPACE
        repeat(3) { fonts.applyTo(body) }
        assertEquals(Typeface.create(Typeface.SERIF, original?.style ?: 0), body.typeface)
        fun spans() = (body.text as Spanned).getSpans(0, 8, FontViews.CodeFont::class.java)
        val font = spans().single()
        assertEquals(4, (body.text as Spanned).getSpanStart(font))
        assertEquals(Typeface.MONOSPACE, font.face)
        val next = TextView(context)
        val nextOriginal = next.typeface
        fonts.onChildViewAttachedToWindow(next)
        assertEquals(body.typeface, next.typeface)
        fonts.reset()
        assertEquals(nextOriginal, next.typeface)
        assertEquals(original, body.typeface)
        assertTrue(spans().isEmpty())
        assertEquals(8, (body.text as Spanned).getSpanEnd(block))
        assertEquals("msg code", body.text.toString())
    }

    @Test fun infoImmediatelyAfterMarkAsRead() {
        val context = RuntimeEnvironment.getApplication()
        R.style.MessageMenu_Row = android.R.style.TextAppearance_Material_Medium
        val group = context.column()
        val mark = TextView(context)
        group.addView(mark)
        val mute = TextView(context)
        group.addView(mute)
        var clicked = false
        val info = insertInfo(mark) { clicked = true }
        assertSame(info, group.getChildAt(1))
        assertSame(mute, group.getChildAt(2))
        info.performClick()
        assertTrue(clicked)
    }

    @Test fun voiceSaveIsBelowCopyLink() {
        val context = RuntimeEnvironment.getApplication()
        R.style.MessageMenu_Row = android.R.style.TextAppearance_Material_Medium
        R.attr.colorInteractiveNormal = android.R.attr.textColorSecondary
        val group = context.column()
        val copy = TextView(context)
        val next = TextView(context)
        group.addView(copy)
        group.addView(next)
        var saved = 0
        val row = insertAudio(copy) { saved++ }
        assertEquals("Save Audio", row.text.toString())
        assertNotNull(row.compoundDrawablesRelative[0])
        assertSame(row, group.getChildAt(1))
        assertSame(next, group.getChildAt(2))
        row.performClick()
        assertEquals(1, saved)
        assertEquals("voice-31.ogg", audioName(31, "../../voice.OGG"))
        assertEquals("voice-31.m4a", audioName(31, "note.m4a"))
        assertEquals("voice-31.ogg", audioName(31, "payload.apk"))
    }

    @Test fun massMentionsIgnoreCodeAndPartialTokens() {
        assertEquals(listOf("@here", "@everyone"), massMentions("@here, @everyone! @here"))
        assertEquals(emptyList<String>(), massMentions("someone@here.io @hereafter @everyone2 <@12> \\@here `@here`"))
        assertEquals(listOf("@everyone"), massMentions("```\n@here\n```\n@everyone"))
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
        var page = ""
        var rpcCleared = false
        val activities = fake<PluginActivities> { name, _ ->
            if (name == "clearActivity") rpcCleared = true
            null
        }
        var renderPage: ((Context) -> View)? = null
        val dialogs = fake<PluginDialogs> { name, args ->
            assertEquals("page", name)
            page = args[0] as String
            @Suppress("UNCHECKED_CAST")
            renderPage = args[2] as (Context) -> View
            null
        }
        plugin.scope = fake<PluginScope> { name, _ -> when (name) {
            "getManifest" -> pluginManifest(PACKAGE_ID, "SuperPlugin", "4.0", 6) { axycordVersionMinimum = 3; axycordVersionMaximumExclusive = 4 }
            "getSettings" -> settings
            "getUi" -> ui
            "getDialogs" -> dialogs
            "getActivities" -> activities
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
        R.drawable.ic_settings_24dp = android.R.drawable.ic_menu_edit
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
        R.id.menu_settings_search = View.generateViewId()
        val toolbar = androidx.appcompat.widget.Toolbar(android.view.ContextThemeWrapper(app, androidx.appcompat.R.style.Theme_AppCompat))
        toolbar.menu.add(0, R.id.menu_settings_search, 0, "Search")
            .setActionView(ImageButton(toolbar.context).apply {
                id = R.id.menu_settings_search
                minimumWidth = dp(48)
            }).setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
        val integration = HostUi(plugin)
        fun layoutBar() {
            toolbar.measure(View.MeasureSpec.makeMeasureSpec(780, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(112, View.MeasureSpec.EXACTLY))
            toolbar.layout(0, 0, 780, 112)
        }
        layoutBar()
        repeat(2) { integration.toolbar(toolbar) }
        layoutBar()
        val shortcut = (0 until toolbar.childCount).map { toolbar.getChildAt(it) }
            .single { it.contentDescription == "SuperPlugin" }
        assertTrue(shortcut.width > 0)
        val search = toolbar.findViewById<View>(R.id.menu_settings_search)
        assertTrue(shortcut.right <= (search.parent as View).left + search.left)
        shortcut.performClick()
        assertEquals("SuperPlugin", page)
        integration.detach(null)
        assertNull(shortcut.parent)
        assertNotNull(search.parent)

        var blocked = false
        var ignored = true
        val screen = plugin.settingsView(host, filters =
            ChatFilterToggle(blocked) { blocked = it } to ChatFilterToggle(ignored) { ignored = it })
        assertNull(screen.background)
        assertEquals(5, (0 until screen.childCount).count { screen.getChildAt(it) is MessageMenuGroup })
        assertEquals(host.color(android.R.attr.textColorSecondary), host.label("Members").currentTextColor)
        fun views(v: View): List<View> = listOf(v) + if (v is ViewGroup)
            (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()
        fun switch(label: String, root: View = screen) = views(root).filterIsInstance<Switch>().single {
            (it.parent as View).findViewById<TextView>(R.id.setting_label).text == label
        }
        fun gear(label: String) = views(screen).filterIsInstance<ImageButton>().single {
            it.contentDescription == "$label settings"
        }
        val toggles = views(screen).filterIsInstance<Switch>()
        assertEquals(17, toggles.size)
        val labels = views(screen).filterIsInstance<TextView>().map { it.text.toString() }
        assertEquals(
            setOf("Staff Tag  NEW", "Better NSFW Tag  NEW", "Auto Switch Status  NEW"),
            labels.filter { it.endsWith("  NEW") }.toSet(),
        )
        assertFalse(switch("Voice Join & Leave Sounds").isChecked)
        assertFalse(switch("Show Badges in Chat").isChecked)
        assertSame(switch("No Blocked Messages"), toggles[toggles.lastIndex - 1])
        assertSame(switch("Hide Ignored Messages"), toggles.last())
        assertFalse(switch("No Blocked Messages").isChecked)
        assertTrue(switch("Hide Ignored Messages").isChecked)
        switch("No Blocked Messages").performClick()
        assertTrue(blocked)
        assertTrue(ignored)
        switch("Hide Ignored Messages").performClick()
        assertTrue(blocked)
        assertFalse(ignored)
        val olderHost = plugin.settingsView(host, filters = ChatFilterToggle(blocked) {} to null)
        assertTrue(switch("No Blocked Messages", olderHost).isChecked)
        assertFalse(views(olderHost).filterIsInstance<TextView>().any { it.text == "Hide Ignored Messages" })
        val gears = views(screen).filterIsInstance<ImageButton>()
        assertEquals(10, gears.size)
        assertTrue(gears.all { it.visibility == View.GONE })
        switch("Mention Avatars").performClick()
        switch("Server Info").performClick()
        assertTrue(plugin.active(Feature.MENTIONS))
        assertTrue(plugin.active(Feature.INFO))
        val actions = views(screen).filterIsInstance<TextView>()
        assertFalse(actions.any { it.text == "Check for updates" || it.text == "Chat filters" || it.text == "Customize" })
        assertEquals(listOf("Profile & Appearance", "Servers", "Chat & Media", "Voice", "Chat Safety"),
            (0 until screen.childCount).mapNotNull { (screen.getChildAt(it) as? TextView)?.text?.toString() })
        assertEquals(View.VISIBLE, gear("Mention Avatars").visibility)
        gear("Mention Avatars").performClick()
        assertEquals("Mention Avatars", page)
        views(renderPage!!(host)).filterIsInstance<Switch>().single().performClick()
        assertEquals(false, state["roleIcons"])
        switch("Font Changer").performClick()
        gear("Font Changer").performClick()
        assertEquals("Font Changer", page)
        val inputs = views(renderPage!!(host)).filterIsInstance<android.widget.EditText>()
        assertEquals(2, inputs.size)
        switch("Font Changer").performClick()
        assertEquals(View.GONE, gear("Font Changer").visibility)
        state["presence"] = """{"name":"Old presence","details":"Old details","type":"WATCHING","elapsed":true}"""
        plugin.editRpc()
        val rpc = views(renderPage!!(host))
        assertTrue(rpc.filterIsInstance<android.widget.EditText>().any { it.text.toString() == "Old presence" })
        rpc.filterIsInstance<TextView>().single { it.text == "Reset to default" }.performClick()
        assertEquals("{}", state["presence"])
        assertTrue(rpcCleared)
        assertTrue(rpc.filterIsInstance<android.widget.EditText>().all { it.text.isNullOrBlank() })
        assertTrue(rpc.filterIsInstance<Switch>().none { it.isChecked })
        assertTrue(rpc.filterIsInstance<TextView>().any { it.text.toString().endsWith("Playing") })
        screen.measure(View.MeasureSpec.makeMeasureSpec(780, View.MeasureSpec.EXACTLY), 0)
        screen.layout(0, 0, 780, screen.measuredHeight)
        val bitmap = Bitmap.createBitmap(780, screen.height, Bitmap.Config.ARGB_8888)
        screen.draw(Canvas(bitmap))
        File("build").resolve("settings.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        switch("Mention Avatars").performClick()
        assertEquals(View.GONE, gear("Mention Avatars").visibility)
        assertEquals(false, state["MENTIONS"])
        assertEquals(true, state["INFO"])
    }
}
