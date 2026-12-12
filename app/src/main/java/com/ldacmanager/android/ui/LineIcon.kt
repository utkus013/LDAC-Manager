package com.ldacmanager.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

internal enum class Symbol {
    BACK, NEXT, GEAR, PALETTE, DYNAMIC, BLACK, HAPTIC, REFRESH, LOGS, INFO, PRIVACY, COPY, DELETE
}

// Icons are decorative. Their parent control supplies the accessible name.
@Composable
internal fun LineIcon(symbol: Symbol, ink: Color = MaterialTheme.colorScheme.onSurface) {
    Canvas(Modifier.size(if (symbol == Symbol.NEXT) 19.dp else 24.dp)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val c = Offset(12f, 12f)
            fun path(block: Path.() -> Unit) = drawPath(Path().apply(block), ink, style = stroke)
            fun line(x: Int, y: Int, a: Int, b: Int) = drawLine(ink,
                Offset(x.toFloat(), y.toFloat()), Offset(a.toFloat(), b.toFloat()), 1.65f, StrokeCap.Round)
            fun polar(i: Int, count: Int, r: Float): Offset {
                val a = (i * 2 * Math.PI / count).toFloat()
                return c + Offset(r * cos(a), r * sin(a))
            }
            when (symbol) {
                Symbol.BACK -> {
                    line(3,12,21,12)
                    path { moveTo(11f,4f); lineTo(3f,12f); lineTo(11f,20f) }
                }
                Symbol.NEXT -> path { moveTo(9f,5f); lineTo(16f,12f); lineTo(9f,19f) }
                Symbol.GEAR -> {
                    path {
                        repeat(32) { i ->
                            val p = polar(i, 32, if (i % 4 in 1..2) 10.8f else 8.4f)
                            if (i == 0) moveTo(p.x,p.y) else lineTo(p.x,p.y)
                        }
                        close()
                    }
                    drawCircle(ink, 3.5f, c, style = stroke)
                }
                Symbol.PALETTE -> {
                    path {
                        moveTo(12f,22f)
                        cubicTo(-1f,22f,-2f,2f,12f,2f)
                        cubicTo(24f,2f,25f,16f,17f,15f)
                        cubicTo(10f,14f,18f,22f,12f,22f)
                    }
                    for (i in 4..7) drawCircle(ink, 1.35f, polar(i,8,5.9f))
                }
                Symbol.DYNAMIC -> {
                    drawCircle(ink, 2.6f, c, style = stroke)
                    repeat(8) {
                        drawCircle(ink, 1.4f, polar(it,8,10f))
                        drawCircle(ink, .8f, polar(it,8,6.7f))
                    }
                }
                Symbol.BLACK -> {
                    drawCircle(ink, 10f, c, style = stroke)
                    line(12,2,12,22)
                    for (x in 5..10 step 2) for (y in 5..19 step 2)
                        if ((x-12)*(x-12)+(y-12)*(y-12) < 69)
                            drawCircle(ink, .62f, Offset(x.toFloat(),y.toFloat()))
                }
                Symbol.HAPTIC -> {
                    drawRoundRect(ink,Offset(8f,4f),Size(8f,16f),CornerRadius(1.2f),style = stroke)
                    for (x in listOf(5,19)) line(x,8,x,16)
                    for (x in listOf(2,22)) line(x,10,x,14)
                }
                Symbol.REFRESH -> {
                    for (a in listOf(15f,195f))
                        drawArc(ink,a,140f,false,Offset(3f,3f),Size(18f,18f),style = stroke)
                    path {
                        moveTo(15f,8f); lineTo(20f,8f); lineTo(20f,3f)
                        moveTo(9f,16f); lineTo(4f,16f); lineTo(4f,21f)
                    }
                }
                Symbol.LOGS -> {
                    path {
                        moveTo(5f,2f); lineTo(14f,2f); lineTo(20f,8f); lineTo(20f,22f)
                        lineTo(5f,22f); close()
                        moveTo(14f,2f); lineTo(14f,8f); lineTo(20f,8f)
                    }
                    line(8,12,16,12); line(8,15,16,15); line(8,18,12,18)
                }
                Symbol.INFO -> {
                    drawCircle(ink,10f,c,style = stroke)
                    drawCircle(ink,1.2f,Offset(12f,7f)); line(12,11,12,17)
                }
                Symbol.PRIVACY -> path {
                    moveTo(12f,2f); lineTo(21f,6f); cubicTo(21f,15f,19f,18f,12f,22f)
                    cubicTo(5f,18f,3f,15f,3f,6f); close()
                    moveTo(8f,12f); lineTo(11f,15f); lineTo(16f,9f)
                }
                Symbol.COPY -> {
                    drawRoundRect(ink,Offset(8f,7f),Size(12f,15f),CornerRadius(2f),style = stroke)
                    path { moveTo(4f,17f); lineTo(4f,2f); lineTo(16f,2f) }
                }
                Symbol.DELETE -> {
                    line(3,5,21,5); line(9,2,15,2); line(10,9,10,17); line(14,9,14,17)
                    path { moveTo(5f,5f); lineTo(6f,21f); lineTo(18f,21f); lineTo(19f,5f) }
                }
            }
        }
    }
}
