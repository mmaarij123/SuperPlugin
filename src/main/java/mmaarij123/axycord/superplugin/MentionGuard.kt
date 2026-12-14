package mmaarij123.axycord.superplugin

import android.text.Editable
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.discord.stores.StoreStream
import java.lang.reflect.Proxy

private val massMention = Regex("""(?<![\p{L}\p{N}_@])@(everyone|here)(?![\p{L}\p{N}_])""")
private val code = Regex("""`{3}[\s\S]*?(?:`{3}|$)|`[^`\n]+`|\\.""")
internal fun massMentions(text: String) =
    massMention.findAll(code.replace(text, " ")).map { it.value }.distinct().toList()

private const val FLEX = "com.lytefast.flexinput.fragment.FlexInputFragment"
private const val MENTION_EVERYONE = 1L shl 17

// API level 3 does not offer a cancellable send hook. Wrap the existing FlexInput listener
// without replacing the composer or sending requests ourselves.
internal class MentionGuard(private val plugin: SuperPlugin) {
    private val bindings = mutableMapOf<Fragment, Binding>()
    private var dialog: AlertDialog? = null
    private fun channel() = StoreStream.getChannelsSelected().getSelectedChannel()
    private fun account() = StoreStream.getUsers().getMe().id

    fun attach(fragment: Fragment) {
        if (!plugin.active(Feature.GUARD)) return
        val type = generateSequence<Class<*>>(fragment.javaClass) { it.superclass }.firstOrNull { it.name == FLEX } ?: return
        runCatching {
            val field = type.getDeclaredField("inputListener").apply { isAccessible = true }
            val original = field.get(fragment) ?: return
            val old = bindings[fragment]
            if (old?.wrapper === original) return
            val methodSend = type.getMethod("onSend")
            val listenerType = field.type
            var approved: Draft? = null
            val proxy = Proxy.newProxyInstance(listenerType.classLoader, arrayOf(listenerType)) { self, method, args ->
                when (method.name) {
                    "toString" -> "SuperPlugin Mention Guard"
                    "hashCode" -> System.identityHashCode(self)
                    "equals" -> self === args?.getOrNull(0)
                    "onSend" -> {
                        val current = channel()
                        val text = (args?.getOrNull(0) as? Editable)?.toString().orEmpty()
                        val attachments = (args?.getOrNull(1) as? List<*>)?.toList().orEmpty()
                        val draft = Draft(account(), current?.id, text, attachments)
                        val ticket = approved
                        if (ticket != null) {
                            approved = null
                            if (ticket.matches(draft)) method.invoke(original, *args.orEmpty()) else false
                        } else {
                            val mentions = if (plugin.active(Feature.GUARD) && current != null && current.guildId != 0L &&
                                (StoreStream.getPermissions().getPermissionsByChannel()[current.id]?.and(MENTION_EVERYONE) != 0L)
                            ) massMentions(text) else emptyList()
                            if (mentions.isEmpty()) method.invoke(original, *args.orEmpty())
                            else {
                                if (dialog?.isShowing != true) fragment.context?.let { context ->
                                    dialog = AlertDialog.Builder(context).setTitle("Send mass mention?")
                                        .setMessage("This message includes ${mentions.joinToString(" and ")}. Do you want to send it?")
                                        .setNegativeButton("Cancel", null)
                                        .setPositiveButton("Send") { _, _ ->
                                            if (fragment.isResumed && plugin.active(Feature.GUARD) && field.get(fragment) === self) {
                                                approved = draft
                                                try {
                                                    methodSend.invoke(fragment)
                                                } finally {
                                                    approved = null
                                                }
                                            }
                                        }.show().apply {
                                            context.font(2)?.let { face -> findViewById<android.widget.TextView>(androidx.appcompat.R.id.alertTitle)?.typeface = face }
                                            context.font()?.let { face ->
                                                findViewById<android.widget.TextView>(android.R.id.message)?.typeface = face
                                                getButton(AlertDialog.BUTTON_POSITIVE)?.typeface = face
                                                getButton(AlertDialog.BUTTON_NEGATIVE)?.typeface = face
                                            }
                                        }
                                }
                                false
                            }
                        }
                    }
                    else -> method.invoke(original, *args.orEmpty())
                }
            }
            field.set(fragment, proxy)
            bindings[fragment] = Binding(field, original, proxy)
        }.onFailure { android.util.Log.w("SuperPlugin", "Mention Guard could not attach", it) }
    }

    fun detach(fragment: Fragment) {
        bindings.remove(fragment)?.let { binding ->
            if (binding.field.get(fragment) === binding.wrapper) binding.field.set(fragment, binding.original)
            dialog?.dismiss()
            dialog = null
        }
    }

    fun close() {
        bindings.keys.toList().forEach(::detach)
        dialog?.dismiss()
        dialog = null
    }

    private data class Draft(val account: Long, val channel: Long?, val text: String, val attachments: List<*>) {
        fun matches(other: Draft) = account == other.account && channel == other.channel && text == other.text &&
            attachments.size == other.attachments.size && attachments.indices.all { attachments[it] === other.attachments[it] }
    }
    private data class Binding(val field: java.lang.reflect.Field, val original: Any, val wrapper: Any)
}
