package com.example.firebase

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp

private const val TAG = "FirebaseBootstrap"

sealed interface FirebaseBootstrapState {
    data class Ready(
        val appCheckConfigured: Boolean,
        val hasDefaultWebClientId: Boolean,
        val hasNamedDatabaseId: Boolean
    ) : FirebaseBootstrapState

    data class ConfigurationMissing(
        val missingResourceKeys: List<String>,
        val summaryReason: String
    ) : FirebaseBootstrapState
}

internal data class FirebaseResourcePresence(
    val hasGoogleAppId: Boolean,
    val hasGoogleApiKey: Boolean,
    val hasProjectId: Boolean,
    val hasDefaultWebClientId: Boolean,
    val hasNamedDatabaseId: Boolean
) {
    fun missingCoreKeys(): List<String> = buildList {
        if (!hasGoogleAppId) add("google_app_id")
        if (!hasGoogleApiKey) add("google_api_key")
        if (!hasProjectId) add("project_id")
        if (!hasNamedDatabaseId) add("firestore_database_id")
    }

    fun missingAllKeys(): List<String> = buildList {
        addAll(missingCoreKeys())
        if (!hasDefaultWebClientId) add("default_web_client_id")
    }
}

internal fun evaluateFirebaseBootstrap(
    presence: FirebaseResourcePresence,
    ensureFirebaseInitialized: () -> Boolean,
    configureAppCheckAction: () -> Boolean
): FirebaseBootstrapState {
    val missingCore = presence.missingCoreKeys()
    if (missingCore.isNotEmpty()) {
        val allMissing = presence.missingAllKeys()
        return FirebaseBootstrapState.ConfigurationMissing(
            missingResourceKeys = allMissing,
            summaryReason = "Required Firebase client configuration resources were not bundled into this APK (typically a compile-only build assembled without app/google-services.json)."
        )
    }

    val initialized = runCatching { ensureFirebaseInitialized() }.getOrDefault(false)
    if (!initialized) {
        return FirebaseBootstrapState.ConfigurationMissing(
            missingResourceKeys = presence.missingAllKeys().ifEmpty { listOf("default_firebase_app") },
            summaryReason = "FirebaseApp.initializeApp(context) returned null or failed to create the default FirebaseApp instance."
        )
    }

    val appCheckOk = runCatching { configureAppCheckAction() }.getOrDefault(false)
    return FirebaseBootstrapState.Ready(
        appCheckConfigured = appCheckOk,
        hasDefaultWebClientId = presence.hasDefaultWebClientId,
        hasNamedDatabaseId = presence.hasNamedDatabaseId
    )
}

@SuppressLint("DiscouragedApi")
private fun hasNonBlankStringResource(context: Context, key: String): Boolean {
    val resId = context.resources.getIdentifier(key, "string", context.packageName)
    if (resId == 0) return false
    return runCatching { context.getString(resId) }
        .getOrNull()
        ?.isNotBlank() == true
}

/**
 * Safely initializes FirebaseApp and Firebase App Check before any Auth, Firestore, or AI calls.
 * Never logs raw Firebase keys, OAuth client IDs, or App Check tokens.
 */
fun initializeFirebaseSafely(context: Context, intent: Intent?): FirebaseBootstrapState {
    val appContext = context.applicationContext
    val presence = FirebaseResourcePresence(
        hasGoogleAppId = hasNonBlankStringResource(appContext, "google_app_id"),
        hasGoogleApiKey = hasNonBlankStringResource(appContext, "google_api_key"),
        hasProjectId = hasNonBlankStringResource(appContext, "project_id"),
        hasDefaultWebClientId = hasNonBlankStringResource(appContext, "default_web_client_id"),
        hasNamedDatabaseId = hasNonBlankStringResource(appContext, "firestore_database_id")
    )

    val state = evaluateFirebaseBootstrap(
        presence = presence,
        ensureFirebaseInitialized = {
            if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                true
            } else {
                FirebaseApp.initializeApp(appContext) != null &&
                    FirebaseApp.getApps(appContext).isNotEmpty()
            }
        },
        configureAppCheckAction = {
            configureAppCheck(appContext, intent)
        }
    )

    when (state) {
        is FirebaseBootstrapState.Ready -> {
            Log.i(
                TAG,
                "FirebaseApp initialized (appCheck=${state.appCheckConfigured}, webClientIdPresent=${state.hasDefaultWebClientId}, namedDbPresent=${state.hasNamedDatabaseId})."
            )
        }
        is FirebaseBootstrapState.ConfigurationMissing -> {
            Log.w(
                TAG,
                "Missing Firebase configuration keys=${state.missingResourceKeys.joinToString(",")}. Displaying controlled diagnostic screen."
            )
        }
    }
    return state
}
