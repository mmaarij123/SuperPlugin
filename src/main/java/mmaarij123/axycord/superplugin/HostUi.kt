package mmaarij123.axycord.superplugin

import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.PathShape
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.core.graphics.PathParser
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.discord.R

// Same vector as assets/superplugin.svg, drawn in the host toolbar's current tint.
private const val LOGO = "M15.8 3 13 7H8.6a1.6 1.6 0 0 0-.3 3.17l6.5 1.23A4.82 4.82 0 0 1 14 21H2l3-4h9a.85.85 0 0 0 .16-1.68l-6.6-1.26A5.58 5.58 0 0 1 8.6 3Z M19 1l1.24 3.76L24 6l-3.76 1.24L19 11l-1.24-3.76L14 6l3.76-1.24Z"

internal class HostUi(private val plugin: SuperPlugin) : FragmentManager.FragmentLifecycleCallbacks() {
    private var shortcut: View? = null
    private val dialogs = mutableMapOf<DialogFragment, Sheet>()

    fun toolbar(root: View) {
        val search = root.findViewById<View>(R.id.menu_settings_search)
        val bar = search?.parent?.parent as? Toolbar
        if (shortcut != null && shortcut?.parent === bar && bar != null) return
        shortcut?.removeFromParent()
        shortcut = null
        if (bar == null) return
        val button = bar.context.iconButton("SuperPlugin") {
            plugin.scope.dialogs.page("SuperPlugin", "Settings") { plugin.settingsView(it, inset = false) }
        }
        button.setImageDrawable(ShapeDrawable(PathShape(PathParser.createPathFromPathData(LOGO), 24f, 24f)).apply {
            intrinsicWidth = bar.dp(24)
            intrinsicHeight = bar.dp(24)
        })
        bar.addView(button, Toolbar.LayoutParams(bar.dp(48), bar.dp(48), Gravity.END or Gravity.CENTER_VERTICAL))
        shortcut = button
    }

    override fun onFragmentResumed(fm: FragmentManager, f: Fragment) {
        if (f is DialogFragment && f !in dialogs) {
            val view = f.dialog?.window?.decorView ?: f.view ?: return
            dialogs[f] = Sheet(view, f)
        }
    }

    override fun onFragmentViewDestroyed(fm: FragmentManager, f: Fragment) {
        if (f is DialogFragment) dialogs.remove(f)?.close()
    }

    fun attach(fm: FragmentManager) {
        fm.registerFragmentLifecycleCallbacks(this, true)
        fun visit(manager: FragmentManager) {
            for (fragment in manager.fragments) if (fragment.isAdded) {
                if (fragment.isResumed) onFragmentResumed(manager, fragment)
                visit(fragment.childFragmentManager)
            }
        }
        visit(fm)
    }

    fun refresh() = dialogs.values.forEach { it.onGlobalLayout() }

    fun detach(fm: FragmentManager?) {
        fm?.unregisterFragmentLifecycleCallbacks(this)
        dialogs.values.forEach { it.close() }
        dialogs.clear()
        shortcut?.removeFromParent()
        shortcut = null
    }

    // The actions are inflated from a ViewStub only after the guild has loaded.
    private inner class Sheet(val root: View, val dialog: DialogFragment) : ViewTreeObserver.OnGlobalLayoutListener {
        private val id = dialog.arguments?.getLong("com.discord.intent.extra.EXTRA_GUILD_ID") ?: 0L
        private var row: View? = null
        init {
            root.viewTreeObserver.addOnGlobalLayoutListener(this)
            onGlobalLayout()
        }
        override fun onGlobalLayout() {
            if (!plugin.active(Feature.INFO)) {
                row?.removeFromParent()
                row = null
            } else if (id > 0 && row?.parent == null) {
                root.findViewById<TextView>(R.id.guild_profile_sheet_mark_as_read)?.let { mark ->
                    row = insertInfo(mark) {
                        dialog.dismissAllowingStateLoss()
                        showServer(plugin.scope, id, false)
                    }
                }
            }
            plugin.fonts.applyTo(root)
        }
        fun close() {
            root.viewTreeObserver.takeIf { it.isAlive }?.removeOnGlobalLayoutListener(this)
            row?.removeFromParent()
        }
    }
}

internal fun insertInfo(mark: TextView, open: () -> Unit): TextView {
    val group = mark.parent as ViewGroup
    val row = TextView(mark.context, null, 0, R.style.MessageMenu_Row).apply {
        text = "Server Info"
        typeface = mark.typeface
        setOnClickListener { open() }
    }
    group.addView(row, group.indexOfChild(mark) + 1, ViewGroup.LayoutParams(-1, -2))
    return row
}

private fun View.removeFromParent() = (parent as? ViewGroup)?.removeView(this)
