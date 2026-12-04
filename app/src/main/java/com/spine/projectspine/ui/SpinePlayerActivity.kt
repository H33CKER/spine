package com.spine.projectspine.ui

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class SpinePlayerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SpineApp() }
    }

    private fun sendMediaKey(code: Int) {
        runCatching {
            val c = SpineNotificationListener.spotifyController
            if (c != null) {
                val tc = c.transportControls
                when (code) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        val playing = c.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING
                        if (playing) tc.pause() else tc.play()
                    }
                    KeyEvent.KEYCODE_MEDIA_NEXT -> tc.skipToNext()
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> tc.skipToPrevious()
                }
                return
            }
            val down = Intent(Intent.ACTION_MEDIA_BUTTON).apply { setPackage("com.spotify.music"); putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code)) }
            val up = Intent(Intent.ACTION_MEDIA_BUTTON).apply { setPackage("com.spotify.music"); putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_UP, code)) }
            sendBroadcast(down); sendBroadcast(up)
        }
    }

    private fun openSpotifyUri(uri: String) {
        runCatching {
            // Open in stock Spotify temporarily (redirect hook checks debug.spine.replace_ui at runtime)
            Runtime.getRuntime().exec(arrayOf("su", "-c", "setprop debug.spine.replace_ui 0; am start -a android.intent.action.VIEW -d '$uri' com.spotify.music; (sleep 2; setprop debug.spine.replace_ui 1) >/dev/null 2>&1 &"))
        }.onFailure {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri)).setPackage("com.spotify.music").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    private fun openSpotify() {
        runCatching {
            // Temporarily disable redirect via runtime prop (hook checks prop at runtime), then launch Spotify.
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "setprop debug.spine.replace_ui 0; monkey -p com.spotify.music -c android.intent.category.LAUNCHER 1; (sleep 2; setprop debug.spine.replace_ui 1) >/dev/null 2>&1 &"))
            p.waitFor()
        }.onFailure {
            runCatching {
                val i = packageManager.getLaunchIntentForPackage("com.spotify.music")
                if (i != null) startActivity(i) else openSpotifyUri("spotify:home")
            }
        }
    }

    data class NowPlayingState(val title: String = "Not playing", val artist: String = "Open Spotify and play a song", val art: Bitmap? = null, val playing: Boolean = false, val position: Long = 0L, val duration: Long = 0L)

    private fun readNowPlaying(): NowPlayingState {
        val c = SpineNotificationListener.spotifyController ?: return NowPlayingState()
        val m = c.metadata
        val s = c.playbackState
        val title = m?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE) ?: "Not playing"
        val artist = m?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST)
            ?: m?.getString(android.media.MediaMetadata.METADATA_KEY_ALBUM) ?: "Spotify"
        val art = m?.getBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: m?.getBitmap(android.media.MediaMetadata.METADATA_KEY_ART)
        val playing = s?.state == android.media.session.PlaybackState.STATE_PLAYING
        val pos = s?.position ?: 0L
        val dur = m?.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        return NowPlayingState(title, artist, art, playing, pos, dur)
    }

    private enum class Tab(val label: String) { Home("Home"), Search("Search"), Library("Library"), Player("Player") }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun SpineApp() {
        var tab by remember { mutableStateOf(Tab.Player) }
        var np by remember { mutableStateOf(NowPlayingState()) }
        val accent = Color(0xFF7CFFB2)
        val bg = Brush.verticalGradient(listOf(Color(0xFF1B3A2B), Color(0xFF101412), Color(0xFF0A0A0A)))

        LaunchedEffect(Unit) {
            while (true) { np = runCatching { readNowPlaying() }.getOrDefault(np); delay(1000) }
        }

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
                                selected = tab == t, onClick = { tab = t },
                                icon = { Icon(when (t) { Tab.Home -> Icons.Default.Home; Tab.Search -> Icons.Default.Search; Tab.Library -> Icons.Default.LibraryMusic; Tab.Player -> Icons.Default.PlayCircle }, null) },
                                label = { Text(t.label) }
                            )
                        }
                    }
                }
            ) { pad ->
                Box(Modifier.fillMaxSize().background(bg).padding(pad)) {
                    when (tab) {
                        Tab.Home -> HomeScreen(accent, np, onOpen = { uri -> openSpotifyUri(uri) }, onOpenSpotify = { openSpotify() }, onPlayer = { tab = Tab.Player })
                        Tab.Search -> SearchScreen(accent, onOpen = { uri -> openSpotifyUri(uri) })
                        Tab.Library -> LibraryScreen(accent, onOpen = { uri -> openSpotifyUri(uri) })
                        Tab.Player -> PlayerScreen(accent, np,
                            onPlayPause = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) },
                            onPrev = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
                            onNext = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) },
                            onOpenSpotify = { openSpotify() }
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun HomeScreen(accent: Color, np: NowPlayingState, onOpen: (String) -> Unit, onOpenSpotify: () -> Unit, onPlayer: () -> Unit) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = PaddingValues(vertical = 20.dp)) {
            item {
                Text("Good evening", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Immersive Spine UI • powered by Spotify backend", color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp)
                Spacer(Modifier.height(16.dp))
                NowPlayingMini(np, accent, onPlayer)
                Spacer(Modifier.height(20.dp))
                QuickActions(accent, onOpen, onOpenSpotify)
                Spacer(Modifier.height(24.dp))
                SectionTitle("Jump back in")
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(listOf(CardItem("Liked Songs","spotify:collection:tracks"), CardItem("Daily Mix","spotify:home"), CardItem("Release Radar","spotify:home"), CardItem("Top Songs","spotify:home"))) { item -> MediaCard(item, accent, onOpen) }
                }
                Spacer(Modifier.height(24.dp))
                SectionTitle("Made for you")
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(listOf(CardItem("Mix 1","spotify:home"), CardItem("Mix 2","spotify:home"), CardItem("Discover Weekly","spotify:home"), CardItem("Chill Mix","spotify:home"))) { item -> MediaCard(item, accent, onOpen) }
                }
                Spacer(Modifier.height(16.dp))
                Text("Note: playlist/album detail data needs Spotify internal hooks; links open Spotify backend for now.", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp)
            }
        }
    }

    @Composable
    fun NowPlayingMini(np: NowPlayingState, accent: Color, onClick: () -> Unit) {
        Surface(Modifier.fillMaxWidth().clickable(onClick = onClick), color = Color.White.copy(alpha = 0.08f), shape = RoundedCornerShape(18.dp)) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val art = np.art
                if (art != null) Image(art.asImageBitmap(), null, Modifier.size(58.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                else Box(Modifier.size(58.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null, tint = accent) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(np.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(np.artist, color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(if (np.playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = accent)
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
                OutlinedTextField(value = q, onValueChange = { q = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("What do you want to listen to?") }, singleLine = true,
                    trailingIcon = { IconButton(onClick = { if (q.isNotBlank()) onOpen("spotify:search:" + android.net.Uri.encode(q)) }) { Icon(Icons.Default.Search, null, tint = accent) } })
                Spacer(Modifier.height(20.dp)); SectionTitle("Browse")
            }
            items(listOf("Charts","Pop","Hip-Hop","Rock","Indie","Podcasts","Mood","Workout")) { cat ->
                Surface(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { onOpen("spotify:search:" + android.net.Uri.encode(cat)) }, color = Color.White.copy(alpha = 0.06f), shape = RoundedCornerShape(14.dp)) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { Icon(Icons.Default.Search, null, tint = accent) }
                        Spacer(Modifier.width(14.dp)); Text(cat, color = Color.White, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }

    @Composable
    fun LibraryScreen(accent: Color, onOpen: (String) -> Unit) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = PaddingValues(vertical = 20.dp)) {
            item { Text("Your Library", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White); Spacer(Modifier.height(16.dp)) }
            items(listOf(CardItem("Liked Songs","spotify:collection:tracks"), CardItem("Playlists","spotify:collection:playlists"), CardItem("Albums","spotify:collection:albums"), CardItem("Artists","spotify:collection:artists"), CardItem("Podcasts","spotify:collection:shows"))) { item ->
                Surface(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { onOpen(item.uri) }, color = Color.White.copy(alpha = 0.06f), shape = RoundedCornerShape(14.dp)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(accent.copy(alpha = 0.4f), Color(0xFF2A2A2A)))), contentAlignment = Alignment.Center) { Icon(Icons.Default.LibraryMusic, null, tint = Color.White) }
                        Spacer(Modifier.width(14.dp))
                        Column { Text(item.title, color = Color.White, fontWeight = FontWeight.SemiBold); Text("Opens Spotify backend", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp) }
                    }
                }
            }
        }
    }

    @Composable
    fun PlayerScreen(accent: Color, np: NowPlayingState, onPlayPause: () -> Unit, onPrev: () -> Unit, onNext: () -> Unit, onOpenSpotify: () -> Unit) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("NOW PLAYING", color = accent.copy(alpha = 0.9f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp)
            Spacer(Modifier.height(18.dp))
            val art = np.art
            if (art != null) Image(art.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(Color(0xFF3A6B55), Color(0xFF1C2A24), Color(0xFF121212)))), contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(120.dp)) }
            Spacer(Modifier.height(28.dp))
            Text(np.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(np.artist, color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(24.dp))
            val progress = if (np.duration > 0) (np.position.toFloat() / np.duration.toFloat()).coerceIn(0f, 1f) else 0f
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)), color = accent, trackColor = Color.White.copy(alpha = 0.12f))
            Spacer(Modifier.height(28.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrev) { Icon(Icons.Default.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(38.dp)) }
                FilledIconButton(onClick = onPlayPause, modifier = Modifier.size(76.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = accent)) {
                    Icon(if (np.playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(42.dp))
                }
                IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, null, tint = Color.White, modifier = Modifier.size(38.dp)) }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = onOpenSpotify) { Icon(Icons.Default.OpenInNew, null); Spacer(Modifier.width(8.dp)); Text("Open stock Spotify") }
            Spacer(Modifier.weight(1f))
            Text(if (SpineNotificationListener.spotifyController == null) "Grant notification access to Spine for live metadata/artwork" else "Live metadata from Spotify backend", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp)
        }
    }

    @Composable private fun SectionTitle(text: String) { Text(text, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White); Spacer(Modifier.height(12.dp)) }
    @Composable private fun QuickActions(accent: Color, onOpen: (String) -> Unit, onOpenSpotify: () -> Unit) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { QuickCard("Liked Songs", Icons.Default.Favorite, accent, Modifier.weight(1f)) { onOpen("spotify:collection:tracks") }; QuickCard("Playlists", Icons.Default.QueueMusic, accent, Modifier.weight(1f)) { onOpen("spotify:collection:playlists") } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { QuickCard("Search", Icons.Default.Search, accent, Modifier.weight(1f)) { onOpen("spotify:search") }; QuickCard("Open stock Spotify", Icons.Default.OpenInNew, accent, Modifier.weight(1f)) { onOpenSpotify() } }
        }
    }
    @Composable private fun QuickCard(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, accent: Color, modifier: Modifier, onClick: () -> Unit) {
        Surface(modifier = modifier.height(64.dp).clickable(onClick = onClick), color = Color.White.copy(alpha = 0.08f), shape = RoundedCornerShape(14.dp)) {
            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(icon, null, tint = accent); Spacer(Modifier.width(10.dp)); Text(title, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
    data class CardItem(val title: String, val uri: String)
    @Composable private fun MediaCard(item: CardItem, accent: Color, onOpen: (String) -> Unit) {
        Column(Modifier.width(150.dp).clickable { onOpen(item.uri) }) {
            Box(Modifier.size(150.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(accent.copy(alpha = 0.35f), Color(0xFF222222)))), contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(44.dp)) }
            Spacer(Modifier.height(10.dp)); Text(item.title, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Spotify backend", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
        }
    }
}
