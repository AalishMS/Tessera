package com.aalish.tessera.ui

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.draw.meter
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.render.FaceRenderer

/** A small sample of a config's panel, ink and accent. */
@Composable
fun PanelSwatch(cfg: WidgetConfig, modifier: Modifier = Modifier, text: String? = null) {
    val world = LocalWorld.current
    val ctx = LocalContext.current
    val amb = world.ambient
    Canvas(modifier) {
        val u = density
        drawIntoCanvas { cv ->
            val n = cv.nativeCanvas.save()
            cv.nativeCanvas.scale(u, u)
            val cc = cfg.copy(corner = (cfg.corner * 0.7f).coerceAtMost(22f), margin = 0f)
            Scene(ctx, cv.nativeCanvas, size.width / u, size.height / u, u, 0f, 0f, cc, FaceRenderer.colors(cc, amb), world.shop).run {
                panel()
                if (text != null) {
                    val sz = fit(text, w * 0.6f, h * if (grainy) 0.36f else 0.3f, 700)
                    textMid(text, cx, cy - h * 0.06f, sz, c.text, Align.Center, 700, Voice.Display)
                    val bw = w * if (grainy) 0.44f else 0.36f
                    meter(RectF(cx - bw / 2, h * 0.72f, cx + bw / 2, h * 0.72f + 4), 0.62f, tip = c.pop)
                }
            }
            cv.nativeCanvas.restoreToCount(n)
        }
    }
}
