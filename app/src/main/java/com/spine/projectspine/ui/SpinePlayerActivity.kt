package com.spine.projectspine.ui

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class SpinePlayerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SpinePlayerScreen() }
    }

    private fun sendMediaKey(code: Int) {
        runCatching {
            val down = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                setPackage("com.spotify.music")
                putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code))
            }
            val up = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                setPackage("com.spotify.music")
                putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_UP, code))
            }
            sendBroadcast(down)
            sendBroadcast(up)
        }
    }

    private fun openSpotifyUri(uri: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri)).setPackage("com.spotify.music"))
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun SpinePlayerScreen() {
        var playing by remember { mutableStateOf(false) }
        var status by remember { mutableStateOf("Controls Spotify via media session (old backend)") }

        MaterialTheme(colorScheme = darkColorScheme(
            primary = Color(0xFF1DB954),
            secondary = Color(0xFF1ED760),
            background = Color(0xFF121212),
            surface = Color(0xFF1A1A1A),
            onPrimary = Color.Black,
            onBackground = Color.White,
            onSurface = Color.White
        )) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color(0xFF2A2A2A), Color(0xFF121212))))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TopAppBar(
                        title = { Text("Spine Player", fontWeight = FontWeight.SemiBold) },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = Color.White)
                    )

                    Spacer(Modifier.height(16.dp))

                    // Artwork placeholder
                    Box(
                        modifier = Modifier
                            .size(280.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF333333), Color(0xFF1DB954).copy(alpha = 0.35f)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(96.dp))
                    }

                    Spacer(Modifier.height(28.dp))

                    Text("Spotify (old backend)", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                    Text(status, color = Color.White.copy(alpha = 0.72f), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)

                    Spacer(Modifier.height(28.dp))

                    // Progress placeholder
                    LinearProgressIndicator(
                        progress = { 0.25f },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = Color(0xFF1DB954),
                        trackColor = Color.White.copy(alpha = 0.15f)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Live", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                        Text("Spotify session", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                    }

                    Spacer(Modifier.height(28.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS); status = "Previous" }) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(36.dp))
                        }
                        FilledIconButton(
                            onClick = {
                                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                                playing = !playing
                                status = if (playing) "Playing" else "Paused"
                            },
                            modifier = Modifier.size(72.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF1DB954))
                        ) {
                            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Play/Pause", tint = Color.Black, modifier = Modifier.size(40.dp))
                        }
                        IconButton(onClick = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT); status = "Next" }) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(36.dp))
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { openSpotifyUri("spotify:home") }) { Text("Open Spotify") }
                        OutlinedButton(onClick = { openSpotifyUri("spotify:search") }) { Text("Search") }
                        OutlinedButton(onClick = { openSpotifyUri("spotify:collection") }) { Text("Library") }
                    }

                    Spacer(Modifier.weight(1f))
                    Text("Project Spine • Material 3 Compose UI • uses Spotify backend", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp)
                }
            }
        }
    }
}
