package mmaarij123.axycord.superplugin

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ReplacementSpan
import android.util.LruCache
import android.widget.TextView
import com.discord.stores.StoreStream
import com.discord.utilities.icon.IconUtils
import com.discord.utilities.images.MGImagesBitmap
import com.discord.utilities.textprocessing.spans.TextBackgroundSpan
import mmaarij.axycord.plugins.api.PluginMessageContext
import mmaarij.axycord.plugins.api.PluginMessageViews
import rx.schedulers.Schedulers

import java.lang.ref.WeakReference

internal val mentionPattern = Regex("""<@([!&]?)([0-9]{1,19})>""")

internal class Messages {
    var crown = false
    var avatars = false
    var roles = true
    private val images = LruCache<String, Bitmap>(96)
    private val waiting = mutableMapOf<String, MutableList<WeakReference<TextView>>>()
    private val loads = mutableMapOf<String, rx.Subscription>()

    fun decorate(views: PluginMessageViews, message: PluginMessageContext) {
        val guildId = message.guildId?.takeIf { it > 0 }
            ?: StoreStream.getChannels().getChannel(message.channelId)?.guildId
        if (crown && guildId != null && StoreStream.getGuilds().getGuild(guildId)?.ownerId == message.authorId
            && message.authorId != null) {
            views.author?.let {
                if (!it.text.endsWith(" 👑")) it.text = TextUtils.concat(it.text, " 👑")
            }
        }
        if (!avatars || "<@" !in message.content) return
        val view = views.content
        val text = view.text as? Spanned ?: return
        if (text.getSpans(0, text.length, Avatar::class.java).isNotEmpty()) return
        val pills = text.getSpans(0, text.length, TextBackgroundSpan::class.java)
            .filter { text.getSpanStart(it) in text.indices && text[text.getSpanStart(it)] == '@' }
            .sortedBy { text.getSpanStart(it) }.toMutableList()
        if (pills.isEmpty()) return
        val result = SpannableStringBuilder(text)
        val guilds = StoreStream.getGuilds()
        var added = false
        for (match in mentionPattern.findAll(message.content)) {
            if (pills.isEmpty()) break
            val id = match.groupValues[2].toLongOrNull() ?: continue
            val names: List<String>
            val url: String?
            if (match.groupValues[1] == "&") {
                if (!roles) continue
                val role = guilds.getRoles()[guildId]?.get(id) ?: continue
                names = listOf(role.name)
                url = role.icon?.let { IconUtils.getRoleIconUrl(id, it, 64) }
            } else {
                val user = StoreStream.getUsers().getUsers()[id] ?: continue
                val member = guildId?.let { guilds.getMember(it, id) }
                names = listOfNotNull(user.username, user.globalName, member?.nick,
                    StoreStream.getUserRelationships().getNickname(id))
                url = IconUtils.getForGuildMemberOrUser(user, member, 64, false)
            }
            val pill = pills.firstOrNull {
                text.subSequence(text.getSpanStart(it) + 1, text.getSpanEnd(it)).toString() in names
            } ?: continue
            pills.remove(pill)
            if (url == null) continue
            val start = text.getSpanStart(pill)
            result.setSpan(Avatar(url), start, start + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            added = true
            if (images.get(url) == null) load(view, url)
        }
        if (added) view.text = result
    }

    private fun load(view: TextView, url: String) {
        val listeners = waiting.getOrPut(url) { mutableListOf() }
        listeners.add(WeakReference(view))
        if (listeners.size != 1) return
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        fun finish(bitmap: Bitmap?) {
            main.post {
                if (waiting[url] !== listeners) return@post
                waiting.remove(url)
                loads.remove(url)
                if (bitmap != null) {
                    images.put(url, bitmap)
                    listeners.forEach { it.get()?.invalidate() }
                }
            }
        }
        loads[url] = rx.Observable.defer { MGImagesBitmap.getBitmap(url, true) }
            .subscribeOn(Schedulers.io()).subscribe({ finish(it) }, { finish(null) })
    }

    // Replace only the drawn @, keeping the original text and the host's clickable range.
    private inner class Avatar(val url: String) : ReplacementSpan() {
        override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?) =
            (paint.textSize * 1.16f + paint.measureText("@")).toInt()

        override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float,
                          top: Int, y: Int, bottom: Int, paint: Paint) {
            val size = paint.textSize
            val mid = y + (paint.ascent() + paint.descent()) / 2
            images.get(url)?.let {
                canvas.drawBitmap(it, null, RectF(x, mid - size/2, x + size, mid + size/2), null)
            } ?: canvas.drawCircle(x + size/2, mid, size/4, paint)
            canvas.drawText("@", x + size * 1.16f, y.toFloat(), paint)
        }
    }

    fun clear() {
        loads.values.forEach { it.unsubscribe() }
        loads.clear()
        waiting.clear()
        images.evictAll()
    }
}
