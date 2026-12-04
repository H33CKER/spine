package com.spine.projectspine.ui

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
        setContent { SpineApp() }
    }

    private fun sendMediaKey(code: Int) {
        runCatching {
            val down = Intent(Intent.ACTION_MEDIA_BUTTON).apply { setPackage("com.spotify.music"); putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code)) }
            val up = Intent(Intent.ACTION_MEDIA_BUTTON).apply { setPackage("com.spotify.music"); putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_UP, code)) }
            sendBroadcast(down); sendBroadcast(up)
        }
    }

    private fun openSpotifyUri(uri: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri)).setPackage("com.spotify.music").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun openSpotify() {
        runCatching {
            val i = packageManager.getLaunchIntentForPackage("com.spotify.music")
            if (i != null) startActivity(i) else openSpotifyUri("spotify:home")
        }
    }

    private enum class Tab(val label: String) { Home("Home"), Search("Search"), Library("Library"), Player("Player") }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun SpineApp() {
        var tab by remember { mutableStateOf(Tab.Player) }
        var playing by remember { mutableStateOf(false) }
        var status by remember { mutableStateOf("Connected to Spotify backend") }
        val accent = Color(0xFF7CFFB2)
        val bg = Brush.verticalGradient(listOf(Color(0xFF1B3A2B), Color(0xFF101412), Color(0xFF0A0A0A)))

        MaterialTheme(colorScheme = darkColorScheme(
            primary = accent, secondary = accent, background = Color(0xFF0A0A0A), surface = Color(0xFF161616),
            onPrimary = Color.Black, onBackground = Color.White, onSurface = Color.White
        )) {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    NavigationBar(containerColor = Color(0xCC121212)) {
                        Tab.entries.forEach { t ->
                            NavigationBarItem(
                                selected = tab == t,
                                onClick = { tab = t },
                                icon = {
                                    Icon(when (t) {
                                        Tab.Home -> Icons.Default.Home
                                        Tab.Search -> Icons.Default.Search
                                        Tab.Library -> Icons.Default.LibraryMusic
                                        Tab.Player -> Icons.Default.PlayCircle
                                    }, contentDescription = t.label)
                                },
                                label = { Text(t.label) }
                            )
                        }
                    }
                }
            ) { pad ->
                Box(Modifier.fillMaxSize().background(bg).padding(pad)) {
                    when (tab) {
                        Tab.Home -> HomeScreen(accent, onOpen = { uri -> openSpotifyUri(uri) }, onOpenSpotify = { openSpotify() })
                        Tab.Search -> SearchScreen(accent, onOpen = { uri -> openSpotifyUri(uri) })
                        Tab.Library -> LibraryScreen(accent, onOpen = { uri -> openSpotifyUri(uri) })
                        Tab.Player -> PlayerScreen(
                            accent = accent,
                            playing = playing,
                            status = status,
                            onPlayPause = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); playing = !playing; status = if (playing) "Playing via Spotify backend" else "Paused" },
                            onPrev = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS); status = "Previous track" },
                            onNext = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT); status = "Next track" },
                            onQueue = { openSpotifyUri("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"); status = "Open Spotify for full queue" },
                            onOpenSpotify = { openSpotify() }
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun HomeScreen(accent: Color, onOpen: (String) -> Unit, onOpenSpotify: () -> Unit) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = PaddingValues(vertical = 20.dp)) {
            item {
                Text("Good evening", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Immersive Spine UI • powered by Spotify backend", color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp)
                Spacer(Modifier.height(20.dp))
                QuickActions(accent, onOpen, onOpenSpotify)
                Spacer(Modifier.height(24.dp))
                SectionTitle("Jump back in")
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(listOf(
                        CardItem("Liked Songs", "spotify:collection:tracks"),
                        CardItem("Daily Mix", "spotify:home"),
                        CardItem("Release Radar", "spotify:home"),
                        CardItem("Your Top Songs", "spotify:home")
                    )) { item -> MediaCard(item, accent, onOpen) }
                }
                Spacer(Modifier.height(24.dp))
                SectionTitle("Made for you")
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(listOf(
                        CardItem("Mix 1", "spotify:home"),
                        CardItem("Mix 2", "spotify:home"),
                        CardItem("Discover Weekly", "spotify:home"),
                        CardItem("Chill Mix", "spotify:home")
                    )) { item -> MediaCard(item, accent, onOpen) }
                }
            }
        }
    }

    @Composable
    fun SearchScreen(accent: Color, onOpen: (String) -> Unit) {
        var q by remember { mutableStateOf("") }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = PaddingValues(vertical = 20.dp)) {
            item {
                Text("Search", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = q, onValueChange = { q = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("What do you want to listen to?") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { if (q.isNotBlank()) onOpen("spotify:search:" + android.net.Uri.encode(q)) }) {
                            Icon(Icons.Default.Search, contentDescription = "Search", tint = accent)
                        }
                    }
                )
                Spacer(Modifier.height(20.dp))
                SectionTitle("Browse")
            }
            items(listOf("Charts", "Pop", "Hip-Hop", "Rock", "Indie", "Podcasts", "Mood", "Workout")) { cat ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { onOpen("spotify:search:" + android.net.Uri.encode(cat)) },
                    color = Color.White.copy(alpha = 0.06f), shape = RoundedCornerShape(14.dp)
                ) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = accent)
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(cat, color = Color.White, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }

    @Composable
    fun LibraryScreen(accent: Color, onOpen: (String) -> Unit) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = PaddingValues(vertical = 20.dp)) {
            item {
                Text("Your Library", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(16.dp))
            }
            items(listOf(
                CardItem("Liked Songs", "spotify:collection:tracks"),
                CardItem("Playlists", "spotify:collection:playlists"),
                CardItem("Albums", "spotify:collection:albums"),
                CardItem("Artists", "spotify:collection:artists"),
                CardItem("Podcasts", "spotify:collection:shows")
            )) { item ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { onOpen(item.uri) },
                    color = Color.White.copy(alpha = 0.06f), shape = RoundedCornerShape(14.dp)
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(accent.copy(alpha = 0.4f), Color(0xFF2A2A2A)))), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = Color.White)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(item.title, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("Open in Spotify backend", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun PlayerScreen(accent: Color, playing: Boolean, status: String, onPlayPause: () -> Unit, onPrev: () -> Unit, onNext: () -> Unit, onQueue: () -> Unit, onOpenSpotify: () -> Unit) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("NOW PLAYING", color = accent.copy(alpha = 0.9f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp)
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF3A6B55), Color(0xFF1C2A24), Color(0xFF121212)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(120.dp))
            }
            Spacer(Modifier.height(28.dp))
            Text("Spine Immersive Player", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(status, color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(24.dp))
            LinearProgressIndicator(progress = { if (playing) 0.35f else 0.1f }, modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)), color = accent, trackColor = Color.White.copy(alpha = 0.12f))
            Spacer(Modifier.height(28.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrev) { Icon(Icons.Default.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(38.dp)) }
                FilledIconButton(onClick = onPlayPause, modifier = Modifier.size(76.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = accent)) {
                    Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(42.dp))
                }
                IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, null, tint = Color.White, modifier = Modifier.size(38.dp)) }
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onQueue) { Icon(Icons.Default.QueueMusic, null); Spacer(Modifier.width(8.dp)); Text("Queue") }
                OutlinedButton(onClick = onOpenSpotify) { Icon(Icons.Default.OpenInNew, null); Spacer(Modifier.width(8.dp)); Text("Spotify") }
            }
            Spacer(Modifier.weight(1f))
            Text("Controls use Spotify backend (media session/intents)", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp)
        }
    }

    @Composable private fun SectionTitle(text: String) { Text(text, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White); Spacer(Modifier.height(12.dp)) }

    @Composable
    private fun QuickActions(accent: Color, onOpen: (String) -> Unit, onOpenSpotify: () -> Unit) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickCard("Liked Songs", Icons.Default.Favorite, accent, Modifier.weight(1f)) { onOpen("spotify:collection:tracks") }
                QuickCard("Playlists", Icons.Default.QueueMusic, accent, Modifier.weight(1f)) { onOpen("spotify:collection:playlists") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickCard("Search", Icons.Default.Search, accent, Modifier.weight(1f)) { onOpen("spotify:search") }
                QuickCard("Open Spotify", Icons.Default.OpenInNew, accent, Modifier.weight(1f)) { onOpenSpotify() }
            }
        }
    }

    @Composable
    private fun QuickCard(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, accent: Color, modifier: Modifier, onClick: () -> Unit) {
        Surface(modifier = modifier.height(64.dp).clickable(onClick = onClick), color = Color.White.copy(alpha = 0.08f), shape = RoundedCornerShape(14.dp)) {
            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = accent)
                Spacer(Modifier.width(10.dp))
                Text(title, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    data class CardItem(val title: String, val uri: String)

    @Composable
    private fun MediaCard(item: CardItem, accent: Color, onOpen: (String) -> Unit) {
        Column(Modifier.width(150.dp).clickable { onOpen(item.uri) }) {
            Box(Modifier.size(150.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(accent.copy(alpha = 0.35f), Color(0xFF222222)))), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.MusicNote, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(44.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(item.title, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Spotify backend", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
        }
    }
}
