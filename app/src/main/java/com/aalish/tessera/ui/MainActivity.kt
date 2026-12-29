package com.aalish.tessera.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Text("stub") }
        window.decorView.postDelayed({ com.aalish.tessera.core.provider.Pin.request(this, com.aalish.tessera.widgets.Registry.get("probe").newConfig()) }, 800)
    }
    companion object {
        fun page(ctx: Context, route: String, widget: Int = 0): Intent = Intent(ctx, MainActivity::class.java).putExtra("route", route).putExtra("widget", widget)
    }
}
