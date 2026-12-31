package com.example

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

const val FIREBASE_MISSING_CHAT_NOTICE =
    "ℹ️ **Konfigurasi Firebase belum terpasang di APK ini** (file `google-services.json` tidak ikut ter-build). " +
        "Permintaanmu otomatis dialihkan ke **Mode Offline (Lokal)**. " +
        "Untuk mengaktifkan AI Cloud, tambahkan secret `GOOGLE_SERVICES_JSON` di GitHub Actions lalu build ulang APK.\n\n"

const val FIREBASE_MISSING_CLOUD_MSG =
    "Fitur AI Cloud membutuhkan konfigurasi Firebase (`google-services.json`) di dalam APK. " +
        "Tambahkan secret `GOOGLE_SERVICES_JSON` di GitHub Actions lalu build ulang APK, atau gunakan fitur lokal yang tetap berjalan 100% offline."

fun isFirebaseConfigured(context: Context): Boolean {
    return try {
        if (FirebaseApp.getApps(context).isNotEmpty()) return true
        val appIdRes = context.resources.getIdentifier(
            "google_app_id",
            "string",
            context.packageName
        )
        if (appIdRes == 0) return false
        val appId = context.getString(appIdRes)
        if (appId.isBlank()) return false
        FirebaseApp.initializeApp(context) != null
    } catch (e: Exception) {
        Log.w(TAG, "Firebase is not configured in this build.", e)
        false
    }
}

fun isFirebaseNotInitializedError(throwable: Throwable): Boolean {
    val combined = generateSequence(throwable) { it.cause }
        .take(6)
        .mapNotNull { it.message }
        .joinToString(" ")
        .lowercase()
    return "firebaseapp is not initialized" in combined ||
        "default firebaseapp" in combined ||
        "firebaseapp.initializeapp" in combined
}

fun getAppCheckDebugToken(context: Context): String? {
    if (!BuildConfig.DEBUG) return null
    return try {
        if (!isFirebaseConfigured(context)) return null
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        prefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        Log.w(TAG, "Unable to read App Check debug token", e)
        null
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (!isFirebaseConfigured(context)) {
            Log.w(TAG, "Skipping App Check: google-services.json is not bundled in this APK build.")
            return
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit ensures secret is persisted before DebugAppCheckProviderFactory reads it
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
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
