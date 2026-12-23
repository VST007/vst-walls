package com.vst.walls

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.vst.walls.ui.AppRoot
import com.vst.walls.ui.theme.VstWallsTheme
import com.vst.walls.widget.TodayWidget

class MainActivity : ComponentActivity() {
    /** Grows with every tap on the widget while the app is already open. */
    private var widgetTaps by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark, so the status bar icons must be light even in the phone's light mode.
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            VstWallsTheme { AppRoot(widgetTaps) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == TodayWidget.ACTION_TODAY) widgetTaps++
    }
}
