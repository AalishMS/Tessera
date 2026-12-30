package com.aalish.tessera.widgets.home

import android.graphics.RectF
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
    styles = listOf(StyleSpec("fill", "Fill")),
    options = listOf(OptionSpec.Text("text", "Note", "Buy oranges. Ring Dad. Take the long way home.", "Write something", 5)),
    defaults = { it.copy(backdrop = Backdrop.Tonal) },
) {
    val t = cfg.opt("text", "Buy oranges. Ring Dad. Take the long way home.").ifBlank { "Tap to write" }
    description = t
    val a = area
    // One cell is narrower than most long words, and a smaller word beats a cut one.
    val set = setWords(t, a.width(), a.height(), if (w < 90) 8.5f else 11f, 72f)
    // A note starts at the top like handwriting, unless it is a single line in a shallow strip.
    drawWords(set, a, if (set.lines.size == 1 || h < 110) a.centerY() - set.height / 2 else a.top + set.cap * 0.1f) { l, i, n -> set.isEnd(l, i, n) }
    tap(RectF(0f, 0f, w, h), Action.Edit, cfg.corner)
}
