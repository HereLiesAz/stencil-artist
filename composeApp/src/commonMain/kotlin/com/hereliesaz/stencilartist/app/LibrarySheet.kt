package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** What only a Google Play install can do: ask for its rating card, and say the codes are gone. [rate] calls back when done. */
internal class PlayStore(val rate: (done: () -> Unit) -> Unit, val codesGone: () -> Boolean)

/** Null anywhere but a Play-installed Android copy. */
@Composable
internal expect fun rememberPlayStore(): PlayStore?

/**
 * The bottom sheet on the projects screen, and on a Project export: a free app and/or a review ask, side by side. Neither depends on the
 * other, and the wording must never say it does: Play forbids giving anything for a rating.
 */
internal enum class Nag { GIFT, RATE }

private const val RATED = "library_nag.rated"

/** Where the sheet is: offering, out of the way for Play's rating card, or asking how that went. */
private enum class Step { OFFER, AWAY, FOLLOW_UP }

/** What the sheet holds, each time the projects are opened. */
internal fun nagDue(giftOffered: Boolean, rateOffered: Boolean, store: KeyValueStore): Set<Nag> = buildSet {
    if (giftOffered) add(Nag.GIFT)
    if (rateOffered && store.get(RATED) == null) add(Nag.RATE)
}

/** [hasProject] gates the review ask until there is work to judge. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibrarySheet(store: KeyValueStore, hasProject: Boolean, dismissed: Boolean, onDismiss: () -> Unit) {
    val claim = rememberPromoClaim()
    val play = rememberPlayStore() ?: return
    var showing by remember(store) { mutableStateOf(emptySet<Nag>()) }
    var step by remember(store) { mutableStateOf(Step.OFFER) }
    var asked by remember(store) { mutableStateOf(false) }
    LaunchedEffect(store, hasProject) {
        if (!dismissed) showing = nagDue(claim != null && !play.codesGone(), hasProject, store)
    }
    if (dismissed || step == Step.AWAY || (step == Step.OFFER && showing.isEmpty())) return
    ModalBottomSheet(onDismissRequest = { showing = emptySet(); onDismiss() }) {
        Column(Modifier.fillMaxWidth().padding(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            if (step == Step.FOLLOW_UP) {
                if (asked) {
                    Text("Did you get to rate and review Stencil Artist?", style = MaterialTheme.typography.bodyMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        // Only a yes stops the ask: Play reports nothing, so this is all there is to go on.
                        TextAction(onClick = { store.put(RATED, "1"); asked = false; if (Nag.GIFT !in showing) onDismiss() },
                            modifier = Modifier.touchTarget()) { Text("Yes") }
                        TextAction(onClick = { asked = false; if (Nag.GIFT !in showing) onDismiss() },
                            modifier = Modifier.touchTarget()) { Text("No") }
                    }
                }
                // Offered whatever the answer above, or with none.
                if (Nag.GIFT in showing) {
                    Text("We also wanted to GIVE you GraffitiXR\u2026", style = MaterialTheme.typography.bodyMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        TextAction(onClick = { if (store.get(RATED) == null) showing = showing + Nag.RATE; step = Step.OFFER },
                            modifier = Modifier.touchTarget()) { Text("Go back") }
                        TextAction(onClick = { showing = showing - Nag.GIFT; claim?.invoke(); if (!asked) onDismiss() },
                            modifier = Modifier.touchTarget()) { Text("Get it") }
                    }
                }
                return@Column
            }
            Text(
                when {
                    showing.size > 1 -> "Rate and review us, and/or get GraffitiXR free."
                    Nag.GIFT in showing -> "GraffitiXR is now free for the first 500 people who want it."
                    else -> "Did we earn five stars? Only you know."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            // Each action takes only itself away, so the other is still there to take.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                if (Nag.RATE in showing) {
                    TextAction(onClick = { step = Step.AWAY; play.rate { asked = true; step = Step.FOLLOW_UP } },
                        modifier = Modifier.touchTarget()) { Text("Rate it") }
                }
                if (Nag.GIFT in showing) {
                    TextAction(onClick = { showing = showing - Nag.GIFT; claim?.invoke(); if (showing.isEmpty()) onDismiss() },
                        modifier = Modifier.touchTarget()) { Text("Get it") }
                }
                TextAction(onClick = { showing = emptySet(); onDismiss() }, modifier = Modifier.touchTarget()) { Text("Not now") }
            }
        }
    }
}
