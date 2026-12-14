package mmaarij123.axycord.superplugin

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.discord.R
import com.discord.stores.StoreStream
import mmaarij.axycord.plugins.api.PluginMessageContext
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** Puts an independent reveal control over native inline media without replacing native click listeners. */
internal class NsfwBlur {
    private data class State(val message: Long, var cover: WeakReference<TextView>? = null, var revealed: Boolean = false)
    private val states = WeakHashMap<ViewGroup, State>()
    private var channelId: Long? = null

    fun bind(root: View, message: PluginMessageContext) {
        if (channelId != message.channelId) {
            clear()
            channelId = message.channelId
        }
        val channels = StoreStream.getChannels()
        val channel = channels.getChannel(message.channelId)
        val blur = channel?.nsfw == true ||
            (channel != null && channels.getChannel(channel.parentId)?.nsfw == true)
        visit(root, message.messageId, blur)
    }

    private fun visit(view: View, message: Long, blur: Boolean) {
        if (view !is ViewGroup) return
        if (view.javaClass.name == "com.discord.widgets.chat.list.InlineMediaView") {
            bindMedia(view, message, blur && view.visibility == View.VISIBLE)
            return
        }
        for (index in 0 until view.childCount) visit(view.getChildAt(index), message, blur)
    }

    internal fun bindMedia(view: ViewGroup, message: Long, blur: Boolean) {
        val previous = states[view]
        if (blur && previous?.message == message) {
            if (previous.revealed) return
            val overlay = previous.cover?.get()
            if (overlay?.parent === view) {
                if (Build.VERSION.SDK_INT >= 31) {
                    effects(view, view.resources.displayMetrics.density * 14f, overlay)
                }
                if (view.getChildAt(view.childCount - 1) !== overlay) overlay.bringToFront()
                return
            }
        }
        previous?.let { reveal(view, it) }
        states.remove(view)
        if (blur) cover(view, message)
    }

    private fun cover(view: ViewGroup, message: Long) {
        val state = State(message)
        val radius = view.resources.displayMetrics.density * 14f
        if (Build.VERSION.SDK_INT >= 31) effects(view, radius)
        val overlay = view.context.label("Tap to reveal", 14, R.attr.colorTextNormal, 1).apply {
            gravity = Gravity.CENTER
            if (Build.VERSION.SDK_INT >= 31) setBackgroundColor(0x55000000)
            else setBackgroundColor(context.color(R.attr.colorBackgroundPrimary))
            setOnClickListener {
                state.revealed = true
                reveal(view, state)
            }
        }
        state.cover = WeakReference(overlay)
        states[view] = state
        view.addView(overlay, FrameLayout.LayoutParams(-1, -1))
    }

    private fun reveal(view: ViewGroup, state: State) {
        if (state.cover == null) return
        state.cover?.get()?.let { view.removeView(it) }
        state.cover = null
        if (Build.VERSION.SDK_INT >= 31) effects(view, null)
    }

    @android.annotation.TargetApi(31)
    private fun effects(view: ViewGroup, radius: Float?, overlay: View? = null) {
        val effect = radius?.let { RenderEffect.createBlurEffect(it, it, Shader.TileMode.CLAMP) }
        for (index in 0 until view.childCount) {
            val child = view.getChildAt(index)
            if (child !== overlay) child.setRenderEffect(effect)
        }
    }

    fun clear() {
        states.toList().forEach { (view, state) -> reveal(view, state) }
        states.clear()
        channelId = null
    }
}
