package com.aalish.tessera.widgets.home

import android.graphics.RectF
import com.aalish.tessera.core.data.Task
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Row
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.min

/** To-do list. Rows scroll and check off right on the home screen. */
val tasksSpec = WidgetSpec(
    id = "tasks", name = "Tasks", category = Category.Personal,
    blurb = "A scrolling to-do list you can tick off without opening anything.",
    cols = 3, rows = 3, minCols = 1, minRows = 1,
    styles = listOf(StyleSpec("list", "List"), StyleSpec("cards", "Cards"), StyleSpec("next", "Next up")),
    options = listOf(
        OptionSpec.Text("title", "Title", "Today"),
        OptionSpec.Toggle("done", "Show finished tasks", true),
    ),
    needs = setOf(Need.Tasks),
) {
    val open = d.tasks.filter { !it.done }
    val shown = if (cfg.flag("done", true)) open + d.tasks.filter { it.done } else open
    description = "${open.size} tasks left"
    when {
        s < 100 || (style != "next" && h < 120 && w < 150) -> tile(open)
        style == "next" -> next(open)
        else -> list(open, shown, cards = style == "cards")
    }
}

private fun Scene.tile(open: List<Task>) {
    val size = fit("${open.size}", w - pad * 2, h * 0.34f, 700)
    if (wide) {
        textMid("${open.size}", pad + 4, cy, size, c.accent, weight = 700, voice = Voice.Display)
        val x = pad + 14 + measure("${open.size}", size, 700, Voice.Display)
        val t = open.firstOrNull()?.text ?: "All done"
        val hh = paragraph(t, x, 0f, w - x - pad, 14f, maxLines = 2, weight = 500, measureOnly = true)
        paragraph(t, x, cy - hh / 2, w - x - pad, 14f, maxLines = 2, weight = 500)
    } else {
        val sz = fit("${open.size}", w - pad * 2, min(h * 0.4f, s * 0.56f), 700)
        val dh = digitH(sz, 700)
        val top = cy - (dh + 17) / 2
        text("${open.size}", cx, top + dh, sz, c.accent, Align.Center, 700, Voice.Display)
        text(if (open.size == 1) "task" else "tasks", cx, top + dh + 16, 12f, c.dim, Align.Center)
    }
    tap(RectF(0f, 0f, w, h), Action.Page("tasks"), cfg.corner)
}

private fun Scene.next(open: List<Task>) {
    val a = area
    val first = open.firstOrNull()
    tap(RectF(0f, 0f, w, h), Action.Page("tasks"), cfg.corner)
    if (first == null) {
        circle(cx, cy - 14, 24f, c.soft); icon("task_alt", cx, cy - 14, 26f, c.onSoft, true)
        text("All done", cx, cy + 34, 15f, align = Align.Center, weight = 600)
        return
    }
    val r = 17f
    circle(a.left + r, a.bottom - r, r, c.accent)
    icon("check", a.left + r, a.bottom - r, 22f, c.onAccent)
    text(if (open.size > 1) "${open.size - 1} more" else "Last one", a.right, a.bottom - r + 4.5f, 13f, c.dim, Align.End)
    val boxH = a.height() - r * 2 - 10
    val sz = fitParagraph(first.text, a.width(), boxH, 14f, 40f, 600, Voice.Display, 1.05f)
    paragraph(first.text, a.left, a.top, a.width(), sz, weight = 600, voice = Voice.Display, lineHeight = 1.05f, maxLines = (boxH / sz).toInt().coerceAtLeast(1))
    tap(RectF(0f, a.bottom - r * 2 - 8, a.left + r * 2 + 14, h), Action.TaskToggle(first.id), 24f)
}

private fun Scene.list(open: List<Task>, shown: List<Task>, cards: Boolean) {
    val a = area
    val head = if (h > 130) 30f else 0f
    if (head > 0) {
        text(cfg.opt("title", "Today").ifBlank { "Today" }, a.left + 2, a.top + 17, 18f, weight = 700, voice = Voice.Display, maxW = a.width() - 76)
        val r = 15f
        circle(a.right - r, a.top + 12, r, c.accent); icon("add", a.right - r, a.top + 12, 20f, c.onAccent)
        text("${open.size}", a.right - r * 2 - 10, a.top + 17, 14f, c.dim, Align.End, 600)
        tap(RectF(0f, 0f, w - 60, a.top + head), Action.Page("tasks"))
        tap(RectF(a.right - r * 2 - 6, a.top - 8, a.right + 6, a.top + 32), Action.Page("tasks/add"), 20f)
    }
    val body = RectF(a.left, a.top + head + if (head > 0) 6 else 0, a.right, h - pad * 0.6f)
    if (shown.isEmpty()) {
        text("Nothing to do", cx, body.centerY() + 5, 14f, c.dim, Align.Center)
        tap(body, Action.Page("tasks/add"))
        return
    }
    val rowH = if (cards) 46f else 38f
    list(body, shown.map { t ->
        Row(rowH, Action.TaskToggle(t.id)) {
            if (cards) tile(RectF(0f, 0f, w, h), if (t.done) c.tile.let { it and 0xFFFFFF or ((it ushr 24) / 2 shl 24) } else c.tile, 14f)
            val x = if (cards) 23f else 11f
            if (t.done) { circle(x, cy, 10f, c.accent); icon("check", x, cy, 15f, c.onAccent) } else ring(x, cy, 9f, 2f, c.faint)
            val tw = textMid(t.text, x + 20, cy, 14.5f, if (t.done) c.dim else c.text, maxW = w - x - 30)
            if (t.done) line(x + 20, cy + 0.5f, x + 20 + tw, cy + 0.5f, 1.2f, c.dim)
        }
    }, gap = if (cards) 6f else 0f)
}
