package com.example.collegebustracker.security

import android.content.Context
import android.util.Log
import com.example.collegebustracker.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/**
 * Initializes Firebase App Check in monitoring-ready mode.
 *
 * - Release builds use Play Integrity.
 * - Debug builds reflectively load DebugAppCheckProviderFactory (only packaged in debugImplementation).
 * - App Check complements—and NEVER replaces—Firebase Auth and Firestore Security Rules.
 */
object AppCheckInitializer {
    private const val TAG = "AppCheckInit"

    fun initialize(context: Context) {
        try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            val appCheck = FirebaseAppCheck.getInstance()
            if (BuildConfig.DEBUG) {
                try {
                    val clazz = Class.forName("com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory")
                    val getInstance = clazz.getMethod("getInstance")
                    val factory = getInstance.invoke(null) as com.google.firebase.appcheck.AppCheckProviderFactory
                    appCheck.installAppCheckProviderFactory(factory)
                } catch (_: Throwable) {
                    appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
                }
            } else {
                appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
            }
        } catch (t: Throwable) {
            // Never crash app startup if Play Integrity isn't registered yet in monitoring mode.
            Log.w(TAG, "App Check initialization skipped: ${t.javaClass.simpleName}")
        }
    }
}
