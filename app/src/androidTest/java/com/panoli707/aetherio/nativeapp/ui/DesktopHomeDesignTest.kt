package com.panoli707.aetherio.nativeapp.ui

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.panoli707.aetherio.nativeapp.data.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DesktopHomeDesignTest {
    val compose = createComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundArtworkTestRule()).around(compose)
    private val movie = MediaItem("900000001", MediaType.MOVIE, "Película de prueba", year = "1999")
    private fun rows() = DesktopHomeCatalog.rails().mapIndexed { index, spec ->
        spec.section(listOf(movie.copy(id = (900000001 + index).toString(), type = spec.type, title = "Título $index", isAnime = spec.anime)))
    }

    @Test fun homeProfileRemainsAndRefreshButtonIsAbsent() {
        compose.setContent { AetherioTheme {
            HomeScreen(AppState(homeLoading = false), rememberLazyListState(), rememberPagerState { 0 }, false, {}, {}, {})
        } }
        compose.onNodeWithTag("homeProfile").assertExists()
        compose.onNodeWithContentDescription("Actualizar catálogo").assertDoesNotExist()
    }

    @Test fun all44RailsAndBothGenreExplorersRemainReachableOnPhone() {
        lateinit var scroll: LazyListState
        compose.setContent { AetherioTheme {
            scroll = rememberLazyListState()
            HomeScreen(AppState(sections = rows(), homeLoading = false), scroll, rememberPagerState { 0 }, false, {}, {}, {})
        } }
        compose.runOnIdle { assertEquals(48, scroll.layoutInfo.totalItemsCount) }
        compose.onNodeWithTag("homeScroll").performScrollToNode(hasTestTag("movieSeriesGenres"))
        compose.onNodeWithText("Explorar géneros - Series y películas").assertIsDisplayed()
        compose.onNodeWithTag("homeScroll").performScrollToNode(hasTestTag("animeGenres"))
        compose.onNodeWithText("Explorar géneros - Anime").assertIsDisplayed()
        compose.onNodeWithTag("homeScroll").performScrollToNode(hasTestTag("homeSection:jikan.top_movies"))
        compose.onNodeWithText("Películas anime más populares").assertIsDisplayed()
    }
    @Test fun everyPlatformCardDispatchesItsOwnCatalogRoute() {
        val opened = mutableListOf<String>()
        compose.setContent { AetherioTheme {
            Box(Modifier.background(Ink)) {
                HomeScreen(AppState(homeLoading = false), rememberLazyListState(), rememberPagerState { 0 }, false, {}, { opened += it }, {})
            }
        } }
        if (InstrumentationRegistry.getArguments().getString("capturePlatformCards") == "true") {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val row = compose.onNodeWithTag("streamingPlatforms").captureToImage().asAndroidBitmap()
            File(context.getExternalFilesDir(null), "streaming-platform-cards.png").outputStream().use {
                row.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        for (platform in DesktopHomeCatalog.platforms) {
            val id = "platform:${platform.id}"
            compose.onNodeWithTag("streamingPlatforms:cards").performScrollToNode(hasTestTag("catalogLink:$id"))
            compose.onNodeWithTag("catalogLink:$id").assertIsDisplayed()
                .assertWidthIsEqualTo(72.dp).assertHeightIsEqualTo(72.dp).performClick()
        }
        compose.runOnIdle { assertEquals(DesktopHomeCatalog.platforms.map { "platform:${it.id}" }, opened) }
    }
    @Test fun genresDispatchDifferentMovieAndAnimeRoutes() {
        var opened: String? = null
        compose.setContent { AetherioTheme {
            HomeScreen(AppState(sections = rows(), homeLoading = false), rememberLazyListState(), rememberPagerState { 0 }, false, {}, { opened = it }, {})
        } }
        compose.onNodeWithTag("homeScroll").performScrollToNode(hasTestTag("movieSeriesGenres"))
        compose.onNodeWithTag("catalogLink:genre:action-adventure").performClick()
        compose.runOnIdle { assertEquals("genre:action-adventure", opened) }
        compose.onNodeWithTag("homeScroll").performScrollToNode(hasTestTag("animeGenres"))
        compose.onNodeWithTag("catalogLink:anime-genre:Action").performClick()
        compose.runOnIdle { assertEquals("anime-genre:Action", opened) }
    }
    @Test fun rankedRailKeepsItsTwentiethTitleAndRealRank() {
        var selected: MediaItem? = null
        val items = (1..20).map { movie.copy(id = (900000000 + it).toString(), title = "Película $it") }
        val section = CatalogSection("tmdb.trending_movie", "Top Películas", items, SectionStyle.RANKED)
        compose.setContent { AetherioTheme {
            HomeScreen(AppState(sections = listOf(section), homeLoading = false), rememberLazyListState(), rememberPagerState { 0 }, false, { selected = it }, {}, {})
        } }
        compose.onNodeWithTag("homeScroll").performScrollToNode(hasTestTag("homeSection:tmdb.trending_movie"))
        compose.onNodeWithTag("catalogItems:tmdb.trending_movie").performScrollToIndex(19)
        compose.onNodeWithText("Película 20").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(items.last().key, selected?.key) }
    }
    @Test fun failedRowDoesNotRemoveHealthyRowsOrTheirCatalogTitles() {
        val failed = DesktopHomeCatalog.rails().first { it.id == "tmdb.home.movie.horror" }.section(error = "Sin conexión")
        compose.setContent { AetherioTheme {
            HomeScreen(AppState(sections = listOf(CatalogSection("healthy", "Catálogo disponible", listOf(movie)), failed), homeLoading = false),
                rememberLazyListState(), rememberPagerState { 0 }, false, {}, {}, {})
        } }
        compose.onNodeWithTag("homeScroll").performScrollToNode(hasTestTag("homeSection:healthy"))
        compose.onNodeWithText("Catálogo disponible").assertIsDisplayed()
        compose.onNodeWithTag("homeScroll").performScrollToNode(hasTestTag("homeSection:tmdb.home.movie.horror"))
        compose.onNodeWithText("Sin conexión").assertIsDisplayed()
        compose.onNodeWithText("Reintentar").assertExists()
    }
    @Test fun platformBrowseAndItsSeeAllGridReturnToTheCorrectParent() {
        val state = mutableStateOf(AppState(homeLoading = false))
        val platformRow = CatalogSection("streaming.netflix.movie.popular", "Películas populares", listOf(movie))
        val platformPreferences = HomePreferences(playStreamingPlatformIntros = false)
        compose.setContent {
            AetherioApp(state.value.copy(homePreferences = platformPreferences), UpdateState(), onSelectMedia = {}, onToggleSaved = {}, onSearch = {}, onRetryHome = {},
                onRetryDetail = {}, onSelectSeason = {}, onRenameProfile = {}, onOpenVideo = { _, _, _ -> }, onAddAddon = {},
                onRemoveAddon = {}, onDesktopSourceToggle = { _, _ -> }, onRequestSources = { _, _, _ -> }, onDismissSources = {},
                onPlaySource = { _, _ -> }, onUpdateAction = {}, onAutomaticUpdatesChange = {}, onBrowse = { id, _ ->
                    state.value = state.value.copy(browse = CatalogBrowseState(id, "Netflix", listOf(platformRow)))
                })
        }
        compose.onNodeWithTag("catalogLink:platform:netflix").performClick()
        compose.onNodeWithTag("catalogBrowse").assertIsDisplayed()
        compose.onNodeWithTag("platformHeroLogo").assertIsDisplayed()
        compose.onNodeWithText("En tendencia ahora").assertIsDisplayed()
        compose.onNodeWithText("Disfruta de series, películas, documentales y producciones originales de todo el mundo, con historias para todos los gustos.").assertIsDisplayed()
        compose.onNodeWithTag("platformTypeFilters").assertDoesNotExist()
        compose.onNodeWithText("Todos").assertIsDisplayed()
        compose.onNodeWithTag("catalogItems:streaming.netflix.movie.popular").assertExists()
        compose.onNodeWithContentDescription("Ver Películas populares").performClick()
        compose.onNodeWithText(movie.title).assertIsDisplayed()
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithTag("catalogBrowse").assertIsDisplayed()
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithTag("homeScroll").assertExists()
    }

    @Test fun mubiUsesDesktopHeaderWithoutTheTypeFilters() {
        compose.setContent {
            AetherioTheme {
                CatalogBrowseScreen(
                    CatalogBrowseState("platform:mubi", "MUBI"),
                    rememberLazyGridState(), rememberLazyListState(),
                    onBack = {}, onSelect = {}, onCategory = {}, onRetry = {}, playPlatformIntros = false
                )
            }
        }
        compose.onNodeWithContentDescription("MUBI").assertIsDisplayed()
        compose.onNodeWithText("Descubre una selección cuidadosamente elegida de cine independiente, clásicos, películas de autor y obras premiadas de todo el mundo.").assertIsDisplayed()
        compose.onNodeWithTag("platformTypeFilters").assertDoesNotExist()
        compose.onNodeWithText("En tendencia ahora").assertIsDisplayed()
        compose.onNodeWithText("Todos").assertIsDisplayed()
        if (InstrumentationRegistry.getArguments().getString("capturePlatformHeader") == "true") {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val screen = compose.onNodeWithTag("catalogBrowse").captureToImage().asAndroidBitmap()
            File(context.getExternalFilesDir(null), "mubi-platform-header.png").outputStream().use {
                screen.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    @Test fun platformIntroFillsTheScreenAndRevealsTheCatalogWhenSkipped() {
        val state = AppState(homeLoading = false)
        compose.setContent {
            AetherioApp(state, UpdateState(), onSelectMedia = {}, onToggleSaved = {}, onSearch = {},
                onRetryHome = {}, onRetryDetail = {}, onSelectSeason = {}, onRenameProfile = {},
                onOpenVideo = { _, _, _ -> }, onAddAddon = {}, onRemoveAddon = {},
                onDesktopSourceToggle = { _, _ -> }, onRequestSources = { _, _, _ -> },
                onDismissSources = {}, onPlaySource = { _, _ -> }, onUpdateAction = {},
                onAutomaticUpdatesChange = {})
        }
        val card = compose.onNodeWithTag("catalogLink:platform:crunchyroll")
        val platforms = compose.onNodeWithTag("streamingPlatforms:cards")
        val intro = compose.onNodeWithTag("platformIntro:crunchyroll")
        val catalog = compose.onNodeWithTag("catalogBrowse")

        platforms.performScrollToNode(hasTestTag("catalogLink:platform:crunchyroll"))
        card.performClick()
        intro.assertIsDisplayed()
        val introBounds = intro.getUnclippedBoundsInRoot()
        compose.onNodeWithTag("platformHeroLogo").assertDoesNotExist()
        val screen = InstrumentationRegistry.getInstrumentation().uiAutomation
        compose.waitUntil("un fotograma visible de la intro", timeoutMillis = 8_000) {
            val frame = screen.takeScreenshot() ?: return@waitUntil false
            try {
                // Sample below the skip button and above system navigation.
                (3..8).any { row ->
                    (1..9).any { column ->
                        val pixel = frame.getPixel(frame.width * column / 10, frame.height * row / 10)
                        Color.red(pixel) > 90 && Color.red(pixel) - Color.blue(pixel) > 50
                    }
                }
            } finally {
                frame.recycle()
            }
        }
        compose.onNodeWithTag("skipPlatformIntro").assertIsDisplayed().performClick()
        intro.assertDoesNotExist()
        catalog.assertIsDisplayed()
        assertEquals(catalog.getUnclippedBoundsInRoot(), introBounds)

        compose.onNodeWithContentDescription("Volver").performClick()
        platforms.performScrollToNode(hasTestTag("catalogLink:platform:crunchyroll"))
        card.performClick()
        intro.assertDoesNotExist()
        catalog.assertIsDisplayed()
    }

    @Test fun hboIntroWordmarkHasSideMarginsInPortrait() {
        compose.setContent {
            AetherioTheme {
                CatalogBrowseScreen(
                    CatalogBrowseState("platform:hbo-max", "HBO Max"),
                    rememberLazyGridState(), rememberLazyListState(),
                    onBack = {}, onSelect = {}, onCategory = {}, onRetry = {}
                )
            }
        }
        val screen = InstrumentationRegistry.getInstrumentation().uiAutomation
        compose.waitUntil("el logo de HBO Max con margen y el color del video extendido", timeoutMillis = 8_000) {
            val frame = screen.takeScreenshot() ?: return@waitUntil false
            try {
                val whiteColumns = (4..96 step 2).filter { column ->
                    (42..58).any { row ->
                        val pixel = frame.getPixel(frame.width * column / 100, frame.height * row / 100)
                        Color.red(pixel) > 220 && Color.green(pixel) > 220 && Color.blue(pixel) > 220
                    }
                }
                val left = whiteColumns.firstOrNull() ?: return@waitUntil false
                val right = whiteColumns.last()
                val extendsVideoColor = listOf(24, 76).all { row ->
                    val pixel = frame.getPixel(frame.width / 2, frame.height * row / 100)
                    Color.blue(pixel) - Color.green(pixel) > 50
                }
                left in 12..32 && right in 68..88 && extendsVideoColor
            } finally {
                frame.recycle()
            }
        }
        compose.onNodeWithTag("platformIntro:hbo-max").assertIsDisplayed()
    }
}
