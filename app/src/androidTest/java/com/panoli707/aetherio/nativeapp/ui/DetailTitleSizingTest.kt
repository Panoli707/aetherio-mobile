package com.panoli707.aetherio.nativeapp.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.panoli707.aetherio.nativeapp.data.MediaItem
import com.panoli707.aetherio.nativeapp.data.MediaType
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DetailTitleSizingTest {
    @get:Rule val compose = createComposeRule()

    @Test fun unbrokenTitleWordFitsAtNormalAndLargeFontScale() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val item = MediaItem("title-layout-fixture", MediaType.SERIES, "HUNTER×HUNTER (2011)")
        var large by mutableStateOf(false)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, if (large) 1.3f else 1f)) {
                AetherioTheme {
                    Box(Modifier.fillMaxSize().background(Ink), contentAlignment = Alignment.Center) {
                        DetailTitle(item, Modifier.width(260.dp), compact = true, insideArtwork = true)
                    }
                }
            }
        }
        val output = File(instrumentation.targetContext.getExternalFilesDir(null), "appearance-review").apply { mkdirs() }
        for (scaled in listOf(false, true)) {
            compose.runOnIdle { large = scaled }
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithTag("detailTitleText").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertEquals(item.title, layout.layoutInput.text.text)
            assertTrue("The first title word must not break inside HUNTER", layout.getLineEnd(0, visibleEnd = true) >= "HUNTER×HUNTER".length)
            assertTrue("Title must remain visible", !layout.hasVisualOverflow)
            compose.waitForIdle()
            val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            File(output, if (scaled) "phone-title-large-text.png" else "phone-title-normal.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
        }
    }
}
