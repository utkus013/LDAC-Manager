package com.ldacmanager.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.ldacmanager.android.data.LdacQuality
import kotlin.math.cos
import kotlin.math.sin

// Original five-column lettering. One five-bit mask per row, top to bottom.
private val letters = mapOf(
    'S' to listOf(15,16,16,14,1,1,30),
    'T' to listOf(31,4,4,4,4,4,4),
    'I' to listOf(31,4,4,4,4,4,31),
    'O' to listOf(14,17,17,17,17,17,14),
    'B' to listOf(30,17,17,30,17,17,30),
    'U' to listOf(17,17,17,17,17,17,14),
    'P' to listOf(30,17,17,30,16,16,16),
    'V' to listOf(17,17,17,17,17,10,4),
    'Y' to listOf(17,17,10,4,4,4,4),
    'L' to listOf(16,16,16,16,16,16,31),
    'D' to listOf(30,17,17,17,17,17,30),
    'A' to listOf(14,17,17,31,17,17,17),
    'C' to listOf(14,17,16,16,16,17,14),
    'M' to listOf(17,27,21,21,17,17,17),
    'N' to listOf(17,25,21,21,19,17,17),
    'G' to listOf(14,17,16,23,17,17,14),
    'E' to listOf(31,16,16,30,16,16,31),
    'R' to listOf(30,17,17,30,20,18,17)
)

@Composable
internal fun Wordmark(modifier: Modifier = Modifier) {
    DotHeading("LDAC Manager", listOf("LDAC", "MANAGER"), modifier)
}

@Composable
internal fun DotHeading(label: String, lines: List<String>, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onBackground
    val columns = lines.maxOf { it.length } * 6 - 1
    val rows = lines.size * 9 - 2
    Canvas(modifier.width((columns * 3.54f).dp).aspectRatio(columns.toFloat() / rows).semantics {
        heading()
        contentDescription = label
    }) {
        val step = size.width / columns
        lines.forEachIndexed { line, word ->
            word.forEachIndexed { index, letter ->
                letters.getValue(letter).forEachIndexed { y, mask ->
                    for (x in 0..4) if (mask and (16 shr x) != 0) {
                        drawCircle(ink, step * .41f, Offset(
                            (index * 6 + x + .5f) * step, (line * 9 + y + .5f) * step
                        ))
                    }
                }
            }
        }
    }
}

private fun DrawScope.rings(ink: Color, strong: Boolean) {
    for (ring in 0..1) {
        val count = if (ring == 0) 88 else 60
        val radius = if (ring == 0) 62f else 43f
        repeat(count) {
            val angle = (2 * Math.PI * it / count).toFloat()
            drawCircle(ink.copy(alpha = if (strong) .42f else .19f),
                if (strong) .78f else .54f,
                Offset(64 + cos(angle) * radius, 64 + sin(angle) * radius))
        }
    }
}

@Composable
internal fun DeviceDrawing(artwork: Artwork?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.onSurface
    Canvas(modifier.aspectRatio(1f)) {
        scale(size.width / 128f, pivot = Offset.Zero) {
            rings(ink, artwork == null)
            when (artwork) {
                Artwork.EARFUN_4I -> {
                    stem(ink, colors.surfaceContainer, colors.surfaceContainerHigh)
                    translate(128f, 18f) {
                        scale(-1f, 1f, Offset.Zero) {
                            stem(ink, colors.surfaceContainer, colors.surfaceContainerHigh)
                        }
                    }
                }
                Artwork.BUDS -> {
                    bud(ink, colors.surfaceContainer)
                    rotate(180f, Offset(64f, 64f)) { bud(ink, colors.surfaceContainer) }
                }
                Artwork.AUDIO -> {
                    val line = Stroke(2f, cap = StrokeCap.Round)
                    drawArc(ink, 180f, 180f, false, Offset(31f, 31f), Size(66f, 66f), style = line)
                    drawArc(ink, 185f, 170f, false, Offset(35f, 35f), Size(58f, 58f), style = line)
                    for (x in listOf(29f, 84f)) {
                        drawRoundRect(ink, Offset(x, 61f), Size(15f, 31f), CornerRadius(6f), style = line)
                        drawLine(ink, Offset(x + 7.5f, 70f), Offset(x + 7.5f, 83f), 1.2f)
                    }
                }
                null -> {
                    val mark = Path().apply {
                        moveTo(54f, 54f); lineTo(73f, 73f); lineTo(64f, 81f)
                        lineTo(64f, 47f); lineTo(73f, 55f); lineTo(54f, 74f)
                    }
                    drawPath(mark, ink, style = Stroke(3.3f, join = StrokeJoin.Miter))
                }
            }
        }
    }
}

// One EarFun shell, silicone tip, recessed face, microphone and flat stem.
private fun DrawScope.stem(ink: Color, base: Color, face: Color) {
    val line = Stroke(1.1f)
    val fine = ink.copy(alpha = .58f)
    val tip = Path().apply {
        moveTo(34f, 38f)
        cubicTo(11f, 39f, 21f, 69f, 38f, 58f)
        lineTo(42f, 54f); close()
    }
    drawPath(tip, base)
    drawPath(tip, ink, style = line)
    drawArc(fine, 95f, 160f, false, Offset(25f, 39f), Size(16f, 20f), style = Stroke(.8f))
    val shell = Path().apply {
        moveTo(32f, 37f)
        cubicTo(42f, 20f, 57f, 21f, 62f, 32f)
        cubicTo(68f, 44f, 56f, 56f, 47f, 59f)
        cubicTo(37f, 61f, 25f, 46f, 32f, 37f)
    }
    drawPath(shell, base)
    drawPath(shell, ink, style = line)
    drawArc(fine, 205f, 95f, false, Offset(35f, 28f), Size(25f, 27f), style = Stroke(.75f))
    val stem = Path().apply {
        moveTo(41f, 49f)
        cubicTo(35f, 30f, 61f, 30f, 55f, 49f)
        lineTo(55f, 82f)
        cubicTo(55f, 91f, 41f, 91f, 41f, 82f)
        close()
    }
    drawPath(stem, face)
    drawPath(stem, ink, style = line)
    drawLine(fine, Offset(43.2f, 49f), Offset(43.2f, 82f), .65f)
    drawLine(fine, Offset(42f, 84f), Offset(54f, 84f), .8f)
    drawCircle(fine, 1.1f, Offset(48f, 42f))
    drawLine(fine, Offset(47f, 80f), Offset(49f, 80f), 1f, StrokeCap.Round)
}

private fun DrawScope.bud(ink: Color, base: Color) {
    rotate(-35f, Offset(46f, 52f)) {
        drawRoundRect(ink, Offset(21f, 41f), Size(26f, 22f), CornerRadius(8f), style = Stroke(1.4f))
        drawCircle(base, 17f, Offset(49f, 52f))
        drawCircle(ink, 17f, Offset(49f, 52f), style = Stroke(1.5f))
        drawCircle(ink, 11f, Offset(49f, 52f), style = Stroke(1f))
        drawCircle(ink, 1.5f, Offset(49f, 45f))
    }
}

@Composable
internal fun Gear() {
    val ink = MaterialTheme.colorScheme.onBackground
    LineIcon(Symbol.GEAR, ink)
}

@Composable
internal fun QualitySymbol(quality: LdacQuality, ink: Color) {
    Canvas(Modifier.size(24.dp)) {
        scale(size.width / 24, pivot = Offset.Zero) {
            fun line(x: Int, y: Int, endX: Int, endY: Int, width: Float = 1.65f) =
                drawLine(ink, Offset(x.toFloat(), y.toFloat()), Offset(endX.toFloat(), endY.toFloat()),
                    width, StrokeCap.Round)
            when (quality) {
                LdacQuality.HIGH -> listOf(1,5,10,6,2).forEachIndexed { i, h ->
                    line(2 + 5*i, 12-h, 2 + 5*i, 12+h, 2f)
                }
                LdacQuality.BALANCED -> {
                    line(12, 2, 12, 21); line(8, 21, 16, 21); line(4, 5, 20, 5)
                    drawCircle(ink, 2f, Offset(12f, 5f))
                    for (x in listOf(5, 19)) {
                        line(x, 5, x-4, 14, 1.15f); line(x, 5, x+4, 14, 1.15f)
                        drawArc(ink, 0f, 180f, true, Offset(x-4.5f, 10.5f), Size(9f, 7f))
                    }
                }
                LdacQuality.CONNECTION -> {
                    line(12, 11, 12, 22)
                    drawCircle(ink, 2.3f, Offset(12f, 10f))
                    for (r in listOf(6f, 11f)) for (a in listOf(-38f,142f))
                        drawArc(ink, a, 76f, false, Offset(12-r, 10-r), Size(2*r, 2*r),
                            style = Stroke(1.6f, cap = StrokeCap.Round))
                }
                LdacQuality.ADAPTIVE -> {
                    line(7, 6, 7, 18, 2f); line(12, 9, 12, 15, 2f); line(17, 4, 17, 20, 2f)
                    for (x in listOf(2f,22f)) for (y in listOf(8f,12f,16f))
                        drawCircle(ink, 1.1f, Offset(x,y))
                }
            }
        }
    }
}
