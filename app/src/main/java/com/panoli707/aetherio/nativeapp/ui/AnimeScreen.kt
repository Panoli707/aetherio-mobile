package com.panoli707.aetherio.nativeapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.panoli707.aetherio.nativeapp.data.*

@Composable
internal fun AnimeScreen(state: AppState, scroll: LazyListState, onSelect: (MediaItem) -> Unit,
    onContinue: (WatchProgress) -> Unit, onAiring: () -> Unit, onBack: (() -> Unit)? = null) {
    var animeFilter by rememberSaveable { mutableStateOf(LibraryCatalog.AnimeFilter.ALL) }
    val current = LibraryCatalog.currentAnime(state, animeFilter)
    val continuing = LibraryCatalog.currentProgress(state, current)
    val hero = current.firstOrNull()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = posterColumns(maxWidth)
        LazyColumn(state = scroll, modifier = Modifier.fillMaxSize().testTag("animeScroll"),
            contentPadding = PaddingValues(bottom = 120.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            item(key = "animeHeader") {
                if (hero == null) Spacer(Modifier.height(1.dp)) else Box(Modifier.fillMaxWidth().height((maxWidth / (16f / 9f)).coerceAtMost(260.dp) + if (onBack != null) WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 80.dp else 0.dp)) {
                    CanonicalPoster(hero, Modifier.fillMaxSize(), portrait = false)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Ink))))
                    Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                        Text(if (continuing.isNotEmpty()) "Continuar viendo" else "Estás viendo", style = MaterialTheme.typography.titleLarge)
                        Text(hero.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            item(key = "animeContinue") {
                if (hero == null || continuing.isEmpty()) Text("Continuar viendo", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(18.dp))
                if (continuing.isEmpty()) Text("Los episodios a medias y el siguiente capítulo de tus animes en seguimiento aparecerán aquí.", color = Muted, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
                else LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(continuing, key = { it.target.key }) { progress ->
                        val upcoming = !progress.watched && progress.positionMs == 0L && progress.durationMs == 0L
                        Column(Modifier.width(280.dp).clickable(onClickLabel = "Continuar ${progress.target.item.title}") { onContinue(progress) }) {
                            if (progress.target.episode != null)
                                EpisodeArtwork(progress.target.imageUrl, progress.target.item, Modifier.fillMaxWidth().height(158.dp).clip(RoundedCornerShape(14.dp)))
                            else CanonicalPoster(progress.target.item, Modifier.fillMaxWidth().height(158.dp).clip(RoundedCornerShape(14.dp)),
                                portrait = false)
                            if (!upcoming) LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = Outline)
                            Text(progress.target.episodeTitle.ifBlank { progress.target.item.title }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                            Text(if (upcoming) "Siguiente capítulo · E${progress.target.episode} · ${progress.target.item.title}"
                                else "T${progress.target.season} · E${progress.target.episode} · ${progress.target.item.title}", color = Muted,
                                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (upcoming) "Aún no empezado" else "${watchTime(progress.positionMs)} / ${watchTime(progress.durationMs)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item(key = "watchingHeading") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 28.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Estás viendo", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    var filterExpanded by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { filterExpanded = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                            Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(animeFilter.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Default.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = filterExpanded, onDismissRequest = { filterExpanded = false }) {
                            LibraryCatalog.AnimeFilter.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    leadingIcon = { if (animeFilter == option) Icon(Icons.Default.Check, contentDescription = null) },
                                    onClick = { animeFilter = option; filterExpanded = false },
                                    modifier = Modifier.testTag("animeFilter:${option.name}")
                                )
                            }
                        }
                    }
                }
                Text(if (animeFilter == LibraryCatalog.AnimeFilter.CURRENT_SEASON) "En seguimiento · ${state.animeSeason.season.label}"
                    else if (animeFilter == LibraryCatalog.AnimeFilter.OTHER_SEASONS) "Animes que sigues de otras temporadas"
                    else "Temporada actual y otras temporadas",
                    color = Muted, modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
            }
            if (current.isEmpty()) item(key = "watchingEmpty") {
                if (state.animeSeason.loading) LoadingRow("Consultando tu temporada…")
                else StatusMessage(
                    when (animeFilter) {
                        LibraryCatalog.AnimeFilter.CURRENT_SEASON -> "Sin animes seguidos de esta temporada"
                        LibraryCatalog.AnimeFilter.OTHER_SEASONS -> "No sigues animes de otras temporadas"
                        LibraryCatalog.AnimeFilter.ALL -> "No hay animes en seguimiento"
                    },
                    when (animeFilter) {
                        LibraryCatalog.AnimeFilter.CURRENT_SEASON -> "Los animes que sigues de otras temporadas no aparecen con este filtro."
                        LibraryCatalog.AnimeFilter.OTHER_SEASONS -> "Los animes de la temporada actual no aparecen con este filtro."
                        LibraryCatalog.AnimeFilter.ALL -> "Sigue animes desde su ficha para verlos aquí."
                    },
                    if (animeFilter == LibraryCatalog.AnimeFilter.CURRENT_SEASON) "Ver temporada actual" else null, onAiring)
            }
            itemsIndexed(current.chunked(columns), key = { _, row -> "watching:${row.first().animeEntryId ?: row.first().key}" }) { _, row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { item ->
                        val watched = state.watchProgress.filter { LibraryCatalog.matchesCurrent(item, it.target) && it.watched && (it.target.season ?: 0) > 0 }
                            .distinctBy { it.target.key }.size
                        val progress = state.watchProgress.filter { LibraryCatalog.matchesCurrent(item, it.target) }
                            .maxByOrNull { it.updatedAt }?.takeIf { !it.watched && it.positionMs > 0 }
                        Column(Modifier.weight(1f)) {
                            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(14.dp))
                                .testTag("watchingArt:${item.animeEntryId ?: item.key}").clickable(onClickLabel = "Ver ${item.title}") { onSelect(item) }) {
                                CanonicalPoster(item, Modifier.fillMaxSize())
                                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Ink))))
                                Text(if (item.episodeCount != null) "$watched/${item.episodeCount} vistos" else "$watched vistos",
                                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp), style = MaterialTheme.typography.labelMedium)
                            }
                            Text(item.title, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                            Text(item.animeSeasonLabel.ifBlank { item.year }, color = Muted, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { if (progress != null) onContinue(progress) else onSelect(item) }) { Text(if (progress != null) "Continuar" else "Ver capítulos") }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (onBack != null) Box(Modifier.align(Alignment.TopCenter)) { ScreenHeader("", onBack) }
    }
}

@Composable
internal fun SeasonalAnimeScreen(state: AnimeSeasonState, scroll: LazyListState, onBack: () -> Unit,
    onSelect: (MediaItem) -> Unit, onRetry: () -> Unit, day: String, onDay: (String) -> Unit) {
    val entries = state.entries.sortedByDescending { it.latestAiringAt ?: 0 }.distinctBy { SeriesIdentity.item(it.item).key }
        .filter { day == "all" || (day == "unknown" && it.weekday == null) || it.weekday?.name == day }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Anime emitiéndose ahora", onBack)
        Text(state.season.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 18.dp))
        Text("AniList · emisión original en Japón (JST). No indica disponibilidad de subtítulos o doblaje.",
            style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf("all" to "Todos") + AnimeWeekday.entries.map { it.name to it.label } + listOf("unknown" to "Sin horario")).forEach { (key, label) ->
                FilterChip(selected = day == key, onClick = { onDay(key) }, label = { Text(label) })
            }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val columns = posterColumns(maxWidth)
            LazyColumn(state = scroll, contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (state.error != null) item(key = "seasonError") {
                    TimedErrorStatusMessage("No se pudo actualizar la temporada", state.error, "Reintentar", onRetry)
                }
                if (state.loading && state.entries.isEmpty()) item(key = "seasonLoading") {
                    LoadingRow("Consultando la temporada actual…")
                }
                else if (entries.isEmpty() && state.loaded && state.error == null && !state.loading) item(key = "seasonEmpty") {
                    StatusMessage("Sin emisiones para este filtro", "No hay animes en emisión de ${state.season.label} con ese horario confirmado.")
                }
                items(entries.chunked(columns), key = { row -> row.first().item.key }) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { entry -> Column(Modifier.weight(1f)) {
                            Poster(entry.item, { onSelect(entry.item) })
                            Text(entry.weekday?.label ?: "Sin horario confirmado", color = Cream, style = MaterialTheme.typography.bodySmall)
                            entry.nextEpisode?.let { Text("Próximo: episodio $it", color = Muted, style = MaterialTheme.typography.bodySmall) }
                        } }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}
