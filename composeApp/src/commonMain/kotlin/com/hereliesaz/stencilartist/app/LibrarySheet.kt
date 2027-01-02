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

/** What only a Google Play install can do: open its own listing, say the day, and say the codes are gone. */
internal class PlayStore(val rate: () -> Unit, val today: () -> Long, val codesGone: () -> Boolean)

/** Null anywhere but a Play-installed Android copy. */
@Composable
internal expect fun rememberPlayStore(): PlayStore?

/**
 * The projects screen's bottom sheet: a free app and/or a review ask, side by side. Neither depends on the
 * other, and the wording must never say it does: Play forbids giving anything for a rating.
 */
internal enum class Nag { GIFT, RATE }

private const val SHOWN_DAY = "library_nag.shown_day"
private const val RATED = "library_nag.rated"
private const val WEEK = 7L

/** What the sheet holds today: nothing within a week of the last one. */
internal fun nagDue(giftOffered: Boolean, rateOffered: Boolean, today: Long, store: KeyValueStore): Set<Nag> {
    val shown = store.get(SHOWN_DAY)?.toLongOrNull()
    if (shown != null && today - shown < WEEK) return emptySet()
    return buildSet {
        if (giftOffered) add(Nag.GIFT)
        if (rateOffered && store.get(RATED) == null) add(Nag.RATE)
    }
}

/** [hasProject] gates the review ask until there is work to judge. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibrarySheet(store: KeyValueStore, hasProject: Boolean) {
    val claim = rememberPromoClaim()
    val play = rememberPlayStore() ?: return
    var showing by remember(store) { mutableStateOf(emptySet<Nag>()) }
    LaunchedEffect(store, hasProject) {
        if (showing.isNotEmpty()) return@LaunchedEffect
        val today = play.today()
        val due = nagDue(claim != null && !play.codesGone(), hasProject, today, store)
        if (due.isNotEmpty()) {
            store.put(SHOWN_DAY, today.toString())
            showing = due
        }
    }
    if (showing.isEmpty()) return
    ModalBottomSheet(onDismissRequest = { showing = emptySet() }) {
        Column(Modifier.fillMaxWidth().padding(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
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
                    TextAction(onClick = { showing = showing - Nag.RATE; store.put(RATED, "1"); play.rate() },
                        modifier = Modifier.touchTarget()) { Text("Rate it") }
                }
                if (Nag.GIFT in showing) {
                    TextAction(onClick = { showing = showing - Nag.GIFT; claim?.invoke() },
                        modifier = Modifier.touchTarget()) { Text("Get it") }
                }
                TextAction(onClick = { showing = emptySet() }, modifier = Modifier.touchTarget()) { Text("Not now") }
            }
        }
    }
}
