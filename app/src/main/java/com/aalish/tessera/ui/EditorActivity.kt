package com.aalish.tessera.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text

class EditorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Text("stub") }
    }
    companion object {
        fun edit(ctx: Context, id: Int): Intent = Intent(ctx, EditorActivity::class.java).putExtra("appWidgetId", id)
    }
}
