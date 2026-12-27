package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hereliesaz.stencilartist.core.export.PrintPdf
import com.hereliesaz.stencilartist.core.export.PrintPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * The stencil at print size with its cuts into pages (thin lines) and, when mounted, poster boards (thick lines).
 * Drawn from the same plan the PDF is written from.
 */
@Composable
internal fun SplitPreview(state: StencilState, settings: PrintSettings, widthMm: Double) {
    val stencil = state.separation ?: return
    val options = settings.options(widthMm).getOrNull() ?: return
    val art = remember(stencil) { argbToImageBitmap(stencil.render(), stencil.width, stencil.height) }
    val plan by produceState<PrintPlan?>(null, stencil, options) {
        value = withContext(Dispatchers.Default) { runCatching { PrintPdf.plan(stencil, options) }.getOrNull() }
    }
    val made = plan ?: return
    val heightMm = widthMm * stencil.height / stencil.width
    val boards = made.boards
    val pageW = PrintPdf.printableWidthMm(settings.page)
    val pageH = PrintPdf.printableHeightMm(settings.page)
    // Everything the pages and boards cover, which is never smaller than the piece.
    val totalW = maxOf(widthMm, made.grid.tiles.maxOf { it.clip.x0 + pageW }, boards?.let { it.cols * it.cutWidthMm } ?: 0.0)
    val totalH = maxOf(heightMm, made.grid.tiles.maxOf { it.clip.y0 + pageH }, boards?.let { it.rows * it.cutHeightMm } ?: 0.0)
    val pages = "${made.grid.cols} by ${made.grid.rows} pages"
    val says = if (boards == null) "Split into $pages per sheet" else "Split into ${boards.cols} by ${boards.rows} poster boards and $pages per sheet"
    val pageInk = MaterialTheme.colorScheme.onSurfaceVariant
    val boardInk = MaterialTheme.colorScheme.onSurface
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(
            // Height first, so a tall piece is made narrower and never outgrows the panel.
            Modifier.heightIn(max = 240.dp).aspectRatio((totalW / totalH).toFloat(), matchHeightConstraintsFirst = true)
                .semantics { contentDescription = says },
        ) {
            val scale = minOf(size.width / totalW, size.height / totalH).toFloat()
            drawImage(art, dstOffset = IntOffset.Zero,
                dstSize = IntSize((widthMm * scale).roundToInt(), (heightMm * scale).roundToInt()))
            for (tile in made.grid.tiles) drawRect(
                pageInk, Offset(tile.clip.x0.toFloat() * scale, tile.clip.y0.toFloat() * scale),
                Size(pageW.toFloat() * scale, pageH.toFloat() * scale), style = Stroke(1.dp.toPx()),
            )
            boards?.cells?.forEach { cell ->
                drawRect(
                    boardInk, Offset(cell.cut.x0.toFloat() * scale, cell.cut.y0.toFloat() * scale),
                    Size(boards.cutWidthMm.toFloat() * scale, boards.cutHeightMm.toFloat() * scale), style = Stroke(3.dp.toPx()),
                )
            }
        }
    }
    Hint(says + ".")
}
