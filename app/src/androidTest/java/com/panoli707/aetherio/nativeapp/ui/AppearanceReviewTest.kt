package com.panoli707.aetherio.nativeapp.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.panoli707.aetherio.nativeapp.data.AppState
import com.panoli707.aetherio.nativeapp.data.ProfileStore
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppearanceReviewTest {
    @get:Rule val compose = createComposeRule()

    @Test fun photographicBannerCanBeReviewedWithoutSavingProfileChanges() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        loadThemePalette(context)
        val originalPalette = ThemePalette.entries.first { it.accent == Accent }
        val savedAppearance = ProfileStore(context).load()
        val photo = requireNotNull(savedAppearance.bannerPath ?: savedAppearance.avatarPath) { "Se necesita una imagen local para comprobar el contraste del banner." }
        val loaded = runBlocking(Dispatchers.IO) {
            context.imageLoader.execute(ImageRequest.Builder(context).data(photo).size(2048).crossfade(false).build())
        }
        check(loaded is SuccessResult) { "La imagen de contraste no se ha podido cargar." }
        try {
            saveThemePalette(context, ThemePalette.GRAY)
            compose.setContent { AetherioTheme {
                Box(Modifier.fillMaxSize().background(Ink)) {
                    ProfileSpace(AppState(addonsLoading = false, profileName = "Vista de prueba",
                        profileAppearance = savedAppearance.copy(bannerPath = photo)), {}, PersonalActions(), {}, {})
                }
            } }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
            val output = File(context.getExternalFilesDir(null), "appearance-review").apply { mkdirs() }
            val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            File(output, "phone-profile-photo-contrast.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        } finally {
            saveThemePalette(context, originalPalette)
            check(ProfileStore(context).load() == savedAppearance) { "La comprobación visual no debe modificar el perfil guardado." }
        }
    }

    @Test fun captureAppearanceAndProfileStates() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        loadThemePalette(context)
        val original = ThemePalette.entries.first { it.accent == Accent }
        var route by mutableStateOf("profile")
        var largeText by mutableStateOf(false)
        val state = AppState(addonsLoading = false)
        val output = File(context.getExternalFilesDir(null), "appearance-review").apply { mkdirs() }
        fun capture(name: String) {
            compose.waitForIdle()
            val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            File(output, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        try {
            saveThemePalette(context, ThemePalette.GRAY)
            compose.setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, if (largeText) 1.3f else density.fontScale)) {
                    AetherioTheme {
                        Box(Modifier.fillMaxSize().background(Ink)) {
                            key(route) {
                                when (route) {
                                    "appearance" -> ThemeColorSettings {}
                                    "library" -> LibraryScreen(state, rememberLazyGridState(), "all", {}, {}, {})
                                    else -> ProfileSpace(state, {}, PersonalActions(), {}, {})
                                }
                            }
                            if (route != "appearance") FloatingNavigation(if (route == "library") "library" else "settings",
                                false, {}, {}, Modifier.align(Alignment.BottomCenter))
                        }
                    }
                }
            }
            capture("phone-profile-gray")
            compose.onNodeWithTag("editProfile").performClick()
            compose.onNodeWithTag("profileEditor").assertExists()
            capture("phone-profile-editor")
            compose.onNodeWithContentDescription("Volver").performClick()
            compose.onNodeWithText("Apariencia").performScrollTo().performClick()
            compose.onNodeWithTag("themeColorSettings").assertExists()
            capture("phone-appearance-gray")
            compose.onNodeWithTag("themePalette:TEAL").performScrollTo().performClick()
            compose.runOnIdle { check(Ink == ThemePalette.TEAL.background); route = "teal-profile" }
            capture("phone-profile-teal")
            compose.runOnIdle { saveThemePalette(context, ThemePalette.GRAY); largeText = true; route = "large-profile" }
            capture("phone-profile-large-text")
            compose.runOnIdle { largeText = false; route = "library" }
            capture("phone-library-empty")
        } finally {
            saveThemePalette(context, original)
        }
    }
}
