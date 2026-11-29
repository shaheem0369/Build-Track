package com.shaheem.buildtrack

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ComposeUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<BuildTrackApp>()
        app.auth?.signOut()
    }

    @Test
    fun loginAndRegistrationNavigation() {
        compose.waitForIdle()
        compose.onNodeWithText("BuildTrack").assertExists()
        compose.onNodeWithText("New Engineer? Register Account").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Register New Site Engineer Account").assertExists()
        compose.onNodeWithText("Full Name (Engineer / Inspector)").assertExists()
        compose.onNodeWithText("Already registered? Sign In").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Sign In to BuildTrack Site Portal").assertExists()
    }

    @Test
    fun brandingDisplaysCorrectly() {
        compose.waitForIdle()
        compose.onNodeWithText("Construction Site Defect Reporting & Management").assertExists()
        compose.onNodeWithText("Building Better Through Quality").assertExists()
    }
}
