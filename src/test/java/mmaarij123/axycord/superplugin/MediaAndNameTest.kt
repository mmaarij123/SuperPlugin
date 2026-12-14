package mmaarij123.axycord.superplugin

import android.graphics.Typeface
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class MediaAndNameTest {
    @Test fun revealPreservesTheNativeClickAndDoesNotReblurOnSameMessage() {
        val app = RuntimeEnvironment.getApplication()
        val image = FrameLayout(app)
        val media = View(app)
        var nativeTaps = 0
        media.setOnClickListener { nativeTaps++ }
        image.addView(media)
        val blur = NsfwBlur()
        blur.bindMedia(image, 100, true)
        assertEquals(2, image.childCount)
        image.getChildAt(1).performClick()
        assertEquals(0, nativeTaps)
        assertEquals(1, image.childCount)
        media.performClick()
        assertEquals(1, nativeTaps)
        blur.bindMedia(image, 100, true)
        assertEquals(1, image.childCount)
        blur.bindMedia(image, 101, true)
        assertEquals(2, image.childCount)
        blur.bindMedia(image, 102, false)
        assertEquals(1, image.childCount)
        blur.bindMedia(image, 103, true)
        blur.clear()
        assertEquals(1, image.childCount)
    }

    @Test fun protectingARecycledNameRestoresThemeTypeface() {
        val name = TextView(RuntimeEnvironment.getApplication())
        name.typeface = Typeface.DEFAULT
        val original = name.typeface
        val fonts = FontViews().apply { main = Typeface.SERIF }
        fonts.applyTo(name)
        assertNotEquals(original, name.typeface)
        fonts.protectName(name, true)
        assertSame(original, name.typeface)
        fonts.applyTo(name)
        assertSame(original, name.typeface)
        fonts.protectName(name, false)
        assertNotEquals(original, name.typeface)
    }
}
