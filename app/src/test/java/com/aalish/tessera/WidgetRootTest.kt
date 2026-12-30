package com.aalish.tessera

import android.graphics.Rect
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ListView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetRootTest {
    /** How the OxygenOS launcher looks for a list under the finger: into the first layout that holds the point, never back out. */
    private fun findsList(host: ViewGroup, x: Int, y: Int): Boolean {
        var g = host
        var left = 0
        var top = 0
        while (true) {
            val v = (0 until g.childCount).map(g::getChildAt).firstOrNull {
                it.visibility != View.GONE && Rect(left + it.left, top + it.top, left + it.right, top + it.bottom).contains(x, y) && it is ViewGroup
            } as ViewGroup? ?: return false
            if (v is ListView) return true
            left += v.left; top += v.top
            g = v
        }
    }

    @Test
    fun oxygenOsFindsTheList() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val host = FrameLayout(ctx)
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_root, host, false)
        host.addView(root)
        val box = root.findViewById<View>(R.id.list_box)
        box.visibility = View.VISIBLE
        host.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY))
        host.layout(0, 0, 600, 900)
        assertTrue("a swipe on the list would open the app drawer", findsList(host, 300, 500))
        assertTrue("whole-widget taps would cover the list", box.z > root.findViewById<View>(R.id.live).z)
        assertTrue("the list would cover the buttons", root.findViewById<View>(R.id.over).z > box.z)
    }
}
