package com.hereliesaz.stencilartist.app

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/**
 * Every screen that has a tutorial step: the two outside the studio, the studio's five tools, and the
 * export sheet. Each step is one short dialog. [id] is what is remembered once it has been shown.
 */
internal enum class TutorialScreen(val id: String, val title: String, val text: String) {
    START("start", "Start",
        "Open an image and the studio turns it into spray-paint stencils, one sheet per colour. " +
            "Saved projects holds earlier versions."),
    PROJECTS("projects", "Projects",
        "Save this version keeps a copy you can return to. Tap a saved version to open it; rename or delete it from its row."),
    SUBJECT("subject", "Subject",
        "Cut out subject separates your subject from the backdrop. Erase and Restore brush over the picture to fix the edge; " +
            "the area brushes take a whole connected region at once."),
    COLOUR("colour", "Colour",
        "Choose how many sheets to cut and how the colours are split. Tap a swatch in the top bar to change that layer's paint."),
    LIGHT("light", "Light",
        "Reshape the picture's light before it is split into sheets. Drag on the picture to move the light; " +
            "3D relief adds shading from depth."),
    EDGES("edges", "Edges",
        "Depth can sharpen where one shape ends and the next begins. Paint height on the depth map to correct what it got wrong."),
    CHECK("check", "Check",
        "Pick a sheet, then Cut risks colours it from green to red by how securely each loose island is held. " +
            "Red islands need a bridge or may fall out when cut."),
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

/** The open tutorial step, if any, as a dialog with a single dismissal. */
@Composable
internal fun TutorialDialog(tutorial: Tutorial) {
    val step = tutorial.showing ?: return
    AlertDialog(
        onDismissRequest = tutorial::dismiss,
        title = { Text(step.title) },
        text = { Text(step.text, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = tutorial::dismiss, modifier = Modifier.touchTarget()) { Text("Got it") } },
    )
}

/** The tutorial step that belongs to what is on screen, or null while nothing is. */
internal fun tutorialScreenFor(ready: Boolean, gallery: Boolean, hasWork: Boolean, exportOpen: Boolean, tool: StudioTool): TutorialScreen? = when {
    !ready -> null
    gallery -> TutorialScreen.PROJECTS
    !hasWork -> TutorialScreen.START
    exportOpen -> TutorialScreen.EXPORT
    else -> when (tool) {
        StudioTool.SUBJECT -> TutorialScreen.SUBJECT
        StudioTool.COLOUR -> TutorialScreen.COLOUR
        StudioTool.LIGHT -> TutorialScreen.LIGHT
        StudioTool.EDGES -> TutorialScreen.EDGES
        StudioTool.CHECK -> TutorialScreen.CHECK
    }
}
