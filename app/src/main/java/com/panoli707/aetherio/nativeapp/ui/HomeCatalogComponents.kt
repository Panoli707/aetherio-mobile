package com.panoli707.aetherio.nativeapp.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.panoli707.aetherio.nativeapp.data.*
import com.panoli707.aetherio.nativeapp.R

@Composable
internal fun CatalogNavigationRow(title: String, tag: String, entries: List<Pair<String, String>>, onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp).testTag(tag)) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
        LazyRow(modifier = Modifier.testTag("$tag:cards"), contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(entries, key = { it.first }) { (id, name) ->
                val isPlatform = id.startsWith("platform:")
                val brand = if (isPlatform) platformBrand(id.removePrefix("platform:")) else null
                val platformId = id.removePrefix("platform:")
                Column(Modifier.width(if (isPlatform) 208.dp else 150.dp).height(if (isPlatform) 136.dp else 84.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isPlatform) platformCardBrush(platformId) else Brush.linearGradient(listOf(Panel, Panel)))
                    .border(1.dp, brand?.accent?.copy(alpha = .58f) ?: Outline, RoundedCornerShape(20.dp))
                    .testTag("catalogLink:$id")
                    .clickable(onClickLabel = "Explorar $name") { onOpen(id) }
                    .padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    if (isPlatform) PlatformLogo(platformId, Modifier.fillMaxWidth().height(74.dp))
                    else Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Cream)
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
    onBack: () -> Unit, onSelect: (MediaItem) -> Unit, onCategory: (String) -> Unit, onRetry: () -> Unit) {
    val isPlatform = state.id?.startsWith("platform:") == true
    val platformId = state.id?.removePrefix("platform:").orEmpty()
    val pageBackground = if (isPlatform) Modifier.background(brush = platformBackdropBrush(platformId)) else Modifier.background(Ink)
    Column(Modifier.fillMaxSize().then(pageBackground).testTag("catalogBrowse")) {
        ScreenHeader(if (isPlatform) "" else state.title.ifBlank { "Catálogo" }, onBack)
        if (isPlatform) {
            val brand = platformBrand(platformId)
            var selectedGenre by rememberSaveable(state.id) { mutableStateOf("Todos") }
            var selectedType by rememberSaveable(state.id) { mutableStateOf("Todo") }
            val visibleSections = remember(state.sections, selectedType) {
                state.sections.filter { section -> when (selectedType) {
                    "Películas" -> ".movie." in section.id
                    "Series" -> ".series." in section.id && ".anime." !in section.id
                    "Anime" -> ".anime." in section.id
                    else -> true
                } }
            }
            val genreOptions = remember(visibleSections) {
                (visibleSections.flatMap { it.items }.flatMap { it.genres } +
                    DesktopDiscover.movieGenres.keys + DesktopDiscover.seriesGenres.keys)
                    .filter(String::isNotBlank).distinct().sortedBy(String::lowercase)
            }
            PlatformHero(platformId, state.title)
            LazyColumn(state = scroll, contentPadding = PaddingValues(bottom = 32.dp)) {
                if (state.loading) item("loading") { LoadingRow("Cargando catálogo…") }
                if (state.error != null) item("error") { TimedErrorStatusMessage("No se pudo actualizar", state.error, "Reintentar", onRetry) }
                item("platform-types") {
                    LazyRow(Modifier.fillMaxWidth().testTag("platformTypeFilters"),
                        contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("Todo", "Películas", "Series", "Anime"), key = { it }) { type ->
                            FilterChip(selectedType == type, {
                                selectedType = type
                                selectedGenre = "Todos"
                            }, label = { Text(type) }, modifier = Modifier.testTag("platformType:$type"))
                        }
                    }
                }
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
                items(visibleSections, key = { it.id }) { section ->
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

@Composable
private fun PlatformHero(id: String, name: String) {
    val description = when (id) {
        "netflix" -> "Disfruta de series, películas, documentales y producciones originales de todo el mundo, con historias para todos los gustos."
        "crunchyroll" -> "Explora anime, películas y series para descubrir tu próxima historia favorita."
        "mubi" -> "Descubre cine seleccionado de todo el mundo."
        else -> "Explora películas y series populares de $name."
    }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 16.dp)
            .heightIn(min = 160.dp, max = 210.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.fillMaxWidth().widthIn(max = 560.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PlatformLogo(id, Modifier.widthIn(max = 260.dp).fillMaxWidth().height(76.dp).testTag("platformHeroLogo"))
            Text(description, style = MaterialTheme.typography.bodyMedium, color = Cream,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

private data class PlatformBrand(val accent: Color, val logo: Int?)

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
    "netflix" -> Brush.linearGradient(listOf(Color(0xFF050505), Color(0xFF111111)))
    "hbo-max" -> Brush.linearGradient(listOf(Color(0xFF7716D7), Color(0xFF315FE6)))
    "crunchyroll" -> Brush.linearGradient(listOf(Color(0xFFFF6A00), Color(0xFFF04D00)))
    "prime-video" -> Brush.linearGradient(listOf(Color(0xFF087FC2), Color(0xFF159FE4)))
    "disney-plus" -> Brush.linearGradient(listOf(Color(0xFF102C62), Color(0xFF101827)))
    "apple-tv-plus" -> Brush.linearGradient(listOf(Color(0xFF242426), Color(0xFF101012)))
    "mubi" -> Brush.linearGradient(listOf(Color(0xFF174D55), Color(0xFF101C20)))
    else -> Brush.linearGradient(listOf(Panel, Panel))
}

private fun platformBrand(id: String) = when (id) {
    "netflix" -> PlatformBrand(Color(0xFFE50914), R.drawable.netflix_logo)
    "hbo-max" -> PlatformBrand(Color(0xFF995CFF), R.drawable.hbo_max_logo)
    "disney-plus" -> PlatformBrand(Color(0xFF4888FF), R.drawable.disney_plus_logo)
    "prime-video" -> PlatformBrand(Color(0xFF00A8E1), R.drawable.prime_video_logo)
    "apple-tv-plus" -> PlatformBrand(Color(0xFFECECF0), R.drawable.apple_tv_plus_logo)
    "crunchyroll" -> PlatformBrand(Color(0xFFF47521), R.drawable.crunchyroll_brand)
    "mubi" -> PlatformBrand(Color(0xFF6DA3A8), null)
    else -> PlatformBrand(Accent, null)
}

@Composable
private fun PlatformLogo(id: String, modifier: Modifier = Modifier) {
    val brand = platformBrand(id)
    if (id == "netflix") {
        Text("NETFLIX", modifier = modifier.wrapContentSize(Alignment.Center), color = brand.accent, fontSize = 34.sp,
            fontWeight = FontWeight.Black, letterSpacing = 3.sp, maxLines = 1,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    } else if (id == "crunchyroll") {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Image(painterResource(brand.logo!!), contentDescription = null, contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(Cream), modifier = Modifier.size(46.dp))
            Text("Crunchyroll", color = Cream, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    } else if (id == "mubi") {
        Text("MUBI", modifier = modifier.wrapContentSize(Alignment.Center), color = Cream, fontSize = 34.sp, fontWeight = FontWeight.Black,
            letterSpacing = 7.sp, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    } else if (brand.logo != null) {
        val tint = if (id == "prime-video") Color(0xFF061C2B) else Cream
        val colorFilter = ColorFilter.tint(tint)
        Image(painterResource(brand.logo), contentDescription = null, contentScale = ContentScale.Fit,
            colorFilter = colorFilter, modifier = modifier.wrapContentSize(Alignment.Center))
    } else {
        Text(DesktopHomeCatalog.platforms.firstOrNull { it.id == id }?.name.orEmpty(),
            color = Cream, style = MaterialTheme.typography.titleMedium, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = modifier)
    }
}
