package com.aalish.tessera.core.draw

import android.content.Context
import android.graphics.Typeface
import com.aalish.tessera.R
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Bundled families plus "system". Android refuses app fonts inside live widget text, so only the system family can tick
 * by itself on the home screen; every other family is drawn into the bitmap and redrawn when the minute turns.
 */
object Fonts {
    const val SYSTEM = "system"
    private val system = FontFamilyDef(SYSTEM, "System", -0.02f, listOf(300, 400, 500, 700, 900).map { FontFace(it, -it) })
    val all: List<FontFamilyDef> = FONT_TABLE + system
    private val byId = all.associateBy { it.id }
    private val faces = ConcurrentHashMap<Int, Typeface>()

    /** Families whose letterforms stay readable at 11-14dp; the others hand labels over to Flex. */
    private val textFamilies = setOf("flex", "round", "swiss", "space", "mono", "tech", "soft", "condensed", "dot", "pixel", SYSTEM)

    /** Grid families have one weight for display text and one for labels; a face's own weights would mix dot sizes. */
    fun gridWeight(family: FontFamilyDef, voice: Voice): Int = if (family.id == "pixel") (if (voice == Voice.Display) 700 else 400) else 600

    fun family(id: String): FontFamilyDef = byId[id] ?: FONT_TABLE.first()
    fun labelFamily(id: String): FontFamilyDef = if (id in textFamilies) family(id) else family("flex")

    fun face(family: FontFamilyDef, weight: Int): FontFace = family.faces.minBy { abs(it.weight - weight) }

    /** Negative ids are system weights; the names match the live layouts in res/layout/tc_*.xml. */
    fun typeface(ctx: Context, res: Int): Typeface = faces.getOrPut(res) {
        when (res) {
            -300 -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            -400 -> Typeface.create("sans-serif", Typeface.NORMAL)
            -500 -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            -700 -> Typeface.create("sans-serif", Typeface.BOLD)
            -900 -> Typeface.create("sans-serif-black", Typeface.NORMAL)
            else -> ctx.resources.getFont(res)
        }
    }
    fun icons(ctx: Context, fill: Boolean): Typeface = typeface(ctx, if (fill) R.font.f_icons_fill else R.font.f_icons_line)

    fun liveLayout(weight: Int, chrono: Boolean, shadow: Boolean): Int = when (weight) {
        300 -> if (chrono) (if (shadow) R.layout.ch_300_s else R.layout.ch_300) else (if (shadow) R.layout.tc_300_s else R.layout.tc_300)
        400 -> if (chrono) (if (shadow) R.layout.ch_400_s else R.layout.ch_400) else (if (shadow) R.layout.tc_400_s else R.layout.tc_400)
        500 -> if (chrono) (if (shadow) R.layout.ch_500_s else R.layout.ch_500) else (if (shadow) R.layout.tc_500_s else R.layout.tc_500)
        700 -> if (chrono) (if (shadow) R.layout.ch_700_s else R.layout.ch_700) else (if (shadow) R.layout.tc_700_s else R.layout.tc_700)
        else -> if (chrono) (if (shadow) R.layout.ch_900_s else R.layout.ch_900) else (if (shadow) R.layout.tc_900_s else R.layout.tc_900)
    }
}
