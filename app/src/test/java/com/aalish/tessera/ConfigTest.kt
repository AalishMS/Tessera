package com.aalish.tessera

import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.ConfigFormat
import com.aalish.tessera.core.model.Grain
import com.aalish.tessera.core.model.Looks
import com.aalish.tessera.core.model.WidgetConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Widgets already on people's home screens must keep loading after the config changes. */
class ConfigTest {
    private fun read(s: String) = WidgetConfig.json.decodeFromString(ConfigFormat, s)

    @Test fun retiredMaterialsBecomeTonal() {
        assertEquals(Backdrop.Tonal, read("""{"kind":"date","backdrop":"Vivid"}""").backdrop)
        assertEquals(Backdrop.Tonal, read("""{"kind":"date","backdrop":"Gradient"}""").backdrop)
        assertEquals(Backdrop.Glass, read("""{"kind":"date","backdrop":"Glass"}""").backdrop)
    }

    @Test fun unknownValuesFallBackInsteadOfLosingTheWidget() {
        assertEquals(Backdrop.Solid, read("""{"kind":"date","backdrop":"Marble"}""").backdrop)
    }

    @Test fun oldDotAndPixelWidgetsGetTheirGrain() {
        val dots = read("""{"kind":"date","font":"dot","palette":"Mono","weight":900}""")
        assertEquals(Grain.Dots, dots.grain); assertEquals(WidgetConfig.POP_RED, dots.pop); assertEquals(0, dots.weight)
        val pixel = read("""{"kind":"date","font":"pixel"}""")
        assertEquals(Grain.Pixels, pixel.grain); assertNull(pixel.pop)
        assertEquals(Grain.Smooth, read("""{"kind":"date","font":"flex"}""").grain)
    }

    @Test fun aChosenGrainIsLeftAlone() {
        val c = WidgetConfig("date", font = "dot", grain = Grain.Smooth, pop = 0xFF00FF00.toInt())
        assertEquals(c, read(WidgetConfig.json.encodeToString(ConfigFormat, c)))
    }

    @Test fun everyLookSurvivesSaving() = Looks.builtIn.forEach { assertEquals(it.name, it.config, read(WidgetConfig.json.encodeToString(ConfigFormat, it.config))) }
}
