package com.hereliesaz.stencilartist.app

import android.app.Activity
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat

/**
 * A picture another app shared to Stencil Artist (`ACTION_SEND`, an image MIME type), waiting to be opened, and who sent it.
 * GraffitiXR's Stencil tool is the one that does this; the finished StencilPack then goes straight back to it.
 */
object IncomingShare {
    /** GraffitiXR's application id. */
    const val GRAFFITIXR = "com.hereliesaz.graffitixr"

    /** The shared picture, until [rememberIncomingImage] has opened it. */
    var uri: Uri? by mutableStateOf(null)
        private set

    /** The package that sent the picture, when Android says (the launching app); kept until the next picture arrives. */
    var sender: String? = null
        private set

    /** Reads [intent]; ignores anything that is not an image share with a content URI. */
    fun accept(activity: Activity, intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("image/") != true) return
        val shared = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: return
        if (shared.scheme != ContentResolver.SCHEME_CONTENT) return
        sender = activity.referrer?.takeIf { it.scheme == "android-app" }?.host
        uri = shared
    }

    /** The picture has been taken; stop offering it. */
    fun consume() { uri = null }

    /** Whether the finished stencil should go straight back to GraffitiXR. */
    val fromGraffitiXr: Boolean get() = sender == GRAFFITIXR
}
