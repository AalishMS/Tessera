package com.aalish.tessera.widgets.home

import android.graphics.RectF
import com.aalish.tessera.core.data.Task
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Row
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Sprite
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.max
import kotlin.math.min

/** To-do list. Rows scroll and check off right on the home screen. */
val tasksSpec = WidgetSpec(
    id = "tasks", name = "Tasks", category = Category.Personal,
    blurb = "A scrolling to-do list you can tick off without opening anything.",
    cols = 3, rows = 3, minCols = 1, minRows = 1,
    styles = listOf(StyleSpec("list", "List"), StyleSpec("next", "Next up")),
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
        else -> list(open, shown)
    }
}

/** Checkboxes drawn cell by cell: round ones for dots, square ones for pixels. */
private val ROUND = Sprite("..#####..", ".#.....#.", "#.......#", "#.......#", "#.......#", "#.......#", "#.......#", ".#.....#.", "..#####..")
/** Dots cannot show a hole one cell wide, so there a finished task is the tick alone. */
private val ROUND_DONE = Sprite(".........", "........#", ".......##", "......##.", "#....##..", "##..##...", ".####....", "..##.....", ".........")
private val SQUARE = Sprite("#########", "#.......#", "#.......#", "#.......#", "#.......#", "#.......#", "#.......#", "#.......#", "#########")
private val SQUARE_DONE = Sprite("#########", "#########", "#######.#", "######.##", "#.###.###", "##.#.####", "###.#####", "#########", "#########")

private fun Scene.box(x: Float, y: Float, size: Float, done: Boolean, color: Int) {
    when {
        grainy -> sprite(if (dotted) (if (done) ROUND_DONE else ROUND) else if (done) SQUARE_DONE else SQUARE, x, y, size, color, color, color)
        done -> { circle(x, y, size / 2, color); icon("check", x, y, size * 0.76f, c.bg or (0xFF shl 24)) }
        else -> ring(x, y, size / 2 - 1, max(2f, size * 0.09f), color)
    }
}

/** Small sizes: how many are left and the one to do now. */
private fun Scene.tile(open: List<Task>) {
    tap(RectF(0f, 0f, w, h), Action.Page("tasks"), cfg.corner)
    val n = "${open.size}"
    if (wide) {
        val sz = fit("88".take(n.length.coerceAtLeast(1)), h * 0.62f, h * 0.5f, 700)
        val x0 = pad + if (bare) 0f else 6f
        val nw = textMid(n, x0, cy, sz, c.pop, weight = 700, voice = Voice.Display)
        val r = RectF(x0 + nw + max(14f, h * 0.18f), pad, w - pad, h - pad)
        val set = setWords(open.firstOrNull()?.text ?: "All done", r.width(), r.height(), 12f, 26f)
        drawWords(set, r, cy - set.height / 2)
        return
    }
    val sz = fit(n, w - pad * 2, min(h * 0.5f, s * 0.6f), 700)
    val dh = digitH(sz, 700)
    val top = cy - (dh + 19) / 2
    text(n, cx, top + dh, sz, c.pop, Align.Center, 700, Voice.Display)
    text(if (open.size == 1) "task" else "tasks", cx, top + dh + 18, 12.5f, c.dim, Align.Center)
}

private fun Scene.next(open: List<Task>) {
    val a = area
    val first = open.firstOrNull()
    tap(RectF(0f, 0f, w, h), Action.Page("tasks"), cfg.corner)
    val k = if (h > 170) 36f else 30f
    if (first == null) {
        val set = setWords("All done", a.width(), a.height() - k - 10, 14f, 60f)
        drawWords(set, a, a.top)
        box(a.left + k / 2, a.bottom - k / 2, k, true, c.pop)
        return
    }
    val y = a.bottom - k / 2
    box(a.left + k / 2, y, k, false, c.pop)
    textMid(if (open.size > 1) "${open.size - 1} more" else "Last one", a.right, y, 14f, c.dim, Align.End)
    val set = setWords(first.text, a.width(), a.height() - k - 18, 13f, 60f)
    drawWords(set, a, a.top + 2)
    tap(RectF(0f, y - k / 2 - 8, a.left + k + 14, h), Action.TaskToggle(first.id), 24f)
}

private fun Scene.list(open: List<Task>, shown: List<Task>) {
    val a = area
    val title = cfg.opt("title", "Today").ifBlank { "Today" }
    val count = "${open.size}"
    val body: RectF
    if (w > 250 && h in 120f..230f) {
        // Wide and low: the count takes the empty side and the rows get the full height.
        val lw = min(a.width() * 0.3f, 104f)
        val sz = fit("88", lw * 0.92f, a.height() * 0.42f, 700)
        text(title, a.left + 1, a.top + 13, 16f, c.dim, weight = 600, maxW = lw)
        text(count, a.left, a.top + 28 + digitH(sz, 700), sz, c.pop, weight = 700, voice = Voice.Display)
        icon("add", a.left + 12, a.bottom - 12, 24f, c.text)
        tap(RectF(0f, 0f, a.left + lw, a.bottom - 34), Action.Page("tasks"))
        tap(RectF(0f, a.bottom - 34, a.left + lw, h), Action.Page("tasks/add"), 20f)
        val x = a.left + lw + 10
        rule(x, a.top, x, a.bottom)
        body = RectF(x + 14, a.top - 4, a.right, h - pad * 0.6f)
    } else {
        val head = if (h > 130) 34f else 0f
        if (head > 0) {
            fun room(size: Float) = a.width() - (if (size < 20f) 33 else 40) - measure(count, size, 700, Voice.Display)
            val big = listOf(22f, 17f, 14.5f).let { all -> all.firstOrNull { measure(title, it, 700, Voice.Display) <= room(it) } ?: all.last() }
            val tw = text(title, a.left + 1, a.top + 18, big, weight = 700, voice = Voice.Display, maxW = room(big))
            text(count, a.left + tw + if (big < 20f) 7 else 10, a.top + 18, big, c.pop, weight = 700, voice = Voice.Display)
            icon("add", a.right - 12, a.top + 10, 24f, c.text)
            tap(RectF(0f, 0f, w - 60, a.top + head), Action.Page("tasks"))
            tap(RectF(a.right - 34, a.top - 10, a.right + 8, a.top + 32), Action.Page("tasks/add"), 20f)
        }
        body = RectF(a.left, a.top + head, a.right, h - pad * 0.6f)
    }
    if (shown.isEmpty()) {
        textMid("Nothing to do", body.left, body.centerY(), 15f, c.dim, maxW = body.width())
        tap(body, Action.Page("tasks/add"))
        return
    }
    val size = if (w < 150) 13f else 15f
    val x = if (w < 150) 25f else 29f
    list(body, shown.map { t ->
        // Narrow widgets wrap a long task rather than cutting it.
        val two = measure(t.text, size) > body.width() - x - 2
        val tall = if (two) paragraph(t.text, x, 0f, body.width() - x, size, weight = 500, maxLines = 3, measureOnly = true) + 18 else 38f
        Row(tall, Action.TaskToggle(t.id)) {
            val ink = if (t.done) c.dim else c.text
            box(10f, cy, 19f, t.done, if (t.done) c.dim else c.text)
            if (two) { val hh = paragraph(t.text, x, 0f, w - x, size, weight = 500, maxLines = 3, measureOnly = true); paragraph(t.text, x, cy - hh / 2, w - x, size, ink, weight = 500, maxLines = 3) }
            else {
                val tw = textMid(t.text, x, cy, size, ink, maxW = w - x)
                if (t.done && !grainy) line(x, cy + 0.5f, x + tw, cy + 0.5f, 1.2f, c.dim)
            }
        }
    }, gap = 0f)
}
