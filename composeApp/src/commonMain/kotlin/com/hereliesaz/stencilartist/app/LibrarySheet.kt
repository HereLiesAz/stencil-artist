package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hereliesaz.stencilartist.app.generated.resources.Res
import com.hereliesaz.stencilartist.app.generated.resources.graffitixr_icon
import com.hereliesaz.stencilartist.app.generated.resources.stencil_artist_icon
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** What only a Google Play install can do: ask for its rating card. [rate] calls back when done. */
internal class PlayStore(val rate: (done: () -> Unit) -> Unit, val hasOther: () -> Boolean)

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
    LaunchedEffect(store, hasProject) {
        if (!dismissed) showing = nagDue(claim != null, hasProject, store)
    }
    if (dismissed || step == Step.AWAY || (step == Step.OFFER && showing.isEmpty())) return
    ModalBottomSheet(
        onDismissRequest = { showing = emptySet(); onDismiss() },
        containerColor = SheetStyle.Surface,
    ) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (step == Step.FOLLOW_UP) {
                AppHeader("Did you get to rate and review Stencil Artist?", other = false)
                if (Nag.GIFT in showing) {
                    HorizontalDivider(color = SheetStyle.Divider)
                    AppHeader("Because we want to give you GraffitiXR for FREE.", other = true)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StarButton("Go back and rate it!") { showing = showing + Nag.RATE; step = Step.OFFER }
                    if (Nag.GIFT in showing) {
                        Link("Get it") { showing = showing - Nag.GIFT; claim?.invoke(); onDismiss() }
                    }
                }
                return@Column
            }
            AppHeader(
                when {
                    showing.size > 1 -> "Rate and review us, and/or get GraffitiXR free."
                    Nag.GIFT in showing -> "GraffitiXR is now free for the first 500 people who want it."
                    else -> "Did we earn five stars? Only you know."
                },
                other = false,
            )
            // Each action takes only itself away, so the other is still there to take.
            Actions {
                Link("Not now") { showing = emptySet(); onDismiss() }
                if (Nag.RATE in showing) {
                    Pill("Rate it", outlined = true) {
                        showing = showing - Nag.RATE
                        step = Step.AWAY
                        // Asked once; the follow-up's star is the way back for anyone who didn't.
                        store.put(RATED, "1")
                        // No follow-up for someone who already has the other app.
                        play.rate { if (play.hasOther()) onDismiss() else step = Step.FOLLOW_UP }
                    }
                }
                if (Nag.GIFT in showing) {
                    Pill("Get it", fill = SheetStyle.Blue, color = SheetStyle.OnBlue) {
                        showing = showing - Nag.GIFT
                        claim?.invoke()
                        if (showing.isEmpty()) onDismiss()
                    }
                }
            }
        }
    }
}

/** The sheet is dressed like Play's own rating card: its greys, its blue, the system font. */
private object SheetStyle {
    val Surface = Color(0xFF1F1F1F)
    val Text = Color(0xFFE3E3E3)
    val Body = Color(0xFFC4C7C5)
    val Blue = Color(0xFFA8C7FA)
    val OnBlue = Color(0xFF062E6F)
    val Outline = Color(0xFF8E918F)
    val Divider = Color(0xFF444746)
    val Sunset = Color(0xFFFFA033)
    val OnSunset = Color(0xFF3A1600)
}

/** Twelve points: Material 3 Expressive's "burst". */
private val Burst = GenericShape { size, _ ->
    val points = 24
    for (i in 0 until points) {
        val reach = if (i % 2 == 0) 0.5f else 0.375f
        val angle = 2 * PI * i / points - PI / 2
        val x = size.width * (0.5f + reach * cos(angle).toFloat())
        val y = size.height * (0.5f + reach * sin(angle).toFloat())
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

@Composable
private fun AppHeader(line: String, other: Boolean) {
    val icon: DrawableResource = if (other) Res.drawable.graffitixr_icon else Res.drawable.stencil_artist_icon
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(icon), contentDescription = null, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (other) "GraffitiXR" else "Stencil Artist",
                color = SheetStyle.Text, fontFamily = FontFamily.Default, fontSize = 16.sp, fontWeight = FontWeight.Medium,
            )
            Text(line, color = SheetStyle.Body, fontFamily = FontFamily.Default, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun Actions(content: @Composable () -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) { content() }
}

@Composable
private fun Label(text: String, color: Color) =
    Text(text, color = color, fontFamily = FontFamily.Default, fontSize = 14.sp, fontWeight = FontWeight.Medium)

@Composable
private fun Link(text: String, onClick: () -> Unit) = Pill(text, onClick = onClick)

/** Drawn by hand: the studio bans Material's buttons, and Convey's would not look like Play's card. */
@Composable
private fun Pill(
    text: String,
    fill: Color = Color.Transparent,
    color: Color = SheetStyle.Blue,
    outlined: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier.minimumInteractiveComponentSize().clip(CircleShape).background(fill)
            .then(if (outlined) Modifier.border(1.dp, SheetStyle.Outline, CircleShape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 40.dp).padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) { Label(text, color) }
}

@Composable
private fun StarButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.size(144.dp).clip(Burst).clickable(role = Role.Button, onClick = onClick).background(SheetStyle.Sunset),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 24.dp),
            color = SheetStyle.OnSunset, fontFamily = FontFamily.Default, fontSize = 14.sp, lineHeight = 18.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
    }
}
