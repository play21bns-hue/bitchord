package com.music.bitchord.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.chords.ChordFingering
import com.music.bitchord.sharedui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * A chord drawn the way a chord book draws it: six strings down, five
 * frets across, dots where the fingers go, the finger number inside
 * each dot, × over a muted string and ○ over an open one. A barre is
 * one long bar across the strings it holds; a shape up the neck says
 * which fret it starts at, on the left.
 */
@Composable
internal fun ChordDiagramView(
    fingering: ChordFingering,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val dotColor = MaterialTheme.colorScheme.primary
    val lineColor = Color.White.copy(alpha = 0.65f)
    val labelStyle = TextStyle(
        color = Color.White.copy(alpha = 0.85f),
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
    val fingerStyle = TextStyle(
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
    Canvas(modifier = modifier.size(width = 168.dp, height = 216.dp)) {
        val w = size.width
        val h = size.height
        val topPad = 28f
        val bottomPad = 8f
        val sidePad = 20f
        val gridTop = topPad
        val gridBottom = h - bottomPad
        val fretHeight = (gridBottom - gridTop) / 5f
        val stringGap = (w - sidePad * 2f) / 5f
        fun stringX(i: Int) = sidePad + i * stringGap
        fun fretY(fret: Int) = gridTop + (fret - fingering.baseFret) * fretHeight

        // The nut: a thick line when the shape starts at the first fret.
        val nutWidth = if (fingering.baseFret == 1) 5f else 2f
        drawLine(
            color = lineColor,
            start = Offset(stringX(0), gridTop),
            end = Offset(stringX(5), gridTop),
            strokeWidth = nutWidth,
        )
        // Frets and strings.
        for (fret in 1..5) {
            val y = gridTop + fret * fretHeight
            drawLine(
                color = lineColor,
                start = Offset(stringX(0), y),
                end = Offset(stringX(5), y),
                strokeWidth = 1.5f,
            )
        }
        for (s in 0..5) {
            drawLine(
                color = lineColor,
                start = Offset(stringX(s), gridTop),
                end = Offset(stringX(s), gridBottom),
                strokeWidth = 1.5f,
            )
        }
        // Which fret the diagram starts at, when it is not the first.
        if (fingering.baseFret > 1) {
            val label = measurer.measure("${fingering.baseFret}", labelStyle)
            drawText(
                textLayoutResult = label,
                topLeft = Offset(0f, fretY(fingering.baseFret) + fretHeight / 2f - label.size.height / 2f),
            )
        }
        // × over a muted string, ○ over an open one.
        fingering.frets.forEachIndexed { string, fret ->
            val mark = when (fret) {
                -1 -> "×"
                0 -> "○"
                else -> null
            } ?: return@forEachIndexed
            val label = measurer.measure(mark, labelStyle)
            drawText(
                textLayoutResult = label,
                topLeft = Offset(
                    stringX(string) - label.size.width / 2f,
                    gridTop - label.size.height - 4f,
                ),
            )
        }
        // The barre first, so the dots sit on top of it.
        val barre = fingering.barreFret
        if (barre != null) {
            val barred = fingering.frets.indices.filter { fingering.frets[it] == barre }
            if (barred.isNotEmpty()) {
                val y = fretY(barre) + fretHeight / 2f
                val radius = fretHeight * 0.32f
                drawRoundRect(
                    color = dotColor,
                    topLeft = Offset(stringX(barred.first()) - radius, y - radius),
                    size = Size(stringX(barred.last()) - stringX(barred.first()) + radius * 2f, radius * 2f),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }
        }
        // One dot per fretted string, with its finger number inside.
        fingering.frets.forEachIndexed { string, fret ->
            if (fret <= 0) return@forEachIndexed
            if (barre != null && fret == barre) return@forEachIndexed
            val center = Offset(stringX(string), fretY(fret) + fretHeight / 2f)
            val radius = fretHeight * 0.32f
            drawCircle(color = dotColor, radius = radius, center = center)
            val finger = fingering.fingers[string]
            if (finger > 0) {
                val label = measurer.measure("$finger", fingerStyle)
                drawText(
                    textLayoutResult = label,
                    topLeft = Offset(
                        center.x - label.size.width / 2f,
                        center.y - label.size.height / 2f,
                    ),
                )
            }
        }
        // The barre's own finger number: the index, on the low string.
        if (barre != null) {
            val barred = fingering.frets.indices.filter { fingering.frets[it] == barre }
            if (barred.isNotEmpty()) {
                val y = fretY(barre) + fretHeight / 2f
                val label = measurer.measure("1", fingerStyle)
                drawText(
                    textLayoutResult = label,
                    topLeft = Offset(
                        stringX(barred.first()) - label.size.width / 2f,
                        y - label.size.height / 2f,
                    ),
                )
            }
        }
    }
}

/**
 * The diagram over the sheet: the chord's name, its shape, and a way
 * back. A chord the table does not know says so instead of drawing a
 * shape that would teach the wrong fingers.
 */
@Composable
internal fun ChordDiagramOverlay(
    chordName: String,
    fingering: ChordFingering?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .playerMenuSurface(RoundedCornerShape(16.dp), hazeState = null)
                .border(0.5.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                .padding(horizontal = 28.dp, vertical = 20.dp),
        ) {
            Text(
                text = chordName,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            if (fingering != null) {
                ChordDiagramView(fingering = fingering)
            } else {
                Text(
                    text = stringResource(Res.string.chords_diagram_missing, chordName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.chords_close))
            }
        }
    }
}
