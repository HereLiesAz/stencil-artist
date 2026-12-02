package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Minimum touch target edge in dp (Material / WCAG guidance). */
const val TOUCH_MIN_DP = 48

/** Ensures the element is at least 48x48dp so fingers can hit it. */
fun Modifier.touchTarget(): Modifier = this.defaultMinSize(TOUCH_MIN_DP.dp, TOUCH_MIN_DP.dp)
