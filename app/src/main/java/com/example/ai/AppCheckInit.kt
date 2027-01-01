package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "AppCheckInit"

// Contract keys defined by Firebase SDK and runtime harness
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

/**
 * Observable Firebase initialization health so startup or config failures are never hidden.
 */
sealed interface FirebaseInitStatus {
    data object Uninitialized : FirebaseInitStatus
    data class Ready(
        val projectId: String,
        val packageName: String,
        val initializedExplicitly: Boolean,
    ) : FirebaseInitStatus

    data class Failed(
        val reason: String,
        val missingResources: List<String> = emptyList(),
    ) : FirebaseInitStatus
}

/**
 * Thread-safe, idempotent initializer for the default [FirebaseApp].
 *
 * Guarantees:
 * - Never creates duplicate [FirebaseApp] instances.
 * - Uses `applicationContext` to prevent Activity leaks.
 * - Never logs API keys or secrets.
 * - Never hides missing `google-services.json` resources or initialization exceptions.
 * - Does NOT install App Check (App Check stays strictly inside `MainActivity.onCreate()`
 *   with the launch `Intent` per the Firebase AI Logic contract).
 */
object SpaidyFirebaseInitializer {
    private val initLock = Any()

    private val _status = MutableStateFlow<FirebaseInitStatus>(FirebaseInitStatus.Uninitialized)
    val status: StateFlow<FirebaseInitStatus> = _status.asStateFlow()

    @Volatile
    private var appCheckInstalled = false

    fun findMissingFirebaseResources(context: Context): List<String> {
        val missing = mutableListOf<String>()
        val required = listOf("google_app_id", "google_api_key", "project_id")
        for (name in required) {
            val resId = context.resources.getIdentifier(name, "string", context.packageName)
            if (resId == 0 || runCatching { context.getString(resId) }.getOrNull().isNullOrBlank()) {
                missing.add(name)
            }
        }
        return missing
    }

    fun ensureInitialized(context: Context): FirebaseApp? {
        val appContext = context.applicationContext ?: context
        synchronized(initLock) {
            val existingApps = FirebaseApp.getApps(appContext)
            if (existingApps.isNotEmpty()) {
                val defaultApp = existingApps.firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
                    ?: existingApps.first()
                _status.value = FirebaseInitStatus.Ready(
                    projectId = defaultApp.options.projectId.orEmpty(),
                    packageName = appContext.packageName,
                    initializedExplicitly = false,
                )
                return defaultApp
            }

            val missingResources = findMissingFirebaseResources(appContext)
            val options = runCatching { FirebaseOptions.fromResource(appContext) }.getOrNull()
            if (options == null || missingResources.isNotEmpty()) {
                val detail = if (missingResources.isNotEmpty()) {
                    "Firebase configuration is missing (${missingResources.joinToString(", ")}). " +
                        "Ensure app/google-services.json matches ${appContext.packageName} and rebuild."
                } else {
                    "FirebaseOptions.fromResource returned null for ${appContext.packageName}. " +
                        "Verify google-services.json and the Google Services Gradle plugin."
                }
                Log.e(TAG, detail)
                _status.value = FirebaseInitStatus.Failed(
                    reason = detail,
                    missingResources = missingResources,
                )
                return null
            }

            return try {
                val initialized = FirebaseApp.initializeApp(appContext, options)
                    ?: FirebaseApp.initializeApp(appContext)
                if (initialized != null) {
                    _status.value = FirebaseInitStatus.Ready(
                        projectId = initialized.options.projectId.orEmpty(),
                        packageName = appContext.packageName,
                        initializedExplicitly = true,
                    )
                    Log.d(
                        TAG,
                        "FirebaseApp explicitly initialized for ${appContext.packageName} " +
                            "(project=${initialized.options.projectId}).",
                    )
                    initialized
                } else {
                    val reason = "FirebaseApp.initializeApp returned null for ${appContext.packageName}."
                    Log.e(TAG, reason)
                    _status.value = FirebaseInitStatus.Failed(reason = reason)
                    null
                }
            } catch (e: Exception) {
                val reason = "Failed to initialize FirebaseApp for ${appContext.packageName}: " +
                    (e.localizedMessage ?: e::class.java.simpleName)
                Log.e(TAG, reason, e)
                _status.value = FirebaseInitStatus.Failed(reason = reason)
                null
            }
        }
    }

    fun requireInitialized(context: Context): FirebaseApp {
        return ensureInitialized(context)
            ?: throw SpaidyAIException.FirebaseNotInitialized(
                message = (_status.value as? FirebaseInitStatus.Failed)?.reason
                    ?: "Firebase is not initialized in this process (${context.packageName}). " +
                    "Verify google-services.json and rebuild.",
            )
    }

    fun markAppCheckInstalled() {
        appCheckInstalled = true
    }

    fun isAppCheckInstalled(): Boolean = appCheckInstalled

    fun resetForTest() {
        synchronized(initLock) {
            appCheckInstalled = false
            _status.value = FirebaseInitStatus.Uninitialized
        }
    }
}

/**
 * Configures Firebase App Check before any Compose UI, ViewModel, or Firebase AI request.
 * Uses synchronous commit() for debug secret persistence to prevent HTTP 403 race conditions.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        // 1. Ensure default FirebaseApp is initialized and verify it actually succeeded
        val firebaseApp = SpaidyFirebaseInitializer.ensureInitialized(context) ?: run {
            Log.e(TAG, "Skipping App Check installation because default FirebaseApp failed to initialize.")
            return
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = firebaseApp.persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE,
                )
                // Synchronous commit() is required before DebugAppCheckProviderFactory reads it
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance(),
            )
            SpaidyFirebaseInitializer.markAppCheckInstalled()
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName,
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey),
                    )
                    SpaidyFirebaseInitializer.markAppCheckInstalled()
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

