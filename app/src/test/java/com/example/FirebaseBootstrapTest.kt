package com.example

import com.example.firebase.FirebaseBootstrapState
import com.example.firebase.FirebaseResourcePresence
import com.example.firebase.evaluateFirebaseBootstrap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseBootstrapTest {

    @Test
    fun `missing google services resources return ConfigurationMissing without invoking Firebase init`() {
        var initCalled = false
        var appCheckCalled = false

        val state = evaluateFirebaseBootstrap(
            presence = FirebaseResourcePresence(
                hasGoogleAppId = false,
                hasGoogleApiKey = false,
                hasProjectId = false,
                hasDefaultWebClientId = false,
                hasNamedDatabaseId = true
            ),
            ensureFirebaseInitialized = {
                initCalled = true
                true
            },
            configureAppCheckAction = {
                appCheckCalled = true
                true
            }
        )

        assertFalse(initCalled)
        assertFalse(appCheckCalled)
        assertTrue(state is FirebaseBootstrapState.ConfigurationMissing)
        val missing = state as FirebaseBootstrapState.ConfigurationMissing
        assertEquals(
            listOf("google_app_id", "google_api_key", "project_id", "default_web_client_id"),
            missing.missingResourceKeys
        )
    }

    @Test
    fun `failed FirebaseApp initialization returns ConfigurationMissing and skips App Check`() {
        var appCheckCalled = false

        val state = evaluateFirebaseBootstrap(
            presence = FirebaseResourcePresence(
                hasGoogleAppId = true,
                hasGoogleApiKey = true,
                hasProjectId = true,
                hasDefaultWebClientId = true,
                hasNamedDatabaseId = true
            ),
            ensureFirebaseInitialized = { false },
            configureAppCheckAction = {
                appCheckCalled = true
                true
            }
        )

        assertFalse(appCheckCalled)
        assertTrue(state is FirebaseBootstrapState.ConfigurationMissing)
        val missing = state as FirebaseBootstrapState.ConfigurationMissing
        assertEquals(listOf("default_firebase_app"), missing.missingResourceKeys)
    }

    @Test
    fun `complete Firebase resources and successful initialization return Ready`() {
        var initCalled = false
        var appCheckCalled = false

        val state = evaluateFirebaseBootstrap(
            presence = FirebaseResourcePresence(
                hasGoogleAppId = true,
                hasGoogleApiKey = true,
                hasProjectId = true,
                hasDefaultWebClientId = true,
                hasNamedDatabaseId = true
            ),
            ensureFirebaseInitialized = {
                initCalled = true
                true
            },
            configureAppCheckAction = {
                appCheckCalled = true
                true
            }
        )

        assertTrue(initCalled)
        assertTrue(appCheckCalled)
        assertEquals(
            FirebaseBootstrapState.Ready(
                appCheckConfigured = true,
                hasDefaultWebClientId = true,
                hasNamedDatabaseId = true
            ),
            state
        )
    }
}
