package com.aalish.tessera.widgets.home

import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.min

private const val HINT = "Try {day}, {date}, {month}, {year}, {time}, {battery}"

/** Fills in the live words people can write between braces. */
private fun Scene.live(t: String): String {
    if ("{time}" in t) staleAfter(Refresh.Minute)
    return t.replace("{day}", format("EEEE")).replace("{date}", format("d")).replace("{month}", format("MMMM")).replace("{year}", format("yyyy"))
        .replace("{time}", format(hourPattern("HH:mm", "h:mm"))).replace("{battery}", "${d.battery?.level ?: 0}%")
}

/** Your own words set like a poster. */
val wordsSpec = WidgetSpec(
    id = "words", name = "Lettering", category = Category.Personal,
    blurb = "Your own words, set like a poster. They can hold live values.",
    cols = 3, rows = 2,
    styles = listOf(StyleSpec("poster", "Poster"), StyleSpec("plain", "Plain"), StyleSpec("round", "Round")),
    options = listOf(
        OptionSpec.Text("text", "Words", "Good things take {day}", HINT, 2),
        OptionSpec.Choice("side", "Align", listOf("start" to "Left", "center" to "Center", "end" to "Right"), "start"),
        OptionSpec.Choice("icon", "Icon in the middle", listOf("star_shine", "favorite", "eco", "bolt", "music_note", "local_cafe", "rocket", "pets", "sunny", "moon_stars", "sports_esports", "code", "flight", "home").filter { it in com.aalish.tessera.core.draw.ICON_CODEPOINTS }.map { it to it }, "star_shine"),
    ),
    needs = setOf(Need.Battery), refresh = Refresh.Quarter,
    defaults = { it.copy(backdrop = Backdrop.Clear, weight = 700) },
) {
    val t = live(cfg.opt("text", "Good things take {day}")).ifBlank { "Tap to write" }.trim()
    description = t
    tap(RectF(0f, 0f, w, h), Action.Edit, cfg.corner)
    val al = when (cfg.opt("side", "start")) { "center" -> Align.Center; "end" -> Align.End; else -> Align.Start }
    when (style) { "round" -> round(t); "plain" -> plain(t, al); else -> poster(t, al) }
}

private fun Scene.plain(t: String, al: Align) {
    val a = area
    val sz = fitParagraph(t, a.width(), a.height(), 12f, 120f, 700, Voice.Display, 1.02f)
    val hh = paragraph(t, 0f, 0f, a.width(), sz, weight = 700, voice = Voice.Display, lineHeight = 1.02f, measureOnly = true)
    paragraph(t, a.left, a.centerY() - hh / 2, a.width(), sz, align = al, weight = 700, voice = Voice.Display, lineHeight = 1.02f)
}

/** Breaks the words into lines and sets every line to the full width, so sizes differ the way they do on a poster. */
private fun Scene.poster(t: String, al: Align) {
    val a = area
    val words = t.split(' ', '\n').filter { it.isNotBlank() }
    if (words.isEmpty()) return
    fun len(s: String) = measure(s, 100f, 700, Voice.Display)
    val cap = digitH(100f, 700)
    fun lines(n: Int): List<String> {
        // Dynamic split that keeps line widths as even as possible.
        val m = words.size
        val best = Array(n + 1) { FloatArray(m + 1) { Float.MAX_VALUE } }
        val cut = Array(n + 1) { IntArray(m + 1) }
        best[0][0] = 0f
        for (k in 1..n) for (j in k..m) for (i in k - 1 until j) {
            if (best[k - 1][i] == Float.MAX_VALUE) continue
            val v = maxOf(best[k - 1][i], len(words.subList(i, j).joinToString(" ")))
            if (v < best[k][j]) { best[k][j] = v; cut[k][j] = i }
        }
        val out = ArrayDeque<String>()
        var j = m
        for (k in n downTo 1) { out.addFirst(words.subList(cut[k][j], j).joinToString(" ")); j = cut[k][j] }
        return out.toList()
    }
    fun sizes(ls: List<String>): Pair<List<Float>, Float> {
        val s0 = ls.map { min(a.width() / len(it) * 100, a.height() * 0.62f / cap * 100) }
        val gap = 0.3f
        val total = s0.sumOf { (it * cap / 100 * (1 + gap)).toDouble() }.toFloat() - s0.last() * cap / 100 * gap
        val k = min(1f, a.height() * 0.96f / total)
        return s0.map { it * k } to total * k
    }
    // The split that covers the most of the area wins.
    val ls = (1..min(words.size, 6)).map { lines(it) }.maxBy { l -> val (z, _) = sizes(l); l.indices.sumOf { (len(l[it]) * z[it] / 100 * z[it]).toDouble() } }
    val (z, total) = sizes(ls)
    // Descenders of the last line need a little room of their own.
    var y = a.centerY() - total / 2
    ls.forEachIndexed { i, l ->
        val hh = z[i] * cap / 100
        y += hh
        val x = when (al) { Align.Start -> a.left; Align.Center -> a.centerX(); Align.End -> a.right }
        text(l, x, y, z[i], if (i % 2 == 1 && ls.size > 1) c.accent else c.text, al, 700, Voice.Display)
        y += hh * 0.3f
    }
}

private fun Scene.round(t: String) {
    val r0 = s / 2 - pad
    var size = min(r0 * 0.34f, 30f)
    val r = r0 - size * 0.78f
    val around = Math.PI.toFloat() * 2 * r
    val one = "$t "
    // Repeat the phrase until the circle closes, then nudge the size so it closes exactly.
    val at = measure(one, size, 700, Voice.Display, tracking = 0.05f)
    val n = (around / at).toInt().coerceAtLeast(1)
    size *= (around / (at * n)).coerceAtMost(1.35f)
    val dots = List(n) { t }.joinToString("  ") + if (n > 1) "  " else ""
    val fin = measure(dots, size, 700, Voice.Display, tracking = 0.05f)
    textAround(dots, cx, cy, r, if (n == 1) 0f else 180f, size * min(1f, around / fin), c.text, 700, tracking = 0.05f)
    val q = r - size * 0.5f
    if (q > 14) { circle(cx, cy, q * 0.66f, c.soft); icon(cfg.opt("icon", "star_shine").takeIf { it in com.aalish.tessera.core.draw.ICON_CODEPOINTS } ?: "star_shine", cx, cy, q * 0.72f, c.onSoft, true) }
}

private val lines = listOf(
    "Start before you feel ready.", "Small steps still cover ground.", "Do the hard thing first. Coffee second.", "Nobody is keeping score.", "Close three tabs. You know which.",
    "Be the calm one in the room.", "Finish something today, however small.", "Water, then screens.", "It can be good without being perfect.", "Go outside. The sky is different today.",
    "Text the friend you just thought of.", "Slow is smooth.", "Say no to one thing.", "You have done harder things on less sleep.", "Read ten pages.", "Leave the phone in the other room.",
    "Rest counts as progress.", "Make it work, then make it lovely.", "Ask the simple question.", "Stand up. Shoulders down. Breathe.", "The first draft only has to exist.", "Eat something green.",
    "Notice one beautiful thing on the way.", "Lower the bar and begin.", "You are allowed to change your mind.", "Fewer plans, more afternoons.", "Tidy one drawer.", "Be curious before you are certain.",
    "What would make today enough?", "Listen all the way to the end.", "Take the stairs, take your time.", "Call home.", "Keep the promise you made to yourself.", "Let it be easy.", "One thing at a time, all day.",
    "Your pace is a fine pace.", "Try it badly, once.", "Leave a little earlier than you need to.", "Someone is glad you exist.", "Put it on paper.", "Stretch like a cat.", "Good enough, shipped.",
    "Spend it on what lasts.", "Do less, and mean it.", "Today is a whole day.", "The boring habit is the magic one.", "Let the kettle boil. Do nothing else.", "Pick the window seat.",
    "Learn one new word.", "You can start again at any hour.", "Plant something.", "Speak kindly, especially inside.", "Look up more often.", "Ten quiet minutes. Take them.",
    "Mistakes are how the map gets drawn.", "Cook the long recipe.", "Be early to bed for once.", "Turn the volume down, then up.", "Give the compliment out loud.", "Enough is a lovely amount.",
)

/** A short line for the day. Tap it for another. */
val dailySpec = WidgetSpec(
    id = "daily", name = "Daily line", category = Category.Personal,
    blurb = "A short nudge for the day. Tap for another.",
    cols = 3, rows = 2,
    styles = listOf(StyleSpec("big", "Big"), StyleSpec("card", "Card")),
    defaults = { it.copy(font = "soft") },
) {
    val i = Math.floorMod(d.today.toEpochDay().toInt() * 7 + stateInt("skip"), lines.size)
    val t = lines[i]
    description = t
    val a = area
    if (style == "card" && h > 100) {
        val q = min(38f, s * 0.26f)
        icon("format_quote", a.left + q * 0.42f, a.top + q * 0.36f, q, c.accent, true)
        val box = RectF(a.left, a.top + q * 0.95f, a.right, a.bottom)
        val sz = fitParagraph(t, box.width(), box.height(), 12f, 30f, 500, Voice.Display, 1.15f)
        val hh = paragraph(t, 0f, 0f, box.width(), sz, weight = 500, voice = Voice.Display, lineHeight = 1.15f, measureOnly = true)
        paragraph(t, box.left, box.bottom - hh, box.width(), sz, weight = 500, voice = Voice.Display, lineHeight = 1.15f)
    } else {
        val sz = fitParagraph(t, a.width(), a.height(), 11.5f, 54f, 600, Voice.Display, 1.06f)
        val hh = paragraph(t, 0f, 0f, a.width(), sz, weight = 600, voice = Voice.Display, lineHeight = 1.06f, measureOnly = true)
        paragraph(t, a.left, a.centerY() - hh / 2, a.width(), sz, weight = 600, voice = Voice.Display, lineHeight = 1.06f)
    }
    tap(RectF(0f, 0f, w, h), Action.Bump("skip", 1), cfg.corner)
}
