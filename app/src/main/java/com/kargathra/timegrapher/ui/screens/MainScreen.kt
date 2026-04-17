package com.kargathra.timegrapher.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kargathra.timegrapher.audio.TimegrapherEngine
import com.kargathra.timegrapher.data.TimegrapherViewModel
import com.kargathra.timegrapher.ui.components.BphSelector
import com.kargathra.timegrapher.ui.components.ConfidenceBar
import com.kargathra.timegrapher.ui.components.MeasureButton
import com.kargathra.timegrapher.ui.components.MetricCard
import com.kargathra.timegrapher.ui.components.TimegrapherTrace
import com.kargathra.timegrapher.ui.components.WaveformCanvas
import com.kargathra.timegrapher.ui.components.rateColor
import com.kargathra.timegrapher.ui.components.rateLabel
import com.kargathra.timegrapher.ui.theme.KargathraColors
import com.kargathra.timegrapher.ui.theme.MonoFamily
import com.kargathra.timegrapher.ui.theme.SerifFamily

@Composable
fun MainScreen(viewModel: TimegrapherViewModel) {
    val showDebug by viewModel.showDebug.collectAsState()
    Column(modifier = Modifier.fillMaxSize().background(KargathraColors.Background)) {
        Row(modifier = Modifier.fillMaxWidth().background(KargathraColors.Surface).height(44.dp)) {
            TabButton("MEASURE", !showDebug, Modifier.weight(1f)) { if (showDebug) viewModel.toggleDebug() }
            TabButton("DEBUG",    showDebug,  Modifier.weight(1f)) { if (!showDebug) viewModel.toggleDebug() }
        }
        if (showDebug) DebugScreen(viewModel) else MeasureScreen(viewModel)
    }
}

@Composable
private fun TabButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val gold = KargathraColors.Gold
    Box(
        modifier = modifier.fillMaxHeight().clickable(onClick = onClick)
            .background(if (selected) KargathraColors.Background else KargathraColors.Surface)
            .then(if (selected) Modifier.drawBehind {
                drawLine(gold, Offset(0f, size.height - 2f), Offset(size.width, size.height - 2f), 2f)
            } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontFamily = MonoFamily, fontSize = 10.sp, letterSpacing = 2.sp,
            color = if (selected) gold else KargathraColors.TextSecondary,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal)
    }
}

@Composable
private fun MeasureScreen(viewModel: TimegrapherViewModel) {
    val engineState by viewModel.engineState.collectAsState()
    val waveform    by viewModel.waveform.collectAsState()
    val result      by viewModel.result.collectAsState()
    val gain        by viewModel.gain.collectAsState()
    val debug       by viewModel.debug.collectAsState()
    val forcedBph   by viewModel.forcedBph.collectAsState()

    val isRunning = engineState == TimegrapherEngine.EngineState.MEASURING ||
                    engineState == TimegrapherEngine.EngineState.CALIBRATING ||
                    engineState == TimegrapherEngine.EngineState.PLACING

    val tracePoints by viewModel.tracePoints.collectAsState()

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header()
        StatusBar(engineState, result.tickCount)

        // Start/Stop + confidence
        Row(
            modifier = Modifier.fillMaxWidth().background(KargathraColors.Surface)
                .borderBottom().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            MeasureButton(
                isRunning = isRunning,
                onClick = { if (isRunning) viewModel.stopMeasurement() else viewModel.startMeasurement() },
                modifier = Modifier.wrapContentWidth()
            )
            Column(modifier = Modifier.weight(1f)) {
                ConfidenceBar(result.confidence)
                if (engineState == TimegrapherEngine.EngineState.CALIBRATING) {
                    Spacer(Modifier.height(5.dp))
                    Text("Keep still — measuring ambient noise (5 seconds)",
                        fontFamily = MonoFamily, fontSize = 9.sp, color = KargathraColors.Blue)
                }
                if (engineState == TimegrapherEngine.EngineState.PLACING) {
                    Spacer(Modifier.height(5.dp))
                    Text("▶  Place watch crown on mic port now",
                        fontFamily = MonoFamily, fontSize = 9.sp,
                        color = KargathraColors.Amber, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                }
            }
        }

        // Gain slider
        GainSlider(gain = gain, onGainChange = { viewModel.setGain(it) })

        // Waveform
        SectionLabel("AUDIO WAVEFORM  •  ${debug.ticksDetected} ticks")
        WaveformCanvas(samples = waveform,
            modifier = Modifier.fillMaxWidth().height(90.dp).padding(horizontal = 16.dp))
        Spacer(Modifier.height(12.dp))

        // Trace
        SectionLabel("TIMEGRAPHER TRACE")
        TimegrapherTrace(results = tracePoints, targetBph = forcedBph,
            modifier = Modifier.fillMaxWidth().height(150.dp).padding(horizontal = 16.dp))
        Spacer(Modifier.height(12.dp))

        // Metrics
        MetricsGrid(result)

        // BPH force selector
        Box(Modifier.fillMaxWidth().height(1.dp).background(KargathraColors.Border))
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text("LOCK BEAT RATE  (prevents harmonic detection errors)",
                fontFamily = MonoFamily, fontSize = 9.sp, letterSpacing = 1.sp,
                color = KargathraColors.TextSecondary, modifier = Modifier.padding(bottom = 8.dp))
            BphSelector(selectedBph = forcedBph, onSelect = { viewModel.setForcedBph(it) },
                modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun GainSlider(gain: Int, onGainChange: (Int) -> Unit) {
    val border = KargathraColors.Border
    Column(
        modifier = Modifier.fillMaxWidth().background(KargathraColors.Surface)
            .drawBehind { drawLine(border, Offset(0f, size.height), Offset(size.width, size.height), 1f) }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("INPUT GAIN", fontFamily = MonoFamily, fontSize = 9.sp,
                letterSpacing = 2.sp, color = KargathraColors.TextSecondary)
            Text("×$gain", fontFamily = MonoFamily, fontSize = 16.sp, fontWeight = FontWeight.Light,
                color = when { gain >= 100 -> KargathraColors.Red; gain >= 30 -> KargathraColors.Amber; else -> KargathraColors.Gold })
        }
        Spacer(Modifier.height(4.dp))
        Slider(
            value = gain.toFloat(),
            onValueChange = { onGainChange(it.toInt()) },
            valueRange = TimegrapherEngine.MIN_GAIN.toFloat()..TimegrapherEngine.MAX_GAIN.toFloat(),
            steps = TimegrapherEngine.MAX_GAIN - TimegrapherEngine.MIN_GAIN - 1,
            colors = SliderDefaults.colors(
                thumbColor = KargathraColors.Gold,
                activeTrackColor = KargathraColors.Gold,
                inactiveTrackColor = KargathraColors.Border),
            modifier = Modifier.fillMaxWidth()
        )
        Text("Note: high gain amplifies noise too — tune threshold in Debug tab if needed",
            fontFamily = MonoFamily, fontSize = 9.sp, color = KargathraColors.TextMuted)
    }
}

@Composable
private fun Header() {
    val border = KargathraColors.Border
    Row(
        modifier = Modifier.fillMaxWidth().background(KargathraColors.Surface)
            .drawBehind { drawLine(border, Offset(0f, size.height), Offset(size.width, size.height), 1f) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text("KARGATHRA & CO", fontFamily = SerifFamily, fontWeight = FontWeight.Light,
                fontSize = 22.sp, letterSpacing = 3.sp, color = KargathraColors.Gold)
            Text("Precision Timing Analysis", fontFamily = MonoFamily, fontSize = 11.sp,
                letterSpacing = 1.sp, color = KargathraColors.TextSecondary)
        }
        KLogo()
    }
}

@Composable
private fun KLogo() {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(id = com.kargathra.timegrapher.R.drawable.logo_kargathra),
        contentDescription = "KARGATHRA & Co",
        modifier = Modifier.size(44.dp)
    )
}

@Composable
private fun StatusBar(state: TimegrapherEngine.EngineState, tickCount: Int) {
    val (dotColor, text) = when (state) {
        TimegrapherEngine.EngineState.IDLE        -> KargathraColors.TextMuted to "Ready — tap Start"
        TimegrapherEngine.EngineState.CALIBRATING -> KargathraColors.Blue     to "Step 1 of 3 — Measuring silence… keep still"
        TimegrapherEngine.EngineState.PLACING     -> KargathraColors.Amber    to "Step 2 of 3 — Place watch crown on mic now"
        TimegrapherEngine.EngineState.MEASURING   -> KargathraColors.Green    to "Measuring  •  $tickCount ticks detected"
        TimegrapherEngine.EngineState.ERROR       -> KargathraColors.Red      to "Error — check Debug tab"
    }
    val inf = rememberInfiniteTransition(label = "dot")
    val alpha by inf.animateFloat(1f,
        if (state == TimegrapherEngine.EngineState.MEASURING ||
            state == TimegrapherEngine.EngineState.PLACING) 0.3f else 1f,
        infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "dot_a")
    val border = KargathraColors.Border
    Row(
        modifier = Modifier.fillMaxWidth().background(KargathraColors.Background)
            .drawBehind { drawLine(border, Offset(0f, size.height), Offset(size.width, size.height), 1f) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(dotColor.copy(alpha = alpha)))
        Text(text, fontFamily = MonoFamily, fontSize = 12.sp, color = KargathraColors.TextSecondary)
    }
}

@Composable
private fun MetricsGrid(result: TimegrapherEngine.MeasurementResult) {
    val has = result.tickCount >= TimegrapherEngine.MIN_TICKS_FOR_RATE
    val rateStr = if (has) rateLabel(result.dailyRateSec) else "--"
    val rateCol = if (has) rateColor(result.dailyRateSec) else KargathraColors.TextMuted
    val bphStr  = if (has) "${result.bph}" else "--"
    val beStr   = if (has) "${"%.1f".format(result.beatErrorMs)} ms" else "--"
    val confStr = if (has) "${(result.confidence * 100).toInt()}%" else "--"
    val confSub = if (result.isReliable) "✓ reliable" else "${result.tickCount} ticks"
    val confCol = if (result.isReliable) KargathraColors.Green else KargathraColors.Amber

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("DAILY RATE", rateStr, "sec / day", rateCol, Modifier.weight(1f))
            MetricCard("BEAT RATE",  bphStr,  "bph", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("BEAT ERROR",  beStr,   "milliseconds", modifier = Modifier.weight(1f))
            MetricCard("CONFIDENCE", confStr, confSub, confCol, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, fontFamily = MonoFamily, fontSize = 9.sp, letterSpacing = 2.sp,
        color = KargathraColors.TextSecondary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
}

private fun Modifier.borderBottom() = this.drawBehind {
    drawLine(KargathraColors.Border, Offset(0f, size.height), Offset(size.width, size.height), 1f)
}
