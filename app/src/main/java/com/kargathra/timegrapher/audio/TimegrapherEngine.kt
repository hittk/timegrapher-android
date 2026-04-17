package com.kargathra.timegrapher.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

class TimegrapherEngine(private val context: Context) {

    companion object {
        const val SAMPLE_RATE = 44100
        val KNOWN_BPH = intArrayOf(18000, 19800, 21600, 25200, 28800, 36000)

        // Threshold detection
        const val COOLDOWN_MS = 50
        val COOLDOWN_SAMPLES = COOLDOWN_MS * SAMPLE_RATE / 1000  // 2205

        // Calibration phase 1: 5 seconds of silence to measure noise floor
        val CALIBRATION_SAMPLES = SAMPLE_RATE * 5
        // Calibration phase 2: 3 second pause before measuring
        const val PLACING_PAUSE_MS = 3000L

        // Default threshold: noise floor × this multiplier
        const val DEFAULT_THRESHOLD_MULTIPLIER = 1.8f

        // Autocorrelation: 2-second window, updated every 0.5s
        // Must be a power of 2 — used as a bitmask for ring buffer indexing
        // 65536 ≈ 1.49 seconds at 44100 Hz — sufficient for autocorrelation
        val AUTOCORR_WINDOW = 65536
        val AUTOCORR_UPDATE = SAMPLE_RATE / 2

        // Read buffer: 4× min to avoid overruns
        const val BUFFER_MULTIPLIER = 4

        // Gain
        const val MIN_GAIN = 1
        const val MAX_GAIN = 200

        // Rate computation
        const val MIN_TICKS_FOR_RATE = 6
        const val MAX_TICK_HISTORY = 300

        // UI throttle: update debug and waveform at most this often (ms)
        const val UI_UPDATE_INTERVAL_MS = 80L   // ~12fps for debug
        const val WAVE_UPDATE_INTERVAL_MS = 33L // ~30fps for waveform
    }

    // ── Public state ──────────────────────────────────────────────────────────

    enum class EngineState { IDLE, CALIBRATING, PLACING, MEASURING, ERROR }

    data class DebugInfo(
        val audioSource: String = "—",
        val sampleRate: Int = 0,
        val unprocessedSupported: Boolean = false,
        val currentAmplitude: Int = 0,
        val noiseFloorRaw: Int = 0,
        val adaptiveThreshold: Int = 0,
        val manualThreshold: Int = 0,
        val thresholdMultiplier: Float = DEFAULT_THRESHOLD_MULTIPLIER,
        val thresholdTrim: Int = 0,
        val gain: Int = 1,
        val ticksDetected: Int = 0,
        val totalSamplesRead: Long = 0L,
        val signalPresent: Boolean = false,
        val autocorrBph: Int = 0,
        val autocorrConfidence: Float = 0f,
        val watchSignalLevel: Int = 0,
        val calibrationPhase: Int = 0,   // 0=idle, 1=silence, 2=placing, 3=measuring
        val lastError: String = ""
    )

    data class MeasurementResult(
        val bph: Int = 0,
        val detectedBph: Int = 0,
        val dailyRateSec: Double = 0.0,
        val beatErrorMs: Double = 0.0,
        val confidence: Double = 0.0,
        val tickCount: Int = 0,
        val isReliable: Boolean = false
    )

    private val _state   = MutableStateFlow(EngineState.IDLE)
    val state: StateFlow<EngineState> = _state

    private val _result  = MutableStateFlow(MeasurementResult())
    val result: StateFlow<MeasurementResult> = _result

    // Pre-allocated waveform array — reused every frame, never reallocated
    private val _waveformArray = FloatArray(512)
    private val _waveform = MutableStateFlow(FloatArray(512))
    val waveform: StateFlow<FloatArray> = _waveform

    private val _debug   = MutableStateFlow(DebugInfo())
    val debug: StateFlow<DebugInfo> = _debug

    // ── Tunable parameters ────────────────────────────────────────────────────

    private val _gain                = MutableStateFlow(1)
    val gain: StateFlow<Int>         = _gain

    private val _thresholdMultiplier = MutableStateFlow(DEFAULT_THRESHOLD_MULTIPLIER)
    val thresholdMultiplier: StateFlow<Float> = _thresholdMultiplier

    private val _thresholdTrim       = MutableStateFlow(0)
    val thresholdTrim: StateFlow<Int> = _thresholdTrim

    private val _forcedBph           = MutableStateFlow(0)
    val forcedBph: StateFlow<Int>    = _forcedBph

    fun setGain(g: Int)                  { _gain.value = g.coerceIn(MIN_GAIN, MAX_GAIN) }
    fun setThresholdMultiplier(m: Float) { _thresholdMultiplier.value = m.coerceIn(1f, 20f) }
    fun setThresholdTrim(t: Int)         { _thresholdTrim.value = t.coerceIn(0, 32767) }
    fun setForcedBph(bph: Int)           { _forcedBph.value = bph }

    // ── Internal ──────────────────────────────────────────────────────────────
    private var audioRecord: AudioRecord? = null
    private var engineJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // Pre-allocated autocorrelation scratch array — avoids per-call allocation
    private val corrScratch = DoubleArray((SAMPLE_RATE * 0.210).toInt() + 1)

    // Kalman filter state
    private var kalmanRate = 0.0
    private var kalmanP    = 1000.0
    private val kalmanQ    = 0.1
    private val kalmanR    = 25.0

    fun start() {
        if (_state.value != EngineState.IDLE) return
        _result.value = MeasurementResult()
        kalmanRate = 0.0; kalmanP = 1000.0
        engineJob = scope.launch { runEngine() }
    }

    fun stop() {
        engineJob?.cancel()
        audioRecord?.stop()
        audioRecord?.release()
        audioRecord = null
        _state.value = EngineState.IDLE
    }

    @SuppressLint("MissingPermission")
    private suspend fun runEngine() {
        // ── Source selection ──────────────────────────────────────────────────
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val unprocessedOk = am.getProperty(
            AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"

        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION",
            MediaRecorder.AudioSource.UNPROCESSED        to "UNPROCESSED",
            MediaRecorder.AudioSource.MIC                to "MIC (fallback)"
        )

        var chosenSource = "NONE"
        for ((srcId, srcName) in sources) {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuf <= 0) continue
            // Use 4× min buffer to prevent overruns — this is the key fix for
            // potential frame drops on loaded devices
            val bufSize = minBuf * BUFFER_MULTIPLIER
            try {
                val ar = AudioRecord(srcId, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufSize)
                if (ar.state == AudioRecord.STATE_INITIALIZED) {
                    audioRecord = ar; chosenSource = srcName; break
                } else ar.release()
            } catch (_: Exception) {}
        }

        if (audioRecord == null) {
            _state.value = EngineState.ERROR
            _debug.value = _debug.value.copy(lastError = "No audio source available")
            return
        }

        _debug.value = _debug.value.copy(
            audioSource = chosenSource, sampleRate = SAMPLE_RATE,
            unprocessedSupported = unprocessedOk)

        try { audioRecord!!.startRecording() }
        catch (e: SecurityException) {
            _state.value = EngineState.ERROR
            _debug.value = _debug.value.copy(lastError = "Permission denied: RECORD_AUDIO")
            return
        }

        // Read buffer: sized to match what AudioRecord was configured with
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val buffer = ShortArray(minBuf)   // read in min-sized chunks for low latency

        // ── Phase 1: 5 seconds silence — measure noise floor ─────────────────
        _state.value = EngineState.CALIBRATING
        _debug.value = _debug.value.copy(calibrationPhase = 1)
        var calibRead = 0
        var calibSumSq = 0.0

        while (engineJob?.isActive == true && calibRead < CALIBRATION_SAMPLES) {
            val n = audioRecord?.read(buffer, 0,
                minOf(buffer.size, CALIBRATION_SAMPLES - calibRead)) ?: break
            if (n > 0) {
                for (i in 0 until n) {
                    val s = buffer[i].toDouble()
                    calibSumSq += s * s
                }
                calibRead += n
            }
        }
        val noiseFloorRaw = sqrt(calibSumSq / calibRead.coerceAtLeast(1))
            .toInt().coerceAtLeast(50)
        Log.d("TimegrapherEngine", "Noise floor: $noiseFloorRaw  source: $chosenSource")

        // ── Phase 2: 3 second pause — tell user to place watch ────────────────
        _state.value = EngineState.PLACING
        _debug.value = _debug.value.copy(calibrationPhase = 2, noiseFloorRaw = noiseFloorRaw)
        val placingStart = System.currentTimeMillis()
        while (engineJob?.isActive == true &&
               System.currentTimeMillis() - placingStart < PLACING_PAUSE_MS) {
            // Keep reading to prevent buffer overrun, but discard
            audioRecord?.read(buffer, 0, buffer.size)
        }

        // ── Measurement state ─────────────────────────────────────────────────
        _state.value = EngineState.MEASURING

        var cooldownSamples = 0
        val tickTimestamps = ArrayDeque<Double>()   // size bounded by MAX_TICK_HISTORY
        var ticksChangedSinceLastResult = false

        // Autocorrelation ring buffer — pre-allocated, never reallocated
        val autocorrBuf = ShortArray(AUTOCORR_WINDOW)
        var autocorrPos = 0
        var autocorrSinceLast = 0
        var autocorrBph = 0
        var autocorrConf = 0f

        // Waveform ring buffer — pre-allocated
        val waveRing = FloatArray(512)
        var wavePos = 0

        var totalSamples = 0L
        var prevSampleBelowThreshold = true

        // UI throttle timestamps
        var lastDebugUpdate = 0L
        var lastWaveUpdate = 0L
        var lastDebugAmplitude = 0
        var lastDebugSignal = false

        while (engineJob?.isActive == true) {
            val n = audioRecord?.read(buffer, 0, buffer.size) ?: break
            if (n <= 0) continue

            val nowMs = System.currentTimeMillis()
            val g = _gain.value
            val adaptiveThreshold = (noiseFloorRaw * _thresholdMultiplier.value).toInt()
            val finalThreshold = (adaptiveThreshold + _thresholdTrim.value).coerceAtLeast(1)

            var chunkPeak = 0

            for (i in 0 until n) {
                val raw = buffer[i].toInt()
                val gainedAmp = (abs(raw) * g).coerceAtMost(32767)
                if (gainedAmp > chunkPeak) chunkPeak = gainedAmp

                // Waveform ring buffer (unsigned write, no allocation)
                waveRing[wavePos and 511] = (raw * g / 32768f).coerceIn(-1f, 1f)
                wavePos++

                // ── Threshold tick detection (rising edge only) ────────────────
                // Only trigger on the rising edge of a burst — not on every sample
                // above threshold. This prevents a single tick's echo/resonance
                // from being counted as multiple ticks.
                if (cooldownSamples > 0) {
                    cooldownSamples--
                } else if (gainedAmp > finalThreshold && prevSampleBelowThreshold) {
                    val t = totalSamples.toDouble() / SAMPLE_RATE
                    tickTimestamps.addLast(t)
                    if (tickTimestamps.size > MAX_TICK_HISTORY) tickTimestamps.removeFirst()
                    cooldownSamples = COOLDOWN_SAMPLES
                    ticksChangedSinceLastResult = true
                }
                prevSampleBelowThreshold = gainedAmp <= finalThreshold

                // ── Autocorrelation ring buffer ────────────────────────────────
                autocorrBuf[autocorrPos and (AUTOCORR_WINDOW - 1)] =
                    (raw * g).coerceIn(-32767, 32767).toShort()
                autocorrPos++
                autocorrSinceLast++

                totalSamples++
            }

            // ── Autocorrelation: run every AUTOCORR_UPDATE samples ────────────
            if (autocorrSinceLast >= AUTOCORR_UPDATE && autocorrPos >= AUTOCORR_WINDOW) {
                autocorrSinceLast = 0
                val (bph, conf) = runAutocorrelation(autocorrBuf, autocorrPos, _forcedBph.value)
                autocorrBph = bph
                autocorrConf = conf
            }

            // ── Waveform: throttled to ~30fps ─────────────────────────────────
            if (nowMs - lastWaveUpdate >= WAVE_UPDATE_INTERVAL_MS) {
                lastWaveUpdate = nowMs
                // Copy ring buffer into pre-allocated display array
                val start = wavePos - 512
                for (i in 0 until 512) {
                    _waveformArray[i] = waveRing[(start + i) and 511]
                }
                // Emit a copy so consumers see a stable snapshot
                _waveform.value = _waveformArray.copyOf()
            }

            // ── Result: only recompute when ticks changed ─────────────────────
            if (ticksChangedSinceLastResult && tickTimestamps.size >= MIN_TICKS_FOR_RATE) {
                ticksChangedSinceLastResult = false
                val raw = computeRate(tickTimestamps, _forcedBph.value, autocorrBph)
                val smoothed = if (raw.bph > 0)
                    raw.copy(dailyRateSec = kalmanUpdate(raw.dailyRateSec))
                else raw
                _result.value = smoothed
            }

            // ── Debug: throttled to ~12fps ────────────────────────────────────
            if (nowMs - lastDebugUpdate >= UI_UPDATE_INTERVAL_MS) {
                lastDebugUpdate = nowMs
                lastDebugAmplitude = chunkPeak
                lastDebugSignal = chunkPeak > finalThreshold / 2
                _debug.value = _debug.value.copy(
                    gain                = g,
                    currentAmplitude    = chunkPeak,
                    noiseFloorRaw       = noiseFloorRaw,
                    adaptiveThreshold   = adaptiveThreshold,
                    manualThreshold     = finalThreshold,
                    thresholdMultiplier = _thresholdMultiplier.value,
                    thresholdTrim       = _thresholdTrim.value,
                    ticksDetected       = tickTimestamps.size,
                    totalSamplesRead    = totalSamples,
                    signalPresent       = lastDebugSignal,
                    autocorrBph         = autocorrBph,
                    autocorrConfidence  = autocorrConf,
                    calibrationPhase    = 3
                )
            }
        }
    }

    // ── Autocorrelation ───────────────────────────────────────────────────────
    private fun runAutocorrelation(
        buf: ShortArray, writePos: Int, forcedBph: Int
    ): Pair<Int, Float> {
        val len = AUTOCORR_WINDOW

        // Extract float signal with bandpass
        val signal = FloatArray(len)
        for (i in 0 until len) {
            signal[i] = buf[(writePos - len + i) and (AUTOCORR_WINDOW - 1)] / 32768f
        }
        val filtered = bandpass(signal)
        val env = envelope(filtered)

        val minLag = (SAMPLE_RATE * 0.038).toInt()
        val maxLag = (SAMPLE_RATE * 0.210).toInt()
        if (maxLag >= len) return Pair(0, 0f)

        var mean = 0.0
        for (v in env) mean += v
        mean /= env.size

        // Reuse pre-allocated scratch array — no allocation here
        for (lag in minLag..maxLag) {
            var c = 0.0
            val n = len - lag
            for (i in 0 until n) c += (env[i] - mean) * (env[i + lag] - mean)
            corrScratch[lag] = c / n
        }

        // Find best peak matching a known BPH period
        var bestLag = 0.0
        var bestScore = Double.NEGATIVE_INFINITY

        if (forcedBph > 0) {
            val expectedPeriod = SAMPLE_RATE * 3600.0 / forcedBph / 2.0
            val lagInt = expectedPeriod.roundToInt().coerceIn(minLag, maxLag)
            // Search ±5% around expected
            val searchRange = (lagInt * 0.05).toInt()
            for (lag in (lagInt - searchRange).coerceAtLeast(minLag)
                     ..(lagInt + searchRange).coerceAtMost(maxLag)) {
                if (corrScratch[lag] > bestScore) {
                    bestScore = corrScratch[lag]; bestLag = lag.toDouble()
                }
            }
        } else {
            val knownPeriods = KNOWN_BPH.map { SAMPLE_RATE * 3600.0 / it / 2.0 }
            for (lag in minLag + 1 until maxLag) {
                if (corrScratch[lag] > corrScratch[lag - 1] &&
                    corrScratch[lag] > corrScratch[lag + 1] &&
                    corrScratch[lag] > 0) {
                    for (kb in knownPeriods) {
                        val r = lag / kb
                        if (abs(r - 1.0) < 0.04 || abs(r - 2.0) < 0.04) {
                            val eff = if (abs(r - 2.0) < 0.04) lag / 2.0 else lag.toDouble()
                            if (corrScratch[lag] > bestScore) {
                                bestScore = corrScratch[lag]; bestLag = eff
                            }
                        }
                    }
                }
            }
        }

        if (bestLag <= 0.0) return Pair(0, 0f)

        val detectedBph = (SAMPLE_RATE * 3600.0 / bestLag / 2.0).roundToInt()
        val snapped = if (forcedBph > 0) forcedBph
            else KNOWN_BPH.minByOrNull { abs(it - detectedBph) } ?: detectedBph

        var zeroMax = 0.0
        for (lag in 0 until minLag) if (corrScratch[lag] > zeroMax) zeroMax = corrScratch[lag]
        val conf = if (zeroMax > 0) (bestScore / zeroMax).toFloat().coerceIn(0f, 1f) else 0f

        return Pair(snapped, conf)
    }

    // ── Rate from tick timestamps ─────────────────────────────────────────────
    private fun computeRate(
        ticks: ArrayDeque<Double>, forcedBph: Int, autocorrBph: Int
    ): MeasurementResult {
        val size = ticks.size
        if (size < MIN_TICKS_FOR_RATE) return MeasurementResult()

        // Compute intervals in a single pass — no list allocation
        // When BPH is known, accept only intervals within 15% of expected
        // This prevents noise bursts from corrupting the rate calculation
        val expectedMs = if (forcedBph > 0) 3600000.0 / forcedBph
                         else if (autocorrBph > 0) 3600000.0 / autocorrBph
                         else 0.0
        val minMs = if (expectedMs > 0) expectedMs * 0.85 else 38.0
        val maxMs = if (expectedMs > 0) expectedMs * 1.15 else 250.0

        var intervalCount = 0
        val intervals = DoubleArray(size - 1)
        for (i in 1 until size) {
            val ms = (ticks[i] - ticks[i - 1]) * 1000.0
            if (ms in minMs..maxMs) intervals[intervalCount++] = ms
        }
        if (intervalCount < MIN_TICKS_FOR_RATE - 1) return MeasurementResult()

        // In-place sort of only the used portion — no new array
        intervals.sort()   // sorts full array but only intervalCount values matter
        val medianInterval = intervals[intervalCount / 2]
        val rawBph = (3600000.0 / medianInterval).roundToInt()

        val targetBph = when {
            forcedBph > 0   -> forcedBph
            autocorrBph > 0 -> autocorrBph
            else -> KNOWN_BPH.minByOrNull { abs(it - rawBph) } ?: rawBph
        }

        val idealInterval = 3600000.0 / targetBph
        val dailyRate = (medianInterval - idealInterval) / idealInterval * 86400.0

        // Beat error and stdDev in a single pass — no filter/map allocations
        var evenSum = 0.0; var evenCount = 0
        var oddSum  = 0.0; var oddCount  = 0
        var mean = 0.0
        for (i in 0 until intervalCount) {
            mean += intervals[i]
            if (i % 2 == 0) { evenSum += intervals[i]; evenCount++ }
            else             { oddSum  += intervals[i]; oddCount++ }
        }
        mean /= intervalCount

        var variance = 0.0
        for (i in 0 until intervalCount) {
            val d = intervals[i] - mean; variance += d * d
        }
        val stdDev = sqrt(variance / intervalCount)

        val beatError = if (evenCount > 0 && oddCount > 0)
            abs(evenSum / evenCount - oddSum / oddCount) else 0.0
        val confidence = (1.0 - stdDev / mean * 10.0).coerceIn(0.0, 1.0)
        val isReliable = intervalCount >= 20 && confidence > 0.5

        return MeasurementResult(
            bph = targetBph, detectedBph = rawBph,
            dailyRateSec = dailyRate, beatErrorMs = beatError,
            confidence = confidence, tickCount = size, isReliable = isReliable
        )
    }

    // ── Kalman filter ─────────────────────────────────────────────────────────
    private fun kalmanUpdate(measurement: Double): Double {
        kalmanP += kalmanQ
        val k = kalmanP / (kalmanP + kalmanR)
        kalmanRate += k * (measurement - kalmanRate)
        kalmanP *= (1.0 - k)
        return kalmanRate
    }

    // ── DSP — bandpass and envelope ───────────────────────────────────────────
    // Single-pole IIR high-pass at 500Hz + low-pass at 10kHz
    // Applied in-place to avoid extra allocation where possible
    private fun bandpass(s: FloatArray): FloatArray {
        val out = FloatArray(s.size)
        val dt  = 1.0 / SAMPLE_RATE
        val aHp = (1.0 / (2.0 * PI * 500.0) / (1.0 / (2.0 * PI * 500.0) + dt)).toFloat()
        val aLp = (dt / (1.0 / (2.0 * PI * 10000.0) + dt)).toFloat()
        var pi = 0f; var po = 0f
        for (i in s.indices) { out[i] = aHp * (po + s[i] - pi); pi = s[i]; po = out[i] }
        var lp = 0f
        for (i in s.indices) { lp += aLp * (out[i] - lp); out[i] = lp }
        return out
    }

    // Full-wave rectify + 2ms moving average
    private fun envelope(s: FloatArray): FloatArray {
        val win = maxOf(1, (SAMPLE_RATE * 0.002).toInt())
        var sum = 0.0
        val out = FloatArray(s.size)
        for (i in s.indices) {
            sum += abs(s[i])
            if (i >= win) sum -= abs(s[i - win])
            out[i] = (sum / minOf(win, i + 1)).toFloat()
        }
        return out
    }

    fun release() { stop(); scope.cancel() }
}
