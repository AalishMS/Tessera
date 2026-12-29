package com.aalish.tessera.core.draw

import android.graphics.Bitmap
import android.graphics.RectF
import com.aalish.tessera.core.model.Action

enum class Align { Start, Center, End }

/** Which typeface a string uses. */
enum class Voice {
    /** Big, characterful text: times, dates, headline numbers. Follows the user's font choice. */
    Display,
    /** Everything that must stay readable when small. Falls back to Flex for decorative fonts. */
    Label,
}

/** Looping overlays that play on the home screen without waking the app. */
enum class Anim { Equalizer, Pulse, Rays, Rain, Snow }

/** Native pieces the launcher runs by itself, collected while a face draws. All coordinates are pixels. */
class LiveSink {
    class Text(
        val p24: String?, val p12: String?, val zone: String?,
        val left: Float, val right: Float, val top: Float, val sizePx: Float,
        val color: Int, val align: Align, val layout: Int,
        /** Set for chronometers only. */
        val chronoBase: Long = 0, val countDown: Boolean = false,
    )
    class Analog(val left: Float, val top: Float, val size: Int, val zone: String?, val hour: Bitmap, val minute: Bitmap, val second: Bitmap?)
    class Tap(val rect: RectF, val action: Action, val radius: Float)
    class Motion(val rect: RectF, val anim: Anim, val color: Int)
    class ListRow(val bitmap: Bitmap, val action: Action)
    class ListArea(val rect: RectF, val gapPx: Int, val rows: List<ListRow>, val launches: Boolean)

    val texts = ArrayList<Text>()
    val analogs = ArrayList<Analog>()
    val taps = ArrayList<Tap>()
    val motions = ArrayList<Motion>()
    var list: ListArea? = null
}

/** One row of a scrolling list. [draw] runs in its own scene, [height] units tall and as wide as the list. */
class Row(val height: Float, val action: Action = Action.None, val draw: Scene.() -> Unit)
