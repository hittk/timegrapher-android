package com.kargathra.timegrapher.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kargathra.timegrapher.audio.TimegrapherEngine
import com.kargathra.timegrapher.data.TimegrapherViewModel
import com.kargathra.timegrapher.ui.components.WaveformCanvas
import com.kargathra.timegrapher.ui.theme.KargathraColors
import com.kargathra.timegrapher.ui.theme.MonoFamily

@Composable
fun DebugScreen(viewModel: TimegrapherViewModel) {
    val debug       by viewModel.debug.collectAsState()
    val gain        by viewModel.gain.collectAsState()
    val result      by viewModel.result.collectAsState()
    val waveform    by viewModel.waveform.collectAsState()
    val multiplier  by viewModel.thresholdMultiplier.collectAsState()
    val trim        by viewModel.thresholdTrim.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().background(KargathraColors.Background)
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("DEBUG CONSOLE", fontFamily = MonoFamily, fontSize = 11.sp,
                letterSpacing = 2.sp, color = KargathraColors.TextSecondary)
            SignalPill(debug.signalPresent)
        }

        // Waveform
        Text("WAVEFORM", fontFamily = MonoFamily, fontSize = 9.sp,
            letterSpacing = 2.sp, color = KargathraColors.TextSecondary)
        WaveformCanvas(samples = waveform, modifier = Modifier.fillMaxWidth().height(100.dp))

        // Audio source
        DebugSection("AUDIO SOURCE") {
            DebugRow("Source", debug.audioSource,
                if (debug.audioSource == "VOICE_RECOGNITION") KargathraColors.Green
                else if (debug.audioSource == "UNPROCESSED") KargathraColors.Amber
                else KargathraColors.Red)
            DebugRow("Sample Rate", "${debug.sampleRate} Hz")
            DebugRow("UNPROCESSED supported",
                if (debug.unprocessedSupported) "YES ✓" else "NO",
                if (debug.unprocessedSupported) KargathraColors.Green else KargathraColors.TextSecondary)
        }

        // Signal levels — raw PCM values (0–32767)
        DebugSection("SIGNAL LEVELS  (raw PCM  0–32767)") {
            DebugRow("Current Peak", debug.currentAmplitude.toString(),
                when {
                    debug.currentAmplitude > debug.manualThreshold -> KargathraColors.Green
                    debug.currentAmplitude > debug.manualThreshold / 2 -> KargathraColors.Amber
                    else -> KargathraColors.TextSecondary
                })
            DebugRow("Noise Floor", debug.noiseFloorRaw.toString())
            DebugRow("Adaptive Threshold", debug.adaptiveThreshold.toString(), KargathraColors.Amber)
            DebugRow("Trim Added", "+${debug.thresholdTrim}")
            DebugRow("Final Threshold", debug.manualThreshold.toString(), KargathraColors.Gold)
        }

        // Level meters — scaled to 0–32767
        DebugSection("LEVEL METERS") {
            LevelMeter("Signal", debug.currentAmplitude, 0, 32767, KargathraColors.Green)
            Spacer(Modifier.height(4.dp))
            LevelMeter("Noise",  debug.noiseFloorRaw,    0, 32767, KargathraColors.TextSecondary)
            Spacer(Modifier.height(4.dp))
            LevelMeter("Thresh", debug.manualThreshold,  0, 32767, KargathraColors.Amber)
        }

        // Threshold controls
        DebugSection("THRESHOLD CONTROL") {
            // Multiplier slider
            Text("ADAPTIVE MULTIPLIER  (threshold = noise × multiplier)",
                fontFamily = MonoFamily, fontSize = 9.sp, letterSpacing = 1.sp,
                color = KargathraColors.TextSecondary)
            Row(modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Multiplier", fontFamily = MonoFamily, fontSize = 10.sp, color = KargathraColors.TextSecondary)
                Text("×${"%.1f".format(multiplier)}", fontFamily = MonoFamily, fontSize = 16.sp,
                    fontWeight = FontWeight.Light, color = KargathraColors.Gold)
            }
            Slider(value = multiplier, onValueChange = { viewModel.setThresholdMultiplier(it) },
                valueRange = 1f..20f,
                colors = SliderDefaults.colors(
                    thumbColor = KargathraColors.Gold, activeTrackColor = KargathraColors.Gold,
                    inactiveTrackColor = KargathraColors.Border),
                modifier = Modifier.fillMaxWidth())
            Text("Lower = more sensitive (may trigger on noise). Higher = needs louder ticks.",
                fontFamily = MonoFamily, fontSize = 9.sp, color = KargathraColors.TextMuted)

            Spacer(Modifier.height(10.dp))

            // Trim slider
            Text("MANUAL TRIM  (added on top of adaptive threshold)",
                fontFamily = MonoFamily, fontSize = 9.sp, letterSpacing = 1.sp,
                color = KargathraColors.TextSecondary)
            Row(modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Trim", fontFamily = MonoFamily, fontSize = 10.sp, color = KargathraColors.TextSecondary)
                Text("+$trim", fontFamily = MonoFamily, fontSize = 16.sp,
                    fontWeight = FontWeight.Light, color = KargathraColors.Amber)
            }
            Slider(value = trim.toFloat(), onValueChange = { viewModel.setThresholdTrim(it.toInt()) },
                valueRange = 0f..8000f,
                colors = SliderDefaults.colors(
                    thumbColor = KargathraColors.Amber, activeTrackColor = KargathraColors.Amber,
                    inactiveTrackColor = KargathraColors.Border),
                modifier = Modifier.fillMaxWidth())
            Text("Use this to fine-tune if multiplier alone isn't enough.",
                fontFamily = MonoFamily, fontSize = 9.sp, color = KargathraColors.TextMuted)
        }

        // Gain control
        DebugSection("GAIN CONTROL") {
            Row(modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("GAIN", fontFamily = MonoFamily, fontSize = 10.sp, color = KargathraColors.TextSecondary)
                Text("×$gain", fontFamily = MonoFamily, fontSize = 22.sp, fontWeight = FontWeight.Light,
                    color = when { gain >= 100 -> KargathraColors.Red; gain >= 30 -> KargathraColors.Amber; else -> KargathraColors.Gold })
            }
            Spacer(Modifier.height(4.dp))
            Slider(value = gain.toFloat(), onValueChange = { viewModel.setGain(it.toInt()) },
                valueRange = TimegrapherEngine.MIN_GAIN.toFloat()..TimegrapherEngine.MAX_GAIN.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = KargathraColors.Gold, activeTrackColor = KargathraColors.Gold,
                    inactiveTrackColor = KargathraColors.Border),
                modifier = Modifier.fillMaxWidth())
            // Preset buttons
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1, 5, 10, 50, 100, 200).forEach { preset ->
                    GainPresetButton("×$preset", gain == preset, { viewModel.setGain(preset) }, Modifier.weight(1f))
                }
            }
        }

        // Tick stats
        DebugSection("TICK DETECTION") {
            DebugRow("Calibration phase", when(debug.calibrationPhase) {
                1 -> "Silence (5s)"; 2 -> "Place watch (3s)"; 3 -> "Measuring"; else -> "Idle"
            })
            DebugRow("Ticks detected", debug.ticksDetected.toString(),
                if (debug.ticksDetected >= TimegrapherEngine.MIN_TICKS_FOR_RATE) KargathraColors.Green else KargathraColors.Amber)
            DebugRow("Threshold BPH", if (result.detectedBph > 0) result.detectedBph.toString() else "--")
            DebugRow("Autocorr BPH",  if (debug.autocorrBph > 0) debug.autocorrBph.toString() else "scanning…",
                if (debug.autocorrConfidence > 0.3f) KargathraColors.Green else KargathraColors.Amber)
            DebugRow("Autocorr conf", if (debug.autocorrConfidence > 0) "${(debug.autocorrConfidence * 100).toInt()}%" else "--",
                if (debug.autocorrConfidence > 0.3f) KargathraColors.Green else KargathraColors.Amber)
            DebugRow("Final BPH",     if (result.bph > 0) result.bph.toString() else "--", KargathraColors.Gold)
            DebugRow("Daily Rate",    if (result.tickCount > 0) "${"%.2f".format(result.dailyRateSec)} s/day" else "--")
            DebugRow("Beat Error",    if (result.tickCount > 0) "${"%.2f".format(result.beatErrorMs)} ms" else "--")
            DebugRow("Confidence",    if (result.tickCount > 0) "${(result.confidence * 100).toInt()}%" else "--")
            DebugRow("Reliable",      if (result.isReliable) "YES ✓" else "NO",
                if (result.isReliable) KargathraColors.Green else KargathraColors.Amber)
        }

        // Stats
        DebugSection("STATISTICS") {
            DebugRow("Total samples", "%,d".format(debug.totalSamplesRead))
            DebugRow("Duration", "${"%.1f".format(debug.totalSamplesRead.toDouble() / TimegrapherEngine.SAMPLE_RATE)} s")
        }

        if (debug.lastError.isNotEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1A0505))
                .border(1.dp, KargathraColors.Red, RoundedCornerShape(8.dp))
                .padding(12.dp)) {
                Text("⚠  ${debug.lastError}", fontFamily = MonoFamily, fontSize = 11.sp, color = KargathraColors.Red)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DebugSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
        .background(KargathraColors.Surface)
        .border(1.dp, KargathraColors.Border, RoundedCornerShape(8.dp))
        .padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontFamily = MonoFamily, fontSize = 9.sp, letterSpacing = 2.sp,
            color = KargathraColors.TextSecondary, modifier = Modifier.padding(bottom = 4.dp))
        content()
    }
}

@Composable
private fun DebugRow(label: String, value: String, valueColor: Color = KargathraColors.Gold) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontFamily = MonoFamily, fontSize = 11.sp, color = KargathraColors.TextSecondary)
        Text(value, fontFamily = MonoFamily, fontSize = 11.sp, color = valueColor, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun LevelMeter(label: String, value: Int, min: Int, max: Int, color: Color) {
    val pct = ((value - min).toFloat() / (max - min).toFloat()).coerceIn(0f, 1f)
    val animPct by animateFloatAsState(pct, animationSpec = tween(80), label = "meter_$label")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, fontFamily = MonoFamily, fontSize = 10.sp, color = KargathraColors.TextSecondary,
            modifier = Modifier.width(44.dp))
        Box(modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
            .background(KargathraColors.Border)) {
            Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(animPct)
                .clip(RoundedCornerShape(3.dp)).background(color))
        }
        Text("$value", fontFamily = MonoFamily, fontSize = 10.sp, color = color,
            modifier = Modifier.width(52.dp))
    }
}

@Composable
private fun GainPresetButton(label: String, isActive: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Box(modifier = modifier.clip(RoundedCornerShape(6.dp))
        .background(if (isActive) KargathraColors.GoldSurface else KargathraColors.SurfaceVariant)
        .border(1.dp, if (isActive) KargathraColors.Gold else KargathraColors.Border, RoundedCornerShape(6.dp))
        .clickable(onClick = onClick).padding(vertical = 7.dp),
        contentAlignment = Alignment.Center) {
        Text(label, fontFamily = MonoFamily, fontSize = 10.sp,
            color = if (isActive) KargathraColors.Gold else KargathraColors.TextSecondary)
    }
}

@Composable
private fun SignalPill(present: Boolean) {
    val inf = rememberInfiniteTransition(label = "pill")
    val alpha by inf.animateFloat(1f, if (present) 0.4f else 1f,
        infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "pill_alpha")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.clip(RoundedCornerShape(12.dp))
            .background(if (present) Color(0xFF0A2A14) else Color(0xFF1A0A0A))
            .border(1.dp, if (present) KargathraColors.Green else KargathraColors.Red, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp)) {
        Box(modifier = Modifier.size(6.dp).clip(RoundedCornerShape(3.dp))
            .background(if (present) KargathraColors.Green.copy(alpha = alpha) else KargathraColors.Red))
        Text(if (present) "SIGNAL" else "NO SIGNAL", fontFamily = MonoFamily, fontSize = 9.sp,
            letterSpacing = 1.sp, color = if (present) KargathraColors.Green else KargathraColors.Red)
    }
}
