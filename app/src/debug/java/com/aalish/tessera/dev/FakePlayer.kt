package com.aalish.tessera.dev

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock

/** Publishes a silent media session, so the music widget can be tried without playing anything. */
class FakePlayer : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (session == null) start()
        finish()
    }

    private fun start() {
        val s = MediaSession(applicationContext, "fake").also { session = it }
        s.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = state(true)
            override fun onPause() = state(false)
            override fun onSkipToNext() { track = (track + 1) % TRACKS.size; song(); state(true) }
            override fun onSkipToPrevious() { track = (track + TRACKS.size - 1) % TRACKS.size; song(); state(true) }
        })
        song(); state(true)
        s.isActive = true
    }

    private fun song() {
        val (title, artist, colors) = TRACKS[track]
        val art = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        Canvas(art).apply {
            drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 380f, 512f, colors.first, colors.second, Shader.TileMode.CLAMP) })
            drawCircle(330f, 190f, 96f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; alpha = 210 })
        }
        session?.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, 214_000).putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art).build())
    }

    private fun state(playing: Boolean) {
        session?.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
            .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, 42_000, if (playing) 1f else 0f, SystemClock.elapsedRealtime()).build())
    }

    private companion object {
        var session: MediaSession? = null
        var track = 0
        val TRACKS = listOf(
            Triple("Paper Lanterns", "Harbour Lights", 0xFFFF8A3D.toInt() to 0xFF8E2DE2.toInt()),
            Triple("Glass Garden", "Low Orbit", 0xFF0BA360.toInt() to 0xFF073B4C.toInt()),
        )
    }
}
