package com.panoli707.aetherio.nativeapp.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import java.io.File
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.panoli707.aetherio.nativeapp.data.*
import com.panoli707.aetherio.nativeapp.player.VideoFormat
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProviderHubUiTest {
    @get:Rule val compose = createComposeRule()
    private val query = SourceQuery(MediaItem("tt5311514", MediaType.MOVIE, "Fixture", CatalogSource.CINEMETA))

    @Test fun freshSourceSheetNeedsNoConfigurationAndOffersAnActualRetryForEmptyResults() {
        var retried = false
        compose.setContent { AetherioTheme {
            SourceSheet(AppState(addonsLoading = false), query, {}, { _, _ -> }, {}, { retried = true })
        } }
        compose.onNodeWithText("Configura tus proveedores").assertDoesNotExist()
        compose.onNodeWithText("Activa AnimeAV1").assertDoesNotExist()
        compose.onNodeWithText("Sin resultados").assertExists()
        compose.onNodeWithContentDescription("Actualizar fuentes").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(retried) }
    }

    @Test fun torrentCanBeSelectedAndHttpKeepsItsHeaders() {
        val result = SourceProtocol.streams("""{"streams":[{"name":"HTTP fixture","url":"https://cdn.example/video.mp4","headers":{"User-Agent":"Fixture"}},
          {"name":"Torrent fixture","infoHash":"0123456789abcdef0123456789abcdef01234567","fileIdx":3,"sources":["tracker:udp://tracker.example:80"]}]}""", ProviderHub.config)
        var played: StreamSource? = null
        compose.setContent { AetherioTheme {
            SourceSheet(AppState(addonsLoading = false, sources = result.sources), query, {}, { source, _ -> played = source }, {})
        } }
        compose.onNodeWithText("Reproducir torrent").assertDoesNotExist()
        compose.onNodeWithText("Reproducir").assertDoesNotExist()
        compose.onNodeWithTag("source:${result.sources[1].addonId}:${result.sources[1].id}").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertTrue(played!!.isTorrent); assertEquals(3, played!!.fileIdx) }
        compose.onNodeWithTag("source:${result.sources[0].addonId}:${result.sources[0].id}").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("Fixture", played?.headers?.get("User-Agent")); assertFalse(played!!.isTorrent) }
    }

    @Test fun providerFiltersShowCountsAndRestoreAllSources() {
        val sources = listOf(
            StreamSource("alpha-1", "alpha", "AnimeAV1", "Alpha uno", "Primer resultado", "https://cdn.example/1.m3u8"),
            StreamSource("alpha-2", "alpha", "AnimeAV1", "Alpha dos", "Segundo resultado", "https://cdn.example/2.m3u8",
                format = com.panoli707.aetherio.nativeapp.player.VideoFormat.HLS,
                subtitles = listOf(StreamSubtitle("es", "https://cdn.example/es.vtt", "es"))),
            StreamSource("beta-1", "beta", "Proveedor Beta", "Beta uno", "Tercer resultado", "https://cdn.example/3.m3u8")
        )
        compose.setContent { AetherioTheme {
            SourceSheet(AppState(addonsLoading = false, sources = sources), query, {}, { _, _ -> }, {})
        } }

        compose.onNodeWithContentDescription("Todas las fuentes, 3").assertExists()
        compose.onNodeWithContentDescription("AnimeAV1, 2 fuentes").performClick()
        compose.onNodeWithText("Alpha uno").assertExists()
        compose.onNodeWithText("Alpha dos").assertExists()
        compose.onNodeWithText("HLS", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Sub: es").assertExists()
        compose.onNodeWithText("Beta uno").assertDoesNotExist()

        compose.onNodeWithContentDescription("Proveedor Beta, 1 fuente").performClick()
        compose.onNodeWithText("Beta uno").assertExists()
        compose.onNodeWithText("Alpha uno").assertDoesNotExist()

        compose.onNodeWithContentDescription("Todas las fuentes, 3").performClick().assertIsSelected()
        val results = compose.onNodeWithTag("sourceResults")
        results.performScrollToNode(hasText("Alpha uno"))
        compose.onNodeWithText("Alpha uno").assertIsDisplayed()
        results.performScrollToNode(hasText("Beta uno"))
        compose.onNodeWithText("Beta uno").assertIsDisplayed()
    }

    @Test fun scrollingAndTouchingListMarginsKeepsSheetOpenAndHeaderActionsAvailable() {
        var refreshes = 0
        val dismissed = mutableStateOf(false)
        val sources = (1..20).map { StreamSource("$it", "fixture", "Fixture", "Fuente $it", "", "https://cdn.example/$it.mp4") }
        compose.setContent { AetherioTheme {
            if (!dismissed.value) {
                SourceSheet(AppState(addonsLoading = false, sources = sources), query, { dismissed.value = true },
                    { _, _ -> }, {}, { refreshes++ })
            }
        } }
        compose.onNodeWithTag("sourceGlassPanel").assertExists()
        compose.onNodeWithText("Formato de reproducción").assertDoesNotExist()
        compose.onNodeWithText("Auto").assertDoesNotExist()
        val refresh = compose.onNodeWithContentDescription("Actualizar fuentes")
        val before = refresh.fetchSemanticsNode().boundsInRoot
        val panel = compose.onNodeWithTag("sourceGlassPanel").fetchSemanticsNode().boundsInRoot
        assertTrue(before.center.x > panel.center.x)
        val results = compose.onNodeWithTag("sourceResults")
        results.performTouchInput {
            swipeDown()
            click(Offset(2f, center.y))
            swipeUp()
        }
        results.performScrollToNode(hasText("Fuente 20"))
        refresh.assertIsDisplayed().performClick()
        assertEquals(before, refresh.fetchSemanticsNode().boundsInRoot)
        compose.runOnIdle { assertEquals(1, refreshes); assertFalse(dismissed.value) }
        compose.onNodeWithContentDescription("Volver").assertDoesNotExist()
        compose.onNodeWithTag("sourceHeader").performTouchInput {
            swipe(start = Offset(width * .4f, 4f), end = Offset(width * .4f, height + 200f))
        }
        compose.onNodeWithTag("sourceGlassPanel").assertDoesNotExist()
        compose.runOnIdle { assertTrue(dismissed.value) }
    }

    @Test fun loadingDisablesDuplicateRefreshAndErrorAndEmptyStatesCanRefreshAgain() {
        val state = mutableStateOf(AppState(addonsLoading = false, sourcesLoading = true))
        var refreshes = 0
        compose.setContent { AetherioTheme {
            SourceSheet(state.value, query, {}, { _, _ -> }, {}, { refreshes++ })
        } }
        compose.onNodeWithContentDescription("Actualizar fuentes").assertIsNotEnabled().performClick()
        compose.runOnIdle { assertEquals(0, refreshes); state.value = state.value.copy(sourcesLoading = false, sourceError = "Sin conexión") }
        compose.onNodeWithText("Sin conexión").assertExists()
        compose.onNodeWithContentDescription("Actualizar fuentes").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(1, refreshes); state.value = state.value.copy(sourceError = null) }
        compose.onNodeWithText("Sin resultados").assertExists()
        compose.onNodeWithContentDescription("Actualizar fuentes").performClick()
        compose.runOnIdle { assertEquals(2, refreshes) }
    }

    @Test fun checksOnlyTheSelectedSourceWithoutReducingTheProviderCount() {
        val source = StreamSource("one", "fixture", "Fixture", "Fuente uno", "", "https://cdn.example/one.mp4")
        val other = source.copy(id = "two", name = "Fuente dos", url = "https://cdn.example/two.mp4")
        val state = mutableStateOf(AppState(addonsLoading = false, sources = listOf(source, other)))
        compose.setContent { AetherioTheme {
            SourceSheet(state.value, query, {}, { item, _ -> state.value = state.value.copy(checkingSource = item) }, {})
        } }
        compose.onNodeWithContentDescription("Todas las fuentes, 2").assertExists()
        compose.onNodeWithTag("source:fixture:one").performClick().assertIsNotEnabled()
        compose.onNodeWithText("Comprobando reproducción…").assertExists()
        compose.onNodeWithContentDescription("Todas las fuentes, 2").assertExists()
        compose.runOnIdle { state.value = state.value.copy(checkingSource = null, unavailableSource = source) }
        compose.onNodeWithText("No se pudo iniciar. Toca para reintentar.").assertExists()
        compose.onNodeWithTag("source:fixture:one").assertIsEnabled()
        compose.onNodeWithTag("source:fixture:two").assertIsEnabled()
    }

    @Test fun removingFormatPickerKeepsDetectedHttpFormatAndTorrentMetadata() {
        val source = StreamSource("fixture", "fixture", "Fixture", "HLS fixture", "", "https://cdn.example/video.m3u8", format = VideoFormat.HLS)
        var chosen: Pair<StreamSource, VideoFormat>? = null
        compose.setContent { AetherioTheme {
            SourceSheet(AppState(addonsLoading = false, sources = listOf(source)), query, {}, { item, format -> chosen = item to format }, {})
        } }
        compose.onNodeWithText("Formato de reproducción").assertDoesNotExist()
        compose.onNode(hasText("HLS") and hasClickAction(), useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Reproducir").assertDoesNotExist()
        compose.onNodeWithTag("source:fixture:fixture").performClick()
        compose.runOnIdle { assertEquals(source to VideoFormat.HLS, chosen) }
    }

    @Test fun partialProviderFailuresDoNotInterruptPlayableResultsOrFilters() {
        val source = StreamSource("available", "fixture", "Fixture", "Fuente disponible", "", "https://cdn.example/video.mp4")
        val message = "Provider Hub o un proveedor opcional no respondió."
        val state = mutableStateOf(AppState(addonsLoading = false, sourcesLoading = true, sourceError = message))
        compose.setContent { AetherioTheme {
            SourceSheet(state.value, query, {}, { _, _ -> }, {})
        } }
        compose.onNodeWithText(message).assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(sourcesLoading = false, sources = listOf(source)) }
        compose.onNodeWithText(message).assertDoesNotExist()
        compose.onNodeWithContentDescription("Fixture, 1 fuente").performClick()
        compose.onNodeWithText(message).assertDoesNotExist()
        compose.onNodeWithTag("source:fixture:available").performScrollTo().assertIsDisplayed().assertIsEnabled()
        compose.runOnIdle { state.value = state.value.copy(sources = emptyList()) }
        compose.onNodeWithText("Sin resultados").assertIsDisplayed()
        compose.onNodeWithText(message).assertIsDisplayed()
        compose.onNodeWithContentDescription("Actualizar fuentes").assertIsEnabled()
    }

    @Test fun sourceCardWithNoPlayableTargetStaysDisabled() {
        val source = StreamSource("unavailable", "fixture", "Fixture", "Sin destino", "Conservado para diagnóstico")
        var selected = false
        compose.setContent { AetherioTheme {
            SourceSheet(AppState(addonsLoading = false, sources = listOf(source)), query, {}, { _, _ -> selected = true }, {})
        } }
        compose.onNodeWithTag("source:fixture:unavailable").assertIsNotEnabled().performClick()
        compose.onNodeWithText("Fuente no compatible", useUnmergedTree = true).assertExists()
        compose.runOnIdle { assertFalse(selected) }
    }

    @Test fun glassKeepsMetadataAndFiltersOverArtwork() {
        val sources = listOf(
            StreamSource("one", "alpha", "AnimeAV1", "AnimeAV1 · Episodio 5", "Duración: 24 min · Sub: Castellano",
                "https://cdn.example/one.m3u8", format = VideoFormat.HLS),
            StreamSource("two", "torrent", "Torrentio", "1080p · Episodio 5", "Tamaño: 1.37 GB · 47 seeders",
                infoHash = "0123456789abcdef0123456789abcdef01234567")
        )
        compose.setContent { AetherioTheme {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF436C80), Color(0xFFAE6587), Color(0xFF718B52)))))
            SourceSheet(AppState(addonsLoading = false, sources = sources, sourceError = "Proveedor opcional no respondió"),
                query, {}, { _, _ -> }, {})
        } }
        compose.onNodeWithText("Presentado por AnimeAV1", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Todas las fuentes, 2").assertIsDisplayed()
        compose.onNodeWithText("Proveedor opcional no respondió").assertDoesNotExist()
        if (InstrumentationRegistry.getArguments().getString("capturePlayer") == "true") {
            compose.waitForIdle()
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val image = instrumentation.uiAutomation.takeScreenshot()
            File(instrumentation.targetContext.getExternalFilesDir(null), "source-glass.png")
                .outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun newHubProviderUsesItsOwnFilterWithoutChangingPlaybackIdentity() {
        val transport = ProviderHub.config.id
        val sources = listOf(
            StreamSource("first", transport, "Aetherio Provider Hub", "First", "", "https://cdn.example/first.mp4",
                display = SourceDisplay(providerKey = "new", providerName = "Proveedor recién añadido")),
            StreamSource("second", transport, "Aetherio Provider Hub", "Second", "", "https://cdn.example/second.mp4",
                display = SourceDisplay(providerKey = "other", providerName = "Otro proveedor"))
        )
        var played: StreamSource? = null
        compose.setContent { AetherioTheme {
            SourceSheet(AppState(addonsLoading = false, sources = sources), query, {}, { source, _ -> played = source }, {})
        } }
        compose.onNodeWithContentDescription("Proveedor recién añadido, 1 fuente").performClick()
        compose.onNodeWithText("First").assertExists()
        compose.onNodeWithText("Second").assertDoesNotExist()
        compose.onNodeWithTag("source:$transport:first").performClick()
        compose.runOnIdle { assertEquals(transport, played!!.addonId); assertEquals("Proveedor recién añadido", played!!.providerName) }
    }

    @Test fun desktopStyleCardShowsStructuredFactsSeedersLanguagesAndBadges() {
        val source = StreamSource("rich", "torrent", "Torrentio", "Torrentio 1080p", "", infoHash = "0123456789abcdef0123456789abcdef01234567",
            display = SourceDisplay(title = "Black Clover - Episodio 1", size = "1.37 GB", indexer = "NyaaSi", durationMinutes = 24,
                seeders = 47, languages = listOf("Latino", "Inglés"), badges = listOf("FHD", "AVC", "AAC")))
        compose.setContent { AetherioTheme {
            SourceSheet(AppState(addonsLoading = false, sources = listOf(source)), query, {}, { _, _ -> }, {})
        } }
        compose.onNodeWithText("Black Clover - Episodio 1").assertIsDisplayed()
        compose.onNodeWithText("Presentado por Torrentio", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Tamaño: 1.37 GB | Fuente: NyaaSi | Duración: 24 min", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("47 seeders", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Idiomas: Latino, Inglés", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("FHD", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("AVC", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("AAC", useUnmergedTree = true).assertExists()
        if (InstrumentationRegistry.getArguments().getString("capturePlayer") == "true") {
            compose.waitForIdle()
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val image = instrumentation.uiAutomation.takeScreenshot()
            File(instrumentation.targetContext.getExternalFilesDir(null), "source-metadata.png")
                .outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
