package net.controlfix.cmptemplate.app.backup

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import net.controlfix.cmptemplate.feature.backup.domain.AuthResult
import net.controlfix.cmptemplate.feature.backup.domain.DRIVE_APPDATA_SCOPE
import net.controlfix.cmptemplate.feature.backup.domain.DriveAuth

/** The resumed activity, for BiometricPrompt. Create it in Application.onCreate (Koin `createdAtStart = true`). */
class ActivityHolder(app: Application) {
    @Volatile var current: Activity? = null
        private set

    init {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) { current = activity }
            override fun onActivityPaused(activity: Activity) { if (current === activity) current = null }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}

/**
 * Google Identity Services AuthorizationClient (play-services-auth), scope drive.appdata only. No Google
 * sign-in to the app, no client id in code: Google matches the package name + signing SHA-1 to the Android
 * OAuth client in the Cloud project. Play services caches the token; we never store it.
 *
 * MainActivity registers the consent launcher while it is built (so a recreated activity still gets the result):
 *   private val driveConsent = registerForActivityResult(StartIntentSenderForResult()) { driveAuth.onResult(it) }
 *   onCreate: driveAuth.attach(driveConsent)
 */
class AndroidDriveAuth(private val context: Context) : DriveAuth {
    private var launcher: ActivityResultLauncher<IntentSenderRequest>? = null
    private var pending: CompletableDeferred<ActivityResult>? = null

    fun attach(launcher: ActivityResultLauncher<IntentSenderRequest>) { this.launcher = launcher }
    fun onResult(result: ActivityResult) { pending?.complete(result); pending = null }

    override suspend fun accessToken(interactive: Boolean): AuthResult {
        val client = Identity.getAuthorizationClient(context)
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE))).build()
        val first = try {
            client.authorize(request).await()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            return AuthResult.Failed
        }
        if (!first.hasResolution()) return first.accessToken?.let { AuthResult.Token(it) } ?: AuthResult.Failed
        if (!interactive) return AuthResult.NeedsUser
        val intent = first.pendingIntent ?: return AuthResult.Failed
        val result = withContext(Dispatchers.Main) {
            val l = launcher ?: return@withContext null
            val d = CompletableDeferred<ActivityResult>().also { pending?.cancel(); pending = it }
            l.launch(IntentSenderRequest.Builder(intent.intentSender).build())
            d
        }?.await() ?: return AuthResult.NeedsUser
        if (result.resultCode != Activity.RESULT_OK) return AuthResult.Cancelled
        return try {
            client.getAuthorizationResultFromIntent(result.data).accessToken?.let { AuthResult.Token(it) } ?: AuthResult.Failed
        } catch (_: Exception) {
            AuthResult.Failed
        }
    }

    override suspend fun invalidate(token: String) {
        withContext(Dispatchers.IO) { runCatching { GoogleAuthUtil.clearToken(context, token) } }
    }

    override suspend fun signOut() {
        // The grant was revoked over HTTP by the repository; dropping the cached token is all that is left.
        // (AuthorizationClient keeps no signed-in account of its own.)
    }
}
