package com.hereliesaz.stencilartist.app

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hereliesaz.stencilartist.core.StencilTips
import kotlin.random.Random
import kotlinx.coroutines.delay

/** Work shorter than this shows no tip: a sentence that flashes past cannot be read. */
private const val TIP_DELAY_MS = 600L
private const val TIP_HOLD_MS = 7000L

/**
 * What there is to watch while the app works: one of [StencilTips] after another, over the picture. It takes no
 * touches, and each wait starts on the piece after the last one shown.
 */
@Composable
internal fun LoadingTip(loading: Boolean, modifier: Modifier = Modifier) {
    val next = remember { intArrayOf(Random.nextInt(StencilTips.pieces.size)) }
    var tip by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(loading) {
        if (!loading) {
            tip = null
            return@LaunchedEffect
        }
        delay(TIP_DELAY_MS)
        while (true) {
            tip = StencilTips.pieces[next[0]]
            next[0] = (next[0] + 1) % StencilTips.pieces.size
            delay(TIP_HOLD_MS)
        }
    }
    Crossfade(tip, modifier, label = "loadingTip") { shown ->
        if (shown != null) Box {
            Text(
                shown,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(Space.m).widthIn(max = 360.dp)
                    .background(MaterialTheme.colorScheme.background.copy(alpha = .85f), MaterialTheme.shapes.large)
                    .padding(Space.l),
            )
        }
    }
}
