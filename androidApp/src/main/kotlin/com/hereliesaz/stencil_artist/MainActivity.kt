package com.hereliesaz.stencil_artist

import android.content.Intent
import android.os.Bundle
import com.hereliesaz.aznavrail.updates.AzUpdateChecker
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.hereliesaz.stencilartist.app.App
import com.hereliesaz.stencilartist.app.IncomingShare

/** The Android entry point. Everything on screen is [App], shared with the web build. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (IncomingShare.isFreshLaunch(savedInstanceState != null, intent?.flags ?: 0)) IncomingShare.accept(this, intent)
        setContent { App() }
        // Play-installed releases receive updates through Google Play, not GitHub APKs.
        if (!BuildConfig.PLAY_RELEASE) AzUpdateChecker.check(this, "HereLiesAz/stencil-artist")
    }

    /** A second picture shared while the app is already open replaces the work, as picking one would. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        IncomingShare.accept(this, intent)
    }
}
