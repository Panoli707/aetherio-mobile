package com.panoli707.aetherio.nativeapp.ui

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.panoli707.aetherio.nativeapp.MainActivity
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppearanceLiveReviewTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun captureLiveDestinationsWithoutChangingLibraryData() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val original = ThemePalette.entries.first { it.accent == Accent }
        val output = File(context.getExternalFilesDir(null), "appearance-live-review").apply { mkdirs() }
        fun capture(name: String) {
            compose.waitForIdle()
            val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            File(output, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        try {
            compose.runOnIdle { saveThemePalette(context, ThemePalette.GRAY) }
            compose.waitUntil(30_000) {
                compose.onAllNodesWithText("Inicio").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Inicio").performClick()
            compose.onNodeWithContentDescription("Abrir perfil").assertExists()
            capture("phone-home")
            if (compose.onAllNodesWithTag("homeHeroMetadata", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                compose.onNode(hasClickAction() and hasAnyDescendant(hasTestTag("homeHeroMetadata")), useUnmergedTree = true).performClick()
                compose.onNodeWithTag("detailScroll").assertExists()
                capture("phone-detail-initial")
                compose.onNodeWithContentDescription("Volver").performClick()
            }
            compose.onNodeWithText("Ajustes").performClick()
            compose.onNodeWithTag("settingsScroll").assertExists()
            capture("phone-settings")
            compose.onNodeWithTag("setting:PROFILE").performClick()
            compose.onNodeWithTag("profileSpace").assertExists()
            capture("phone-profile-connected")
            compose.onNodeWithText("Biblioteca").performClick()
            capture("phone-library")
            compose.onNodeWithText("Calendario").performClick()
            capture("phone-calendar")
            compose.onNodeWithText("Inicio").performClick()
        } finally {
            compose.runOnIdle { saveThemePalette(context, original) }
        }
    }
}
