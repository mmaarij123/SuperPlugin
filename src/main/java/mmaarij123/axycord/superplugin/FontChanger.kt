package mmaarij123.axycord.superplugin

import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.LinearLayout
import androidx.core.widget.doAfterTextChanged
import rx.Observable
import rx.Subscription
import rx.schedulers.Schedulers

internal class FontChanger(private val plugin: SuperPlugin) {
    private val scope get() = plugin.scope
    private val views = FontViews()
    private val handler = Handler(Looper.getMainLooper())
    private var catalog: List<Family>? = null
    private val jobs = mutableMapOf<String, Subscription>()
    private enum class Slot(val title: String) { MAIN("Main font"), CODE("Code block font") }

    private fun <T> load(key: String, task: () -> T, done: (T?) -> Unit) {
        jobs.remove(key)?.unsubscribe()
        lateinit var job: Subscription
        fun finish(value: T?) {
            handler.post {
                if (jobs[key] === job) {
                    jobs.remove(key)
                    done(value)
                }
            }
        }
        job = Observable.fromCallable(task).subscribeOn(Schedulers.io()).subscribe(::finish) { finish(null) }
        jobs[key] = job
    }

    fun configure(enabled: Boolean) {
        jobs.values.forEach { it.unsubscribe() }
        jobs.clear()
        views.reset()
        if (!enabled) return
        for (slot in Slot.entries) {
            val name = scope.settings.getString(slot.name)
            if (name.isBlank()) continue
            load(slot.name, { Typeface.createFromFile(GoogleFonts.file(scope.storage.filesDir, name)) }) { face ->
                if (face == null) scope.settings.putString(slot.name, "")
                else setFace(slot, face)
            }
        }
    }

    private fun setFace(slot: Slot, face: Typeface?) {
        val main = if (slot == Slot.MAIN) face else views.main
        val code = if (slot == Slot.CODE) face else views.code
        views.reset()
        views.main = main
        views.code = code
        plugin.redraw()
    }

    fun applyTo(root: View) = views.applyTo(root)

    fun bindAuthor(view: android.widget.TextView?, message: mmaarij.axycord.plugins.api.PluginMessageContext) {
        if (view == null) return
        val store = com.discord.stores.StoreStream
        val author = message.authorId?.let { store.getUsers().getUsers()[it] }
        val raw = store.getMessages().getMessage(message.channelId, message.messageId)?.author
        views.protectName(view, !author?.globalName.isNullOrBlank() || !raw?.globalName.isNullOrBlank() ||
            author?.displayNameStyles != null || raw?.displayNameStyles?.value != null)
    }

    fun open() {
        scope.dialogs.page("Font Changer", "SuperPlugin") { context ->
            context.column().apply {
                for (slot in Slot.entries) picker(slot)
            }
        }
    }

    private fun LinearLayout.picker(slot: Slot) {
        val key = slot.name
        val input = field(slot.title, "", "Search Google Fonts")
        val status = context.label("", 14).apply {
            pad(0, 8)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        addView(status)
        val results = group()
        fun current() = scope.settings.getString(key)
        fun applySelection(name: String, face: Typeface?) {
            if (!plugin.active(Feature.FONTS)) return
            jobs.remove(key)?.unsubscribe()
            val previous = current()
            scope.settings.putString(key, name)
            setFace(slot, face)
            if (previous.isNotBlank() && Slot.entries.none { scope.settings.getString(it.name) == previous }) {
                GoogleFonts.file(scope.storage.filesDir, previous).delete()
            }
            input.setText("")
        }
        fun render() {
            results.removeAllViews()
            val query = input.text.toString().trim()
            if (query.isEmpty()) {
                status.text = current().ifBlank { "Axycord default" }
                if (current().isNotBlank()) results.addView(context.action("Restore default") { applySelection("", null) })
                results.refresh()
                return
            }
            val items = catalog
            if (items == null) {
                status.text = "Loading Google Fonts…"
                if (key + "Search" !in jobs) load(key + "Search", GoogleFonts::catalog) { loaded ->
                    catalog = loaded
                    if (loaded != null || input.text.isNullOrBlank()) render()
                    else {
                        status.text = "Couldn’t load Google Fonts."
                        results.addView(context.action("Try again") { render() })
                        results.refresh()
                    }
                }
                return
            }
            val matches = GoogleFonts.search(items, query)
            status.text = if (matches.isEmpty()) "No matching fonts" else "Tap a font to apply it"
            for (family in matches) results.addView(context.action(family.name) {
                if (!plugin.active(Feature.FONTS)) return@action
                status.text = "Applying ${family.name}…"
                load(key, { GoogleFonts.download(scope.storage.filesDir, family) }) { face ->
                    if (face == null) status.text = "Couldn’t load ${family.name}. Tap to retry."
                    else applySelection(family.name, face)
                }
            })
            results.refresh()
        }
        input.doAfterTextChanged { render() }
        render()
    }
}
