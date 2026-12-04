package com.spine.projectspine.ui

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.KeyEvent
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.ui.viewinterop.AndroidView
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
        }
    }

    private fun playUri(uri: String) {
        runCatching { SpineNotificationListener.spotifyController?.transportControls?.playFromUri(android.net.Uri.parse(uri), null) }
    }

    data class NowPlayingState(val title: String = "Not playing", val artist: String = "Play something from Browse", val art: Bitmap? = null, val playing: Boolean = false, val position: Long = 0L, val duration: Long = 0L)
    data class QueueItem(val title: String, val subtitle: String)

    private fun readNowPlaying(): NowPlayingState {
        val c = SpineNotificationListener.spotifyController ?: return NowPlayingState()
        val m = c.metadata
        val s = c.playbackState
        return NowPlayingState(
            title = m?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE) ?: "Not playing",
            artist = m?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST) ?: m?.getString(android.media.MediaMetadata.METADATA_KEY_ALBUM) ?: "Spotify",
            art = m?.getBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(android.media.MediaMetadata.METADATA_KEY_ART),
            playing = s?.state == android.media.session.PlaybackState.STATE_PLAYING,
            position = s?.position ?: 0L,
            duration = m?.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        )
    }

    private fun readQueue(): List<QueueItem> {
        val c = SpineNotificationListener.spotifyController ?: return emptyList()
        return c.queue?.mapNotNull { item ->
            val d = item.description
            val t = d?.title?.toString() ?: return@mapNotNull null
            val s = d.subtitle?.toString() ?: d.description?.toString() ?: ""
            QueueItem(t, s)
        } ?: emptyList()
    }

    private enum class Tab(val label: String) { Home("Home"), Search("Search"), Library("Library"), Player("Player"), Queue("Queue") }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun SpineApp() {
        var tab by remember { mutableStateOf(Tab.Player) }
        var np by remember { mutableStateOf(NowPlayingState()) }
        var queue by remember { mutableStateOf<List<QueueItem>>(emptyList()) }
        var browseUrl by remember { mutableStateOf("https://open.spotify.com/") }
        val accent = Color(0xFF7CFFB2)
        val bg = Brush.verticalGradient(listOf(Color(0xFF1B3A2B), Color(0xFF101412), Color(0xFF0A0A0A)))

        LaunchedEffect(Unit) {
            while (true) {
                np = runCatching { readNowPlaying() }.getOrDefault(np)
                queue = runCatching { readQueue() }.getOrDefault(queue)
                delay(1000)
            }
        }

        MaterialTheme(colorScheme = darkColorScheme(primary = accent, secondary = accent, background = Color(0xFF0A0A0A), surface = Color(0xFF161616), onPrimary = Color.Black, onBackground = Color.White, onSurface = Color.White)) {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    NavigationBar(containerColor = Color(0xCC121212)) {
                        Tab.entries.forEach { t ->
                            NavigationBarItem(selected = tab == t, onClick = { tab = t },
                                icon = { Icon(when (t) { Tab.Home -> Icons.Default.Home; Tab.Search -> Icons.Default.Search; Tab.Library -> Icons.Default.LibraryMusic; Tab.Player -> Icons.Default.PlayCircle; Tab.Queue -> Icons.Default.QueueMusic }, null) },
                                label = { Text(t.label, maxLines = 1) })
                        }
                    }
                }
            ) { pad ->
                Box(Modifier.fillMaxSize().background(bg).padding(pad)) {
                    when (tab) {
                        Tab.Home -> HomeScreen(accent, np, onBrowse = { url -> browseUrl = url; tab = Tab.Search }, onPlayer = { tab = Tab.Player })
                        Tab.Search -> BrowseScreen(accent, browseUrl, onUrlChange = { browseUrl = it })
                        Tab.Library -> LibraryScreen(accent, onBrowse = { url -> browseUrl = url; tab = Tab.Search })
                        Tab.Player -> PlayerScreen(accent, np, onPlayPause = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }, onPrev = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }, onNext = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }, onQueue = { tab = Tab.Queue })
                        Tab.Queue -> QueueScreen(accent, np, queue)
                    }
                }
            }
        }
    }

    @Composable
    fun HomeScreen(accent: Color, np: NowPlayingState, onBrowse: (String) -> Unit, onPlayer: () -> Unit) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = PaddingValues(vertical = 20.dp)) {
            item {
                Text("Good evening", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Spine UI • Spotify backend", color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp)
                Spacer(Modifier.height(16.dp))
                NowPlayingMini(np, accent, onPlayer)
                Spacer(Modifier.height(20.dp))
                QuickActions(accent, onBrowse)
                Spacer(Modifier.height(24.dp))
                SectionTitle("Browse")
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(listOf(CardItem("Liked Songs","https://open.spotify.com/collection/tracks"), CardItem("Playlists","https://open.spotify.com/collection/playlists"), CardItem("Search","https://open.spotify.com/search"), CardItem("Home","https://open.spotify.com/"))) { item -> MediaCard(item, accent, onBrowse) }
                }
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
    fun BrowseScreen(accent: Color, url: String, onUrlChange: (String) -> Unit) {
        var currentUrl by remember(url) { mutableStateOf(url) }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = currentUrl, onValueChange = { currentUrl = it }, modifier = Modifier.weight(1f), singleLine = true, placeholder = { Text("Search or URL") })
                Spacer(Modifier.width(8.dp))
                FilledIconButton(onClick = {
                    val target = if (currentUrl.startsWith("http")) currentUrl else "https://open.spotify.com/search/" + android.net.Uri.encode(currentUrl)
                    onUrlChange(target); currentUrl = target
                }) { Icon(Icons.Default.Search, null) }
            }
            AndroidView(factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = settings.userAgentString.replace("; wv", "")
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, u: String?) { if (u != null) currentUrl = u }
                    }
                    loadUrl(url)
                }
            }, update = { w -> if (w.url != url && url.startsWith("http")) w.loadUrl(url) }, modifier = Modifier.fillMaxSize())
        }
    }

    @Composable
    fun LibraryScreen(accent: Color, onBrowse: (String) -> Unit) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = PaddingValues(vertical = 20.dp)) {
            item { Text("Your Library", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White); Spacer(Modifier.height(16.dp)) }
            items(listOf(CardItem("Liked Songs","https://open.spotify.com/collection/tracks"), CardItem("Playlists","https://open.spotify.com/collection/playlists"), CardItem("Albums","https://open.spotify.com/collection/albums"), CardItem("Artists","https://open.spotify.com/collection/artists"), CardItem("Podcasts","https://open.spotify.com/collection/podcasts"))) { item ->
                Surface(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { onBrowse(item.uri) }, color = Color.White.copy(alpha = 0.06f), shape = RoundedCornerShape(14.dp)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(accent.copy(alpha = 0.4f), Color(0xFF2A2A2A)))), contentAlignment = Alignment.Center) { Icon(Icons.Default.LibraryMusic, null, tint = Color.White) }
                        Spacer(Modifier.width(14.dp))
                        Column { Text(item.title, color = Color.White, fontWeight = FontWeight.SemiBold); Text("Browse in Spine", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp) }
                    }
                }
            }
        }
    }

    @Composable
    fun QueueScreen(accent: Color, np: NowPlayingState, queue: List<QueueItem>) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = PaddingValues(vertical = 20.dp)) {
            item { Text("Queue", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White); Spacer(Modifier.height(12.dp)); SectionTitle("Now playing") ; NowPlayingMini(np, accent) {} ; Spacer(Modifier.height(16.dp)); SectionTitle("Next in queue") }
            if (queue.isEmpty()) item { Text("No queue data available. Grant notification access and play music in Spotify.", color = Color.White.copy(alpha = 0.65f)) }
            items(queue) { item ->
                Surface(Modifier.fillMaxWidth().padding(vertical = 4.dp), color = Color.White.copy(alpha = 0.05f), shape = RoundedCornerShape(12.dp)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MusicNote, null, tint = accent)
                        Spacer(Modifier.width(12.dp))
                        Column { Text(item.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(item.subtitle, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
    }

    @Composable
    fun PlayerScreen(accent: Color, np: NowPlayingState, onPlayPause: () -> Unit, onPrev: () -> Unit, onNext: () -> Unit, onQueue: () -> Unit) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("NOW PLAYING", color = accent.copy(alpha = 0.9f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp)
            Spacer(Modifier.height(18.dp))
            val art = np.art
            if (art != null) Image(art.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(Color(0xFF3A6B55), Color(0xFF1C2A24), Color(0xFF121212)))), contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(120.dp)) }
            Spacer(Modifier.height(24.dp))
            Text(np.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(np.artist, color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(20.dp))
            val progress = if (np.duration > 0) (np.position.toFloat() / np.duration.toFloat()).coerceIn(0f, 1f) else 0f
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)), color = accent, trackColor = Color.White.copy(alpha = 0.12f))
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrev) { Icon(Icons.Default.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(38.dp)) }
                FilledIconButton(onClick = onPlayPause, modifier = Modifier.size(76.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = accent)) { Icon(if (np.playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(42.dp)) }
                IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, null, tint = Color.White, modifier = Modifier.size(38.dp)) }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = onQueue) { Icon(Icons.Default.QueueMusic, null); Spacer(Modifier.width(8.dp)); Text("Queue") }
            Spacer(Modifier.weight(1f))
            Text(if (SpineNotificationListener.spotifyController == null) "Grant notification access for live metadata/queue" else "Live from Spotify backend", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp)
        }
    }

    @Composable private fun SectionTitle(text: String) { Text(text, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White); Spacer(Modifier.height(12.dp)) }
    @Composable private fun QuickActions(accent: Color, onBrowse: (String) -> Unit) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { QuickCard("Liked Songs", Icons.Default.Favorite, accent, Modifier.weight(1f)) { onBrowse("https://open.spotify.com/collection/tracks") }; QuickCard("Playlists", Icons.Default.QueueMusic, accent, Modifier.weight(1f)) { onBrowse("https://open.spotify.com/collection/playlists") } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { QuickCard("Search", Icons.Default.Search, accent, Modifier.weight(1f)) { onBrowse("https://open.spotify.com/search") }; QuickCard("Home", Icons.Default.Home, accent, Modifier.weight(1f)) { onBrowse("https://open.spotify.com/") } }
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
        }
    }
}
