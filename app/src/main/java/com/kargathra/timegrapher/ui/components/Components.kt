package com.kargathra.timegrapher.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kargathra.timegrapher.ui.theme.KargathraColors
import com.kargathra.timegrapher.ui.theme.MonoFamily
import kotlin.math.abs

// ── Metric card ───────────────────────────────────────────────────────────────

@Composable
fun MetricCard(
    label: String,
    value: String,
    unit: String,
    valueColor: Color = KargathraColors.Gold,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(KargathraColors.Surface)
            .border(1.dp, KargathraColors.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            fontFamily = MonoFamily,
            fontSize = 9.sp,
            letterSpacing = 1.5.sp,
            color = KargathraColors.TextSecondary,
            fontWeight = FontWeight.Normal
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            fontFamily = MonoFamily,
            fontSize = 28.sp,
            fontWeight = FontWeight.Light,
            color = valueColor,
            maxLines = 1
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = unit,
            fontFamily = MonoFamily,
            fontSize = 10.sp,
            color = KargathraColors.TextMuted
        )
    }
}

// ── Daily rate display with colour coding ──────────────────────────────────────

fun rateColor(rate: Double): Color = when {
    abs(rate) < 5  -> KargathraColors.Green
    abs(rate) < 15 -> KargathraColors.Amber
    else           -> KargathraColors.Red
}

fun rateLabel(rate: Double): String {
    val sign = if (rate >= 0) "+" else ""
    return "$sign${"%.1f".format(rate)}"
}

// ── BPH selector button grid ───────────────────────────────────────────────────

@Composable
fun BphSelector(
    selectedBph: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = listOf(18000, 21600, 25200, 28800, 36000, 0) // 0 = AUTO

    Column(modifier = modifier) {
        Text(
            text = "TARGET BEAT RATE",
            fontFamily = MonoFamily,
            fontSize = 9.sp,
            letterSpacing = 1.5.sp,
            color = KargathraColors.TextSecondary,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        // 3×2 grid
        for (row in 0..1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (col in 0..2) {
                    val idx = row * 3 + col
                    val bph = options[idx]
                    val isSelected = bph == selectedBph
                    val label = if (bph == 0) "AUTO" else bph.toString()

                    val bgColor by animateColorAsState(
                        if (isSelected) KargathraColors.GoldSurface else KargathraColors.Surface,
                        label = "bph_bg"
                    )
                    val borderColor by animateColorAsState(
                        if (isSelected) KargathraColors.Gold else KargathraColors.Border,
                        label = "bph_border"
                    )
                    val textColor by animateColorAsState(
                        if (isSelected) KargathraColors.Gold else KargathraColors.TextSecondary,
                        label = "bph_text"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(bgColor)
                            .border(1.dp, borderColor, RoundedCornerShape(6.dp))
                            .clickable { onSelect(bph) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontFamily = MonoFamily,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                            color = textColor,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            if (row == 0) Spacer(Modifier.height(6.dp))
        }
    }
}

// ── Confidence indicator bar ───────────────────────────────────────────────────

@Composable
fun ConfidenceBar(
    confidence: Double,
    modifier: Modifier = Modifier
) {
    val pct = (confidence * 100).coerceIn(0.0, 100.0).toFloat()
    val barColor = when {
        pct > 50 -> KargathraColors.Green
        pct > 25 -> KargathraColors.Amber
        else     -> KargathraColors.Red
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "Signal Confidence",
                fontFamily = MonoFamily,
                fontSize = 10.sp,
                color = KargathraColors.TextSecondary
            )
            Text(
                "${pct.toInt()}%",
                fontFamily = MonoFamily,
                fontSize = 10.sp,
                color = barColor
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(KargathraColors.Border)
        ) {
            val animPct by animateFloatAsState(
                targetValue = pct / 100f,
                animationSpec = tween(500),
                label = "conf_anim"
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(animPct)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor)
            )
        }
    }
}

// ── Start/Stop button ─────────────────────────────────────────────────────────

@Composable
fun MeasureButton(
    isRunning: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        if (isRunning) Color(0xFF1A0A0A) else Color(0xFF0A1A0A),
        label = "btn_bg"
    )
    val borderColor by animateColorAsState(
        if (isRunning) KargathraColors.Red else KargathraColors.Green,
        label = "btn_border"
    )
    val textColor by animateColorAsState(
        if (isRunning) KargathraColors.Red else KargathraColors.Green,
        label = "btn_text"
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.5.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (isRunning) "■  STOP" else "▶  START",
            fontFamily = MonoFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 2.sp,
            color = textColor
        )
    }
}
