package net.controlfix.cmptemplate.app.play

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import net.controlfix.cmptemplate.core.common.Analytics
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Google Analytics for Firebase, only when the build has a config (androidApp/google-services.json). The manifest
 * keeps collection off; it is on only while the app says so. Every call runs on one background thread: the first use
 * of Google's measurement library can take seconds.
 */
class FirebaseUsageAnalytics(
    context: Context,
    private val worker: Executor = Executors.newSingleThreadExecutor { r -> Thread(r, "analytics").apply { isDaemon = true } },
) : Analytics {
    private val app = context.applicationContext
    override val available: Boolean = app.resources.getIdentifier("google_app_id", "string", app.packageName) != 0
    private var enabled = false

    override fun setEnabled(enabled: Boolean) {
        // Never touched at all until the first time statistics are switched on.
        if (!available || (!enabled && !this.enabled)) return
        this.enabled = enabled
        worker.execute {
            runCatching {
                if (FirebaseApp.getApps(app).isEmpty() && FirebaseApp.initializeApp(app) == null) return@runCatching
                FirebaseAnalytics.getInstance(app).setAnalyticsCollectionEnabled(enabled)
            }
        }
    }
}
