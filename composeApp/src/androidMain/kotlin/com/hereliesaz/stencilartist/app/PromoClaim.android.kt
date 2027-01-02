package com.hereliesaz.stencilartist.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.tasks.Task
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.StandardIntegrityManager.PrepareIntegrityTokenRequest
import com.google.android.play.core.integrity.StandardIntegrityManager.StandardIntegrityTokenRequest
import com.google.android.play.core.review.ReviewManagerFactory
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Base64
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val OTHER_APP = "com.hereliesaz.graffitixr"
private const val PLAY_INSTALLER = "com.android.vending"

/** Filled in by the application module from its BuildConfig. */
object PromoConfig {
    var serverUrl: String = ""
    var cloudProject: Long = 0L
}

/** Only a Play install can be verified, and there is nothing to give someone who has GraffitiXR. */
internal fun promoOffered(server: String, project: Long, installer: String?, hasOther: Boolean): Boolean =
    server.isNotBlank() && project > 0 && installer == PLAY_INSTALLER && !hasOther

/** What the server compares with the token: base64url SHA-256 of the device id, unpadded. */
internal fun promoRequestHash(device: String): String = Base64.getUrlEncoder().withoutPadding()
    .encodeToString(MessageDigest.getInstance("SHA-256").digest(device.toByteArray()))

/** Outlives the About screen, so closing it does not drop a claim in flight. */
private val claims = CoroutineScope(SupervisorJob() + Dispatchers.Main)
private var claiming = false

@Composable
internal actual fun rememberPromoClaim(): (() -> Unit)? {
    val context = LocalContext.current.applicationContext
    val offered = remember {
        promoOffered(
            PromoConfig.serverUrl,
            PromoConfig.cloudProject,
            installerOf(context),
            context.packageManager.getLaunchIntentForPackage(OTHER_APP) != null,
        )
    }
    if (!offered) return null
    return {
        if (!claiming) {
            claiming = true
            claims.launch { try { claim(context) } finally { claiming = false } }
        }
    }
}

private const val PREFS = "library_nag"
private const val NONE_LEFT = "none_left"

/** The server's answer to a claim: once the codes run out the sheet stops offering, until one is handed out. */
private fun noteCodesLeft(context: Context, left: Boolean) =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(NONE_LEFT, !left).apply()

@Composable
internal actual fun rememberPlayStore(): PlayStore? {
    val activity = LocalContext.current.findActivity()
    val context = LocalContext.current.applicationContext
    return remember<PlayStore?>(activity) {
        if (installerOf(context) != PLAY_INSTALLER) return@remember null
        PlayStore(
            rate = { done -> askForReview(activity, context, done) },
            codesGone = { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(NONE_LEFT, false) },
        )
    }
}

/**
 * Asks Play for its own rating card, then calls [done]: when the card closes, or at once if it never showed. Play decides whether to show it and reports neither that nor what the
 * user did with it. The listing opens only when the card cannot be requested at all.
 */
private fun askForReview(activity: Activity?, context: Context, done: () -> Unit) {
    if (activity == null) {
        openListing(context)
        return done()
    }
    val reviews = ReviewManagerFactory.create(activity)
    reviews.requestReviewFlow().addOnCompleteListener { request ->
        if (request.isSuccessful) {
            reviews.launchReviewFlow(activity, request.result).addOnCompleteListener { flow ->
                if (!flow.isSuccessful) openListing(context)
                done()
            }
        } else {
            openListing(context)
            done()
        }
    }
}

private fun openListing(context: Context) {
    val listing = Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, listing).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun installerOf(context: Context): String? = runCatching {
    val pm = context.packageManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        pm.getInstallSourceInfo(context.packageName).installingPackageName
    } else {
        @Suppress("DEPRECATION")
        pm.getInstallerPackageName(context.packageName)
    }
}.getOrNull()

/** Opens Play's redeem screen with this device's code, or says why not. */
@SuppressLint("HardwareIds") // One code per device is the point.
private suspend fun claim(context: Context) {
    val failure = try {
        val device = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        val provider = IntegrityManagerFactory.createStandard(context).prepareIntegrityToken(
            PrepareIntegrityTokenRequest.builder().setCloudProjectNumber(PromoConfig.cloudProject).build(),
        ).await()
        val token = provider.request(
            StandardIntegrityTokenRequest.builder().setRequestHash(promoRequestHash(device)).build(),
        ).await().token()
        val (status, body) = withContext(Dispatchers.IO) { post(context.packageName, device, token) }
        when (status) {
            200 -> {
                val link = Uri.parse(JSONObject(body).getString("url"))
                noteCodesLeft(context, true)
                context.startActivity(Intent(Intent.ACTION_VIEW, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                null
            }
            410 -> "No codes left for now. Try again later.".also { noteCodesLeft(context, false) }
            else -> "Couldn\u2019t get your code. Try again later."
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        "Couldn\u2019t get your code. Try again later."
    }
    if (failure != null) Toast.makeText(context, failure, Toast.LENGTH_LONG).show()
}

private fun post(app: String, device: String, token: String): Pair<Int, String> {
    val connection = URL("${PromoConfig.serverUrl.trimEnd('/')}/claim").openConnection() as HttpURLConnection
    return try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.doOutput = true
        connection.setRequestProperty("content-type", "application/json")
        val request = JSONObject().put("app", app).put("device", device).put("token", token)
        connection.outputStream.use { it.write(request.toString().toByteArray()) }
        val status = connection.responseCode
        status to if (status == 200) connection.inputStream.bufferedReader().use { it.readText() } else ""
    } finally {
        connection.disconnect()
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
}
