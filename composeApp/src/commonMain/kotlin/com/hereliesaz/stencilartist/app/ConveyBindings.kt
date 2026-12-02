package com.hereliesaz.stencilartist.app

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hereliesaz.stencilartist.app.generated.resources.Res
import com.hereliesaz.stencilartist.app.generated.resources.azrienoch_vf
import compose.conveyance.ConveyGrammar
import compose.conveyance.ConveySystem
import compose.conveyance.ConveyWeight
import compose.conveyance.LocalConveyGrammar
import compose.conveyance.conveyPress
import compose.conveyance.conveyWeight
import compose.conveyance.foundation.ConveyConstruct
import compose.conveyance.foundation.ConveyEscorted
import compose.conveyance.foundation.ConveyGate
import compose.conveyance.foundation.ConveyOutcome
import compose.conveyance.foundation.ConveySwitch
import compose.conveyance.rememberConveyGrammar
import org.jetbrains.compose.resources.Font

/*
 * The Conveyance adoption layer. Everything the rest of the UI needs from Convey goes through here, so
 * the grammar, the violation policy, the font and the act/gate vocabulary each live in one place.
 *
 * Hierarchy per stage (the registry is per surface, and a stage's controls come and go with it):
 *   Hero    exactly one: the stage's forward act. "Next: <name>" in the footer; "Open image" in the empty
 *           state (where Next cannot go anywhere); the final cutter download on the last stage.
 *   Primary at most two (ConveySystem is given maxPrimaryWeight = 2): the stage's own deliverables
 *           (the PNG exports, the print PDF, applying a mask or depth edit).
 *   Everything else is Secondary or Ghost and is left undeclared.
 */

/** What the motion in this app means. Eight meanings at most; these are seven and each is used. */
@Composable
internal fun rememberStencilGrammar(): ConveyGrammar = rememberConveyGrammar {
    meaning("navigate", "The person moved to another stage or place.") {
        spring(stiffness = 380f, dampingRatio = 0.9f)
    }
    meaning("reveal", "Guidance or content arrived without the person asking for another place.") {
        spring(stiffness = 220f, dampingRatio = 0.9f)
    }
    meaning("confirm", "The system received a touch. Quick, then gone.") {
        spring(stiffness = 600f, dampingRatio = 0.75f)
    }
    meaning("dismiss", "Content finished its job and left.") {
        tween(180, easing = FastOutLinearInEasing)
    }
    meaning("morph", "One control became another state of itself: a selection moved, a switch flipped.") {
        spring(stiffness = 300f, dampingRatio = 0.85f)
    }
    meaning("load", "The app is working and says so, without hurry.") {
        tween(300)
    }
    meaning("error", "Something is wrong. It interrupts instead of animating.") {
        snap()
    }
}

/**
 * The Convey root. A violation is only ever logged: on the web the library's default is to throw,
 * and an uncaught exception would take the whole installed app down with it.
 */
@Composable
internal fun StencilConveySystem(content: @Composable () -> Unit) {
    ConveySystem(
        grammar = rememberStencilGrammar(),
        maxPrimaryWeight = 2,
        onViolation = { message -> println("[convey] $message") },
        content = content,
    )
}

/**
 * Azrienoch, from this app's own bundled copy (the library's own copy is not packaged on the web).
 * Null until the file has been read, and null for good if it cannot be, so text keeps the default
 * typeface instead of the app failing to render.
 */
@Composable
internal fun rememberAzrienochFamily(): FontFamily? {
    val readable by produceState(false) {
        value = try {
            Res.readBytes("font/azrienoch_vf.ttf").isNotEmpty()
        } catch (error: Throwable) {
            println("[convey] Azrienoch could not be loaded; using the default typeface: ${error.message}")
            false
        }
    }
    if (!readable) return null
    val weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)
    return FontFamily(weights.map { weight ->
        Font(
            Res.font.azrienoch_vf,
            weight = weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
        )
    })
}

/** Identity of the one gate every export waits behind: a stencil that is ready and not mid-update. */
internal const val EXPORT_GATE = "export-ready"

/** Identity of the gate the stage buttons wait behind: an image to work on. */
internal const val IMAGE_GATE = "image-opened"

internal fun conveyGateOf(identity: String, satisfied: Boolean) = ConveyGate(identity) { satisfied }

private val OpenGate = ConveyGate("always") { true }

/**
 * An act. It carries its declared [weight] (and, for Hero and Primary, the purpose and outcome the library
 * asks of them). When its [gate] is closed it is not greyed out: pressing it shakes it and carries the
 * person to whatever unblocks it (the element marked with `conveyGateLocation` for that gate), while the
 * accessibility tree still reports it as unavailable so assistive technology and tests do not assume it works.
 */
@Composable
internal fun ConveyAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    weight: ConveyWeight = ConveyWeight.Secondary,
    purpose: String = "",
    produces: ConveyOutcome = ConveyOutcome.Unspecified,
    gate: ConveyGate? = null,
    contentDescription: String? = null,
    fillWidth: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val resolved = gate ?: OpenGate
    val satisfied = resolved.isSatisfied()
    val container = when (weight) {
        ConveyWeight.Hero -> scheme.primary
        ConveyWeight.Primary -> scheme.primaryContainer
        else -> Color.Transparent
    }
    val ink = when (weight) {
        ConveyWeight.Hero -> scheme.onPrimary
        ConveyWeight.Primary -> scheme.onPrimaryContainer
        else -> scheme.primary
    }
    val shape = CircleShape
    val declared = weight == ConveyWeight.Hero || weight == ConveyWeight.Primary
    val weighted = if (declared) Modifier.conveyWeight(weight) else Modifier
    val act: @Composable () -> Unit = {
        ConveyEscorted(
            gate = resolved,
            onClick = onClick,
            modifier = modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .touchTarget()
                .then(weighted)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    if (contentDescription != null) this.contentDescription = contentDescription
                    if (!satisfied) disabled()
                }
                .conveyPress(grammar = LocalConveyGrammar.current),
        ) {
            CompositionLocalProvider(LocalContentColor provides ink) {
                ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                    Row(
                        Modifier
                            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                            .heightIn(min = TOUCH_MIN_DP.dp)
                            .widthIn(min = 64.dp)
                            .clip(shape)
                            .background(container)
                            .then(if (weight == ConveyWeight.Secondary) Modifier.border(BorderStroke(1.dp, scheme.outline), shape) else Modifier)
                            .padding(horizontal = Space.xl, vertical = Space.s),
                        horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        content = content,
                    )
                }
            }
        }
    }
    if (declared) ConveyConstruct(purpose = purpose, weight = weight, produces = produces) { act() } else act()
}

/**
 * A labelled on/off setting: the label and a [ConveySwitch] whose one thumb slides rather than being swapped.
 * The whole row reads as a single switch to assistive technology.
 */
@Composable
internal fun ToggleRow(label: String, checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val change by rememberUpdatedState(onChange)
    Row(
        modifier.fillMaxWidth().touchTarget().semantics(mergeDescendants = true) {
            role = Role.Switch
            toggleableState = ToggleableState(checked)
            onClick(label = null) { change(!checked); true }
        },
        horizontalArrangement = Arrangement.spacedBy(Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).pointerInput(checked) { detectTapGestures { change(!checked) } },
        )
        val scheme = MaterialTheme.colorScheme
        ConveySwitch(
            checked = checked, onCheckedChange = { change(it) },
            checkedTrackColor = scheme.primary, checkedThumbColor = scheme.onPrimary,
            uncheckedTrackColor = scheme.surfaceVariant, uncheckedThumbColor = scheme.onSurfaceVariant,
        )
    }
}
