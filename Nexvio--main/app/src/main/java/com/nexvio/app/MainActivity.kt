package com.nexvio.app

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.Manifest
import android.content.pm.PackageManager
import android.content.pm.ActivityInfo
import android.os.Build
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.content.res.Configuration
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.PermissionRequest
import android.webkit.WebResourceRequest
import android.webkit.WebResourceError
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionDialogBuilder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint

private val Ink: Color get() = AppAppearanceState.background
private val Panel: Color get() = AppAppearanceState.panel
private val Accent: Color get() = AppAppearanceState.accent
private val Muted: Color get() = AppAppearanceState.muted
private const val MAX_PLAYLIST_BYTES = 5 * 1024 * 1024
private const val PLAYBACK_TAG = "NexvioPlayback"

private val tvChannelSaver = Saver<TvChannel?, Bundle>(
    save = { channel -> channel?.let { value ->
        Bundle().apply {
            putString("id", value.id)
            putString("name", value.name)
            putString("streamUrl", value.streamUrl)
            putString("requestHeaders", org.json.JSONObject(value.requestHeaders).toString())
            putString("logoUrl", value.logoUrl)
            putString("category", value.category)
            putString("tvgId", value.tvgId)
            putString("tvgName", value.tvgName)
            putBoolean("isFavorite", value.isFavorite)
            putString("subtitleId", value.subtitleId)
            putString("subtitleType", value.subtitleType)
            putInt("subtitleSeason", value.subtitleSeason ?: -1)
            putInt("subtitleEpisode", value.subtitleEpisode ?: -1)
            putInt("preferredVideoHeight", value.preferredVideoHeight ?: -1)
        }
    } },
    restore = { state -> state?.let { value ->
        val streamUrl = value.getString("streamUrl")
        val name = value.getString("name")
        if (!streamUrl.isNullOrBlank() && !name.isNullOrBlank()) TvChannel(
            id = value.getString("id").orEmpty(),
            name = name,
            streamUrl = streamUrl,
            logoUrl = value.getString("logoUrl"),
            category = value.getString("category"),
            tvgId = value.getString("tvgId"),
            tvgName = value.getString("tvgName"),
            isFavorite = value.getBoolean("isFavorite"),
            subtitleId = value.getString("subtitleId"),
            subtitleType = value.getString("subtitleType"),
            subtitleSeason = value.getInt("subtitleSeason").takeIf { it > 0 },
            subtitleEpisode = value.getInt("subtitleEpisode").takeIf { it > 0 },
            preferredVideoHeight = value.getInt("preferredVideoHeight", -1).takeIf { it > 0 },
            requestHeaders = runCatching {
                val headers = org.json.JSONObject(value.getString("requestHeaders").orEmpty())
                buildMap { val keys = headers.keys(); while (keys.hasNext()) { val key = keys.next(); put(key, headers.optString(key)) } }
            }.getOrDefault(emptyMap())
        ) else null
    } }
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

class MainActivity : ComponentActivity() {
    private var foregroundSyncJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent { NexvioApp(); NexvioUpdateChecker() }
    }

    override fun onStart() {
        super.onStart()
        // Sync sequentially while foregrounded. Each delay starts after the previous
        // sync finishes; failed attempts back off longer to avoid hammering the network.
        foregroundSyncJob?.cancel()
        foregroundSyncJob = lifecycleScope.launch {
            while (true) {
                val succeeded = syncNexvioAccountAutomatically(applicationContext)
                delay(if (succeeded) 5_000L else 15_000L)
            }
        }
    }

    override fun onStop() {
        foregroundSyncJob?.cancel()
        foregroundSyncJob = null
        super.onStop()
    }
}

@Composable fun NexvioApp() {
    val appearanceContext = LocalContext.current
    val appearancePrefs = remember(appearanceContext, activeProfileIdForSettings(appearanceContext)) { settingsPrefs(appearanceContext) }
    LaunchedEffect(appearancePrefs) {
        AppAppearanceState.selectedTheme = appearancePrefs.getString("theme_name", "Emerald") ?: "Emerald"
        AppAppearanceState.amoledBlack = appearancePrefs.getBoolean("amoled_black", false)
        AppAppearanceState.initialized = true
    }
    val onboardingPrefs = remember(appearanceContext) {
        appearanceContext.getSharedPreferences("nexvio_onboarding", Context.MODE_PRIVATE)
    }
    var onboardingComplete by remember {
        mutableStateOf(
            onboardingPrefs.getBoolean(
                "complete",
                NexvioProfileStore.hasSavedProfiles(appearanceContext) || hasNexvioAccountSession(appearanceContext)
            )
        )
    }
    var showingWelcome by remember { mutableStateOf(!onboardingComplete) }
    var restoringAccountProfiles by remember { mutableStateOf(false) }
    var accountRestoreError by remember { mutableStateOf<String?>(null) }
    val onboardingScope = rememberCoroutineScope()
    var current by remember { mutableStateOf("Home") }
    var profileGate by remember { mutableStateOf(!NexvioProfileStore.hasSavedProfiles(appearanceContext)) }
    var showingProfilePicker by remember { mutableStateOf(false) }
    var activeProfileId by remember { mutableStateOf(NexvioProfileStore.activeId(appearanceContext)) }
    var searchKind by remember { mutableStateOf("movie") }
    var detail by remember { mutableStateOf<String?>(null) }
    var selectedTitle by remember { mutableStateOf<TmdbTitle?>(null) }
    var streamSearch by remember { mutableStateOf<Triple<TmdbTitle, Int, Int>?>(null) }
    var playing by rememberSaveable(stateSaver = tvChannelSaver) { mutableStateOf<TvChannel?>(null) }
    var playbackQueue by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    var playbackQueueIndex by remember { mutableIntStateOf(0) }
    fun playDownloadQueue(queue: List<TvChannel>, index: Int) { playbackQueue = queue; playbackQueueIndex = index.coerceIn(queue.indices); playing = queue[playbackQueueIndex] }
    fun moveDownloadQueue(index: Int) { if (index in playbackQueue.indices) { playbackQueueIndex = index; playing = playbackQueue[index] } }

    // If another device permanently deletes the active profile, switch this device to a
    // remaining profile as soon as the background account sync has removed it locally.
    LaunchedEffect(appearanceContext, activeProfileId) {
        while (true) {
            delay(2500)
            val profiles = NexvioProfileStore.all(appearanceContext)
            if (profiles.isNotEmpty() && profiles.none { it.id == activeProfileId }) {
                val next = profiles.firstOrNull { it.id == NexvioProfileStore.activeId(appearanceContext) } ?: profiles.first()
                NexvioProfileStore.setActive(appearanceContext, next.id)
                activeProfileId = next.id
                current = "Home"
                detail = null
                selectedTitle = null
                streamSearch = null
            }
        }
    }

    // Handle Back in screen order so it returns to the previous screen instead of closing the app.
    BackHandler(enabled = showingWelcome || profileGate || showingProfilePicker || playing != null || streamSearch != null || selectedTitle != null || detail != null || current != "Home") {
        when {
            showingWelcome -> { /* The welcome screen is the required first-launch destination. */ }
            profileGate -> { /* First profile creation is required until complete. */ }
            showingProfilePicker -> showingProfilePicker = false
            playing != null -> playing = null
            streamSearch != null -> streamSearch = null
            selectedTitle != null -> selectedTitle = null
            detail == "Add-ons" || detail == "Plugin repositories" -> detail = "Content providers"
            detail != null -> detail = null
            current != "Home" -> current = "Home"
        }
    }

    var navCollapsed by remember { mutableStateOf(false) }
    val navWidth by animateFloatAsState(if (navCollapsed) 0.76f else 1f, animationSpec = tween(260), label = "navigation-capsule-width")
    val navScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -1.5f) navCollapsed = true
                else if (available.y > 1.5f) navCollapsed = false
                return Offset.Zero
            }
        }
    }
    val hazeState = remember { dev.chrisbanes.haze.HazeState() }
    SideEffect { AppAppearanceState.hazeState = hazeState }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Accent,
        secondary = AppAppearanceState.glassHighlight,
        tertiary = AppAppearanceState.posterReflection,
        background = Ink,
        surface = Panel,
        surfaceVariant = Panel,
        onBackground = Color.White,
        onSurface = Color.White
    )) {
        val homeFullBleed = !restoringAccountProfiles && !showingWelcome && !profileGate && !showingProfilePicker &&
            playing == null && streamSearch == null && selectedTitle == null && detail == null && current == "Home"
        Surface(
            Modifier.fillMaxSize().navigationBarsPadding().imePadding()
                .then(if (homeFullBleed) Modifier else Modifier.statusBarsPadding()),
            // Only Home keeps the pure-black canvas in Liquid Glass mode.
            color = if (AppAppearanceState.isLiquidGlass && homeFullBleed) Color.Black else Ink
        ) {
            if (restoringAccountProfiles) {
                Column(
                    Modifier.fillMaxSize().background(Ink).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = Accent)
                    Spacer(Modifier.height(18.dp))
                    Text("Restoring your account and profiles…", color = Color.White, fontSize = 17.sp)
                }
            } else if (showingWelcome) {
                NexvioWelcomeScreen(
                    externalMessage = accountRestoreError,
                    onContinueWithoutAccount = {
                        onboardingPrefs.edit().putBoolean("complete", true).apply()
                        onboardingComplete = true
                        showingWelcome = false
                        profileGate = !NexvioProfileStore.hasSavedProfiles(appearanceContext)
                    },
                    onAuthenticated = {
                        // Restore cloud profiles before deciding whether this is a first-time account.
                        restoringAccountProfiles = true
                        accountRestoreError = null
                        onboardingScope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    syncNexvioAccount(appearanceContext)
                                }
                                onboardingPrefs.edit().putBoolean("complete", true).apply()
                                onboardingComplete = true
                                showingWelcome = false
                                val profiles = NexvioProfileStore.all(appearanceContext)
                                profileGate = profiles.isEmpty()
                                if (profiles.isNotEmpty()) {
                                    val active = profiles.firstOrNull {
                                        it.id == NexvioProfileStore.activeId(appearanceContext)
                                    } ?: profiles.first()
                                    NexvioProfileStore.setActive(appearanceContext, active.id)
                                    activeProfileId = active.id
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (e: Exception) {
                                // Keep the user out of first-profile onboarding if cloud restore failed.
                                accountRestoreError = "Couldn't restore your account profiles. Check your connection and try again. " + (e.message ?: "")
                            } finally {
                                restoringAccountProfiles = false
                            }
                        }
                    }
                )
            } else if (profileGate || showingProfilePicker) {
                ProfileSystemScreen(
                    onProfileSelected = { profile ->
                        activeProfileId = profile.id
                        profileGate = false
                        showingProfilePicker = false
                        current = if (current == "Profile") "Profile" else "Home"
                        detail = null; selectedTitle = null; streamSearch = null
                    },
                    onExit = { profileGate = false; showingProfilePicker = false; current = "Profile" },
                    requireSelection = profileGate
                )
            } else if (playing != null) {
                PlayerScreen(channel = playing!!, profileId = activeProfileId, queue = playbackQueue, queueIndex = playbackQueueIndex, onQueueMove = { moveDownloadQueue(it) }, onBack = { playing = null; playbackQueue = emptyList(); playbackQueueIndex = 0 })
            } else Box(Modifier.fillMaxSize().nestedScroll(navScrollConnection)) {
                Box(Modifier.fillMaxSize().hazeSource(state = hazeState)) {
                    if (streamSearch != null) {
                        val request = streamSearch!!
                        StreamSearchPage(item = request.first, seasonNumber = request.second, episodeNumber = request.third, onBack = { streamSearch = null }, onPlay = { playing = it })
                    } else if (selectedTitle != null) {
                        TitleDetailPage(item = selectedTitle!!, onBack = { selectedTitle = null }, onPlay = { playing = it }, onFindStreams = { item, season, episode -> streamSearch = Triple(item, season, episode) }, profileId = activeProfileId)
                    } else if (detail == "Content providers") {
                        ContentProvidersScreen(
                            onOpenAddons = { detail = "Add-ons" },
                            onOpenRepositories = { detail = "Plugin repositories" },
                            onBack = { detail = null }
                        )
                    } else if (detail == "Add-ons") {
                        AddonManagerScreen(onBack = { detail = "Content providers" })
                    } else if (detail == "Plugin repositories") {
                        PluginRepositoryScreen(onBack = { detail = "Content providers" })
                    } else if (detail == "Watch history") {
                        WatchHistoryScreen(profileId = activeProfileId, onPlay = { playing = it })
                    } else if (detail == "Layout") {
                        LayoutSettingsScreenV2(onBack = { detail = null })
                    } else if (detail == "Content & Discovery") {
                        ContentProvidersScreen(
                            onOpenAddons = { detail = "Add-ons" },
                            onOpenRepositories = { detail = "Plugin repositories" },
                            onBack = { detail = null }
                        )
                    } else if (detail == "Playback") {
                        PlaybackSettingsScreenV2(onBack = { detail = null })
                    } else if (detail == "Account") {
                        AccountSettingsScreen(
                            onBack = { detail = null },
                            onSignedOut = {
                                onboardingPrefs.edit().putBoolean("complete", false).apply()
                                onboardingComplete = false
                                showingWelcome = true
                                restoringAccountProfiles = false
                                accountRestoreError = null
                                current = "Home"
                                detail = null
                                selectedTitle = null
                                streamSearch = null
                                playing = null
                                showingProfilePicker = false
                                profileGate = false
                            }
                        )
                    } else if (detail == "Integrations") {
                        IntegrationsSettingsScreen(onBack = { detail = null })
                    } else if (detail == "Notifications") {
                        NotificationsSettingsScreen(onBack = { detail = null })
                    } else if (detail != null) {
                        Column {
                            Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment=Alignment.CenterVertically) {
                                Text("‹  Back", color=Accent, modifier=Modifier.clickable { detail=null })
                                Spacer(Modifier.width(18.dp)); Text(detail!!, fontSize=20.sp, fontWeight=FontWeight.Bold)
                            }
                            if (detail == "Downloads") DownloadsScreen(onPlay = { playbackQueue = emptyList(); playing = it }, profileId = activeProfileId, onPlayQueue = { queue, index -> playDownloadQueue(queue, index) }) else InfoPage(detail!!)
                        }
                    } else when(current) {
                        "Home" -> HomeScreen(profileId = activeProfileId, onOpen={ item -> searchKind = if (item == "Series") "tv" else "movie"; current = if (item == "Live TV") "Live TV" else "Search" }, onDetail={detail=it}, onPlay={ playing=it }, onTitleSelected={ selectedTitle = it })
                        "Search" -> TmdbCatalogueScreen(searchKind, onPlay = { playing = it }, onTitleSelected = { selectedTitle = it }, profileId = activeProfileId)
                        "Live TV" -> LiveScreen(onDetail={detail=it}, onPlay={ playing=it })
                        "Sports" -> SportsScreen(onPlay = { playing = it })
                        "Library" -> OfflineLibraryScreen(onPlay = { playbackQueue = emptyList(); playing = it }, onPlayQueue = { queue, index -> playDownloadQueue(queue, index) }, profileId = activeProfileId, onTitleSelected = { selectedTitle = it })
                        else -> SettingsScreen(onDetail={ item ->
                        if (item == "Switch Profile") {
                            showingProfilePicker = true
                        } else {
                            detail = item
                        }
                    })
                    }
                }
                val navPrefs = settingsPrefs(appearanceContext)
                val navStyle = navPrefs.getString("navigation_style", "Adaptive") ?: "Adaptive"
                val navGlow = navPrefs.getBoolean("navigation_glow", true)
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(navWidth)
                        .padding(horizontal = if (navStyle == "Compact") 16.dp else 22.dp, vertical = if (navStyle == "Compact") 9.dp else 14.dp)
                        .then(if (AppAppearanceState.isLiquidGlass) Modifier.hazeEffect(
                            state = hazeState,
                            style = HazeStyle(
                                backgroundColor = Color(0xFF101820),
                                tints = listOf(HazeTint(AppAppearanceState.posterReflection.copy(alpha = 0.20f))),
                                blurRadius = 28.dp,
                                noiseFactor = 0.04f
                            )
                        ) else Modifier)
                        .background(if (AppAppearanceState.isLiquidGlass) Panel.copy(alpha = 0.40f) else Panel.copy(alpha = 0.97f), RoundedCornerShape(40.dp))
                        .border(1.dp, if (AppAppearanceState.isLiquidGlass) Brush.linearGradient(listOf(Color.White.copy(alpha = 0.46f), AppAppearanceState.posterReflection.copy(alpha = 0.55f), Color.White.copy(alpha = 0.10f))) else Brush.linearGradient(listOf(Panel, Panel)), RoundedCornerShape(40.dp))
                        .padding(horizontal = 5.dp, vertical = if (navStyle == "Compact") 2.dp else 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Home","Search","Live TV","Sports","Library","Profile").forEach { item ->
                        val selected = current == item && selectedTitle == null && detail == null
                        Column(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(32.dp))
                                .background(if (selected && navGlow) Accent.copy(alpha = 0.16f) else if (selected) Ink else Color.Transparent)
                                .clickable { streamSearch = null; detail = null; selectedTitle = null; current = item }
                                .padding(vertical = if (navStyle == "Compact") 5.dp else 9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(if (navStyle == "Compact") 1.dp else 4.dp)
                        ) {
                            Text(when(item) { "Home" -> "⌂"; "Search" -> "⌕"; "Live TV" -> "⊙"; "Sports" -> "⚽"; "Library" -> "▤"; else -> "●" },
                                color = if (selected) Accent else Muted, fontSize = if (navStyle == "Compact") 18.sp else 21.sp, lineHeight = 23.sp)
                            if (navStyle != "Minimal") Text(item, color = if (selected) Accent else Muted, fontSize = if (navStyle == "Compact") 9.sp else 10.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Brand() { Row(verticalAlignment=Alignment.CenterVertically) { Box(Modifier.size(38.dp).background(Accent, RoundedCornerShape(12.dp)), contentAlignment=Alignment.Center) { Text("N", color=Ink, fontSize=25.sp, fontWeight=FontWeight.Black) }; Spacer(Modifier.width(10.dp)); Column { Text("NEXVIO", fontWeight=FontWeight.Black, letterSpacing=2.sp, fontSize=19.sp); Text("Movies • Series • Live TV", color=Muted, fontSize=11.sp) } } }
@Composable private fun HomeScreen(profileId: String, onOpen:(String)->Unit,onDetail:(String)->Unit,onPlay:(TvChannel)->Unit,onTitleSelected:(TmdbTitle)->Unit) {
    val context = LocalContext.current
    val prefs = remember(context, profileId) { settingsPrefs(context) }
    val collectionPrefs = remember(context) { context.getSharedPreferences("nexvio_settings", Context.MODE_PRIVATE) }
    var collectionRevision by remember(collectionPrefs) { mutableIntStateOf(0) }
    DisposableEffect(collectionPrefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "layout_collections" || key == "layout_collection_items") collectionRevision++
        }
        collectionPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { collectionPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val customCollections = remember(collectionPrefs, collectionRevision) {
        CustomCollectionStore.names(context).map { name -> name to CustomCollectionStore.titles(context, name) }.filter { it.second.isNotEmpty() }
    }
    var posterSettingsRevision by remember(prefs) { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key in setOf("home_style", "show_descriptions", "poster_size", "poster_card_width", "poster_corner_radius", "continue_watching_enabled", "continue_watching_completed")) {
                posterSettingsRevision++
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val homeStyle = remember(prefs, posterSettingsRevision) { prefs.getString("home_style", "Featured") ?: "Featured" }
    val showDescriptions = remember(prefs, posterSettingsRevision) { prefs.getBoolean("show_descriptions", true) }
    val posterSize = remember(prefs, posterSettingsRevision) { prefs.getString("poster_size", "Comfortable") ?: "Comfortable" }
    val posterWidth = remember(prefs, posterSettingsRevision) { prefs.getFloat("poster_card_width", 126f) * when (posterSize) { "Compact" -> 0.82f; "Large" -> 1.15f; else -> 1f } }
    val posterRadius = remember(prefs, posterSettingsRevision) { prefs.getFloat("poster_corner_radius", 13f) }
    val continueWatchingEnabled = remember(prefs, posterSettingsRevision) { prefs.getBoolean("continue_watching_enabled", true) }
    val showCompletedInContinueWatching = remember(prefs, posterSettingsRevision) { prefs.getBoolean("continue_watching_completed", false) }
    val historyStore = remember(context, profileId) { WatchHistoryStore(context, profileId) }
    var watchEntries by remember { mutableStateOf(historyStore.all()) }
    var movies by remember { mutableStateOf<List<TmdbTitle>>(emptyList()) }
    var series by remember { mutableStateOf<List<TmdbTitle>>(emptyList()) }
    var homeCategories by remember { mutableStateOf<Map<String, List<TmdbTitle>>>(emptyMap()) }
    var featuredIndex by remember { mutableIntStateOf(0) }
    val featuredTitles = remember(movies, series) { (movies.take(4) + series.take(4)).distinctBy { it.mediaType + "-" + it.id } }
    LaunchedEffect(Unit) {
        while (true) { watchEntries = historyStore.all(); delay(1500) }
    }
    LaunchedEffect(Unit) {
        try { movies = fetchTmdbTitles("movie", "").take(10); series = fetchTmdbTitles("tv", "").take(10) } catch (_: Exception) { }
        val categorySpecs = listOf(
            "Hot Animes" to ("16" to "JP"),
            "For Kids" to ("10751|16" to null),
            "Mystery" to ("9648" to null),
            "Adventure" to ("12" to null),
            "Sci-Fi" to ("878" to null),
            "Family Drama" to ("10751|18" to null)
        )
        categorySpecs.forEach { (name, spec) ->
            runCatching {
                val titles = fetchTmdbHomeCategory(
                    genreIds = spec.first,
                    includeMovies = name != "Mystery",
                    includeTv = name != "Mystery",
                    originCountry = spec.second
                )
                homeCategories = homeCategories + (name to titles)
            }
        }
    }
    LaunchedEffect(featuredTitles.size, featuredIndex) {
        if (featuredTitles.size > 1) {
            delay(5000)
            featuredIndex = (featuredIndex + 1) % featuredTitles.size
        }
    }
    LaunchedEffect(featuredTitles) {
        // Save the big hero posters too, so Home still looks right offline.
        TmdbOfflineCache.prefetchPosters(featuredTitles.mapNotNull { it.posterPath }, "w780")
    }
    LazyColumn(contentPadding=PaddingValues(bottom=22.dp), verticalArrangement=Arrangement.spacedBy(20.dp)) {
        item {
            if (homeStyle != "Grid") {
                FeaturedHero(
                    titles = featuredTitles,
                    index = featuredIndex,
                    compact = homeStyle == "Compact",
                    showDescription = showDescriptions,
                    onIndexChange = { featuredIndex = it },
                    onOpen = onTitleSelected
                )
            } else {
                Spacer(Modifier.statusBarsPadding().height(16.dp))
            }
        }
        item { HomeTitleRow("Trending Movies","See all") { onOpen("Movies") } }
        if (homeStyle == "Grid") {
            items(movies.chunked(2).size) { index ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    movies.chunked(2)[index].forEach { title -> HomePosterCard(title, onTitleSelected, posterWidth, posterRadius, showDescriptions, Modifier.weight(1f), fillCell = true) }
                    if (movies.chunked(2)[index].size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            item { HomePosterRow(movies, onTitleSelected, posterWidth, posterRadius, showDescriptions) }
        }
        item { HomeTitleRow("Popular Series","See all") { onOpen("Series") } }
        if (homeStyle == "Grid") {
            items(series.chunked(2).size) { index ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    series.chunked(2)[index].forEach { title -> HomePosterCard(title, onTitleSelected, posterWidth, posterRadius, showDescriptions, Modifier.weight(1f)) }
                    if (series.chunked(2)[index].size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            item { HomePosterRow(series, onTitleSelected, posterWidth, posterRadius, showDescriptions) }
        }
        listOf("Hot Animes", "For Kids", "Mystery", "Adventure", "Sci-Fi", "Family Drama").forEach { categoryName ->
            val categoryTitles = homeCategories[categoryName].orEmpty()
            item { HomeTitleRow(categoryName, "See all") { onOpen(if (categoryName == "Mystery") "Movies" else "Search") } }
            if (homeStyle == "Grid") {
                items(categoryTitles.chunked(2).size) { index ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        categoryTitles.chunked(2)[index].forEach { title ->
                            HomePosterCard(title, onTitleSelected, posterWidth, posterRadius, showDescriptions, Modifier.weight(1f), fillCell = true)
                        }
                        if (categoryTitles.chunked(2)[index].size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else if (categoryTitles.isNotEmpty()) {
                item { HomePosterRow(categoryTitles, onTitleSelected, posterWidth, posterRadius, showDescriptions) }
            }
        }
        customCollections.forEach { (collectionName, collectionTitles) ->
            item { HomeTitleRow(collectionName, "Edit") { onDetail("Layout") } }
            if (homeStyle == "Grid") {
                items(collectionTitles.chunked(2).size) { index ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        collectionTitles.chunked(2)[index].forEach { title ->
                            HomePosterCard(title, onTitleSelected, posterWidth, posterRadius, showDescriptions, Modifier.weight(1f), fillCell = true)
                        }
                        if (collectionTitles.chunked(2)[index].size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                item { HomePosterRow(collectionTitles, onTitleSelected, posterWidth, posterRadius, showDescriptions) }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                HomeQuickCard("Live TV","Watch channels",Modifier.weight(1f)) { onOpen("Live TV") }
                HomeQuickCard("My Library","Your downloads",Modifier.weight(1f)) { onDetail("Downloads") }
            }
        }
        if (continueWatchingEnabled) {
            item {
                Column(Modifier.padding(horizontal = 18.dp)) {
                    val continueEntries = watchEntries.filter { it.positionMs > 0L && (showCompletedInContinueWatching || !it.completed) }.take(5)
                    WatchHistorySection(
                        title = "Continue watching",
                        entries = continueEntries,
                        onPlay = onPlay,
                        onSeeAll = { onDetail("Watch history") },
                        onRemove = { entry -> historyStore.remove(entry.id); watchEntries = historyStore.all() }
                    )
                }
            }
        }
        item { Column(Modifier.padding(horizontal=18.dp)) { WatchHistorySection("Recently watched",watchEntries.take(5),onPlay,onSeeAll={onDetail("Watch history")}) } }
    }
}

@Composable private fun FeaturedHero(
    titles: List<TmdbTitle>,
    index: Int,
    compact: Boolean,
    showDescription: Boolean,
    onIndexChange: (Int) -> Unit,
    onOpen: (TmdbTitle) -> Unit
) {
    val featured = titles.getOrNull(if (titles.isEmpty()) 0 else index % titles.size)
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val heroHeight = screenHeight * (if (compact) 0.46f else 0.66f) + statusBarTop
    val dragTotal = remember { FloatArray(1) }
    val currentIndex by rememberUpdatedState(index)
    val changeIndex by rememberUpdatedState(onIndexChange)
    Box(
        Modifier.fillMaxWidth().height(heroHeight)
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .nexvioGlass()
            .pointerInput(titles.size) {
                detectHorizontalDragGestures(
                    onDragStart = { dragTotal[0] = 0f },
                    onDragEnd = {
                        if (titles.size > 1) {
                            if (dragTotal[0] < -80f) changeIndex((currentIndex + 1) % titles.size)
                            else if (dragTotal[0] > 80f) changeIndex((currentIndex - 1 + titles.size) % titles.size)
                        }
                    },
                    onHorizontalDrag = { _, amount -> dragTotal[0] += amount }
                )
            }
            .clickable(enabled = featured != null) { featured?.let(onOpen) }
    ) {
        Crossfade(targetState = featured, animationSpec = tween(600)) { item ->
            val path = item?.posterPath
            if (path != null) {
                AsyncImage(
                    model = "https://image.tmdb.org/t/p/w780$path",
                    contentDescription = item?.title,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize(),
                    onSuccess = { AppAppearanceState.updatePosterReflection(it.result.drawable) }
                )
            }
        }
        // Light scrims only at the very top (status bar icons) and the bottom (text), so the poster stays bright.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x80000000),
                    0.2f to Color.Transparent,
                    0.5f to Color.Transparent,
                    0.82f to Ink.copy(alpha = 0.85f),
                    1f to Ink.copy(alpha = 0.97f)
                )
            )
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                featured?.title ?: "Find your next favourite",
                color = Color.White, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold,
                maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            if (featured != null) {
                Spacer(Modifier.height(8.dp))
                val meta = listOfNotNull(
                    if (featured.mediaType == "movie") "Movie" else "Series",
                    featured.year.takeIf { it.isNotBlank() },
                    featured.rating.takeIf { it > 0.0 }?.let { "★ " + "%.1f".format(it) }
                ).joinToString("  •  ")
                Text(meta, color = Color.White.copy(alpha = 0.92f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                if (showDescription && !compact && featured.overview.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        featured.overview,
                        color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 19.sp,
                        maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "View Details",
                color = Color(0xFF101114), fontWeight = FontWeight.Bold, fontSize = 16.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White)
                    .clickable(enabled = featured != null) { featured?.let(onOpen) }
                    .padding(horizontal = 34.dp, vertical = 13.dp)
            )
            if (titles.size > 1) {
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val active = index % titles.size
                    titles.indices.forEach { dot ->
                        Box(
                            Modifier.height(8.dp).width(if (dot == active) 26.dp else 8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (dot == active) Color.White else Color.White.copy(alpha = 0.45f))
                        )
                    }
                }
            }
        }
    }
}

@Composable private fun HomeTitleRow(title:String,action:String,onClick:()->Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(title,color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        Text(action,color=Accent,fontSize=12.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.clickable(onClick=onClick))
    }
}

@Composable private fun HomePosterRow(titles:List<TmdbTitle>,onClick:(TmdbTitle)->Unit,posterWidth:Float=126f,posterRadius:Float=13f,showDescriptions:Boolean=true) {
    if(titles.isEmpty()) Text("Loading titles…",color=Muted,modifier=Modifier.padding(horizontal=18.dp))
    else LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        items(titles,key={"poster-${it.mediaType}-${it.id}"}) { title ->
            HomePosterCard(title,onClick,posterWidth,posterRadius,showDescriptions)
        }
    }
}

@Composable private fun HomePosterCard(title:TmdbTitle,onClick:(TmdbTitle)->Unit,posterWidth:Float,posterRadius:Float,showDescriptions:Boolean,modifier:Modifier=Modifier,fillCell:Boolean=false) {
    val cardModifier = if (fillCell) modifier.fillMaxWidth() else modifier.width(posterWidth.dp)
    Column(cardModifier.clickable { onClick(title) }) {
        AsyncImage(model=title.posterPath?.let{"https://image.tmdb.org/t/p/w500$it"},contentDescription=title.title,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxWidth().height((posterWidth*1.45f).dp).clip(RoundedCornerShape(posterRadius.dp)).nexvioGlass(RoundedCornerShape(posterRadius.dp)))
        Spacer(Modifier.height(7.dp))
        Text(title.title,color=Color.White,fontSize=13.sp,fontWeight=FontWeight.SemiBold,maxLines=2)
        if(showDescriptions) Text(title.year,color=Muted,fontSize=11.sp)
    }
}

@Composable private fun HomeQuickCard(title:String,subtitle:String,modifier:Modifier=Modifier,onClick:()->Unit) {
    Column(modifier.nexvioGlass(RoundedCornerShape(16.dp)).clickable(onClick=onClick).padding(15.dp)) {
        Text(title,color=Color.White,fontSize=15.sp,fontWeight=FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Text(subtitle,color=Muted,fontSize=12.sp)
    }
}
@Composable private fun EmptySection(title:String, message:String) { Column(Modifier.fillMaxWidth().nexvioGlass(RoundedCornerShape(16.dp)).padding(16.dp)) { Text(title, fontSize=18.sp, fontWeight=FontWeight.Bold); Spacer(Modifier.height(8.dp)); Text(message, color=Muted, fontSize=13.sp); Spacer(Modifier.height(10.dp)); Text("FOUNDATION", color=Accent, fontSize=10.sp, letterSpacing=1.sp) } }
@Composable private fun CatalogueScreen(title:String, subtitle:String,onDetail:(String)->Unit) { Column(Modifier.fillMaxSize().padding(20.dp)) { Text(title, fontSize=30.sp, fontWeight=FontWeight.ExtraBold); Text(subtitle, color=Muted); Spacer(Modifier.height(18.dp)); Row(Modifier.fillMaxWidth().nexvioGlass(RoundedCornerShape(14.dp)).clickable { onDetail("Search") }.padding(14.dp)) { Text("⌕  Search $title", color=Muted) }; Spacer(Modifier.height(20.dp)); EmptySection("Your $title collection", "Connect a compatible content provider in a later phase to browse real titles. No demonstration streams are provided.") } }
private class PlaylistStore(context: Context) {
    private val prefs = context.getSharedPreferences("nexvio_iptv", Context.MODE_PRIVATE)
    fun source() = prefs.getString("source", null)
    fun label() = prefs.getString("label", null)
    fun favorites() = prefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()
    fun saveSource(source: String, label: String, local: Boolean) { prefs.edit().putString("source", source).putString("label", label).putBoolean("local", local).apply() }
    fun isLocal() = prefs.getBoolean("local", false)
    fun saveFavorites(ids: Set<String>) { prefs.edit().putStringSet("favorites", ids).apply() }
    fun clearSource() { prefs.edit().remove("source").remove("label").remove("local").apply() }
}

private suspend fun downloadPlaylist(urlText: String): String = withContext(Dispatchers.IO) {
    val uri = URI(urlText)
    require((uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) && !uri.host.isNullOrBlank()) { "Enter a valid HTTP or HTTPS URL." }
    val conn = URL(urlText).openConnection() as HttpURLConnection
    try {
        conn.connectTimeout = 12_000
        conn.readTimeout = 15_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "Nexvio/1.0 Android")
        conn.connect()
        val code = conn.responseCode
        if (code !in 200..299) throw IllegalStateException("The server returned HTTP $code.")
        val length = conn.contentLengthLong
        if (length > MAX_PLAYLIST_BYTES) throw IllegalStateException("Playlist is larger than the 5 MB limit.")
        val out = conn.inputStream.buffered().use { input ->
            val bytes = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                if (total > MAX_PLAYLIST_BYTES) throw IllegalStateException("Playlist is larger than the 5 MB limit.")
                bytes.write(buffer, 0, n)
            }
            bytes.toByteArray()
        }
        out.toString(Charsets.UTF_8)
    } finally { conn.disconnect() }
}

@Composable private fun LiveScreen(onDetail:(String)->Unit, onPlay:(TvChannel)->Unit) {
    val context = LocalContext.current
    val store = remember { PlaylistStore(context) }
    val scope = rememberCoroutineScope()
    var channels by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    var sourceLabel by remember { mutableStateOf(store.label()) }
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var urlDialog by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf("") }
    var loadedOnce by remember { mutableStateOf(false) }
    val favorites = remember { mutableStateListOf<String>().also { it.addAll(store.favorites()) } }

    fun applyPlaylist(text: String, label: String) {
        val parsed = M3uParser.parse(text)
        if (parsed.channels.isEmpty()) { error = parsed.error ?: "No valid channels found."; channels = emptyList(); return }
        channels = parsed.channels.map { it.copy(isFavorite = it.id in favorites) }
        sourceLabel = label
        error = null
        loadedOnce = true
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                loading = true; error = null
                try {
                    try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
                    val text = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                            val output = StringBuilder()
                            val buffer = CharArray(8192)
                            var count = 0
                            while (true) {
                                val n = reader.read(buffer)
                                if (n < 0) break
                                count += n
                                if (count > MAX_PLAYLIST_BYTES) throw IllegalStateException("Playlist is larger than the 5 MB limit.")
                                output.append(buffer, 0, n)
                            }
                            output.toString()
                        } ?: throw IllegalStateException("Could not open the selected file.")
                    }
                    val label = uri.lastPathSegment?.substringAfterLast('/')?.take(80) ?: "Local playlist"
                    applyPlaylist(text, label)
                    if (channels.isNotEmpty()) store.saveSource(uri.toString(), label, true)
                } catch (e: Exception) { error = e.message?.take(180) ?: "Could not read this playlist file." }
                finally { loading = false }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!loadedOnce) {
            // Also seed the built-in playlist for users who choose Continue without account.
            // Signed-in users are seeded during cloud sync; this fallback covers local-only use.
            val playlistPrefs = context.getSharedPreferences("nexvio_iptv", Context.MODE_PRIVATE)
            if (playlistPrefs.getString("source", null).isNullOrBlank()) {
                playlistPrefs.edit()
                    .putString("source", "http://108.175.13.7/playlist.m3u")
                    .putString("label", "Nexvio IPTV")
                    .putBoolean("local", false)
                    .putBoolean("default_playlist_initialized", true)
                    .commit()
            }
            val saved = store.source()
            if (saved != null) {
                loading = true
                try {
                    if (store.isLocal()) {
                        val uri = Uri.parse(saved)
                        val text = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: throw IllegalStateException("Local playlist access expired. Please re-import the file.") }
                        applyPlaylist(text, store.label() ?: "Local playlist")
                    } else {
                        applyPlaylist(downloadPlaylist(saved), store.label() ?: "Playlist URL")
                    }
                } catch (e: Exception) { error = e.message?.take(180) ?: "Could not reload the saved playlist." }
                finally { loading = false }
            }
        }
    }

    val categories = listOf("All") + channels.mapNotNull { it.category }.distinct().sorted()
    val filtered = channels.filter { (it.name.contains(search, true) || (it.tvgName?.contains(search, true) == true)) && (category == "All" || it.category == category) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding=PaddingValues(18.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item { Text("Live TV", fontSize=30.sp, fontWeight=FontWeight.ExtraBold); Text("Import and browse your authorized IPTV channels", color=Muted) }
        item {
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp), modifier=Modifier.fillMaxWidth()) {
                Button(onClick={ filePicker.launch(arrayOf("audio/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "application/octet-stream", "*/*")) }, modifier=Modifier.weight(1f).then(if (AppAppearanceState.isLiquidGlass) Modifier.nexvioGlass(RoundedCornerShape(50)) else Modifier), shape=RoundedCornerShape(50), colors=ButtonDefaults.buttonColors(containerColor=if (AppAppearanceState.isLiquidGlass) Color(0xB51A3440) else Accent, contentColor=if (AppAppearanceState.isLiquidGlass) Color(0xFFBDEFFF) else Ink)) { Text("Import file") }
                OutlinedButton(onClick={ urlInput=""; urlDialog=true }, modifier=Modifier.weight(1f).then(if (AppAppearanceState.isLiquidGlass) Modifier.nexvioGlass(RoundedCornerShape(50)) else Modifier), shape=RoundedCornerShape(50), border=androidx.compose.foundation.BorderStroke(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha=.65f), AppAppearanceState.posterReflection, Color.White.copy(alpha=.2f))))) { Text("Import URL") }
            }
        }
        if (sourceLabel != null) item {
            Row(Modifier.fillMaxWidth().nexvioGlass(RoundedCornerShape(12.dp)).padding(14.dp), verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(sourceLabel!!, fontWeight=FontWeight.SemiBold, maxLines=1); Text("${channels.size} channels", color=Muted, fontSize=12.sp) }
                Text("Clear", color=Accent, modifier=Modifier.clickable { channels=emptyList(); sourceLabel=null; error=null; loadedOnce=true; store.clearSource() }.padding(8.dp))
            }
        }
        if (loading) item { Row(verticalAlignment=Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(22.dp), color=Accent, strokeWidth=2.dp); Spacer(Modifier.width(12.dp)); Text("Loading playlist…", color=Muted) } }
        if (error != null) item { Column(Modifier.fillMaxWidth().nexvioGlass(RoundedCornerShape(12.dp)).padding(14.dp)) { Text("Playlist issue", color=Accent, fontWeight=FontWeight.Bold); Spacer(Modifier.height(4.dp)); Text(error!!, color=Color.White, fontSize=13.sp); if (store.source() != null) Text("Check the source or re-import the playlist.", color=Muted, fontSize=12.sp) } }
        if (channels.isNotEmpty()) {
            item {
                OutlinedTextField(value=search, onValueChange={search=it}, modifier=Modifier.fillMaxWidth().then(if (AppAppearanceState.isLiquidGlass) Modifier.nexvioGlass(RoundedCornerShape(16.dp)) else Modifier), singleLine=true, label={Text("Search channels")}, placeholder={Text("Channel name")}, shape=RoundedCornerShape(16.dp), colors=OutlinedTextFieldDefaults.colors(focusedBorderColor=Accent, unfocusedBorderColor=if (AppAppearanceState.isLiquidGlass) Color.White.copy(alpha=.35f) else Color.Gray, focusedContainerColor=Color.Transparent, unfocusedContainerColor=Color.Transparent))
            }
            item {
                Row(verticalAlignment=Alignment.CenterVertically) { Text("Category", color=Muted, modifier=Modifier.padding(end=8.dp)); var expanded by remember { mutableStateOf(false) }
                    Box { OutlinedButton(onClick={expanded=true}, modifier=Modifier.then(if (AppAppearanceState.isLiquidGlass) Modifier.nexvioGlass(RoundedCornerShape(50)) else Modifier), shape=RoundedCornerShape(50)) { Text(category) }; DropdownMenu(expanded=expanded, onDismissRequest={expanded=false}) { categories.forEach { cat -> DropdownMenuItem(text={Text(cat)}, onClick={ category=cat; expanded=false }) } } }
                }
            }
            if (filtered.isEmpty()) item { EmptySection("No matching channels", "Try another search or category.") }
            items(filtered, key={it.id}) { channel ->
                Row(Modifier.fillMaxWidth().nexvioGlass(RoundedCornerShape(14.dp)).clickable { Log.d(PLAYBACK_TAG, "Selected channel name=${channel.name} streamUrl=${channel.streamUrl}"); onPlay(channel) }.padding(12.dp), verticalAlignment=Alignment.CenterVertically) {
                    if (!channel.logoUrl.isNullOrBlank()) AsyncImage(model=channel.logoUrl, contentDescription=null, error=painterResource(id=R.drawable.ic_launcher), placeholder=painterResource(id=R.drawable.ic_launcher), modifier=Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).nexvioGlassRim(RoundedCornerShape(10.dp)).background(Ink, RoundedCornerShape(10.dp)))
                    else Box(Modifier.size(48.dp).nexvioGlass(RoundedCornerShape(10.dp), Ink), contentAlignment=Alignment.Center) { Text("▶", color=Accent, fontSize=20.sp) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text(channel.name, fontWeight=FontWeight.SemiBold, maxLines=2); Text(channel.category ?: "Uncategorized", color=Muted, fontSize=12.sp) }
                    Text(if (channel.id in favorites) "♥" else "♡", color=if (channel.id in favorites) Accent else Muted, fontSize=24.sp, modifier=Modifier.clickable {
                        if (channel.id in favorites) favorites.remove(channel.id) else favorites.add(channel.id)
                        store.saveFavorites(favorites.toSet())
                        channels = channels.map { it.copy(isFavorite = it.id in favorites) }
                    }.padding(8.dp))
                }
            }
        } else if (!loading && error == null) item { EmptySection("No playlist configured", "Import an .m3u or .m3u8 file, or enter a playlist URL. Only channels in a playlist you are authorized to use will be shown.") }
        item { Text("Some streams may be unavailable or use formats unsupported by this device.", color=Muted, fontSize=11.sp) }
    }

    if (urlDialog) AlertDialog(
        onDismissRequest={if (!loading) urlDialog=false},
        title={Text("Import playlist URL")},
        text={Column { Text("Enter a direct HTTP or HTTPS URL to an M3U/M3U8 text playlist.", color=Muted, fontSize=13.sp); Spacer(Modifier.height(10.dp)); OutlinedTextField(value=urlInput, onValueChange={urlInput=it}, label={Text("Playlist URL")}, singleLine=true, keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri), placeholder={Text("https://example.com/list.m3u")}) }},
        confirmButton={ TextButton(onClick={
            val input=urlInput.trim()
            val valid = try { val u=URI(input); (u.scheme.equals("http",true)||u.scheme.equals("https",true)) && !u.host.isNullOrBlank() } catch (_:Exception) { false }
            if (!valid) error="Enter a valid HTTP or HTTPS playlist URL."
            else {
                urlDialog=false
                scope.launch {
                    loading=true; error=null
                    try {
                        val text=downloadPlaylist(input)
                        val before=channels.size
                        applyPlaylist(text, "Playlist URL")
                        if (channels.isNotEmpty()) store.saveSource(input, "Playlist URL", false)
                        else if (before==0) error=error ?: "No valid channels found."
                    } catch (e:Exception) { error=e.message?.take(180) ?: "Could not download playlist." }
                    finally { loading=false }
                }
            }
        }) { Text("Import") }},
        dismissButton={TextButton(onClick={urlDialog=false}) { Text("Cancel") }}
    )
}

private fun formatPlayerTime(milliseconds: Long): String {
    val totalSeconds = milliseconds.coerceAtLeast(0L) / 1_000L
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3_600
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(totalSeconds / 60, seconds)
}

@Composable
private fun EmbeddedProviderPlayerScreen(channel: TvChannel, onBack: () -> Unit) {
    val context = LocalContext.current
    var webView by remember(channel.id) { mutableStateOf<WebView?>(null) }
    var isFullscreen by remember(channel.id) { mutableStateOf(false) }
    var exitFullscreen by remember(channel.id) { mutableStateOf<(() -> Unit)?>(null) }
    var pageError by remember(channel.id) { mutableStateOf<String?>(null) }

    BackHandler {
        if (isFullscreen) exitFullscreen?.invoke() else onBack()
    }

    DisposableEffect(webView) {
        onDispose {
            webView?.apply {
                stopLoading()
                loadUrl("about:blank")
                removeAllViews()
                destroy()
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF101014)).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.clickable {
                if (isFullscreen) exitFullscreen?.invoke() else onBack()
            }.padding(end = 16.dp))
            Column(Modifier.weight(1f)) {
                Text(channel.category ?: "Provider player", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Embedded stream", color = Color(0xFF9A9AA3), fontSize = 11.sp)
            }
        }
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { viewContext ->
                val container = FrameLayout(viewContext)
                val playerWebView = WebView(viewContext)
                webView = playerWebView
                playerWebView.setBackgroundColor(android.graphics.Color.BLACK)
                playerWebView.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    loadsImagesAutomatically = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    setSupportMultipleWindows(false)
                    javaScriptCanOpenWindowsAutomatically = false
                    allowFileAccess = false
                    allowContentAccess = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                }
                playerWebView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(playerWebView, true)
                playerWebView.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val scheme = request.url.scheme?.lowercase()
                        return scheme != "http" && scheme != "https"
                    }

                    @Suppress("DEPRECATION")
                    override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                        val scheme = Uri.parse(url).scheme?.lowercase()
                        return scheme != "http" && scheme != "https"
                    }

                    override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                        pageError = null
                    }

                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (request.isForMainFrame) {
                            pageError = "Player page failed: " + (error.description?.toString() ?: "unknown WebView error")
                        }
                    }

                    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: android.webkit.WebResourceResponse) {
                        if (request.isForMainFrame && response.statusCode >= 400) {
                            pageError = "Player page returned HTTP " + response.statusCode
                        }
                    }
                }
                playerWebView.webChromeClient = object : WebChromeClient() {
                    private var customView: View? = null
                    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

                    override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                        if (message.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR) {
                            pageError = "Player script error: " + message.message().take(180)
                        }
                        return true
                    }

                    override fun onPermissionRequest(request: PermissionRequest) {
                        val allowed = request.resources.filter {
                            it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                        }.toTypedArray()
                        if (allowed.isNotEmpty()) request.grant(allowed) else request.deny()
                    }

                    override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                        if (customView != null) {
                            callback.onCustomViewHidden()
                            return
                        }
                        customView = view
                        customViewCallback = callback
                        playerWebView.visibility = View.GONE
                        container.addView(view, FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        ))
                        isFullscreen = true
                        exitFullscreen = { onHideCustomView() }
                    }

                    override fun onHideCustomView() {
                        customView?.let { container.removeView(it) }
                        customView = null
                        playerWebView.visibility = View.VISIBLE
                        customViewCallback?.onCustomViewHidden()
                        customViewCallback = null
                        isFullscreen = false
                        exitFullscreen = null
                    }
                }
                container.addView(playerWebView, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                ))

                // These providers document iframe embedding and require the iframe's
                // allow-list for autoplay, fullscreen, encrypted media and PiP.
                val iframeDocument = """
                    <!doctype html>
                    <html>
                    <head>
                      <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
                      <style>
                        html, body { margin:0; padding:0; width:100%; height:100%; overflow:hidden; background:#000; }
                        iframe { display:block; width:100%; height:100%; border:0; background:#000; }
                      </style>
                    </head>
                    <body>
                      <iframe id="provider-player"
                        allow="autoplay; fullscreen; encrypted-media; picture-in-picture"
                        allowfullscreen
                        webkitallowfullscreen
                        referrerpolicy="strict-origin-when-cross-origin"></iframe>
                      <script>
                        document.getElementById('provider-player').src = ${org.json.JSONObject.quote(channel.streamUrl)};
                      </script>
                    </body>
                    </html>
                """.trimIndent()
                playerWebView.loadDataWithBaseURL(
                    channel.streamUrl,
                    iframeDocument,
                    "text/html",
                    "UTF-8",
                    null
                )
                container
            }
        )
        pageError?.let { message ->
            Text(
                message,
                color = Color(0xFFFF7777),
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().background(Color(0xFF201010)).padding(8.dp)
            )
        }
    }
}

@Composable private fun PlayerScreen(channel: TvChannel, profileId: String, queue: List<TvChannel> = emptyList(), queueIndex: Int = 0, onQueueMove: (Int) -> Unit = {}, onBack:()->Unit) {
    if (channel.category.equals("VidFast", ignoreCase = true) || channel.category.equals("VidSrc", ignoreCase = true) || (channel.category.equals("Sports Streams", ignoreCase = true) && !Uri.parse(channel.streamUrl).path.orEmpty().substringBeforeLast("?").matches(Regex("(?i).*\\.(m3u8|mpd|mp4|mkv|webm|ts|m4v)$")))) {
        EmbeddedProviderPlayerScreen(channel, onBack)
        return
    }
    val context = LocalContext.current
    val playerPrefs = remember(context) { settingsPrefs(context) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val activity = remember(context) { context.findActivity() }
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var fullscreenOverride by rememberSaveable(channel.id) { mutableStateOf<Boolean?>(null) }
    val fullscreen = fullscreenOverride ?: isLandscape
    var resumeAfterLifecyclePause by remember { mutableStateOf(false) }
    var isBuffering by remember(channel.id) { mutableStateOf(true) }
    var isPlaying by remember(channel.id) { mutableStateOf(false) }
    var playbackError by remember(channel.id) { mutableStateOf<String?>(null) }
    var playbackDetails by remember(channel.id) { mutableStateOf<String?>(null) }
    var retry by remember(channel.id) { mutableIntStateOf(0) }
    var savedPositionMs by rememberSaveable(channel.id) { mutableLongStateOf(WatchHistoryStore(context, profileId).get(channel.id)?.positionMs ?: 0L) }
    var shouldResumePlayback by rememberSaveable(channel.id) { mutableStateOf(true) }
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var playbackSpeed by rememberSaveable(channel.id) { mutableFloatStateOf(1f) }
    var controlsVisible by rememberSaveable(channel.id) { mutableStateOf(true) }
    var controlsInteraction by remember(channel.id) { mutableIntStateOf(0) }
    var screenLocked by rememberSaveable(channel.id) { mutableStateOf(false) }
    var muted by rememberSaveable(channel.id) { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var videoAspectRatioChoice by rememberSaveable(channel.id) { mutableStateOf(runCatching { playerPrefs.getString("playback_aspect_ratio", "Auto") ?: "Auto" }.getOrDefault("Auto")) }
    val selectedVideoAspectRatio = when (videoAspectRatioChoice) { "16:9" -> 16f / 9f; "4:3" -> 4f / 3f; "1:1" -> 1f; "21:9" -> 21f / 9f; else -> null }
    var trackDialogOpen by remember { mutableStateOf(false) }
    var subtitleDialogOpen by remember { mutableStateOf(false) }
    var subtitleDiagnostic by remember(channel.id) { mutableStateOf("No subtitle diagnostics yet.") }
    var subtitleSearchMode by remember { mutableStateOf(false) }
    var subtitleLanguage by rememberSaveable(channel.id) { mutableStateOf("en") }
    // Keep the episode identifier visible in the search field (for example,
    // "The Example Show S02E05"), but send only the series title plus explicit
    // season/episode parameters to the subtitle provider.
    var subtitleSearchTitle by rememberSaveable(channel.id) {
        mutableStateOf(channel.name.substringBefore(" • ").trim())
    }
    var subtitleResults by remember(channel.id) { mutableStateOf<List<SubtitleOption>>(emptyList()) }
    var subtitleLoading by remember(channel.id) { mutableStateOf(false) }
    var subtitleError by remember(channel.id) { mutableStateOf<String?>(null) }
    var subtitleDownloading by remember(channel.id) { mutableStateOf(false) }
    var positionMs by remember(channel.id) { mutableLongStateOf(0L) }
    var scrubPositionMs by remember(channel.id) { mutableStateOf<Long?>(null) }
    var durationMs by remember(channel.id) { mutableLongStateOf(0L) }
    var brightnessLevel by rememberSaveable { mutableFloatStateOf(0.6f) }
    var gestureVisible by remember { mutableStateOf(false) }
    var gestureKind by remember { mutableStateOf("volume") }
    var gestureLevel by remember { mutableFloatStateOf(0f) }
    var gestureTick by remember { mutableIntStateOf(0) }
    var lockHintVisible by remember(channel.id) { mutableStateOf(false) }
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val touchGesturesEnabled = runCatching { playerPrefs.getBoolean("playback_touch_gestures", true) }.getOrDefault(false)
    var playerGestureDetector by remember(channel.id) { mutableStateOf<android.view.GestureDetector?>(null) }

    fun revealControls() { controlsVisible = true; controlsInteraction++ }
    fun showPlayerMessage(message: String) { android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show() }
    fun openTrackDialog(trackType: Int, title: String, showDisableOption: Boolean = false) {
        val active = player ?: run { showPlayerMessage("Player is not ready yet."); return }
        if (active.currentTracks.groups.none { it.type == trackType }) {
            showPlayerMessage("This stream does not provide selectable $title.")
            return
        }
        val builder = TrackSelectionDialogBuilder(context, title, active, trackType)
        if (showDisableOption) builder.setShowDisableOption(true)
        val dialog = builder.build()
        trackDialogOpen = true
        dialog.setOnDismissListener {
            trackDialogOpen = false
            revealControls()
        }
        dialog.show()
        revealControls()
    }
    fun cyclePlaybackSpeed() {
        val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
        val next = speeds[(speeds.indexOf(playbackSpeed).takeIf { it >= 0 }?.plus(1) ?: 0) % speeds.size]
        playbackSpeed = next
        player?.setPlaybackSpeed(next)
        revealControls()
    }

    val watchHistory = remember(context, profileId) { WatchHistoryStore(context, profileId) }
    LaunchedEffect(channel.id) { watchHistory.record(channel, savedPositionMs, watchHistory.get(channel.id)?.durationMs ?: 0L) }

    // Landscape is fullscreen by default. Back exits fullscreen first; rotating again
    // clears the temporary override so orientation-driven fullscreen works normally.
    LaunchedEffect(configuration.orientation) { fullscreenOverride = null }
    // Start every video in landscape and return the app to portrait when the player closes.
    DisposableEffect(activity) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    // Keep the display awake for the entire playback session. ExoPlayer can continue
    // decoding audio/video while Android turns the display off if this window flag is absent.
    DisposableEffect(activity) {
        val window = activity?.window
        window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    LaunchedEffect(fullscreen, activity) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (fullscreen) {
            // Hide status and navigation bars at the Activity window level. Transient
            // bars may appear for a deliberate system gesture and Android hides them again.
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(activity) {
        onDispose {
            activity?.window?.let { window ->
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            }
        }
    }
    // Back is handled by the app-level player handler so one press closes playback.
    // Do not consume Back here to exit fullscreen first.

    // Create/release the player in an effect, never while Compose is evaluating a
    // remember block. The URI is passed through unchanged; only known HLS paths
    // receive an explicit HLS MIME type.
    DisposableEffect(channel.streamUrl, retry) {
        isBuffering = true
        isPlaying = false
        playbackError = null
        playbackDetails = null
        Log.i(PLAYBACK_TAG, "Preparing channel name=${channel.name} host=${Uri.parse(channel.streamUrl).host ?: "unknown"}")
        var createdPlayer: ExoPlayer? = null
        try {
            // Preserve provider headers (including VidLink Referer/Origin) across CDN redirects.
            // Stripping them for the VidLink CDN was not a reliable fix for its HTTP 429 failures.
            val playbackHeaders = channel.requestHeaders
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(playbackHeaders.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value ?: "Nexvio/1.0 (Android)")
                .setDefaultRequestProperties(playbackHeaders.filterKeys { !it.equals("User-Agent", true) })
                .setAllowCrossProtocolRedirects(true)
            val dataSourceFactory = DefaultDataSource.Factory(context.applicationContext, httpFactory)
            val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            val minBufferMs = (playerPrefs.getInt("playback_min_buffer", 15).coerceIn(5, 60) * 1_000)
            val maxBufferMs = maxOf(minBufferMs, playerPrefs.getInt("playback_max_buffer", 45).coerceIn(15, 120) * 1_000)
            val startBufferMs = playerPrefs.getInt("playback_start_buffer", 5).coerceIn(1, 30) * 1_000
            val backBufferMs = playerPrefs.getInt("playback_back_buffer", 10).coerceIn(0, 60) * 1_000
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(minBufferMs, maxBufferMs, startBufferMs.coerceAtMost(minBufferMs), 3_000)
                .setBackBuffer(backBufferMs, true)
                .build()
            val instance = ExoPlayer.Builder(context.applicationContext)
                .setLoadControl(loadControl)
                .setMediaSourceFactory(mediaSourceFactory)
                .setSeekBackIncrementMs(10_000L)
                .setSeekForwardIncrementMs(10_000L)
                .build()
            createdPlayer = instance
            player = instance
            // Restore the saved position only on the FIRST ready state. Without this, every
            // buffering->ready transition (including after a seek) jumped back to the stale
            // position that is refreshed once per second, which undid skips and drags.
            var initialResumeHandled = false
            var preferredQualityApplied = false
            instance.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) {
                        // Mark the finished episode as watched, then move to the next one in the folder.
                        val endedDuration = instance.duration
                        if (endedDuration > 0L && endedDuration != C.TIME_UNSET && !instance.isCurrentMediaItemLive) {
                            watchHistory.record(channel, endedDuration, endedDuration)
                        }
                        if (playerPrefs.getBoolean("playback_autoplay_next", true) && queue.size > 1 && queueIndex < queue.lastIndex) {
                            onQueueMove(queueIndex + 1)
                        }
                    }
                    isBuffering = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_READY) {
                        playbackError = null
                        playbackDetails = null
                        // For seekable/VOD sources, restore a saved position once. Do not
                        // seek live IPTV streams away from their default live position.
                        if (!initialResumeHandled) {
                            initialResumeHandled = true
                            val readyDuration = instance.duration
                            val nearlyFinished = readyDuration > 0L && readyDuration != C.TIME_UNSET && savedPositionMs >= readyDuration * 0.92f
                            if (playerPrefs.getBoolean("playback_resume", true) && savedPositionMs > 0L && !nearlyFinished && !instance.isCurrentMediaItemLive) {
                                instance.seekTo(savedPositionMs)
                                savedPositionMs = 0L
                            }
                        }
                    }
                }

                override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                    val cueCount = cueGroup.cues.size
                    val sample = cueGroup.cues.firstOrNull()?.text?.toString()?.take(100).orEmpty()
                    subtitleDiagnostic = if (cueCount > 0) "Player received $cueCount subtitle cue(s). Example: $sample" else "Player reported no subtitle cues."
                    Log.i("NexvioSubtitles", "onCues count=$cueCount sample=$sample")
                }

                override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                    if (!preferredQualityApplied && (channel.preferredVideoHeight ?: 0) > 0) {
                        val targetHeight = channel.preferredVideoHeight!!
                        val videoGroup = tracks.groups.firstOrNull { group ->
                            group.type == C.TRACK_TYPE_VIDEO && (0 until group.length).any { group.getTrackFormat(it).height == targetHeight }
                        }
                        val matchingIndex = videoGroup?.let { group -> (0 until group.length).firstOrNull { group.getTrackFormat(it).height == targetHeight } }
                        if (videoGroup != null && matchingIndex != null) {
                            instance.trackSelectionParameters = instance.trackSelectionParameters.buildUpon()
                                .setOverrideForType(TrackSelectionOverride(videoGroup.mediaTrackGroup, listOf(matchingIndex)))
                                .build()
                            preferredQualityApplied = true
                            Log.i(PLAYBACK_TAG, "Applied stream-search quality " + targetHeight + "p")
                        }
                    }
                    val textTracks = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
                    val details = textTracks.flatMap { group -> (0 until group.length).map { index ->
                        val format = group.getTrackFormat(index)
                        "lang=${format.language}, label=${format.label}, mime=${format.sampleMimeType}, selected=${group.isTrackSelected(index)}"
                    } }
                    Log.i("NexvioSubtitles", "Text tracks: " + details.joinToString(" | ").ifBlank { "none" })
                }

                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    shouldResumePlayback = playWhenReady
                }

                override fun onPlayerError(error: PlaybackException) {
                    val failure = describePlaybackFailure(error)
                    playbackError = failure.message
                    playbackDetails = "${failure.details}\nHost: ${Uri.parse(channel.streamUrl).host ?: "unknown"}"
                    isBuffering = false
                    isPlaying = false
                    Log.e(
                        PLAYBACK_TAG,
                        "Playback failed channel=${channel.name} streamUrl=${channel.streamUrl} details=${failure.details}",
                        error
                    )
                }
            })
            val uri = Uri.parse(channel.streamUrl)
            val isVixsrcStream = channel.category.equals("Vixsrc", ignoreCase = true)
            val isHlsStream = uri.path?.endsWith(".m3u8", ignoreCase = true) == true || isVixsrcStream
            val mediaItem = MediaItem.Builder().setUri(uri).apply {
                // Vixsrc's signed HLS variant URLs do not necessarily end in .m3u8.
                // Without an explicit MIME type Media3 treats them as progressive files
                // and fails with UnrecognizedInputFormatException (3003).
                if (isHlsStream) setMimeType(MimeTypes.APPLICATION_M3U8)
            }.build()
            instance.setMediaItem(mediaItem)
            instance.playWhenReady = shouldResumePlayback && playerPrefs.getBoolean("playback_autoplay", true)
            instance.prepare()
        } catch (e: Exception) {
            Log.e(PLAYBACK_TAG, "Player initialization failed for channel=${channel.name} host=${Uri.parse(channel.streamUrl).host ?: "unknown"}", e)
            createdPlayer?.release()
            createdPlayer = null
            player = null
            playbackError = "Nexvio could not initialize playback for this channel."
            playbackDetails = "${e.javaClass.simpleName}: ${e.message ?: "No detail provided"}\nHost: ${Uri.parse(channel.streamUrl).host ?: "unknown"}"
            isBuffering = false
            isPlaying = false
        }

        onDispose {
            val oldPlayer = createdPlayer
            if (oldPlayer != null && player === oldPlayer) player = null
            oldPlayer?.release()
        }
    }

    LaunchedEffect(player) {
        val activePlayer = player ?: return@LaunchedEffect
        var saveTick = 0
        while (true) {
            delay(1_000)
            saveTick++
            shouldResumePlayback = activePlayer.playWhenReady
            positionMs = activePlayer.currentPosition.coerceAtLeast(0L)
            durationMs = activePlayer.duration.takeIf { it > 0L && it != androidx.media3.common.C.TIME_UNSET } ?: 0L
            // Live streams should reopen at the provider's live edge. Preserve position
            // only for non-live media that supports a meaningful seek position.
            if (activePlayer.playbackState == Player.STATE_READY && !activePlayer.isCurrentMediaItemLive) {
                savedPositionMs = activePlayer.currentPosition.coerceAtLeast(0L)
                if (saveTick % 5 == 0) {
                    watchHistory.record(channel, savedPositionMs, activePlayer.duration.takeIf { it > 0L } ?: 0L)
                }
            }
        }
    }

    LaunchedEffect(controlsVisible, channel.id, controlsInteraction, screenLocked, playbackError, moreMenuExpanded, trackDialogOpen, isPlaying) {
        // Keep controls visible while paused, while an error needs attention, or while
        // a track-selection dialog/menu is open. Resume the timer when playback resumes.
        if (controlsVisible && isPlaying && playbackError == null && !screenLocked && !moreMenuExpanded && !trackDialogOpen) {
            delay(3_500)
            controlsVisible = false
        }
    }
    LaunchedEffect(player, muted) { player?.volume = if (muted) 0f else 1f }
    LaunchedEffect(gestureTick) { if (gestureTick > 0) { delay(900); gestureVisible = false } }
    LaunchedEffect(lockHintVisible, screenLocked) { if (screenLocked && lockHintVisible) { delay(3_000); lockHintVisible = false } }

    DisposableEffect(player, lifecycleOwner) {
        val activePlayer = player
        if (activePlayer == null) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> {
                        resumeAfterLifecyclePause = activePlayer.playWhenReady
                        activePlayer.pause()
                    }
                    Lifecycle.Event.ON_RESUME -> {
                        if (resumeAfterLifecyclePause && activePlayer.playerError == null) activePlayer.play()
                        resumeAfterLifecyclePause = false
                    }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                if (!activePlayer.isCurrentMediaItemLive) {
                    val position = activePlayer.currentPosition.coerceAtLeast(0L)
                    val duration = activePlayer.duration.takeIf { it > 0L } ?: 0L
                    watchHistory.record(channel, position, duration)
                }
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    val subtitleScope = rememberCoroutineScope()

    // Applies a downloaded WebVTT file to the active player and selects its track.
    suspend fun applySubtitleFile(file: java.io.File, option: SubtitleOption) {
        val active = player ?: throw IllegalStateException("Player is not ready.")
        val currentItem = active.currentMediaItem ?: throw IllegalStateException("No video is loaded.")
        val subtitle = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(file))
            .setMimeType(MimeTypes.TEXT_VTT)
            .setId("nexvio-downloaded-subtitle")
            .setLanguage(option.language.ifBlank { "en" })
            .setLabel(option.label)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        val updatedItem = currentItem.buildUpon().setSubtitleConfigurations(listOf(subtitle)).build()
        val position = active.currentPosition.coerceAtLeast(0L)
        val resume = active.playWhenReady
        active.setMediaItem(updatedItem, position)
        active.trackSelectionParameters = active.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .build()
        active.prepare()

        // Wait for Media3 to discover the external subtitle, then
        // explicitly select that track instead of relying on language
        // preference or the stream's embedded subtitle tracks.
        var downloadedTrackSelected = false
        // setMediaItem() resets the track list asynchronously. Wait for the replacement
        // media item to become READY and require the unique ID assigned to our external
        // subtitle; never mistake an unrelated embedded track for the downloaded file.
        for (attempt in 0 until 100) {
            if (active.playerError != null) {
                throw IllegalStateException("The video player failed while loading the downloaded subtitle.")
            }
            if (active.playbackState == Player.STATE_READY) {
                val textGroup = active.currentTracks.groups.firstOrNull { group ->
                    group.type == C.TRACK_TYPE_TEXT &&
                        (0 until group.length).any {
                            group.getTrackFormat(it).id == "nexvio-downloaded-subtitle"
                        }
                }
                if (textGroup != null) {
                    val matchingIndex = (0 until textGroup.length).first {
                        textGroup.getTrackFormat(it).id == "nexvio-downloaded-subtitle"
                    }
                    active.trackSelectionParameters = active.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(
                            TrackSelectionOverride(textGroup.mediaTrackGroup, listOf(matchingIndex))
                        )
                        .build()
                    downloadedTrackSelected = true
                    break
                }
            }
            delay(200)
        }
        if (!downloadedTrackSelected) {
            throw IllegalStateException("Subtitle downloaded, but the player did not expose its subtitle track. Please try another subtitle.")
        }
        active.playWhenReady = resume
    }

    // Automatically picks and applies the best online subtitle for movies/episodes.
    LaunchedEffect(player, channel.id) {
        val active = player ?: return@LaunchedEffect
        if (!playerPrefs.getBoolean("auto_subtitles", true)) return@LaunchedEffect
        val code = subtitleLanguageCode(playerPrefs.getString("preferred_subtitle_language", "Device language") ?: "Device language")
            ?: return@LaunchedEffect
        var waited = 0
        while (active.playbackState != Player.STATE_READY && waited < 300) { delay(200); waited++ }
        if (active.playbackState != Player.STATE_READY || active.isCurrentMediaItemLive) return@LaunchedEffect
        // 2) Offline downloads keep an English WebVTT sidecar beside the video.
        // Load the persistent file before checking the temporary player cache or network.
        val offlineDownloadId = channel.id.takeIf { it.startsWith("offline-download-") }
            ?.removePrefix("offline-download-")?.toLongOrNull()
        if (code.equals("en", ignoreCase = true) && offlineDownloadId != null) {
            val offlineSubtitle = OfflineDownloads(context, profileId).subtitleFile(offlineDownloadId)
            if (offlineSubtitle != null) {
                try {
                    validateSubtitleDuration(offlineSubtitle, active.duration)
                    applySubtitleFile(offlineSubtitle, SubtitleOption(offlineSubtitle.absolutePath, "en", "English (offline)", "offline"))
                    return@LaunchedEffect
                } catch (e: Exception) {
                    Log.w("NexvioSubtitles", "Saved offline subtitle could not be loaded: ${e.message}")
                }
            }
        }
        val textGroups = active.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        // Only skip downloading when the currently selected embedded subtitle is already
        // in the requested language. A selected subtitle in another language must not block
        // automatic selection/download of the user's preferred language.
        val preferredEmbeddedTrackSelected = textGroups.any { group ->
            (0 until group.length).any { index ->
                group.isTrackSelected(index) &&
                    group.getTrackFormat(index).language.orEmpty().startsWith(code, ignoreCase = true)
            }
        }
        if (preferredEmbeddedTrackSelected) return@LaunchedEffect
        // 1) Prefer an embedded track in the preferred language, even if another language
        // was selected automatically by the stream.
        for (group in textGroups) {
            val index = (0 until group.length).firstOrNull {
                group.getTrackFormat(it).language.orEmpty().startsWith(code, ignoreCase = true)
            }
            if (index != null) {
                active.trackSelectionParameters = active.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, listOf(index)))
                    .build()
                return@LaunchedEffect
            }
        }
        // 3) Re-use the temporary subtitle already saved for this video, if any.
        val cached = java.io.File(context.cacheDir, "nexvio_subtitle_" + channel.id.hashCode() + ".vtt")
        try {
            if (cached.exists() && cached.length() > 0L) {
                validateSubtitleDuration(cached, active.duration)
                applySubtitleFile(cached, SubtitleOption("cached", code, "Subtitle", ""))
                return@LaunchedEffect
            }
        } catch (e: Exception) {
            Log.w("NexvioSubtitles", "Cached subtitle failed validation: ${e.message}")
            cached.delete()
        }
        // 3) Use the configured Stremio subtitle add-on for TMDB-linked streams.
        // IPTV streams without an IMDb identity are deliberately not title-guessed.
        val imdbId = channel.subtitleId?.takeIf { it.startsWith("tt") } ?: return@LaunchedEffect
        val resourceType = channel.subtitleType ?: return@LaunchedEffect
        try {
            val candidates = withContext(Dispatchers.IO) {
                searchStremioSubtitles(imdbId, resourceType, channel.subtitleSeason, channel.subtitleEpisode, code)
            }
            for (option in candidates.take(8)) {
                try {
                    val file = withContext(Dispatchers.IO) { downloadSubtitleVtt(context.cacheDir, channel.id, option.url) }
                    validateSubtitleDuration(file, active.duration)
                    applySubtitleFile(file, option)
                    showPlayerMessage("Subtitles loaded (${code.uppercase()})")
                    return@LaunchedEffect
                } catch (e: CancellationException) { throw e
                } catch (e: Exception) { Log.w("NexvioSubtitles", "Auto subtitle candidate failed: ${e.message}") }
            }
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) { Log.w("NexvioSubtitles", "Auto subtitle search failed: ${e.message}") }
    }

    if (subtitleDialogOpen) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { subtitleDialogOpen = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.88f),
                shape = RoundedCornerShape(24.dp),
                color = Panel
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Online subtitles", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text("Search and download subtitles from your configured OpenSubtitles V3 add-on", color = Muted, fontSize = 12.sp)
                        }
                        IconButton(onClick = { subtitleDialogOpen = false }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close subtitles", tint = Color.White)
                        }
                    }
                    if (!subtitleSearchMode) {
                        val embeddedSubtitleGroups = player?.currentTracks?.groups?.count { it.type == C.TRACK_TYPE_TEXT } ?: 0
                        val downloadedSubtitleFile = java.io.File(context.cacheDir, "nexvio_subtitle_" + channel.id.hashCode() + ".vtt")
                        Text("AVAILABLE SUBTITLES", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        if (embeddedSubtitleGroups > 0) {
                            Text("Subtitle tracks are available in this video.", color = Color.White, fontSize = 14.sp)
                            Button(onClick = { subtitleDialogOpen = false; openTrackDialog(C.TRACK_TYPE_TEXT, "Subtitle tracks", true) }, modifier = Modifier.fillMaxWidth()) { Text("Choose available video subtitles") }
                        } else {
                            Text("This video does not provide embedded subtitle tracks.", color = Muted, fontSize = 13.sp)
                        }
                        Text("DOWNLOADED SUBTITLES", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        if (downloadedSubtitleFile.exists() && downloadedSubtitleFile.length() > 0L) {
                            Text("Downloaded subtitle is saved for this video.", color = Color(0xFF80D8A5), fontSize = 14.sp)
                            Text("It is applied to the player. If it is not visible, check subtitle track settings.", color = Muted, fontSize = 12.sp)
                            Text(subtitleDiagnostic, color = Muted, fontSize = 11.sp)
                        } else {
                            Text("No downloaded subtitles for this video yet.", color = Muted, fontSize = 13.sp)
                        }
                        Button(onClick = { subtitleSearchMode = true; subtitleError = null }, modifier = Modifier.fillMaxWidth(), enabled = !subtitleLoading && !subtitleDownloading) { Text("Search online subtitles") }
                    } else {
                        TextButton(onClick = { subtitleSearchMode = false; subtitleError = null }) { Text("Back to available subtitles") }
                    OutlinedTextField(
                        value = subtitleSearchTitle,
                        onValueChange = { subtitleSearchTitle = it },
                        label = { Text("Film or series name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = subtitleLanguage,
                        onValueChange = { subtitleLanguage = it.take(8) },
                        label = { Text("Language code (e.g. en)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            subtitleScope.launch {
                                subtitleLoading = true
                                subtitleError = null
                                subtitleResults = emptyList()
                                try {
                                    val (results, statusMessage) = withContext(Dispatchers.IO) {
                                        val imdbId = channel.subtitleId?.takeIf { it.startsWith("tt") }
                                            ?: throw IllegalStateException("This stream has no IMDb-linked title. Open the movie or episode from Nexvio Movies/Series to search add-on subtitles; IPTV channel names cannot be safely matched automatically.")
                                        val resourceType = channel.subtitleType
                                            ?: throw IllegalStateException("Subtitle lookup metadata is unavailable for this stream.")
                                        val language = subtitleLanguage.trim().ifBlank { "en" }
                                        val found = searchStremioSubtitles(
                                            imdbId, resourceType, channel.subtitleSeason, channel.subtitleEpisode, language
                                        )
                                        val statusMessage = if (found.isEmpty()) "No subtitles were returned by the configured add-on for this title and language."
                                            else "Found ${found.size} subtitle option(s) from the OpenSubtitles V3 add-on."
                                        found to statusMessage
                                    }
                                    subtitleResults = results
                                    subtitleError = statusMessage
                                } catch (e: Exception) {
                                    subtitleError = e.message ?: "Could not search subtitles."
                                } finally { subtitleLoading = false }
                            }
                        },
                        enabled = !subtitleLoading && !subtitleDownloading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (subtitleLoading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Text("Search subtitles")
                    }
                    if (subtitleLoading) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Searching subtitle add-on…", color = Color.White, fontSize = 13.sp)
                        }
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else if (subtitleError != null) {
                        val isSuccess = subtitleResults.isNotEmpty()
                        Text(
                            subtitleError!!,
                            color = if (isSuccess) Color(0xFF80D8A5) else Color(0xFFFFA0A0),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (subtitleResults.isNotEmpty()) {
                        Text("SEARCH RESULTS  •  ${subtitleResults.size}", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            subtitleResults.forEach { option ->
                                TextButton(
                                    enabled = !subtitleDownloading,
                                    onClick = {
                                        subtitleScope.launch {
                                            subtitleDownloading = true
                                            subtitleError = null
                                            try {
                                                val file = withContext(Dispatchers.IO) {
                                                    downloadSubtitleVtt(context.cacheDir, channel.id, option.url)
                                                }
                                                applySubtitleFile(file, option)
                                                subtitleDialogOpen = false
                                                showPlayerMessage("Subtitle downloaded and selected.")
                                            } catch (e: Exception) {
                                                subtitleError = e.message ?: "Could not download subtitle."
                                            } finally { subtitleDownloading = false }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                        Text(option.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                        Text(
                                            listOf(option.language.uppercase(), option.release).filter { it.isNotBlank() }.joinToString(" • "),
                                            color = Muted, fontSize = 11.sp, maxLines = 2
                                        )
                                        Text("Tap to download and apply", color = Accent, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            subtitleDialogOpen = false
                            openTrackDialog(C.TRACK_TYPE_TEXT, "Subtitle tracks", true)
                        },
                        enabled = !subtitleLoading && !subtitleDownloading
                    ) { Text("Choose embedded subtitles") }
                    if (subtitleDownloading) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Downloading and applying subtitle…", color = Color.White, fontSize = 12.sp)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { subtitleSearchMode = false; subtitleError = null }, enabled = !subtitleLoading && !subtitleDownloading) { Text("Back") }
                        TextButton(onClick = { subtitleDialogOpen = false }, enabled = !subtitleLoading && !subtitleDownloading) { Text("Close") }
                    }
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black), verticalArrangement = Arrangement.Center) {
        if (!fullscreen) Spacer(Modifier.weight(1f))
        Box((if (fullscreen) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().aspectRatio(16f / 9f)).background(Color.Black), contentAlignment=Alignment.Center) {
            if (player != null) {
                AndroidView(
                    factory = { ctx -> object : PlayerView(ctx) {
                        // Observe touch events before PlayerView child views can consume them.
                        override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
                            playerGestureDetector?.onTouchEvent(event)
                            return super.dispatchTouchEvent(event)
                        }
                    }.apply {
                        // Keep Media3's native controller enabled as the reliable playback-control layer.
                        // The Compose overlay remains responsible for Nexvio-specific actions and menus.
                        useController = true
                        controllerShowTimeoutMs = 3_500
                        resizeMode = when {
                            videoAspectRatioChoice == "Stretch" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            selectedVideoAspectRatio != null -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            playerPrefs.getString("playback_resize", "Fit") == "Fill" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            playerPrefs.getString("playback_resize", "Fit") == "Zoom" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        setKeepContentOnPlayerReset(true)
                        // Bold white subtitles with a black outline, no background box.
                        subtitleView?.apply {
                            setApplyEmbeddedStyles(false)
                            setStyle(
                                androidx.media3.ui.CaptionStyleCompat(
                                    android.graphics.Color.WHITE,
                                    android.graphics.Color.TRANSPARENT,
                                    android.graphics.Color.TRANSPARENT,
                                    androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                                    android.graphics.Color.BLACK,
                                    android.graphics.Typeface.DEFAULT_BOLD
                                )
                            )
                        }
                        this.player = player
                    } },
                    update = { view ->
                        view.resizeMode = when {
                            videoAspectRatioChoice == "Stretch" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            selectedVideoAspectRatio != null -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            playerPrefs.getString("playback_resize", "Fit") == "Fill" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            playerPrefs.getString("playback_resize", "Fit") == "Zoom" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        if (view.player !== player) view.player = player

                        // PlayerView is an Android View hosted by AndroidView. Handle gestures
                        // in its native touch dispatch path so taps cannot be lost between
                        // Android's View hierarchy and Compose pointer input.
                        // AndroidView.update runs on every Compose recomposition. Only create
                        // the detector once: assigning a fresh detector to Compose state here
                        // caused an endless update/recomposition loop and unreliable tap handling.
                        if (playerGestureDetector == null) {
                            playerGestureDetector = android.view.GestureDetector(
                                view.context,
                                object : android.view.GestureDetector.SimpleOnGestureListener() {
                                    override fun onDown(e: android.view.MotionEvent): Boolean = true
    
                                    override fun onSingleTapUp(e: android.view.MotionEvent): Boolean {
                                        if (screenLocked) lockHintVisible = true
                                        else { controlsVisible = true; controlsInteraction++ }
                                        return true
                                    }
    
                                    override fun onDoubleTap(e: android.view.MotionEvent): Boolean {
                                        if (!screenLocked) {
                                            val active = player
                                            if (active != null && active.isCurrentMediaItemSeekable) {
                                                if (e.x < view.width / 2f) active.seekBack() else active.seekForward()
                                            }
                                            revealControls()
                                        }
                                        return true
                                    }
    
                                    override fun onScroll(
                                        e1: android.view.MotionEvent?,
                                        e2: android.view.MotionEvent,
                                        distanceX: Float,
                                        distanceY: Float
                                    ): Boolean {
                                        if (!touchGesturesEnabled || screenLocked || kotlin.math.abs(distanceY) < 0.5f) return false
                                        if (e2.x < view.width / 2f) {
                                            val window = activity?.window
                                            if (window != null) {
                                                val current = window.attributes.screenBrightness.takeIf { it >= 0f } ?: brightnessLevel
                                                brightnessLevel = (current + distanceY / 900f).coerceIn(0.05f, 1f)
                                                window.attributes = window.attributes.apply { screenBrightness = brightnessLevel }
                                                gestureKind = "brightness"; gestureLevel = brightnessLevel; gestureVisible = true; gestureTick++
                                            }
                                        } else {
                                            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                            val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                            val step = kotlin.math.ceil(kotlin.math.abs(distanceY) / 24f).toInt().coerceAtLeast(1)
                                            val newVolume = if (distanceY > 0f) (currentVolume + step).coerceAtMost(maxVolume) else (currentVolume - step).coerceAtLeast(0)
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVolume, 0)
                                            gestureKind = "volume"; gestureLevel = newVolume.toFloat() / maxVolume; gestureVisible = true; gestureTick++
                                        }
                                        return true
                                    }
                                }
                            )
                        }
                    },
                    onRelease = { view ->
                        view.player = null
                        playerGestureDetector = null
                    },
                    modifier = if (selectedVideoAspectRatio == null) {
                        if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    } else if (selectedVideoAspectRatio <= 16f / 9f) {
                        Modifier.fillMaxHeight().aspectRatio(selectedVideoAspectRatio)
                    } else {
                        Modifier.fillMaxWidth().aspectRatio(selectedVideoAspectRatio)
                    }
                )

            }
            if (isBuffering && playbackError == null && playerPrefs.getBoolean("playback_loading_overlay", true)) CircularProgressIndicator(color = Accent)
            androidx.compose.animation.AnimatedVisibility(
                visible = gestureVisible,
                enter = fadeIn(animationSpec = tween(durationMillis = 120)),
                exit = fadeOut(animationSpec = tween(durationMillis = 300)),
                modifier = Modifier.align(if (gestureKind == "brightness") Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 36.dp)
            ) {
                Column(
                    Modifier.background(Color(0xAA000000), RoundedCornerShape(22.dp)).padding(horizontal = 14.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        when {
                            gestureKind == "brightness" -> Icons.Filled.BrightnessMedium
                            gestureLevel <= 0f -> Icons.Filled.VolumeOff
                            gestureLevel < 0.5f -> Icons.Filled.VolumeDown
                            else -> Icons.Filled.VolumeUp
                        },
                        contentDescription = if (gestureKind == "brightness") "Brightness" else "Volume",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                    Box(
                        Modifier.width(6.dp).height(110.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x55FFFFFF)),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(gestureLevel.coerceIn(0f, 1f)).background(Color.White))
                    }
                    Text("${(gestureLevel.coerceIn(0f, 1f) * 100).toInt()}%", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (playbackError != null) Column(Modifier.padding(24.dp), horizontalAlignment=Alignment.CenterHorizontally) {
                Text(playbackError!!, color=Color.White)
                if (!playbackDetails.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Technical details: ${playbackDetails}", color=Muted, fontSize=11.sp)
                    TextButton(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Nexvio playback error", playbackDetails.orEmpty()))
                    }) { Text("Copy", color=Accent) }
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick={ playbackError=null; shouldResumePlayback=true; retry++ }, colors=ButtonDefaults.buttonColors(containerColor=Accent, contentColor=Ink)) { Text("Retry") }
            }
            if (screenLocked) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = lockHintVisible,
                    enter = fadeIn(animationSpec = tween(durationMillis = 150)),
                    exit = fadeOut(animationSpec = tween(durationMillis = 250)),
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 18.dp)
                ) {
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).background(Color(0x99080A0F))
                            .clickable { screenLocked = false; lockHintVisible = false; revealControls() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.LockOpen, contentDescription = "Unlock controls", tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                }
            } else {
                androidx.compose.animation.AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn(animationSpec = tween(durationMillis = 180)),
                    exit = fadeOut(animationSpec = tween(durationMillis = 220)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Row(
                            Modifier.align(Alignment.Center)
                                .background(Color(0x66000000), RoundedCornerShape(48.dp))
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (queue.size > 1) PlayerIconButton(Icons.Filled.SkipPrevious, "Previous episode", { onQueueMove((queueIndex - 1).coerceAtLeast(0)); revealControls() }, size = 30, enabled = queueIndex > 0)
                            PlayerIconButton(
                                Icons.Filled.Replay10,
                                "Rewind 10 seconds",
                                {
                                    player?.let { if (it.isCurrentMediaItemSeekable) it.seekBack() }
                                    revealControls()
                                },
                                size = 34,
                                enabled = player?.isCurrentMediaItemSeekable == true
                            )
                            Box(
                                Modifier.size(64.dp).clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable {
                                        player?.let { active ->
                                            if (active.isPlaying) active.pause()
                                            else {
                                                playbackError = null
                                                playbackDetails = null
                                                shouldResumePlayback = true
                                                active.play()
                                            }
                                        } ?: run {
                                            playbackError = null
                                            shouldResumePlayback = true
                                            retry++
                                        }
                                        revealControls()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause playback" else "Start playback",
                                    tint = Color.White,
                                    modifier = Modifier.size(42.dp)
                                )
                            }
                            PlayerIconButton(
                                Icons.Filled.Forward10,
                                "Forward 10 seconds",
                                {
                                    player?.let { if (it.isCurrentMediaItemSeekable) it.seekForward() }
                                    revealControls()
                                },
                                size = 34,
                                enabled = player?.isCurrentMediaItemSeekable == true
                            )
                            if (queue.size > 1) PlayerIconButton(Icons.Filled.SkipNext, "Next episode", { if (queueIndex < queue.lastIndex) onQueueMove(queueIndex + 1); revealControls() }, size = 30, enabled = queueIndex < queue.lastIndex)
                        }
                        Column(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xD9000000), Color.Transparent)))
                        .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 20.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        PlayerIconButton(Icons.Filled.ArrowBack, "Back", {
                            onBack()
                        }, size = 26)
                        Text(
                            if (queue.size > 1) channel.name + "  (" + (queueIndex + 1) + "/" + queue.size + ")" else channel.name,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.weight(1f).padding(start = 4.dp, end = 3.dp)
                        )
                        PlayerIconButton(Icons.Filled.Lock, "Lock controls", {
                            moreMenuExpanded = false
                            controlsVisible = false
                            screenLocked = true
                            lockHintVisible = true
                            showPlayerMessage("Locked. Tap the screen to show the unlock button.")
                        }, size = 23)
                        PlayerIconButton(Icons.Filled.Cast, "Cast", {
                            showPlayerMessage("Casting is not configured in this build.")
                            revealControls()
                        }, size = 23)
                        PlayerIconButton(Icons.Filled.HighQuality, "Video quality", { openTrackDialog(C.TRACK_TYPE_VIDEO, "Video quality") }, size = 25)
                        PlayerIconButton(Icons.Filled.ClosedCaption, "Subtitles", { subtitleSearchMode = false; subtitleDialogOpen = true; subtitleError = null; revealControls() }, size = 24)
                        PlayerIconButton(Icons.Filled.QueueMusic, "Playlist", {
                            if ((player?.mediaItemCount ?: 0) > 1) showPlayerMessage("Use previous/next to navigate this playlist.")
                            else showPlayerMessage("No playlist is attached to this stream.")
                            revealControls()
                        }, size = 23)
                        Box {
                            PlayerIconButton(Icons.Filled.MoreVert, "More options", { moreMenuExpanded = true; revealControls() }, size = 25)
                            DropdownMenu(
                                expanded = moreMenuExpanded,
                                onDismissRequest = { moreMenuExpanded = false }
                            ) {
                                listOf("Auto", "16:9", "4:3", "1:1", "21:9", "Stretch").forEach { ratio ->
                                    DropdownMenuItem(
                                        text = { Text(if (ratio == videoAspectRatioChoice) "✓  $ratio" else ratio) },
                                        onClick = {
                                            videoAspectRatioChoice = ratio
                                            playerPrefs.edit().putString("playback_aspect_ratio", ratio).apply()
                                            moreMenuExpanded = false
                                            revealControls()
                                        }
                                    )
                                }
                                DropdownMenuItem(text = { Text("Video quality") }, onClick = {
                                    moreMenuExpanded = false
                                    openTrackDialog(C.TRACK_TYPE_VIDEO, "Video quality")
                                })
                                DropdownMenuItem(text = { Text("Audio tracks") }, onClick = {
                                    moreMenuExpanded = false
                                    openTrackDialog(C.TRACK_TYPE_AUDIO, "Audio tracks")
                                })
                                DropdownMenuItem(text = { Text("Subtitles") }, onClick = {
                                    moreMenuExpanded = false
                                    subtitleSearchMode = false
                                    subtitleDialogOpen = true
                                    subtitleError = null
                                    revealControls()
                                })
                                DropdownMenuItem(text = { Text("Cycle playback speed") }, onClick = {
                                    moreMenuExpanded = false
                                    cyclePlaybackSpeed()
                                })
                                DropdownMenuItem(text = { Text("Brightness down") }, onClick = {
                                    moreMenuExpanded = false
                                    brightnessLevel = (brightnessLevel - 0.1f).coerceAtLeast(0.05f)
                                    activity?.window?.attributes = activity.window.attributes.apply { screenBrightness = brightnessLevel }
                                    revealControls()
                                })
                                DropdownMenuItem(text = { Text("Brightness up") }, onClick = {
                                    moreMenuExpanded = false
                                    brightnessLevel = (brightnessLevel + 0.1f).coerceAtMost(1f)
                                    activity?.window?.attributes = activity.window.attributes.apply { screenBrightness = brightnessLevel }
                                    revealControls()
                                })
                                DropdownMenuItem(text = { Text("Volume down") }, onClick = {
                                    moreMenuExpanded = false
                                    val volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (volume - 1).coerceAtLeast(0), 0)
                                    revealControls()
                                })
                                DropdownMenuItem(text = { Text("Volume up") }, onClick = {
                                    moreMenuExpanded = false
                                    val volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (volume + 1).coerceAtMost(audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0)
                                    revealControls()
                                })
                                DropdownMenuItem(text = { Text("Cast") }, onClick = {
                                    moreMenuExpanded = false
                                    showPlayerMessage("Casting is not configured in this build.")
                                    revealControls()
                                })
                                DropdownMenuItem(text = { Text("Retry stream") }, onClick = {
                                    moreMenuExpanded = false
                                    playbackError = null
                                    playbackDetails = null
                                    shouldResumePlayback = true
                                    retry++
                                    revealControls()
                                })
                            }
                        }
                    }

                                    }

                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9000000))))
                        .padding(start = 14.dp, end = 14.dp, top = 24.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (player?.isCurrentMediaItemSeekable == true && durationMs > 0L) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            val shownPosition = (scrubPositionMs ?: positionMs).coerceIn(0L, durationMs)
                            Text(formatPlayerTime(shownPosition), color = Color.White, fontSize = 12.sp)
                            Slider(
                                value = shownPosition.toFloat(),
                                onValueChange = {
                                    scrubPositionMs = it.toLong()
                                    revealControls()
                                },
                                onValueChangeFinished = {
                                    scrubPositionMs?.let { target ->
                                        val safeTarget = target.coerceIn(0L, durationMs)
                                        player?.seekTo(safeTarget)
                                        positionMs = safeTarget
                                    }
                                    scrubPositionMs = null
                                    revealControls()
                                },
                                valueRange = 0f..durationMs.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color(0x77FFFFFF)
                                ),
                                modifier = Modifier.weight(1f).height(28.dp)
                            )
                            Text("-${formatPlayerTime((durationMs - shownPosition).coerceAtLeast(0L))}", color = Color.White, fontSize = 12.sp)
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (player?.isCurrentMediaItemLive == true) "● LIVE STREAM" else "SEEKING UNAVAILABLE",
                                color = if (player?.isCurrentMediaItemLive == true) Color(0xFFFF7777) else Color.White.copy(alpha = 0.7f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }

                                            }
                    }
                }
            }
        }
        if (!fullscreen) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun PlayerOverlayButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fontSize: Int = 22,
    enabled: Boolean = true
) {
    Box(
        modifier.sizeIn(minWidth = 32.dp, minHeight = 40.dp)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
            fontSize = fontSize.sp,
            maxLines = 1,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun PlayerIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 24,
    enabled: Boolean = true
) {
    Box(
        modifier.sizeIn(minWidth = 32.dp, minHeight = 40.dp)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
            modifier = Modifier.size(size.dp)
        )
    }
}

@Composable
private fun PlayerFloatingIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    size: Int = 23
) {
    Box(
        Modifier.size(46.dp).nexvioGlass(CircleShape, Color(0x99080A0F))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(size.dp))
    }
}

@Composable
private fun PlayerFloatingButton(
    label: String,
    onClick: () -> Unit,
    description: String,
    fontSize: Int = 22
) {
    Box(
        Modifier.size(46.dp).nexvioGlass(CircleShape, Color(0x99080A0F))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = fontSize.sp, maxLines = 1, fontWeight = FontWeight.Medium)
    }
}

internal data class SubtitleOption(val url: String, val language: String, val label: String, val release: String)

/** Normalizes common ISO-639 aliases returned by subtitle add-ons. */
internal fun normalizeSubtitleLanguageCode(raw: String): String {
    val value = raw.trim().lowercase(java.util.Locale.ROOT).replace('_', '-')
    return when {
        value == "english" || value == "eng" || value == "en" || value.startsWith("en-") -> "en"
        value == "japanese" || value == "jpn" || value == "ja" || value.startsWith("ja-") -> "ja"
        value == "spanish" || value == "spa" || value == "es" || value.startsWith("es-") -> "es"
        value == "french" || value == "fra" || value == "fre" || value == "fr" || value.startsWith("fr-") -> "fr"
        else -> value.substringBefore('-')
    }
}

private const val OPENSUBTITLES_V3_PRO_MANIFEST =
    "https://opensubtitlesv3-pro.dexter21767.com/eyJsYW5ncyI6WyJlbmdsaXNoIl0sInNvdXJjZSI6ImFsbCIsImFpVHJhbnNsYXRlZCI6dHJ1ZSwiYXV0b0FkanVzdG1lbnQiOmZhbHNlfQ==/manifest.json"
private const val OPENSUBTITLES_V3_OFFICIAL_MANIFEST =
    "https://opensubtitles-v3.strem.io/manifest.json"

private fun subtitleLanguageCode(pref: String): String? = when (pref) {
    "No subtitles" -> null
    "English" -> "en"
    "Japanese" -> "ja"
    "Spanish" -> "es"
    "French" -> "fr"
    else -> java.util.Locale.getDefault().language.ifBlank { "en" }
}

internal fun searchStremioSubtitles(
    imdbId: String, resourceType: String, season: Int?, episode: Int?, language: String
): List<SubtitleOption> {
    require(imdbId.startsWith("tt")) { "A valid IMDb title ID is required for subtitle lookup." }
    require(resourceType == "movie" || resourceType == "series") { "Unsupported subtitle media type." }
    if (resourceType == "series" && (season == null || episode == null || season < 0 || episode <= 0)) {
        throw IllegalStateException("Season and episode metadata are required for series subtitles.")
    }

    val contentId = if (resourceType == "series") "$imdbId:$season:$episode" else imdbId
    val manifests = listOf(OPENSUBTITLES_V3_PRO_MANIFEST, OPENSUBTITLES_V3_OFFICIAL_MANIFEST)
    val results = linkedMapOf<String, SubtitleOption>()
    var lastFailure: Exception? = null
    var successfulProviders = 0

    for (manifest in manifests) {
        try {
            val manifestUri = URI(manifest)
            val basePath = manifestUri.path.orEmpty()
                .removeSuffix("/").removeSuffix("manifest.json").trimEnd('/')
            val base = "${manifestUri.scheme}://${manifestUri.rawAuthority}$basePath"
            val endpoint = "$base/subtitles/$resourceType/$contentId.json"
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 20000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Nexvio/1.0 Android")
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    throw IllegalStateException("Subtitle add-on request failed (HTTP $code).")
                }
                successfulProviders++
                val subtitles = org.json.JSONObject(body).optJSONArray("subtitles") ?: org.json.JSONArray()
                for (i in 0 until subtitles.length()) {
                    val item = subtitles.optJSONObject(i) ?: continue
                    val url = item.optString("url").trim()
                    if (!(url.startsWith("https://") || url.startsWith("http://"))) continue
                    val rawLanguage = item.optString("lang").ifBlank { language }
                    val lang = normalizeSubtitleLanguageCode(rawLanguage).ifBlank { language }
                    val label = item.optString("label").ifBlank { "Subtitle • ${lang.uppercase()}" }
                    results.putIfAbsent(url, SubtitleOption(url, lang, label, item.optString("id")))
                }
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            lastFailure = e
            android.util.Log.w("NexvioSubtitles", "Subtitle provider failed; trying fallback: ${e.message}")
        }
    }

    if (successfulProviders == 0 && lastFailure != null) throw lastFailure
    return results.values.toList()
}

internal fun downloadSubtitleVtt(cacheDir: java.io.File, channelId: String, subtitleUrl: String, onProgress: (Long, Long) -> Unit = { _, _ -> }): java.io.File {
    require(subtitleUrl.startsWith("https://") || subtitleUrl.startsWith("http://")) {
        "The subtitle add-on returned an invalid download URL."
    }
    val connection = (URL(subtitleUrl).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000; readTimeout = 30000; instanceFollowRedirects = true
        setRequestProperty("User-Agent", "Nexvio/1.0 Android")
        setRequestProperty("Accept", "text/vtt, text/plain, */*")
    }
    try {
        val code = connection.responseCode
        if (code !in 200..299) throw IllegalStateException("Subtitle file download failed (HTTP $code).")
        val expected = connection.contentLengthLong
        val rawBytes = connection.inputStream.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > 2L * 1024 * 1024) throw IllegalStateException("Subtitle file is too large.")
                output.write(buffer, 0, count)
                onProgress(total, expected)
            }
            output.toByteArray()
        }
        if (rawBytes.isEmpty()) throw IllegalStateException("Subtitle file was empty.")
        val text = rawBytes.toString(Charsets.UTF_8).trimStart('\uFEFF')
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val vtt = if (normalized.startsWith("WEBVTT")) normalized else {
            if (!normalized.contains("-->")) throw IllegalStateException("Subtitle file is not a supported SRT or WebVTT file.")
            "WEBVTT\n\n" + normalized.lines().joinToString("\n") { line ->
                if (line.contains("-->")) line.replace(',', '.') else line
            }
        }
        if (!vtt.contains("-->")) throw IllegalStateException("Subtitle file contained no cues.")
        return java.io.File(cacheDir, "nexvio_subtitle_${channelId.hashCode()}.vtt")
            .apply { writeText(vtt, Charsets.UTF_8) }
    } finally { connection.disconnect() }
}

private fun subtitleEndTimeMs(file: java.io.File): Long? {
    val timestamp = Regex("(?:^|\\s)(\\d{1,2}:\\d{2}:\\d{2}[.,]\\d{3}|\\d{2}:\\d{2}[.,]\\d{3})\\s*$")
    var last: Long? = null
    file.useLines { lines ->
        lines.forEach { line ->
            if ("-->" in line) {
                val end = line.substringAfter("-->").trim().substringBefore(' ')
                if (timestamp.matches(end)) {
                    val parts = end.replace(',', '.').split(':')
                    val millis = parts.last().substringAfter('.').toLongOrNull() ?: 0L
                    val seconds = parts.last().substringBefore('.').toLongOrNull() ?: return@forEach
                    val totalSeconds = if (parts.size == 3) {
                        (parts[0].toLongOrNull() ?: return@forEach) * 3600L +
                            (parts[1].toLongOrNull() ?: return@forEach) * 60L + seconds
                    } else {
                        (parts[0].toLongOrNull() ?: return@forEach) * 60L + seconds
                    }
                    last = totalSeconds * 1000L + millis
                }
            }
        }
    }
    return last
}

/** Rejects obvious wrong-edition/episode subtitle files; it cannot detect dialogue-level sync drift. */
private fun validateSubtitleDuration(file: java.io.File, videoDurationMs: Long) {
    if (videoDurationMs <= 0L) return
    val subtitleDuration = subtitleEndTimeMs(file) ?: return
    val ratio = subtitleDuration.toDouble() / videoDurationMs.toDouble()
    if (ratio < 0.55 || ratio > 1.35) {
        throw IllegalStateException("Subtitle duration does not match this video; trying another result.")
    }
}

private data class PlaybackFailure(val message: String, val details: String)

private fun describePlaybackFailure(error: PlaybackException): PlaybackFailure {
    val causes = mutableListOf<Throwable>()
    var current: Throwable? = error
    while (current != null && causes.size < 12) {
        causes += current
        current = current.cause
    }
    val httpError = causes.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
    val causeText = causes.drop(1).firstOrNull()?.let {
        "${it.javaClass.simpleName}: ${it.message ?: "No message"}"
    }
    val failedUri = httpError?.dataSpec?.uri
    val failedTarget = failedUri?.let { uri ->
        val host = uri.host ?: "unknown"
        val path = uri.encodedPath.orEmpty().take(240)
        "${uri.scheme ?: "https"}://${host}${path}"
    }
    val diagnosticHeaders = httpError?.headerFields
        ?.filterKeys { key ->
            key != null && key.lowercase() in setOf(
                "retry-after", "content-type", "server", "via", "cf-ray",
                "x-cache", "x-served-by", "x-ratelimit-limit",
                "x-ratelimit-remaining", "x-ratelimit-reset"
            )
        }
        ?.entries
        ?.mapNotNull { (key, values) ->
            val value = values?.firstOrNull()?.take(160)
            if (key != null && !value.isNullOrBlank()) "${key}: ${value}" else null
        }
        .orEmpty()
    val details = buildString {
        append("${error.errorCodeName} (${error.errorCode})")
        if (httpError != null) append(" • HTTP ${httpError.responseCode}")
        if (!failedTarget.isNullOrBlank()) append("\nFailed request: ${failedTarget}")
        if (diagnosticHeaders.isNotEmpty()) append("\nCDN response: ${diagnosticHeaders.joinToString(" | ")}")
        if (causeText != null) append("\n${causeText}")
    }
    val message = when {
        httpError?.responseCode == 401 || httpError?.responseCode == 403 ->
            "The stream provider denied access. The channel may require authorization."
        httpError?.responseCode == 404 ->
            "The provider could not find this stream (HTTP 404)."
        httpError?.responseCode == 429 ->
            "The stream provider is temporarily rate-limiting requests. Try again later."
        httpError != null ->
            "The stream server returned HTTP ${httpError.responseCode}."
        causes.any { it.message?.contains("CLEARTEXT", ignoreCase = true) == true } ->
            "Android blocked HTTP for this channel's host under the app's network security policy."
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
            "Could not connect to the stream server. Check the connection and try again."
        error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ->
            "The stream data could not be parsed. Its format may be unsupported or the server response may be invalid."
        else -> "Playback failed. See the technical details for the Media3 error."
    }
    return PlaybackFailure(message, details)
}

@Composable private fun LibraryScreen() { LazyColumn(contentPadding=PaddingValues(20.dp), verticalArrangement=Arrangement.spacedBy(14.dp)) { item { Text("Your Library", fontSize=30.sp, fontWeight=FontWeight.ExtraBold); Text("A home for your saved and watched titles", color=Muted) }; item { EmptySection("Favorites", "Saved TV channels are available in Live TV. Movie and series favorites require catalogue support.") }; item { EmptySection("Watch history", "Viewing history is not recorded in this phase.") }; item { EmptySection("Continue watching", "Playback progress is not persisted in Phase 2.") } } }

private fun activeProfileIdForSettings(context: Context): String = NexvioProfileStore.active(context).id

internal fun settingsPrefs(context: Context): android.content.SharedPreferences {
    val profile = NexvioProfileStore.active(context)
    val name = if (profile.isPrimary) "nexvio_settings" else "nexvio_settings_profile_${profile.id}"
    return context.getSharedPreferences(name, Context.MODE_PRIVATE)
}

@Composable private fun LayoutSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { settingsPrefs(context) }
    var homeStyle by remember { mutableStateOf(prefs.getString("home_style", "Featured") ?: "Featured") }
    var posterSize by remember { mutableStateOf(prefs.getString("poster_size", "Comfortable") ?: "Comfortable") }
    var showDescriptions by remember { mutableStateOf(prefs.getBoolean("show_descriptions", true)) }
    SettingsPage("Layout", "Personalize how content is presented.", onBack = onBack) {
        SettingsChoice("Home screen style", "Choose the default Home presentation.", listOf("Featured", "Grid", "Compact"), homeStyle) {
            homeStyle = it; prefs.edit().putString("home_style", it).apply()
        }
        SettingsChoice("Poster size", "Adjust poster density across catalogue screens.", listOf("Compact", "Comfortable", "Large"), posterSize) {
            posterSize = it; prefs.edit().putString("poster_size", it).apply()
        }
        SettingsToggle("Show content descriptions", "Display extra descriptions where available.", showDescriptions) {
            showDescriptions = it; prefs.edit().putBoolean("show_descriptions", it).apply()
        }
        Text("Preferences are saved on this device. Some layout choices will apply as the corresponding catalogue layouts are connected.", color=Muted, fontSize=12.sp)
    }
}

@Composable private fun PlaybackSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { settingsPrefs(context) }
    var autoplay by remember { mutableStateOf(prefs.getBoolean("playback_autoplay", true)) }
    var resume by remember { mutableStateOf(prefs.getBoolean("playback_resume", true)) }
    var fit by remember { mutableStateOf(prefs.getString("playback_resize", "Fit") ?: "Fit") }
    SettingsPage("Playback", "Choose your preferred playback behavior.", onBack = { /* handled by system back */ }) {
        SettingsToggle("Autoplay streams", "Allow playback to start automatically when a stream is selected.", autoplay) {
            autoplay = it; prefs.edit().putBoolean("playback_autoplay", it).apply()
        }
        SettingsToggle("Resume playback", "Remember the player's play/pause state during player recreation.", resume) {
            resume = it; prefs.edit().putBoolean("playback_resume", it).apply()
        }
        SettingsChoice("Video sizing", "Default display sizing preference.", listOf("Fit", "Fill", "Zoom"), fit) {
            fit = it; prefs.edit().putString("playback_resize", it).apply()
        }
        Text("These preferences are saved. Applying them to every provider and player path is a follow-up integration step.", color=Muted, fontSize=12.sp)
    }
}

@Composable private fun IntegrationsSettingsScreen(onBack: () -> Unit) {
    SettingsPage("Integrations", "Connect external services when supported by Nexvio.", onBack = { /* handled by system back */ }) {
        SettingsInfoCard("TMDB catalogue", "Used for movie and series metadata. API connection is managed by the catalogue feature.")
        SettingsInfoCard("IPTV playlists", "Import an M3U/M3U8 playlist from the Live TV section.")
        SettingsInfoCard("Provider add-ons", "Manage installed add-ons and plugin repositories under Content & Discovery.")
        SettingsInfoCard("Account sync", "Cloud account synchronization is not configured in this build.")
    }
}

@Composable private fun NotificationsSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context.findActivity()
    var message by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) postNexvioTestNotification(context) else message = "Notification permission was not granted. You can enable it in Android app settings."
    }
    SettingsPage("Notifications", "Manage episode alerts and verify that notifications can appear on this device.", onBack = { /* handled by system back */ }) {
        SettingsInfoCard("Episode release alerts", "Release alerts need a connected tracking provider and schedule service before real episode alerts can be sent.")
        Button(onClick = {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                postNexvioTestNotification(context)
                message = "Test notification sent."
            }
        }, colors=ButtonDefaults.buttonColors(containerColor=Accent, contentColor=Color.White)) {
            Text("Send test notification")
        }
        message?.let { Text(it, color=Muted, fontSize=12.sp) }
        if (activity == null) Text("Open this screen from the Nexvio app to test notifications.", color=Muted, fontSize=12.sp)
    }
}

private fun postNexvioTestNotification(context: Context) {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val channelId = "nexvio_general"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        manager.createNotificationChannel(NotificationChannel(channelId, "Nexvio notifications", NotificationManager.IMPORTANCE_DEFAULT))
    }
    val notification = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(android.R.drawable.ic_media_play)
        .setContentTitle("Nexvio notifications are working")
        .setContentText("This is a test notification from your settings.")
        .setAutoCancel(true)
        .build()
    manager.notify(4107, notification)
}

@Composable private fun SettingsPage(title: String, subtitle: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("‹  Back", color=Accent, modifier=Modifier.clickable { onBack() })
        Spacer(Modifier.height(10.dp))
        Text(title, fontSize=28.sp, fontWeight=FontWeight.ExtraBold)
        Text(subtitle, color=Muted, fontSize=13.sp)
        Spacer(Modifier.height(18.dp))
        Column(verticalArrangement=Arrangement.spacedBy(12.dp), content=content)
    }
}

@Composable private fun SettingsToggle(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().nexvioGlass(RoundedCornerShape(14.dp)).padding(16.dp), verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight=FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(description, color=Muted, fontSize=12.sp, lineHeight=17.sp)
        }
        Switch(checked=checked, onCheckedChange=onCheckedChange)
    }
}

@Composable private fun SettingsChoice(title: String, description: String, choices: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().nexvioGlass(RoundedCornerShape(14.dp)).padding(16.dp)) {
        Text(title, fontWeight=FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(description, color=Muted, fontSize=12.sp, lineHeight=17.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            choices.forEach { choice ->
                FilterChip(selected=selected == choice, onClick={ onSelect(choice) }, label={ Text(choice, fontSize=11.sp) })
            }
        }
    }
}

@Composable private fun SettingsInfoCard(title: String, description: String) {
    Column(Modifier.fillMaxWidth().nexvioGlass(RoundedCornerShape(14.dp)).padding(16.dp)) {
        Text(title, fontWeight=FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(description, color=Muted, fontSize=12.sp, lineHeight=17.sp)
    }
}

@Composable private fun SettingsScreen(onDetail:(String)->Unit) {
    val sections = listOf(
        "PROFILE" to listOf("Switch Profile" to "Change to a different profile", "Account" to "Account and sync status", "Watch party" to "Watch together with a party code", "Tracking" to "Connect tracking providers and choose Library tracking"),
        "GENERAL" to listOf("Layout" to "Home, streams, collections, and detail pages", "Content & Discovery" to "Manage add-ons and discovery sources", "Playback" to "Player behavior and playback preferences", "Integrations" to "Connect supported services", "Notifications" to "Episode release alerts and test notifications"),
        "ABOUT" to listOf("Supporters & Contributors" to "Project credits and acknowledgements", "Privacy Policy" to "Learn how Nexvio handles your data", "Licenses & Attribution" to "Data sources and open-source licenses", "Update channel" to "Choose stable or beta updates", "Check for updates" to "Check for the latest Nexvio release"),
        "ADVANCED" to listOf("Advanced" to "Startup and profile behavior")
    )
    LazyColumn(contentPadding=PaddingValues(start=20.dp,end=20.dp,top=20.dp,bottom=28.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item {
            Text("Settings", fontSize=30.sp, fontWeight=FontWeight.ExtraBold)
            Text("Make Nexvio yours", color=Muted)
            Spacer(Modifier.height(8.dp))
        }
        sections.forEach { (section, options) ->
            item {
                Text(section, color=Muted, fontSize=12.sp, fontWeight=FontWeight.Bold, letterSpacing=1.1.sp, modifier=Modifier.padding(top=8.dp,bottom=2.dp))
                Column(Modifier.fillMaxWidth().nexvioGlass(RoundedCornerShape(16.dp))) {
                    options.forEachIndexed { index, option ->
                        val (title, desc) = option
                        Row(Modifier.fillMaxWidth().clickable { onDetail(title) }.padding(horizontal=16.dp, vertical=15.dp), verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(title, fontWeight=FontWeight.SemiBold, color=Color.White)
                                Spacer(Modifier.height(4.dp))
                                Text(desc, color=Muted, fontSize=12.sp, lineHeight=17.sp)
                            }
                            Text("›", color=Accent, fontSize=25.sp)
                        }
                        if (index < options.lastIndex) Divider(color=Color.White.copy(alpha=0.06f))
                    }
                }
            }
        }
    }
}
@Composable private fun InfoPage(title:String) { Column(Modifier.fillMaxWidth().padding(20.dp).nexvioGlass(RoundedCornerShape(18.dp)).padding(18.dp)) { Text(title, fontSize=23.sp, fontWeight=FontWeight.Bold); Spacer(Modifier.height(12.dp)); Text(when(title) { "About Nexvio" -> "Nexvio 1.0.0 • Phase 2\nMovies • Series • Live TV\nAn original Android application."; "Search" -> "Search will become available when a real movie or series catalogue provider is connected."; "Appearance" -> "Nexvio currently uses its premium dark appearance."; "Playback preferences" -> "Live TV uses AndroidX Media3. Supported formats depend on stream and device compatibility."; "Content providers" -> "Movie and series provider integration is planned for a later phase."; "IPTV playlists" -> "Import an M3U/M3U8 file from Live TV or provide an HTTP/HTTPS playlist URL."; "Downloads" -> "Download supported direct media URLs and manage your offline files."; else -> "This feature is planned for a later Nexvio phase." }, color=Muted, lineHeight=23.sp); Spacer(Modifier.height(14.dp)); Text("NEXVIO", color=Accent, fontSize=10.sp, letterSpacing=1.5.sp) } }
