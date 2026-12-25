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
 * GraffitiXR's Stencil tool is the one that does this; a Graffux project (.fux) made from that picture then goes
 * straight back to it. A StencilPack does not: GraffitiXR cannot open one.
 */
object IncomingShare {
    /** GraffitiXR's application id. */
    const val GRAFFITIXR = "com.hereliesaz.graffitixr"

    /** The shared picture, until [rememberIncomingImage] has opened it. */
    var uri: Uri? by mutableStateOf(null)
        private set

    internal val origin = ShareOrigin()

    /** Runs [accept] on the launch intent of a new activity only; see [isFreshLaunch]. */
    fun acceptLaunch(savedInstanceState: Any?, intentFlags: Int, accept: () -> Unit) {
        if (isFreshLaunch(savedInstanceState != null, intentFlags)) accept()
    }

    /**
     * Whether a newly created activity should read its launch intent. A recreated one ([restored]) or one
     * reopened from Recents still carries the old share, and importing it again would replace later edits.
     */
    fun isFreshLaunch(restored: Boolean, intentFlags: Int): Boolean =
        !restored && intentFlags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0

    /** Reads [intent]; ignores anything that is not an image share with a content URI. */
    fun accept(activity: Activity, intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("image/") != true) return
        val shared = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: return
        if (shared.scheme != ContentResolver.SCHEME_CONTENT) return
        origin.offer(activity.referrer?.takeIf { it.scheme == "android-app" }?.host)
        uri = shared
    }

    /** The picture has been read ([opened]) or could not be; either way, stop offering it. */
    fun consume(opened: Boolean) {
        uri = null
        if (opened) origin.opened() else origin.failed()
    }

    /** The work is now something else, so it is nobody's to send back. */
    fun forgetOrigin() = origin.replaced()

    /** Whether the finished stencil should go straight back to GraffitiXR. */
    val fromGraffitiXr: Boolean get() = origin.sender == GRAFFITIXR
}

/** Who sent the picture the current work was made from: it changes only when the picture does. */
internal class ShareOrigin {
    private var offered: String? = null

    var sender: String? = null
        private set

    /** A picture has arrived from [from] but is not the work yet. */
    fun offer(from: String?) { offered = from }

    fun opened() { sender = offered; offered = null }

    /** The offered picture could not be read, so the work (and its origin) is unchanged. */
    fun failed() { offered = null }

    fun replaced() { sender = null }
}
