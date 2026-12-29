package com.aalish.tessera.widgets.home

import android.graphics.RectF
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec

/** A note whose text grows or shrinks to fill whatever size the widget has. */
val noteSpec = WidgetSpec(
    id = "note", name = "Note", category = Category.Personal,
    blurb = "Words that scale to fill the space you give them.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("fill", "Fill"), StyleSpec("paper", "Paper")),
    options = listOf(OptionSpec.Text("text", "Note", "Buy oranges. Ring Dad. Take the long way home.", "Write something", 5)),
    defaults = { it.copy(backdrop = Backdrop.Tonal) },
) {
    val a = area
    val t = cfg.opt("text", "Buy oranges. Ring Dad. Take the long way home.").ifBlank { "Tap to write" }
    description = t
    val paper = style == "paper"
    val sz = fitParagraph(t, a.width(), a.height(), 11f, if (paper) 22f else 64f, if (paper) 450 else 600, Voice.Display, 1.08f)
    val lh = if (paper) 1.3f else 1.08f
    val hh = paragraph(t, a.left, a.top, a.width(), sz, weight = if (paper) 450 else 600, voice = Voice.Display, lineHeight = lh, maxLines = (a.height() / (sz * lh)).toInt().coerceAtLeast(1))
    if (paper) {
        var y = a.top + sz * 1.32f
        while (y < a.bottom) { line(a.left, y, a.right, y, 0.8f, c.track); y += sz * 1.52f }
    }
    if (hh < 0) return@WidgetSpec
    tap(RectF(0f, 0f, w, h), Action.Edit, cfg.corner)
}
