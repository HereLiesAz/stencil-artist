package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import compose.conveyance.foundation.ConveyLabels
import compose.conveyance.foundation.ConveyNotice
import compose.conveyance.foundation.ConveyState

/**
 * Every screen that has a tutorial step: the two outside the studio, the studio, its five sets of controls, and the
 * export sheet. Each step is one short dialog. [id] is what is remembered once it has been shown.
 */
internal enum class TutorialScreen(val id: String, val title: String, val text: String) {
    START("start", "Start",
        "Open an image and the studio turns it into spray-paint stencils, one sheet per colour. " +
            "Saved projects holds earlier versions."),
    PROJECTS("projects", "Projects",
        "Save this version keeps a copy you can return to. Tap a saved version to open it; rename or delete it from its row."),
    STUDIO("studio", "Studio",
        "Hold the picture, or press Menu. 1 is the original. Each dab is a layer; hold one to try a paint."),
    SUBJECT("subject", "Cut out",
        "Erase and Restore fix the subject edge; area brushes take a whole connected region at once."),
    COLOUR("colour", "Colour",
        "Choose how many sheets to cut and how the colours are split. Tap a dab to see that sheet, tap it again to change its paint, or hold it to try another colour first."),
    LIGHT("light", "Light",
        "Aim light moves the light on any frontal view. Paint depth or protect detail with their own gestures. " +
            "Every change updates the combined stencil; Look compares it with the original."),
    EDGES("edges", "Edges",
        "Cut solid shapes or brush marks. Under Advanced, smoothing and gap closing tidy ragged edges."),
    CHECK("check", "Check",
        "Tap a dab to see its sheet with its cut risks; red marks islands that may need a bridge. " +
            "Paint progression and comparisons are under Look, in Diagnostics."),
    EXPORT("export", "Export",
        "Choose a format, then save or share. PNG and PDF are for printing and tracing; cutter formats go to a cutting machine."),
}

/**
 * Which tutorial steps have been seen, and which one is open. A step opens by itself the first time its screen
 * appears, and again whenever it is asked for. Remembered in [store], which may be unable to keep it; then the
 * steps simply show again next run.
 */
internal class Tutorial(private val store: KeyValueStore) {
    private var seen: Set<String> =
        store.get(KEY)?.split(',')?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()

    var showing: TutorialScreen? by mutableStateOf(null)
        private set

    /** Opens the step for [screen] if it has not been seen and nothing else is open. */
    fun visit(screen: TutorialScreen) {
        if (showing != null || screen.id in seen) return
        showing = screen
    }

    /** Opens the step for [screen] regardless of whether it was seen. */
    fun open(screen: TutorialScreen) { showing = screen }

    fun dismiss() {
        val shown = showing ?: return
        seen = seen + shown.id
        store.put(KEY, seen.joinToString(","))
        showing = null
    }

    private companion object { const val KEY = "tutorial.seen" }
}

/** The open tutorial step, if any, as a notice with a single dismissal: it takes its room and nothing else. */
@Composable
internal fun TutorialNotice(tutorial: Tutorial, modifier: Modifier = Modifier) {
    val step = tutorial.showing
    ConveyNotice(
        modifier.widthIn(max = 480.dp), state = if (step == null) ConveyState.Rest else ConveyState.Blocked,
        labels = ConveyLabels(blocked = step?.let { "${it.title}. ${it.text}" }),
        actionLabel = "Got it", onAction = tutorial::dismiss,
    )
}

/** The tutorial step that belongs to what is on screen, or null while nothing is. */
internal fun tutorialScreenFor(ready: Boolean, gallery: Boolean, hasWork: Boolean, exportOpen: Boolean, tool: StudioTool, panelOpen: Boolean = true): TutorialScreen? = when {
    !ready -> null
    gallery -> TutorialScreen.PROJECTS
    !hasWork -> TutorialScreen.START
    exportOpen -> TutorialScreen.EXPORT
    !panelOpen -> TutorialScreen.STUDIO
    else -> when (tool) {
        StudioTool.SUBJECT -> TutorialScreen.SUBJECT
        StudioTool.COLOUR -> TutorialScreen.COLOUR
        StudioTool.LIGHT -> TutorialScreen.LIGHT
        StudioTool.EDGES -> TutorialScreen.EDGES
        StudioTool.CHECK -> TutorialScreen.CHECK
    }
}
