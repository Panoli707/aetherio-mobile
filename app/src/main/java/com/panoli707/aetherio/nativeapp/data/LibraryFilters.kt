package com.panoli707.aetherio.nativeapp.data

import java.text.Collator
import java.util.Locale

data class LibraryFilters(val list: String = "all", val type: String = "all", val genre: String = "all", val sort: String = "added_desc", val status: String = "all")
internal data class LibraryEntry(val item: MediaItem, val addedAt: Long, val list: String, val label: String,
    val status: AnimeStatus? = null, val seasonStatuses: Set<AnimeStatus> = emptySet(),
    val seasons: Map<Int, AnimeStatus> = emptyMap(), val seasonCards: Map<Int, MediaItem> = emptyMap(),
    val displayItem: MediaItem = item)
internal data class LibraryFacet(val key: String, val label: String, val count: Int)
internal data class FilteredLibrary(val entries: List<LibraryEntry>, val lists: List<LibraryFacet>,
    val types: List<LibraryFacet>, val genres: List<LibraryFacet>, val filters: LibraryFilters)

/** Desktop libraryLogic semantics, preserving mobile's in-progress and followed-anime library. */
internal object LibraryFiltering {
    private fun genreKey(value: String) = value.trim().lowercase(Locale.ROOT)

    fun entries(state: AppState): List<LibraryEntry> {
        val entries = linkedMapOf<String, LibraryEntry>()
        val remoteStatuses = state.animeTracking.connections[AnimeService.ANILIST]?.entries.orEmpty()
            .mapNotNull { remote -> remote.item()?.let { SeriesIdentity.item(it).key to remote.status } }.toMap()
        fun add(item: MediaItem, time: Long, list: String, label: String) {
            val canonical = SeriesIdentity.item(item)
            if (canonical.key in state.hiddenLibraryItems) return
            val old = entries[canonical.key]
            val enriched = canonical.copy(genres = (canonical.genres + old?.item?.genres.orEmpty()).distinct())
            entries[canonical.key] = LibraryEntry(enriched, time, list, label)
        }
        state.watchProgress.filter { it.watched || it.positionMs > 0 }.sortedBy { it.updatedAt }.forEach {
            add(it.target.item, it.updatedAt, "activity", "Actividad")
        }
        state.watchingAnime.forEach { if (SeriesIdentity.item(it).key !in entries) add(it, 0, "following", "En seguimiento") }
        // Connected lists are read-only here: browsing never imports or overwrites local progress.
        state.animeTracking.connections[AnimeService.ANILIST]?.let { connection ->
            connection.entries.forEach { entry -> entry.item()?.let {
                add(it.copy(genres = listOf("Anime")), connection.updatedAt, "anilist:${entry.status?.name ?: "UNKNOWN"}", "${entry.status?.label ?: "Sin estado"} en AniList")
            } }
        }
        state.savedItems.forEachIndexed { index, item -> add(item,
            state.savedAddedAt[SeriesIdentity.item(item).key]?.takeIf { it > 0 } ?: -index.toLong(), "saved", "Mi lista") }
        return entries.values.map { entry ->
            val saved = entry.list == "saved"
            val seasonNumbers = if (!entry.item.isAnime) emptySet() else (state.mediaStates.keys.mapNotNull { key ->
                Regex("^${Regex.escape(entry.item.key)}:season:([0-9]+)$").matchEntire(key)?.groupValues?.get(1)?.toIntOrNull()
            } + state.watchProgress.filter { it.target.item.key == entry.item.key }.mapNotNull { it.target.season }).toSet()
            val seasons = seasonNumbers.associateWith { season -> effectiveMediaListState(entry.item, season,
                state.mediaStates, state.watchProgress, saved).status }
            val global = effectiveMediaListState(entry.item, null, state.mediaStates, state.watchProgress, saved).status
            val remoteStatus = remoteStatuses[entry.item.key]
            val cards = state.librarySeasonCards.filter { it.key == entry.item.key && it.seasonHint != null }
                .associateBy { requireNotNull(it.seasonHint) }
            val useRemoteStatus = remoteStatus != null && entry.list.startsWith("anilist:")
            entry.copy(status = if (useRemoteStatus) remoteStatus else global,
                seasonStatuses = if (useRemoteStatus && seasons.isEmpty()) setOf(requireNotNull(remoteStatus))
                else seasons.values.toSet(), seasons = seasons, seasonCards = cards)
        }
    }

    fun filter(entries: List<LibraryEntry>, filters: LibraryFilters): FilteredLibrary {
        val list = filters.list.takeIf { it == "all" || entries.any { entry -> entry.list == it } } ?: "all"
        val base = entries.filter { entry ->
            (list == "all" || entry.list == list) && (filters.status == "all" ||
                (if (entry.seasons.isNotEmpty()) entry.seasonStatuses.any { it.name == filters.status }
                else entry.status?.name == filters.status))
        }.flatMap { entry ->
            val matching = entry.seasons.filterValues { it.name == filters.status }.keys.sorted()
            if (filters.status == "all" || matching.isEmpty()) listOf(entry)
            else matching.map { season ->
                val target = entry.item.copy(seasonHint = season, animeEntryId = null)
                val card = entry.seasonCards[season] ?: target.copy(title = "${entry.item.title} · Temporada $season")
                entry.copy(item = target, displayItem = card)
            }
        }
        fun hasType(entry: LibraryEntry, candidate: String) = when (candidate) {
            "anime" -> entry.item.type == MediaType.SERIES && entry.item.isAnime
            "tv" -> entry.item.type == MediaType.SERIES && !entry.item.isAnime
            "movie" -> entry.item.type == MediaType.MOVIE
            else -> true
        }
        val type = filters.type.takeIf { it == "all" || base.any { entry -> hasType(entry, it) } } ?: "all"
        val genre = filters.genre.takeIf { it == "all" || base.any { entry -> entry.item.genres.any { name -> genreKey(name) == it } } } ?: "all"
        val normalized = filters.copy(list = list, type = type, genre = genre,
            sort = filters.sort.takeIf { it in setOf("added_desc", "added_asc", "title_asc", "title_desc") } ?: "added_desc")
        fun matchesType(entry: LibraryEntry) = type == "all" || hasType(entry, type)
        fun matchesGenre(entry: LibraryEntry) = genre == "all" || entry.item.genres.any { genreKey(it) == genre }
        val collator = Collator.getInstance(Locale.forLanguageTag("es")).apply { strength = Collator.PRIMARY }
        val titles = Comparator<LibraryEntry> { a, b ->
            fun title(entry: LibraryEntry) = entry.item.title.trim().replace(Regex("^(the|an|a|el|la|los|las|un|una)\\s+", RegexOption.IGNORE_CASE), "")
            collator.compare(title(a), title(b))
        }
        val ordering = when (normalized.sort) {
            "added_asc" -> compareBy<LibraryEntry> { it.addedAt }.then(titles)
            "title_asc" -> titles
            "title_desc" -> titles.reversed()
            else -> compareByDescending<LibraryEntry> { it.addedAt }.then(titles)
        }
        val lists = entries.groupBy { it.list }.map { (key, values) -> LibraryFacet(key, values.first().label, values.size) }
            .sortedBy { when (it.key) { "saved" -> 0; "activity" -> 1; else -> 2 } }
        val typeBase = base.filter(::matchesGenre)
        val genreBase = base.filter(::matchesType)
        val types = listOf("movie", "tv", "anime").mapNotNull { candidate ->
            val count = typeBase.count { hasType(it, candidate) }
            if (count == 0 && type != candidate) null else LibraryFacet(candidate,
                when (candidate) { "movie" -> "Películas"; "anime" -> "Anime"; else -> "Series" }, count)
        }
        val genres = base.flatMap { it.item.genres }.filter(String::isNotBlank).associateBy(::genreKey).map { (key, label) ->
            LibraryFacet(key, label, genreBase.count { entry -> entry.item.genres.any { genreKey(it) == key } })
        }.sortedWith { a, b -> collator.compare(a.label, b.label) }
        return FilteredLibrary(base.filter { matchesType(it) && matchesGenre(it) }.sortedWith(ordering),
            listOf(LibraryFacet("all", "Todo", entries.size)) + lists,
            listOf(LibraryFacet("all", "Todos", typeBase.size)) + types,
            listOf(LibraryFacet("all", "Todos los géneros", genreBase.size)) + genres, normalized)
    }
}
