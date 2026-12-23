package com.vst.walls.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vst.walls.data.CatalogItem
import com.vst.walls.ui.theme.Ink
import com.vst.walls.ui.theme.Muted
import com.vst.walls.ui.theme.Paper
import com.vst.walls.ui.theme.SpaceGrotesk

/** Remembers that the welcome screen was seen, so it shows only the first time the app opens. */
class Welcome(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("welcome", Context.MODE_PRIVATE)
    var seen: Boolean
        get() = prefs.getBoolean("seen", false)
        set(value) = prefs.edit().putBoolean("seen", value).apply()
}

/**
 * What VST Walls is, over today's picture. Without internet the background simply stays dark.
 *
 * @param item today's picture; null while the catalog loads.
 */
@Composable
fun WelcomeScreen(item: CatalogItem?, onStart: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Ink)) {
        if (item != null) {
            AsyncImage(
                model = pictureRequest(item).crossfade(600).build(),
                contentDescription = null, // named in the last line below
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(item.focusX * 2 - 1, item.focusY * 2 - 1),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Ink.copy(alpha = 0.25f), 0.3f to Ink.copy(alpha = 0.35f), 0.62f to Ink.copy(alpha = 0.92f), 1f to Ink),
            ),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState()) // a phone turned sideways, or very large text
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "VST Walls", color = Paper, fontSize = 40.sp, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            Text("Real art by real people, and real photos of space and nature, as your wallpaper.", color = Paper, fontSize = 18.sp, lineHeight = 26.sp)
            Text(
                "About 2,000 pictures from museums, NASA and US national parks, with new ones every week. Adjust them your way, or use your own photos.",
                color = Muted, fontSize = 15.sp, lineHeight = 22.sp,
            )
            Text("Free and open source. No ads, no accounts, no tracking.", color = Muted, fontSize = 15.sp, lineHeight = 22.sp)
            Button(onClick = onStart, modifier = Modifier.padding(top = 8.dp).fillMaxWidth().height(56.dp)) {
                Text("Start exploring", fontSize = 16.sp)
            }
            if (item != null) {
                val picture = listOf(item.title, item.creator, item.source).filter { it.isNotBlank() }.joinToString(" · ")
                Text("Picture: $picture", color = Muted, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
