package com.panoli707.aetherio.nativeapp.ui

import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.panoli707.aetherio.nativeapp.data.*
import com.panoli707.aetherio.nativeapp.R
import kotlinx.coroutines.delay

internal object PlatformIntroSession {
    private val played = mutableSetOf<String>()

    @Synchronized
    fun claim(id: String): Boolean = played.add(id)
}

private val streamingPlatformCardOrder = listOf("netflix", "disney-plus", "prime-video", "hbo-max", "apple-tv-plus")

@Composable
internal fun StreamingPlatformRow(onOpen: (String) -> Unit) {
    val platforms = remember {
        DesktopHomeCatalog.platforms.sortedBy { platform ->
            streamingPlatformCardOrder.indexOf(platform.id).takeIf { it >= 0 } ?: streamingPlatformCardOrder.size
        }
    }
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().padding(top = 20.dp).testTag("streamingPlatforms")) {
        Text("Explora por plataforma", style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
        LazyRow(
            modifier = Modifier.testTag("streamingPlatforms:cards"),
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(platforms, key = { it.id }) { platform ->
                val route = "platform:${platform.id}"
                Box(
                    Modifier.size(72.dp)
                        .clip(shape)
                        .background(platformCardBrush(platform.id))
                        .border(1.dp, Color.White.copy(alpha = .10f), shape)
                        .testTag("catalogLink:$route")
                        .clickable(onClickLabel = "Explorar ${platform.name}") { onOpen(route) },
                    contentAlignment = Alignment.Center
                ) {
                    StreamingPlatformMark(platform)
                }
            }
        }
    }
}

@Composable
private fun StreamingPlatformMark(platform: StreamingPlatform) {
    val logo = platformCardLogo(platform.id)
    if (logo == null) {
        Text(platform.name, color = Color.White, style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp))
        return
    }

    val painter = if (platform.id == "apple-tv-plus") {
        // Use only the Apple symbol from the shared horizontal lockup.
        val lockup = ImageBitmap.imageResource(logo)
        remember(lockup) { BitmapPainter(lockup, srcSize = IntSize(lockup.width * 29 / 100, lockup.height)) }
    } else {
        painterResource(logo)
    }
    val markSize = when (platform.id) {
        "netflix" -> 49.dp
        "apple-tv-plus" -> 40.dp
        "crunchyroll" -> 44.dp
        "prime-video" -> 68.dp
        else -> 57.dp
    }
    Image(painter, contentDescription = platform.name, modifier = Modifier.size(markSize),
        contentScale = ContentScale.Fit,
        colorFilter = if (platform.id == "netflix") null else ColorFilter.tint(Color.White))
}

@Composable
internal fun CatalogNavigationRow(title: String, tag: String, entries: List<Pair<String, String>>, onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp).testTag(tag)) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
        LazyRow(modifier = Modifier.testTag("$tag:cards"), contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(entries, key = { it.first }) { (id, name) ->
                Column(Modifier.width(150.dp).height(84.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Panel)
                    .border(1.dp, Outline, RoundedCornerShape(20.dp))
                    .testTag("catalogLink:$id")
                    .clickable(onClickLabel = "Explorar $name") { onOpen(id) }
                    .padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Cream)
                }
            }
        }
    }
}

@Composable
internal fun HomeCatalogSection(section: CatalogSection, onSelect: (MediaItem) -> Unit, onCategory: (String) -> Unit,
    onRetry: () -> Unit, airing: AnimeSeasonState? = null, horizontalPosters: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp).testTag("homeSection:${section.id}")) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(section.title, style = MaterialTheme.typography.titleLarge)
            }
            if (section.items.isNotEmpty()) RoundAction("Ver ${section.title}", Icons.AutoMirrored.Filled.ArrowForward,
                { onCategory(if (section.id == "mal.airing_anime") "airing" else section.id) })
        }
        if (section.loading && section.items.isEmpty()) LoadingRow("Cargando ${section.title.lowercase()}…")
        if (section.error != null) TimedErrorStatusMessage("${section.title}: sin actualizar", section.error, "Reintentar", onRetry)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val bannerWidth = (maxWidth - 36.dp).coerceAtMost(520.dp)
            val coverWidth = posterWidth(maxWidth)
            LazyRow(modifier = Modifier.testTag("catalogItems:${section.id}"), contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(section.items, key = { _, item -> item.key }, contentType = { _, _ -> section.style }) { index, item ->
                    val width = Modifier.width(if (horizontalPosters) bannerWidth else coverWidth)
                        .testTag("homePoster:${section.id}:${item.key}")
                    val episode = if (section.id == "mal.airing_anime") airing?.entries?.firstOrNull { SeriesIdentity.item(it.item).key == SeriesIdentity.item(item).key } else null
                    when {
                        section.style == SectionStyle.FEATURED -> Featured(item, { onSelect(item) }, Modifier.width(bannerWidth))
                        episode != null -> AiringAnimeCard(episode.copy(item = item), { onSelect(item) }, width)
                        horizontalPosters -> HorizontalPoster(item, { onSelect(item) }, width,
                            rank = if (section.style == SectionStyle.RANKED) index + 1 else null)
                        else -> Poster(item, { onSelect(item) }, width, rank = if (section.style == SectionStyle.RANKED) index + 1 else null)
                    }
                }
            }
        }
    }
}

@Composable
internal fun CatalogBrowseScreen(state: CatalogBrowseState, grid: LazyGridState, scroll: LazyListState,
    onBack: () -> Unit, onSelect: (MediaItem) -> Unit, onCategory: (String) -> Unit, onRetry: () -> Unit,
    playPlatformIntros: Boolean = true) {
    val isPlatform = state.id?.startsWith("platform:") == true
    val platformId = state.id?.removePrefix("platform:").orEmpty()
    val introAsset = if (isPlatform && playPlatformIntros) PlatformIntros.asset(platformId) else null
    var showPlatformIntro by rememberSaveable(state.id, introAsset) { mutableStateOf(false) }
    LaunchedEffect(platformId, introAsset) {
        if (introAsset != null && !showPlatformIntro) {
            showPlatformIntro = PlatformIntroSession.claim(platformId)
        }
    }
    if (showPlatformIntro && introAsset != null) {
        BackHandler { showPlatformIntro = false }
        PlatformIntroOverlay(platformId, introAsset) { showPlatformIntro = false }
        return
    }

    val pageBackground = if (isPlatform) Modifier.background(brush = platformBackdropBrush(platformId)) else Modifier.background(Ink)
    Column(Modifier.fillMaxSize().then(pageBackground).testTag("catalogBrowse")) {
        ScreenHeader(if (isPlatform) "" else state.title.ifBlank { "Catálogo" }, onBack)
        if (isPlatform) {
            var selectedGenre by rememberSaveable(state.id) { mutableStateOf("Todos") }
            val genreOptions = remember(state.sections) {
                (state.sections.flatMap { it.items }.flatMap { it.genres } +
                    DesktopDiscover.movieGenres.keys + DesktopDiscover.seriesGenres.keys)
                    .filter(String::isNotBlank).distinct().sortedBy(String::lowercase)
            }
            PlatformHero(platformId, state.title)
            LazyColumn(state = scroll, modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 32.dp)) {
                if (state.loading) item("loading") { LoadingRow("Cargando catálogo…") }
                if (state.error != null) item("error") { TimedErrorStatusMessage("No se pudo actualizar", state.error, "Reintentar", onRetry) }
                item("trending-genres") {
                    Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
                        Text("En tendencia ahora", style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 8.dp))
                        LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item(key = "all-genres") {
                                FilterChip(selectedGenre == "Todos", { selectedGenre = "Todos" }, label = { Text("Todos") })
                            }
                            items(genreOptions, key = { it }) { genre ->
                                FilterChip(selectedGenre == genre, { selectedGenre = genre }, label = { Text(genre) })
                            }
                        }
                    }
                }
                items(state.sections, key = { it.id }) { section ->
                    val filteredItems = if (selectedGenre == "Todos") section.items else
                        section.items.filter { item -> item.genres.any { it.equals(selectedGenre, ignoreCase = true) } }
                    if (selectedGenre == "Todos" || filteredItems.isNotEmpty()) {
                        HomeCatalogSection(section.copy(items = filteredItems), onSelect, onCategory, onRetry)
                    }
                }
            }
        } else {
            if (state.loading) LoadingRow("Cargando catálogo…")
            if (state.error != null) TimedErrorStatusMessage("No se pudo actualizar", state.error, "Reintentar", onRetry)
            val items = state.sections.flatMap { it.items }.distinctBy { it.key }
            if (!state.loading && state.error == null && items.isEmpty()) StatusMessage("No hay títulos disponibles", "Prueba otra categoría.", "Reintentar", onRetry)
            CatalogGrid(items, grid, onSelect, Modifier.weight(1f))
        }
    }
}

private object PlatformIntros {
    private val videos = mapOf(
        "netflix" to R.raw.platform_intro_netflix,
        "hbo-max" to R.raw.platform_intro_hbo_max,
        "crunchyroll" to R.raw.platform_intro_crunchyroll,
        "prime-video" to R.raw.platform_intro_prime_video,
        "apple-tv-plus" to R.raw.platform_intro_apple_tv_plus,
        "mubi" to R.raw.platform_intro_mubi,
        "disney-plus" to R.raw.platform_intro_disney_plus
    )
    fun asset(id: String): Int? = videos[id]
}

@Composable
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun PlatformIntroOverlay(platformId: String, introAsset: Int, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val dismiss by rememberUpdatedState(onDismiss)
    val player = remember(introAsset) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri("android.resource://${context.packageName}/$introAsset"))
            repeatMode = Player.REPEAT_MODE_OFF
            volume = 1f
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> player.play()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> player.pause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) dismiss()
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) = dismiss()
        }
        player.addListener(listener)
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player) {
        delay(30_000)
        dismiss()
    }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .clipToBounds()
            .testTag("platformIntro:$platformId")
    ) {
        val portrait = maxHeight > maxWidth
        val background = if (portrait) Modifier.background(platformBackdropBrush(platformId))
            else Modifier.background(Color.Black)
        Box(Modifier.matchParentSize().then(background))
        AndroidView(
            factory = { viewContext ->
                // A texture is drawn with the Compose overlay rather than in a separate SurfaceView layer.
                val view = LayoutInflater.from(viewContext).inflate(R.layout.platform_intro_player, null) as PlayerView
                view.contentDescription = "Intro de ${DesktopHomeCatalog.platforms.firstOrNull { it.id == platformId }?.name.orEmpty()}"
                PlatformIntroFrame(viewContext, view)
            },
            update = { frame ->
                val view = frame.playerView
                // Limit portrait crop so wide wordmarks stay within the frame.
                view.resizeMode = if (portrait) AspectRatioFrameLayout.RESIZE_MODE_FIT
                    else AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                val scale = if (portrait) 1.14f else 1f
                view.scaleX = scale
                view.scaleY = scale
                view.player = player
                frame.extendEdges = portrait
            },
            onRelease = { frame ->
                frame.extendEdges = false
                frame.playerView.player = null
            },
            modifier = Modifier.fillMaxSize()
        )
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .padding(top = 12.dp, end = 16.dp)
                .heightIn(min = 48.dp).background(Color.Black.copy(alpha = .55f), RoundedCornerShape(24.dp))
                .testTag("skipPlatformIntro")
        ) {
            Icon(Icons.Default.Close, contentDescription = null, tint = Color.White)
            Spacer(Modifier.width(4.dp))
            Text("Omitir intro", color = Color.White)
        }
    }
}

@Composable
private fun PlatformHero(id: String, name: String) {
    val header = platformHeaders[id]
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val logoModifier = Modifier.testTag("platformHeroLogo").semantics { heading() }
            if (header != null) {
                Image(painterResource(header.logo), contentDescription = name, contentScale = ContentScale.Fit,
                    modifier = logoModifier.widthIn(max = 280.dp).fillMaxWidth().height(74.dp))
            } else {
                Text(name, modifier = logoModifier, style = MaterialTheme.typography.headlineSmall)
            }
            Text(header?.description ?: "Explora películas y series populares de $name.",
                style = MaterialTheme.typography.bodyMedium, color = Cream, textAlign = TextAlign.Center)
        }
    }
}

private data class PlatformHeader(val logo: Int, val description: String)

// Title artwork and copy from Aetherio PC's public/assets/streaming-platforms and streamingPlatforms.ts.
private val platformHeaders = mapOf(
    "netflix" to PlatformHeader(R.drawable.platform_title_netflix,
        "Disfruta de series, películas, documentales y producciones originales de todo el mundo, con historias para todos los gustos."),
    "hbo-max" to PlatformHeader(R.drawable.platform_title_hbo_max,
        "Explora grandes historias, series originales, películas exitosas y contenido exclusivo de HBO, Warner Bros. y DC."),
    "crunchyroll" to PlatformHeader(R.drawable.platform_title_crunchyroll,
        "Sumérgete en el mundo del anime con miles de episodios, películas y nuevos estrenos directamente desde Japón."),
    "prime-video" to PlatformHeader(R.drawable.platform_title_prime_video,
        "Disfruta de películas, series y producciones originales de Prime Video, con estrenos para todos los gustos."),
    "apple-tv-plus" to PlatformHeader(R.drawable.platform_title_apple_tv_plus,
        "Disfruta de series y películas originales exclusivas, con historias innovadoras, producciones galardonadas y nuevos estrenos cada semana."),
    "mubi" to PlatformHeader(R.drawable.platform_title_mubi,
        "Descubre una selección cuidadosamente elegida de cine independiente, clásicos, películas de autor y obras premiadas de todo el mundo."),
    "disney-plus" to PlatformHeader(R.drawable.platform_title_disney_plus,
        "Descubre la magia de Disney, Pixar, Marvel, Star Wars y National Geographic, con clásicos inolvidables y producciones exclusivas.")
)

private fun platformBackdropBrush(id: String) = when (id) {
    "netflix" -> Brush.radialGradient(listOf(Color(0xFF351315), Color(0xFF1B1113), Ink), center = Offset.Zero, radius = 1900f)
    "hbo-max" -> Brush.radialGradient(listOf(Color(0xFF2A1B42), Color(0xFF17131D), Ink), center = Offset.Zero, radius = 1900f)
    "crunchyroll" -> Brush.radialGradient(listOf(Color(0xFF382510), Color(0xFF1C1711), Ink), center = Offset.Zero, radius = 1900f)
    "prime-video" -> Brush.radialGradient(listOf(Color(0xFF122B39), Color(0xFF13191D), Ink), center = Offset.Zero, radius = 1900f)
    "disney-plus" -> Brush.radialGradient(listOf(Color(0xFF172B52), Color(0xFF121720), Ink), center = Offset.Zero, radius = 1900f)
    "apple-tv-plus" -> Brush.radialGradient(listOf(Color(0xFF29292D), Color(0xFF171719), Ink), center = Offset.Zero, radius = 1900f)
    "mubi" -> Brush.radialGradient(listOf(Color(0xFF19383B), Color(0xFF121A1B), Ink), center = Offset.Zero, radius = 1900f)
    else -> Brush.radialGradient(listOf(Panel, Ink), center = Offset.Zero, radius = 1900f)
}

private fun platformCardBrush(id: String) = when (id) {
    "netflix", "hbo-max" -> Brush.linearGradient(listOf(Color(0xFF0A0A0A), Color(0xFF020202)))
    "crunchyroll" -> Brush.verticalGradient(listOf(Color(0xFFD14E04), Color(0xFFB53305)))
    "prime-video" -> Brush.verticalGradient(listOf(Color(0xFF0872ED), Color(0xFF0951CD)))
    "disney-plus" -> Brush.verticalGradient(listOf(Color(0xFF092730), Color(0xFF10434F), Color(0xFF167E8B)))
    "apple-tv-plus" -> Brush.linearGradient(listOf(Color(0xFF333336), Color(0xFF151517)))
    "mubi" -> Brush.linearGradient(listOf(Color(0xFF202B89), Color(0xFF121944)))
    else -> Brush.linearGradient(listOf(Panel, Panel))
}

private fun platformCardLogo(id: String) = when (id) {
    "netflix" -> R.drawable.netflix_logo
    "hbo-max" -> R.drawable.hbo_max_logo
    "disney-plus" -> R.drawable.disney_plus_logo
    "prime-video" -> R.drawable.prime_video_logo
    "apple-tv-plus" -> R.drawable.apple_tv_plus_logo
    "crunchyroll" -> R.drawable.crunchyroll_brand
    else -> null
}
