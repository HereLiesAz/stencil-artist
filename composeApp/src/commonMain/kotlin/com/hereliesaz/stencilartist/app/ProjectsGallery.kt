package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.conveyance.ConveyWeight
import compose.conveyance.foundation.ConveyOutcome
import compose.conveyance.foundation.ConveyReversal
import compose.conveyance.foundation.ConveyReversalState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The projects screen: every saved version with its thumbnail, to open, rename or delete. It replaces the
 * studio while open. "Open image" is its one Hero; deleting leaves an "Undo delete" in place for a moment.
 */
@Composable
internal fun ProjectsGallery(
    library: ProjectLibrary,
    hasWork: Boolean,
    revision: Int,
    onOpenImage: () -> Unit,
    onSaveVersion: () -> Unit,
    onOpenVersion: (ProjectEntry) -> Unit,
    onBack: () -> Unit,
    onFailure: (String) -> Unit,
    onHelp: () -> Unit,
    /** Outlives this screen. */
    deletes: CoroutineScope,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var changes by remember { mutableIntStateOf(0) }
    var unreadable by remember { mutableStateOf(false) }
    val entries by produceState<List<ProjectEntry>?>(null, library, revision, changes) {
        value = try { library.entries().also { unreadable = false } } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Throwable) {
            unreadable = true
            onFailure("Couldn't read saved versions: ${describeFailure(error)}")
            emptyList()
        }
    }
    Column(Modifier.fillMaxSize().background(scheme.background).padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.l)) {
        // Three short rows rather than one long one: Back and Help on the first, the title, then the Hero and Save,
        // so nothing runs off a narrow screen and the Hero is always reachable.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            if (hasWork) SecondaryAction(onClick = onBack, modifier = Modifier.touchTarget()) { Text("Back to studio") }
            Spacer(Modifier.weight(1f))
            TextAction(onClick = onHelp, modifier = Modifier.touchTarget()) { Text("Help") }
        }
        Text("Projects", style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            ConveyAction(
                onClick = onOpenImage, weight = ConveyWeight.Hero,
                purpose = "Open an image to start a new stencil",
                produces = ConveyOutcome.StateChange("a new image is loaded in the studio"),
            ) { Text("Open image") }
            if (hasWork) SecondaryAction(onClick = onSaveVersion, modifier = Modifier.touchTarget()) { Text("Save this version") }
        }
        val list = entries
        when {
            list == null -> Hint("Loading…")
            // Not the same as having none: saying so would tell the person their work is gone.
            unreadable -> Hint("The list of saved versions is unreadable. Nothing has been deleted.")
            list.isEmpty() -> Hint("No saved versions yet. Save one from the studio and it appears here.")
            else -> LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                items(list.size, key = { list[it].id }) { i ->
                    val entry = list[i]
                    key(entry.id) {
                        VersionRow(library, entry,
                            onOpen = { onOpenVersion(entry) },
                            onRename = { name ->
                                scope.launch {
                                    try { library.rename(entry.id, name) }
                                    catch (cancelled: CancellationException) { throw cancelled }
                                    catch (error: Throwable) { onFailure("Couldn't rename ${entry.name}: ${describeFailure(error)}") }
                                    changes++
                                }
                            },
                            onDelete = {
                                // On the app's scope: leaving the gallery must not cancel a delete already under way.
                                deletes.launch {
                                    try { library.delete(entry.id) }
                                    catch (cancelled: CancellationException) { throw cancelled }
                                    catch (error: Throwable) { onFailure("Couldn't delete ${entry.name}: ${describeFailure(error)}") }
                                    changes++
                                }
                            })
                    }
                }
            }
        }
    }
    // After the Hero, so it is disposed first and the Hero is still registered when it audits on the way out.
    HeroAudit("Projects")
}

@Composable
private fun VersionRow(
    library: ProjectLibrary,
    entry: ProjectEntry,
    onOpen: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val thumbnail by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, entry.id) {
        value = library.thumbnail(entry.id)?.let { argbToImageBitmap(it.pixels, it.width, it.height) }
    }
    var renaming by remember { mutableStateOf(false) }
    // Deleting is undoable for a moment: the row becomes "Undo delete", and the version is removed for good
    // when that window passes or the screen is left.
    val reversal = remember { ConveyReversalState(listOf(entry)) }
    val delete by rememberUpdatedState(onDelete)
    LaunchedEffect(reversal.items) { if (reversal.items.isEmpty()) delete() }
    DisposableEffect(Unit) { onDispose { if (reversal.pending != null) { reversal.commit(); delete() } } }
    ConveyReversal(
        item = entry, state = reversal, residueHeight = 56.dp,
        modifier = Modifier.fillMaxWidth(),
        residueContent = {
            Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.CenterStart) {
                SecondaryAction(onClick = { reversal.restore() }, modifier = Modifier.touchTarget()) { Text("Undo delete") }
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(scheme.surface).padding(Space.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            Box(Modifier.size(72.dp).clip(MaterialTheme.shapes.small).checkerboard(), contentAlignment = Alignment.Center) {
                thumbnail?.let { Image(it, contentDescription = "${entry.name} thumbnail", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (renaming) {
                    var text by remember { mutableStateOf(entry.name) }
                    BasicTextField(
                        value = text, onValueChange = { text = it }, singleLine = true,
                        textStyle = TextStyle(color = scheme.onSurface, fontSize = 14.sp),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier.fieldBox("Version name"),
                        decorationBox = { inner -> Box(Modifier.padding(horizontal = Space.m), contentAlignment = Alignment.CenterStart) { inner() } },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        SecondaryAction(onClick = { renaming = false }, modifier = Modifier.touchTarget()) { Text("Cancel") }
                        SecondaryAction(onClick = { onRename(text); renaming = false }, enabled = text.isNotBlank(),
                            modifier = Modifier.touchTarget()) { Text("Save name") }
                    }
                } else {
                    Text(entry.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        SecondaryAction(onClick = onOpen, modifier = Modifier.touchTarget()
                            .semantics { contentDescription = "Open ${entry.name}" }) { Text("Open") }
                        SecondaryAction(onClick = { renaming = true }, modifier = Modifier.touchTarget()
                            .semantics { contentDescription = "Rename ${entry.name}" }) { Text("Rename") }
                        SecondaryAction(onClick = { reversal.destroy(entry) }, modifier = Modifier.touchTarget()
                            .semantics { contentDescription = "Delete ${entry.name}" }) { Text("Delete") }
                    }
                }
            }
        }
    }
}

/** What a saved version's thumbnail shows: the finished stencil if there is one, else the image. */
internal fun thumbnailOf(state: StencilState): com.hereliesaz.stencilartist.core.RgbaImage? {
    val stencil = state.separation
    if (stencil != null) return com.hereliesaz.stencilartist.core.RgbaImage(stencil.width, stencil.height, stencil.render())
    return state.source
}
