package com.kargathra.timegrapher.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.kargathra.timegrapher.audio.TimegrapherEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import androidx.lifecycle.viewModelScope

class TimegrapherViewModel(app: Application) : AndroidViewModel(app) {

    private val engine = TimegrapherEngine(app.applicationContext)

    val engineState         = engine.state
    val waveform            = engine.waveform
    val debug               = engine.debug
    val result              = engine.result
    val gain                = engine.gain
    val forcedBph           = engine.forcedBph
    val thresholdMultiplier = engine.thresholdMultiplier
    val thresholdTrim       = engine.thresholdTrim

    private val _liftAngle = MutableStateFlow(53)
    val liftAngle: StateFlow<Int> = _liftAngle

    private val _showDebug = MutableStateFlow(false)
    val showDebug: StateFlow<Boolean> = _showDebug

    // Accumulated trace points — one dot per reliable result update
    private val _tracePoints = MutableStateFlow<List<Pair<Double, Double>>>(emptyList())
    val tracePoints: StateFlow<List<Pair<Double, Double>>> = _tracePoints

    private var lastTracedTickCount = 0

    init {
        // Collect results and accumulate trace points
        viewModelScope.launch {
            engine.result.collect { r ->
                if (r.isReliable && r.tickCount != lastTracedTickCount) {
                    lastTracedTickCount = r.tickCount
                    val current = _tracePoints.value
                    val next = (current + (r.tickCount.toDouble() to r.dailyRateSec))
                        .takeLast(120) // keep last 120 dots max
                    _tracePoints.value = next
                }
            }
        }
    }

    fun toggleDebug()                    { _showDebug.value = !_showDebug.value }
    fun startMeasurement()               { _tracePoints.value = emptyList(); lastTracedTickCount = 0; engine.start() }
    fun stopMeasurement()                = engine.stop()
    fun setGain(g: Int)                  = engine.setGain(g)
    fun setForcedBph(bph: Int)           = engine.setForcedBph(bph)
    fun setThresholdMultiplier(m: Float) = engine.setThresholdMultiplier(m)
    fun setThresholdTrim(t: Int)         = engine.setThresholdTrim(t)
    fun setLiftAngle(a: Int)             { _liftAngle.value = a }

    override fun onCleared() { engine.release(); super.onCleared() }
}
