package com.hereliesaz.stencilartist.app

import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density

/** A composable rendered off screen, read and pressed through its semantics. */
internal class Screen(content: @Composable () -> Unit) : AutoCloseable {
    private val scene = ImageComposeScene(600, 2400, Density(1f)) { StencilArtistTheme { StencilConveySystem { content() } } }
    private var clock = 0L

    init { frames() }

    /** Draws a few frames, so changes are recomposed and effects run. */
    fun frames(count: Int = 5) = repeat(count) {
        Snapshot.sendApplyNotifications()
        clock += 16_000_000L
        scene.render(clock)
    }

    /** Draws until [done], waiting in real time for work on other threads. */
    fun until(what: String, done: () -> Boolean) {
        val deadline = System.nanoTime() + 30_000_000_000L
        while (!done()) {
            check(System.nanoTime() < deadline) { "never happened: $what; on screen: ${texts()}" }
            Thread.sleep(10)
            frames(1)
        }
    }

    fun nodes(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return scene.semanticsOwners.flatMap { walk(it.unmergedRootSemanticsNode) }
    }

    private fun own(node: SemanticsNode): List<String> =
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

    fun texts(): List<String> = nodes().flatMap(::own)

    fun shows(part: String) = texts().any { part in it }

    /** Presses the control named [name], by its own name or that of something inside it. */
    fun press(name: String) {
        var node: SemanticsNode? = checkNotNull(nodes().firstOrNull { name in own(it) }) { "no $name among ${texts()}" }
        while (node != null && node.config.getOrNull(SemanticsActions.OnClick) == null) node = node.parent
        checkNotNull(node) { "$name can't be pressed" }.config[SemanticsActions.OnClick].action!!.invoke()
        frames()
    }

    /** Holds a finger on the control named [name] until [done]. */
    fun hold(name: String, drag: Float = 0f, done: () -> Boolean) {
        val at = checkNotNull(nodes().firstOrNull { name in own(it) }) { "no $name among ${texts()}" }.boundsInRoot.center
        scene.sendPointerEvent(PointerEventType.Press, at, type = PointerType.Touch)
        until("a hold on $name", done)
        val to = at.copy(x = at.x + drag)
        if (drag != 0f) {
            scene.sendPointerEvent(PointerEventType.Move, to, type = PointerType.Touch)
            frames()
        }
        scene.sendPointerEvent(PointerEventType.Release, to, type = PointerType.Touch)
        frames()
    }

    override fun close() = scene.close()
}
