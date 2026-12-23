package com.panoli707.aetherio.nativeapp.data

internal object LibraryCatalog {
    enum class AnimeFilter(val label: String) {
        ALL("Todo"), CURRENT_SEASON("De temporada"), OTHER_SEASONS("Otras temporadas")
    }

    fun all(state: AppState): List<MediaItem> = SeriesIdentity.items(
        state.watchProgress.sortedByDescending { it.updatedAt }.filter { it.positionMs > 0 || it.watched }.map { it.target.item } +
            state.watchingAnime + state.savedItems)

    fun currentAnime(state: AppState, filter: AnimeFilter = AnimeFilter.ALL): List<MediaItem> {
        val remoteWatching = state.animeTracking.connections[AnimeService.ANILIST]?.entries.orEmpty()
            .filter { it.status == AnimeStatus.WATCHING || it.status == AnimeStatus.REWATCHING }.mapNotNull { it.item() }
        val tracked = (state.watchingAnime + remoteWatching).map(SeriesIdentity::item)
            .distinctBy { it.key }
        val seasonal = state.animeSeason.entries.sortedByDescending { it.latestAiringAt ?: 0 }
            .map { SeriesIdentity.item(it.item) }.distinctBy { it.key }
        fun follows(item: MediaItem) = tracked.any { samePart(item, it) }
        val items = when (filter) {
            AnimeFilter.ALL -> (seasonal.filter(::follows) + tracked).distinctBy { it.key }
            AnimeFilter.CURRENT_SEASON -> seasonal.filter(::follows)
            AnimeFilter.OTHER_SEASONS -> tracked.filter { trackedItem -> seasonal.none { samePart(it, trackedItem) } }
        }
        return items.mapNotNull { current ->
            val entry = state.animeSeason.entries.firstOrNull { SeriesIdentity.item(it.item).key == current.key }
            val progress = state.watchProgress.filter { matchesCurrent(current, it.target) }
            val remote = state.animeTracking.connections[AnimeService.ANILIST]?.entries
                ?.firstOrNull { it.id.toString() == (current.animeEntryId ?: current.id) }
            val total = current.episodeCount ?: entry?.item?.episodeCount ?: remote?.episodes?.takeIf { it > 0 }
            if (remote?.status in setOf(AnimeStatus.COMPLETED, AnimeStatus.PAUSED, AnimeStatus.DROPPED)) return@mapNotNull null
            if (total != null && progress.filter { it.watched }.distinctBy { it.target.key }.size >= total) return@mapNotNull null
            current
        }.distinctBy { it.key }
    }

    fun currentProgress(state: AppState, current: List<MediaItem>): List<WatchProgress> {
        val partial = WatchProgressRules.continuing(state.watchProgress)
            .filter { progress -> current.any { matchesCurrent(it, progress.target) } &&
                releaseAllowed(state, progress.target) }
        val next = current.mapNotNull { item ->
            if (!item.isAnime || item.type != MediaType.SERIES) return@mapNotNull null
            val seasonal = state.animeSeason.entries.firstOrNull { SeriesIdentity.item(it.item) == item }
            val remote = state.animeTracking.connections[AnimeService.ANILIST]?.entries
                ?.firstOrNull { it.id.toString() == (item.animeEntryId ?: item.id) }
            val entryItem = seasonal?.item ?: item
            val id = entryItem.id.toIntOrNull() ?: item.animeEntryId?.toIntOrNull() ?: return@mapNotNull null
            val total = entryItem.episodeCount ?: item.episodeCount ?: remote?.episodes?.takeIf { it > 0 }
            val localProgress = state.watchProgress.filter { matchesCurrent(item, it.target) }
            val locallyWatched = localProgress.filter { it.watched }.distinctBy { it.target.key }.size
            val hasPartial = localProgress.any { !it.watched && it.positionMs > 0 }
            if (remote?.status != AnimeStatus.REWATCHING && total != null && locallyWatched >= total && !hasPartial)
                return@mapNotNull null
            val watched = if (remote != null) (1..remote.progress.coerceAtMost(100_000)).toMutableSet() else
                state.watchProgress.asSequence().filter { it.watched }.mapNotNull { progress ->
                    val target = progress.target
                    val mapped = AnimeSyncRules.episode(target, SeriesIdentity.index)
                    when {
                        mapped?.first == id -> mapped.second
                        target.item.key == entryItem.key && target.season == 1 -> target.episode
                        else -> null
                    }
                }.toMutableSet()
            val partialEpisode = partial.firstOrNull { matchesCurrent(item, it.target) }?.target?.let { target ->
                AnimeSyncRules.episode(target, SeriesIdentity.index)?.takeIf { it.first == id }?.second
                    ?: target.episode.takeIf { target.item.key == entryItem.key }
            }
            var episode = 1
            while ((episode in watched || episode == partialEpisode) && episode < 100_000) episode++
            if (total != null && episode > total) return@mapNotNull null
            val target = SeriesIdentity.index.target(WatchTarget(entryItem, 1, episode, "Episodio $episode"))
            WatchProgress(target).takeIf { releaseAllowed(state, target) }
        }
        return (partial + next).distinctBy { it.target.key }
    }

    /** The announced series total is never evidence that an episode has aired. */
    fun releaseAllowed(state: AppState, target: WatchTarget, nowSeconds: Long = System.currentTimeMillis() / 1000): Boolean {
        if (!target.item.isAnime || target.item.type != MediaType.SERIES) return true
        val seasonal = state.animeSeason.entries.firstOrNull { matchesCurrent(SeriesIdentity.item(it.item), target) }
            ?: return true
        val latest = seasonal.latestEpisode ?: return false
        val airedAt = seasonal.latestAiringAt ?: return false
        if (airedAt > nowSeconds) return false
        val mapped = AnimeSyncRules.episode(target, SeriesIdentity.index)
        val episode = if (mapped?.first?.toString() == seasonal.item.id) mapped.second else target.episode ?: return false
        return episode in 1..latest
    }

    fun matchesCurrent(current: MediaItem, target: WatchTarget): Boolean {
        if (current.key != target.item.key || (current.seasonHint != null && current.seasonHint != target.season)) return false
        val parts = SeriesIdentity.index.parts(current)
        val part = parts.firstOrNull { it.animeId == current.animeEntryId } ?: return true
        val start = part.offset - SeriesIdentity.index.baseOffset(parts, part.season)
        val end = current.episodeCount?.let { start + it } ?: parts.filter { it.season == part.season && it.offset > part.offset }
            .minOfOrNull { it.offset - SeriesIdentity.index.baseOffset(parts, part.season) } ?: Int.MAX_VALUE
        return target.episode != null && target.episode > start && target.episode <= end
    }

    private fun samePart(first: MediaItem, second: MediaItem): Boolean {
        if (first.key != second.key) return false
        if ((first.animeEntryId != null || second.animeEntryId != null) && first.animeEntryId != second.animeEntryId) return false
        if ((first.seasonHint != null || second.seasonHint != null) && first.seasonHint != second.seasonHint) return false
        return true
    }
}
