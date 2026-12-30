package com.aalish.tessera

import com.aalish.tessera.core.data.Sky
import com.aalish.tessera.core.draw.ICON_CODEPOINTS
import com.aalish.tessera.core.draw.MOONS
import com.aalish.tessera.core.draw.SKY_LARGE
import com.aalish.tessera.core.draw.SKY_SMALL
import com.aalish.tessera.core.draw.SPRITES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpritesTest {
    private val sets = mapOf("icon" to SPRITES, "small sky" to SKY_SMALL, "large sky" to SKY_LARGE, "moon" to MOONS.withIndex().associate { "${it.index}" to it.value })

    @Test fun rowsAreEvenAndLegal() = sets.forEach { (set, sprites) ->
        // One grid per set, so pictures side by side get the same cell size.
        assertEquals("$set grid", 1, sprites.values.map { it.w to it.h }.toSet().size)
        sprites.forEach { (name, s) ->
            assertTrue("$set $name has uneven rows", s.rows.all { it.length == s.w })
            assertTrue("$set $name has an unknown mark", s.rows.all { row -> row.all { it in ".#+o" } })
            assertTrue("$set $name is empty", s.rows.any { row -> row.any { it != '.' } })
        }
    }

    @Test fun iconNamesExist() = assertEquals(emptySet<String>(), SPRITES.keys - ICON_CODEPOINTS.keys)

    @Test fun everySkyHasDayAndNight() = Sky.entries.forEach { sky ->
        for (key in listOf(sky.name, "${sky.name}_night")) {
            assertTrue("$key missing at reading size", key in SKY_SMALL)
            assertTrue("$key missing at hero size", key in SKY_LARGE)
        }
    }

    @Test fun eightMoons() = assertEquals(8, MOONS.size)
}
