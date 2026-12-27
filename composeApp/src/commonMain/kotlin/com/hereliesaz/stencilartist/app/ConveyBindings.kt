package com.hereliesaz.stencilartist.app

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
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
import compose.conveyance.LocalConveyWeightRegistry
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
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
 * Hierarchy per screen (the registry is per surface):
 *   Hero    exactly one: the predicted next move in the studio (see predictNext), above the dabs or, with the
 *           ring open, on it; "Open image" on the empty screen and in the projects gallery. It is the only
 *           control drawn in the accent colour.
 *   Primary at most two (ConveySystem is given maxPrimaryWeight = 2): the export sheet's Save.
 *   Everything else is Secondary (SecondaryAction, TextAction) and is left undeclared; chips are ConveyChip.
 * Undoable destruction (deleting a saved version, removing a can) goes through ConveyReversal, and an
 * export that cannot run yet escorts the person to the reason (ConveyEscorted, EXPORT_GATE).
 * In debug builds a violation throws, so a screen with two Heroes fails the moment it is drawn.
 */

/** Whether Convey violations end the session: debug builds and local development pages. */
@Composable
internal expect fun conveyStrictMode(): Boolean

/** What happens on a violation: thrown when [strict], otherwise logged and survived. */
internal fun conveyViolation(strict: Boolean, message: String) {
    if (strict) throw IllegalStateException("[convey] $message")
    println("[convey] $message")
}

/**
 * Checks, once the screen has settled, that it carries exactly one Hero. Convey's own registry already
 * refuses a second one; this also catches a screen that has lost its Hero altogether.
 */
@Composable
internal fun HeroAudit(screen: String) {
    val registry = LocalConveyWeightRegistry.current ?: return
    val strict = conveyStrictMode()
    var audited by remember(screen) { mutableStateOf(false) }
    val audit = {
        if (!audited) {
            audited = true
            val heroes = registry.heroCount
            if (heroes != 1) conveyViolation(strict, "$screen has $heroes Hero acts; it needs exactly one. ${registry.snapshot()}")
        }
    }
    val current by rememberUpdatedState(audit)
    LaunchedEffect(screen) {
        delay(1_500)
        current()
    }
    // A screen closed before it settles (the menu, dismissed early) is audited as it leaves, not skipped. Declared
    // after the screen's Hero, so it is disposed first and the Hero is still registered.
    DisposableEffect(screen) { onDispose { current() } }
}

/** What the motion in this app means. The nine the Convey library requires, plus load and error; the library warns above eleven. */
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
    // The library's own elements resolve these four by name (scrub fields use delight and refuse, the
    // busy fill yield, teaching pulses tell). A grammar without one throws the first time it is needed,
    // so all nine the library requires are registered, with its default motion.
    meaning("delight", "A peak moment: a scrub field settling into its value.") {
        spring(stiffness = 260f, dampingRatio = 0.38f)
    }
    meaning("refuse", "Not now, and here is where to fix it. A short shake in place.") {
        tween(260, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))
    }
    meaning("yield", "Busy, in place, for as long as it takes: one period of the progress fill.") {
        tween(1100, easing = FastOutSlowInEasing)
    }
    meaning("tell", "You can do this: a single pulse that teaches a gesture.") {
        tween(1400, easing = FastOutSlowInEasing)
    }
}

/**
 * The Convey root. In debug builds and on a local development page a violation throws; in a release
 * it is logged, since an uncaught exception would take the whole installed app down with it.
 */
@Composable
internal fun StencilConveySystem(content: @Composable () -> Unit) {
    val strict = conveyStrictMode()
    ConveySystem(
        grammar = rememberStencilGrammar(),
        maxPrimaryWeight = 2,
        onViolation = { message -> conveyViolation(strict, message) },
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
    enabled: Boolean = true,
    bordered: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val resolved = gate ?: OpenGate
    val satisfied = resolved.isSatisfied() && enabled
    // The accent belongs to the Hero alone; everything else is ink on grey. A gated action stays tappable
    // (it escorts to what it waits for) but is drawn at half strength so it reads as waiting.
    val container = when (weight) {
        ConveyWeight.Hero -> scheme.tertiary
        ConveyWeight.Primary -> scheme.primary
        else -> Color.Transparent
    }.let { if (satisfied) it else it.copy(alpha = it.alpha * .5f) }
    val ink = when (weight) {
        ConveyWeight.Hero -> scheme.onTertiary
        ConveyWeight.Primary -> scheme.onPrimary
        else -> scheme.onSurface
    }.let { if (satisfied) it else it.copy(alpha = it.alpha * .5f) }
    val shape = CircleShape
    val declared = weight == ConveyWeight.Hero || weight == ConveyWeight.Primary
    val weighted = if (declared) Modifier.conveyWeight(weight) else Modifier
    val act: @Composable () -> Unit = {
        ConveyEscorted(
            gate = resolved,
            onClick = if (enabled) onClick else ({}),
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
                            .then(if (weight == ConveyWeight.Secondary && bordered) Modifier.border(BorderStroke(1.dp, scheme.outline), shape) else Modifier)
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

/** A Secondary act with the outline: every button that is not the screen's Hero or a Primary. */
@Composable
internal fun SecondaryAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) = ConveyAction(onClick, modifier, weight = ConveyWeight.Secondary, enabled = enabled, content = content)

/** A Secondary act with no outline, for text-only buttons in a row or a pill. */
@Composable
internal fun TextAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) = ConveyAction(onClick, modifier, weight = ConveyWeight.Secondary, enabled = enabled, bordered = false, content = content)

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
