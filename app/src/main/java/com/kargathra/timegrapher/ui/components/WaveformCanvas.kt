package com.kargathra.timegrapher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.kargathra.timegrapher.ui.theme.KargathraColors
import kotlin.math.abs

@Composable
fun WaveformCanvas(
    samples: FloatArray,
    modifier: Modifier = Modifier,
    waveColor: Color = KargathraColors.Gold,
    backgroundColor: Color = Color(0xFF050508)
) {
    // Remembered path object — reset and reused on every draw, never reallocated
    val path = remember { Path() }
    val stroke = remember { Stroke(width = 1.5f, cap = StrokeCap.Round) }

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
    ) {
        val w = size.width
        val h = size.height
        val midY = h / 2f

        drawLine(
            color = KargathraColors.Border,
            start = Offset(0f, midY),
            end = Offset(w, midY),
            strokeWidth = 1f
        )

        if (samples.isEmpty()) return@Canvas

        path.reset()
        val step = w / samples.size
        for (i in samples.indices) {
            val x = i * step
            val y = midY - samples[i].coerceIn(-1f, 1f) * (h * 0.45f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path = path, color = waveColor, style = stroke)
    }
}

@Composable
fun TimegrapherTrace(
    results: List<Pair<Double, Double>>,
    targetBph: Int,
    modifier: Modifier = Modifier
) {
    // Pre-compute colours and path effects once — never reallocated per frame
    val borderColor     = remember { KargathraColors.Border }
    val borderDim       = remember { KargathraColors.Border.copy(alpha = 0.5f) }
    val centreDash      = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 12f)) }
    val guideDash       = remember { PathEffect.dashPathEffect(floatArrayOf(3f, 8f)) }

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF050508))
    ) {
        val w = size.width
        val h = size.height
        val midY = h / 2f

        // Centre line
        drawLine(borderColor, Offset(0f, midY), Offset(w, midY), 1f, pathEffect = centreDash)

        // ±5 s/day guide lines
        val fiveSec = h * 0.20f
        drawLine(borderDim, Offset(0f, midY - fiveSec), Offset(w, midY - fiveSec), 0.5f, pathEffect = guideDash)
        drawLine(borderDim, Offset(0f, midY + fiveSec), Offset(w, midY + fiveSec), 0.5f, pathEffect = guideDash)

        if (results.isEmpty()) return@Canvas

        val maxRate = 30.0
        val dotSpacing = w / maxOf(results.size.toFloat(), 20f)
        val totalWidth = results.size * dotSpacing
        val startX = if (totalWidth < w) (w - totalWidth) / 2f else 0f

        results.forEachIndexed { idx, (_, rate) ->
            val x = startX + idx * dotSpacing
            val y = midY + (rate.coerceIn(-maxRate, maxRate) / maxRate * h * 0.45).toFloat()
            val dotColor = when {
                abs(rate) < 5.0  -> KargathraColors.Green
                abs(rate) < 15.0 -> KargathraColors.Amber
                else             -> KargathraColors.Red
            }
            drawCircle(color = dotColor, radius = 4f, center = Offset(x, y))
        }
    }
}
