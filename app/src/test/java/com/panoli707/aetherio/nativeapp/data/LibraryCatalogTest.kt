package com.panoli707.aetherio.nativeapp.data

import org.junit.Assert.*
import org.junit.Test

class LibraryCatalogTest {
    @Test fun remoteProgressSuppliesNextEpisodeWithoutLocalHistory() {
        val entry = AnimeEntry(900000001, 900000001, null, "Actual", episodes = 12,
            progress = 5, status = AnimeStatus.WATCHING)
        val app = state.copy(watchingAnime = emptyList(), watchProgress = emptyList(),
            animeTracking = AnimeTrackingState(connections = mapOf(AnimeService.ANILIST to
                AnimeConnection(AnimeAccount(1, "Cuenta", null), listOf(entry)))))
        val tracked = LibraryCatalog.currentAnime(app)
        assertEquals(1, tracked.size)
        assertEquals(6, LibraryCatalog.currentProgress(app, tracked).single().target.episode)
    }
    @Test fun connectedAniListProgressTakesPriorityOverDifferentLocalHistory() {
        val entry = AnimeEntry(900000001, 900000001, null, "Actual", episodes = 12,
            progress = 5, status = AnimeStatus.WATCHING)
        val localHistory = (1..8).map { WatchProgress(WatchTarget(current, 1, it), watched = true, updatedAt = it.toLong()) }
        val app = state.copy(watchProgress = localHistory,
            animeTracking = AnimeTrackingState(connections = mapOf(AnimeService.ANILIST to
                AnimeConnection(AnimeAccount(1, "Cuenta", null), listOf(entry)))))
        assertEquals(6, LibraryCatalog.currentProgress(app, listOf(current)).single().target.episode)
    }
    @Test fun absentRemoteEntryFallsBackToLocalProgressEvenWithConnectedAccount() {
        val other = AnimeEntry(900000099, 900000099, null, "Otro", episodes = 12,
            progress = 11, status = AnimeStatus.WATCHING)
        val localHistory = (1..5).map { WatchProgress(WatchTarget(current, 1, it), watched = true, updatedAt = it.toLong()) }
        val app = state.copy(watchProgress = localHistory,
            animeTracking = AnimeTrackingState(connections = mapOf(AnimeService.ANILIST to
                AnimeConnection(AnimeAccount(1, "Cuenta", null), listOf(other)))))
        assertEquals(6, LibraryCatalog.currentProgress(app, listOf(current)).single().target.episode)
    }
    @Test fun remoteRewatchDoesNotSkipEpisodesFromPreviousLocalViewing() {
        val entry = AnimeEntry(900000001, 900000001, null, "Actual", episodes = 12,
            progress = 2, status = AnimeStatus.REWATCHING)
        val app = state.copy(watchProgress = (1..12).map { WatchProgress(WatchTarget(current, 1, it), watched = true) },
            animeTracking = AnimeTrackingState(connections = mapOf(AnimeService.ANILIST to
                AnimeConnection(AnimeAccount(1, "Cuenta", null), listOf(entry)))))
        assertEquals(3, LibraryCatalog.currentProgress(app, listOf(current)).single().target.episode)
    }
    private val current = MediaItem("900000001", MediaType.SERIES, "Actual", CatalogSource.ANILIST, isAnime = true, episodeCount = 12)
    private val old = current.copy(id = "900000002", title = "Otra temporada")
    private val movie = MediaItem("900000003", MediaType.MOVIE, "Película vista")
    private val progress = WatchProgress(WatchTarget(current, 1, 2), 10000, 1440000, updatedAt = 2)
    private val state = AppState(savedItems = listOf(old), watchingAnime = listOf(current, old), watchProgress = listOf(progress,
        WatchProgress(WatchTarget(movie), watched = true), WatchProgress(WatchTarget(old, 1, 1), 1000, 1440000)),
        animeSeason = AnimeSeasonState(entries = listOf(SeasonalAnime(current, AnimeWeekday.MONDAY, 13, 1793973600,
            latestEpisode = 12, latestAiringAt = 1)), loaded = true))

    @Test fun libraryIncludesWatchedMoviesOngoingSeriesAndOldFavoritesWithoutDuplicates() {
        assertEquals(setOf(current.key, old.key, movie.key), LibraryCatalog.all(state).map { it.key }.toSet())
        assertEquals(3, LibraryCatalog.all(state).size)
    }
    @Test fun animePageContainsOnlyTrackedCurrentSeasonAndItsPendingPlayback() {
        val currentItems = LibraryCatalog.currentAnime(state)
        assertEquals(listOf(current, old), currentItems)
        assertEquals(setOf(1, 2), LibraryCatalog.currentProgress(state, currentItems).mapNotNull { it.target.episode }.toSet())
        assertTrue(LibraryCatalog.currentAnime(state.copy(watchingAnime = emptyList())).isEmpty())
    }
    @Test fun animeFollowingCanBeFilteredByCurrentOrOtherSeason() {
        assertEquals(listOf(current), LibraryCatalog.currentAnime(state, LibraryCatalog.AnimeFilter.CURRENT_SEASON))
        assertEquals(listOf(old), LibraryCatalog.currentAnime(state, LibraryCatalog.AnimeFilter.OTHER_SEASONS))
        assertEquals(listOf(current, old), LibraryCatalog.currentAnime(state, LibraryCatalog.AnimeFilter.ALL))
    }
    @Test fun finishedAiringMovesToOtherSeasonsButKeepsItsNextUnwatchedEpisode() {
        val watched = (1..11).map { WatchProgress(WatchTarget(current, 1, it), watched = true) }
        val ended = state.copy(watchingAnime = listOf(current), watchProgress = watched,
            animeSeason = AnimeSeasonState(AnimeSeason(2026, "FALL"), loaded = true))
        assertTrue(LibraryCatalog.currentAnime(ended, LibraryCatalog.AnimeFilter.CURRENT_SEASON).isEmpty())
        assertEquals(listOf(current), LibraryCatalog.currentAnime(ended, LibraryCatalog.AnimeFilter.OTHER_SEASONS))
        assertEquals(listOf(current), LibraryCatalog.currentAnime(ended, LibraryCatalog.AnimeFilter.ALL))
        assertEquals(12, LibraryCatalog.currentProgress(ended, listOf(current)).single().target.episode)
        val fullyWatched = ended.copy(watchProgress = (1..12).map {
            WatchProgress(WatchTarget(current, 1, it), watched = true)
        })
        assertTrue(LibraryCatalog.currentAnime(fullyWatched, LibraryCatalog.AnimeFilter.ALL).isEmpty())
        assertTrue(LibraryCatalog.currentProgress(fullyWatched, listOf(current)).isEmpty())
    }
    @Test fun finishingASeasonMovesItOutOfAnimeButKeepsItInTheLibrary() {
        val completed = (1..12).map { WatchProgress(WatchTarget(current, 1, it), watched = true) }
        val updated = state.copy(watchProgress = completed)
        assertFalse(LibraryCatalog.currentAnime(updated).any { it.key == current.key })
        assertTrue(LibraryCatalog.all(updated).any { it.key == current.key })
    }
    @Test fun currentProgressAddsNextEpisodeAfterConsecutiveWatchedEpisodes() {
        val watched = (1..5).map { WatchProgress(WatchTarget(current, 1, it), watched = true, updatedAt = it.toLong()) }
        val app = state.copy(watchProgress = watched)
        val target = LibraryCatalog.currentProgress(app, listOf(current)).single()
        assertEquals(6, target.target.episode)
        assertEquals(0L, target.positionMs)
    }
    @Test fun partialEpisodeAndNextUnstartedEpisodeAreSeparateContinueItems() {
        val watched = WatchProgress(WatchTarget(current, 1, 1), watched = true, updatedAt = 1)
        val partial = WatchProgress(WatchTarget(current, 1, 2), 10_000, 100_000, updatedAt = 2)
        val result = LibraryCatalog.currentProgress(state.copy(watchProgress = listOf(watched, partial)), listOf(current))
        assertTrue(result.any { it.target.episode == 3 })
        assertTrue(result.any { it.target.episode == 2 && it.positionMs > 0 })
    }
    @Test fun completedSeriesHasNoSyntheticNextEpisode() {
        val watched = (1..12).map { WatchProgress(WatchTarget(current, 1, it), watched = true) }
        assertTrue(LibraryCatalog.currentProgress(state.copy(watchProgress = watched), listOf(current)).isEmpty())
    }
    @Test fun locallyCompletedSeriesIsHiddenEvenWhenAniListStillSaysWatching() {
        val watched = (1..12).map { WatchProgress(WatchTarget(current, 1, it), watched = true) }
        val remote = AnimeEntry(900000001, 900000001, null, "Actual", episodes = 12,
            progress = 11, status = AnimeStatus.WATCHING)
        val app = state.copy(watchProgress = watched, animeTracking = AnimeTrackingState(connections = mapOf(
            AnimeService.ANILIST to AnimeConnection(AnimeAccount(1, "Cuenta", null), listOf(remote)))))
        assertFalse(LibraryCatalog.currentAnime(app).any { it.key == current.key })
        assertTrue(LibraryCatalog.currentProgress(app, listOf(current)).isEmpty())
    }
    @Test fun announcedTotalDoesNotExposeUnairedEpisodesOrAllowTheirSources() {
        val watched = (1..5).map { WatchProgress(WatchTarget(current, 1, it), watched = true) }
        val seasonal = SeasonalAnime(current, AnimeWeekday.MONDAY, 6, Long.MAX_VALUE, 5, 1)
        val app = state.copy(watchProgress = watched, animeSeason = AnimeSeasonState(entries = listOf(seasonal)))
        assertTrue(LibraryCatalog.currentProgress(app, listOf(current)).isEmpty())
        assertTrue(LibraryCatalog.currentAnime(app).isNotEmpty())
        assertFalse(LibraryCatalog.releaseAllowed(app, WatchTarget(current, 1, 6)))
        assertFalse(LibraryCatalog.releaseAllowed(app, WatchTarget(current, 1, 7)))
        assertTrue(LibraryCatalog.releaseAllowed(app, WatchTarget(current, 1, 5)))
        val published = app.copy(animeSeason = AnimeSeasonState(entries = listOf(seasonal.copy(latestEpisode = 6))))
        assertEquals(6, LibraryCatalog.currentProgress(published, listOf(current)).single().target.episode)
    }
    @Test fun unknownOrFutureAiringEvidenceDoesNotOfferNextEpisode() {
        val unknown = state.copy(animeSeason = AnimeSeasonState(entries = listOf(SeasonalAnime(current, null, 6, Long.MAX_VALUE))))
        assertTrue(LibraryCatalog.currentProgress(unknown, listOf(current)).isEmpty())
        val future = unknown.copy(animeSeason = AnimeSeasonState(entries = listOf(SeasonalAnime(current, null, 7, null, 6, Long.MAX_VALUE))))
        assertFalse(LibraryCatalog.releaseAllowed(future, WatchTarget(current, 1, 6)))
    }
    @Test fun splitCourReleaseLimitUsesEntryEpisodeNumbersNotCombinedSeasonNumbers() {
        val raw = MediaItem("104578", MediaType.SERIES, "Parte 2", CatalogSource.ANILIST, isAnime = true, episodeCount = 10)
        val canonical = SeriesIdentity.item(raw)
        val seasonal = SeasonalAnime(raw, null, 6, Long.MAX_VALUE, 5, 1)
        val watched = (1..5).map { WatchProgress(SeriesIdentity.index.target(WatchTarget(raw, 1, it)), watched = true) }
        val app = AppState(watchProgress = watched, animeSeason = AnimeSeasonState(entries = listOf(seasonal)))
        assertTrue(LibraryCatalog.currentProgress(app, listOf(canonical)).isEmpty())
        assertFalse(LibraryCatalog.releaseAllowed(app, SeriesIdentity.index.target(WatchTarget(raw, 1, 6))))
        val published = app.copy(animeSeason = AnimeSeasonState(entries = listOf(seasonal.copy(latestEpisode = 6))))
        assertEquals(SeriesIdentity.index.target(WatchTarget(raw, 1, 6)).key,
            LibraryCatalog.currentProgress(published, listOf(canonical)).single().target.key)
    }
    @Test fun watchingAnOldPartStaysInOtherSeasonsWithoutFollowingTheCurrentPart() {
        val oldRoot = SeriesIdentity.item(MediaItem("220542", MediaType.SERIES, "La boticaria", isAnime = true))
        val third = MediaItem("195516", MediaType.SERIES, "Tercera entrega", CatalogSource.ANILIST, isAnime = true)
        val oldHistory = WatchProgress(WatchTarget(oldRoot, 1, 1), watched = true)
        val mixed = AppState(watchProgress = listOf(oldHistory), watchingAnime = listOf(oldRoot),
            animeSeason = AnimeSeasonState(entries = listOf(SeasonalAnime(third, AnimeWeekday.MONDAY, 6, 1793973600)), loaded = true))
        assertEquals(listOf(oldRoot), LibraryCatalog.currentAnime(mixed, LibraryCatalog.AnimeFilter.OTHER_SEASONS))
        assertEquals(1, LibraryCatalog.all(mixed).size)
        assertEquals(1, LibraryCatalog.currentAnime(mixed.copy(watchingAnime = listOf(SeriesIdentity.item(third)))).size)
    }
    @Test fun aCurrentSplitCourDoesNotCountThePreviousCoursEpisodesAsCompleted() {
        val part = SeriesIdentity.item(MediaItem("104578", MediaType.SERIES, "Parte 2", CatalogSource.ANILIST,
            isAnime = true, episodeCount = 10))
        assertEquals(3, part.seasonHint)
        assertFalse(LibraryCatalog.matchesCurrent(part, WatchTarget(part, 3, 12)))
        assertTrue(LibraryCatalog.matchesCurrent(part, WatchTarget(part, 3, 13)))
        assertTrue(LibraryCatalog.matchesCurrent(part, WatchTarget(part, 3, 22)))
        assertFalse(LibraryCatalog.matchesCurrent(part, WatchTarget(part, 3, 23)))
    }
}
