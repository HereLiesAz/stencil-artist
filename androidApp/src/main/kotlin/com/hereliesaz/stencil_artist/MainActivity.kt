package com.hereliesaz.stencil_artist

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.hereliesaz.aznavrail.updates.AzUpdateChecker
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.hereliesaz.stencilartist.app.App
import com.hereliesaz.stencilartist.app.IncomingShare
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.model.UpdateAvailability
import com.hereliesaz.stencilartist.app.PromoConfig

/** The Android entry point. Everything on screen is [App], shared with the web build. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        IncomingShare.acceptLaunch(savedInstanceState, intent?.flags ?: 0) { IncomingShare.accept(this, intent) }
        PromoConfig.serverUrl = BuildConfig.PROMO_SERVER_URL
        PromoConfig.cloudProject = BuildConfig.PROMO_CLOUD_PROJECT
        setContent { App() }
        // Once per launch: a rotation must not bring back a dialog that was already answered.
        if (savedInstanceState == null) checkPlayForUpdate()
        // Play-installed releases receive updates through Google Play, not GitHub APKs.
        if (!BuildConfig.PLAY_RELEASE) AzUpdateChecker.check(this, "HereLiesAz/stencil-artist")
    }

    /**
     * Says when Google Play has a newer build, and opens the store page for it. Play only answers for copies it
     * installed; anything else fails quietly here and is left to the GitHub check.
     */
    private fun checkPlayForUpdate() {
        AppUpdateManagerFactory.create(this).appUpdateInfo.addOnSuccessListener { info ->
            if (info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE) return@addOnSuccessListener
            if (isFinishing || isDestroyed) return@addOnSuccessListener
            AlertDialog.Builder(this)
                .setMessage("A newer version of Stencil Artist is on Google Play.")
                .setPositiveButton("Update") { _, _ -> openStorePage() }
                .setNegativeButton("Later", null)
                .show()
        }
    }

    private fun openStorePage() {
        for (uri in listOf("market://details?id=$packageName", "https://play.google.com/store/apps/details?id=$packageName")) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
                return
            } catch (_: ActivityNotFoundException) {
            }
        }
    }

    /** A second picture shared while the app is already open replaces the work, as picking one would. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        IncomingShare.accept(this, intent)
    }
}
