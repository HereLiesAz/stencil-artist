package com.hereliesaz.stencilartist.app

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/**
 * The action that claims the free GraffitiXR a Play purchase includes, or null where it cannot be offered
 * (anywhere but a Play-installed Android copy without GraffitiXR).
 */
@Composable
internal expect fun rememberPromoClaim(): (() -> Unit)?

private const val POPUP_SEEN = "promo.popup_seen"

/** The announcement opens by itself once, and only to someone who can act on it. */
internal fun promoPopupDue(offered: Boolean, store: KeyValueStore): Boolean =
    offered && store.get(POPUP_SEEN) == null

/** Says once that GraffitiXR is free for now. The offer stays on the About screen afterwards. */
@Composable
internal fun PromoPopup(store: KeyValueStore) {
    val claim = rememberPromoClaim()
    var due by remember(store) { mutableStateOf(promoPopupDue(claim != null, store)) }
    if (!due || claim == null) return
    fun close() {
        store.put(POPUP_SEEN, "1")
        due = false
    }
    AlertDialog(
        onDismissRequest = ::close,
        text = {
            Text("GraffitiXR is now free for the first 500 people who want it.",
                style = MaterialTheme.typography.bodyMedium)
        },
        confirmButton = {
            TextAction(onClick = { close(); claim() }, modifier = Modifier.touchTarget()) { Text("Get it") }
        },
        dismissButton = { TextAction(onClick = ::close, modifier = Modifier.touchTarget()) { Text("Not now") } },
    )
}
