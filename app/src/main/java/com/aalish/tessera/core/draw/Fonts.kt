package com.aalish.tessera.core.draw

import android.content.Context
import android.graphics.Typeface
import com.aalish.tessera.R
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

object Fonts {
    private val byId = FONT_TABLE.associateBy { it.id }
    private val faces = ConcurrentHashMap<Int, Typeface>()

    /** Families whose letterforms stay readable at 11-14dp; the others hand labels over to Flex. */
    private val textFamilies = setOf("flex", "round", "swiss", "space", "mono", "tech", "soft", "condensed")

    fun family(id: String): FontFamilyDef = byId[id] ?: FONT_TABLE.first()
    fun labelFamily(id: String): FontFamilyDef = if (id in textFamilies) family(id) else family("flex")

    fun face(family: FontFamilyDef, weight: Int): FontFace = family.faces.minBy { abs(it.weight - weight) }

    fun typeface(ctx: Context, res: Int): Typeface = faces.getOrPut(res) { ctx.resources.getFont(res) }
    fun icons(ctx: Context, fill: Boolean): Typeface = typeface(ctx, if (fill) R.font.f_icons_fill else R.font.f_icons_line)
}
