package mmaarij123.axycord.superplugin

import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.method.PasswordTransformationMethod
import android.text.style.MetricAffectingSpan
import android.text.style.TypefaceSpan
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.discord.R
import com.discord.utilities.textprocessing.spans.BlockBackgroundSpan
import java.util.WeakHashMap

internal class FontViews : RecyclerView.OnChildAttachStateChangeListener {
    private val lists = WeakHashMap<RecyclerView, Boolean>()
    override fun onChildViewAttachedToWindow(view: View) = applyTo(view)
    override fun onChildViewDetachedFromWindow(view: View) = Unit

    private data class Face(val original: Typeface?, val applied: Typeface)
    private val faces = WeakHashMap<TextView, Face>()
    private val protectedNames = WeakHashMap<TextView, Boolean>()
    private val blocks = WeakHashMap<TextView, Boolean>()
    var main: Typeface? = null
    var code: Typeface? = null

    fun protectName(view: TextView, protect: Boolean) {
        protectedNames[view] = protect
        if (protect) restoreName(view) else applyTo(view)
    }

    private fun restoreName(view: TextView) {
        val old = faces.remove(view) ?: return
        if (view.typeface === old.applied) view.typeface = old.original
    }

    fun applyTo(view: View) {
        if (main == null && code == null) return
        if (view is RecyclerView && lists.put(view, true) == null) {
            view.addOnChildAttachStateChangeListener(this)
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) applyTo(view.getChildAt(i))
        } else if (view is TextView && view.transformationMethod !is PasswordTransformationMethod) {
            val current = view.typeface
            val old = faces[view]
            val defaultNameFace = R.id.display_name_style_default_typeface.takeIf { it != 0 }
                ?.let { view.getTag(it) as? Typeface }
            val hostFace = if (current === old?.applied) old?.original else current
            if (protectedNames[view] == true || (defaultNameFace != null && hostFace != defaultNameFace) ||
                (protectedNames[view] == null && view.javaClass.name == "com.discord.views.DisplayNameTextView")) {
                restoreName(view)
                return
            }
            if (old == null || current !== old.applied) {
                val mono = current == Typeface.MONOSPACE
                val base = if (mono) code else main
                if (base != null) {
                    view.typeface = Typeface.create(base, current?.style ?: Typeface.NORMAL)
                    faces[view] = Face(current, view.typeface)
                } else faces.remove(view)
            }
            if (code != null && view !is EditText) applyCode(view, code)
        }
    }

    // Add the override last so the host keeps syntax colors, copy actions and block backgrounds.
    private fun applyCode(view: TextView, face: Typeface?) {
        val text = view.text as? Spanned ?: return
        val old = text.getSpans(0, text.length, CodeFont::class.java)
        if (old.isNotEmpty() && old.all { it.face === face }) return
        val ranges = if (face == null) emptyList() else {
            val blocks = text.getSpans(0, text.length, BlockBackgroundSpan::class.java)
            if (blocks.isNotEmpty()) blocks.toList()
            else text.getSpans(0, text.length, TypefaceSpan::class.java).filter { it.family == "monospace" }
        }
        if (old.isEmpty() && ranges.isEmpty()) return
        val result = text as? Spannable ?: SpannableString(text)
        old.forEach(result::removeSpan)
        if (face != null) {
            for (span in ranges) {
                val start = text.getSpanStart(span)
                val end = text.getSpanEnd(span)
                if (start >= 0 && end > start) result.setSpan(CodeFont(face), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            blocks[view] = true
        }
        if (result !== text) view.text = result
    }

    fun reset() {
        main = null
        code = null
        lists.keys.toList().forEach { it.removeOnChildAttachStateChangeListener(this) }
        lists.clear()
        faces.forEach { (view, face) -> if (view.typeface === face.applied) view.typeface = face.original }
        faces.clear()
        blocks.keys.toList().forEach { applyCode(it, null) }
        blocks.clear()
    }

    internal class CodeFont(val face: Typeface) : MetricAffectingSpan() {
        override fun updateDrawState(tp: TextPaint) = updateMeasureState(tp)
        override fun updateMeasureState(tp: TextPaint) {
            tp.typeface = Typeface.create(face, tp.typeface?.style ?: Typeface.NORMAL)
        }
    }
}
