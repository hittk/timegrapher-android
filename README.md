# KARGATHRA & Co — Timegrapher

A native Android timegrapher app using raw unprocessed microphone input and epoch folding DSP.

## Why native Android

Web Audio API on Android Chrome routes through the audio HAL even with all processing constraints disabled. Native `AudioRecord` with `AudioSource.UNPROCESSED` bypasses all DSP at the driver level — the same signal path that Watch Accuracy Meter uses.

## Algorithm

1. `AudioRecord(UNPROCESSED)` → raw 44100Hz mono PCM
2. Bandpass filter 500–10000 Hz (watch tick range)
3. Full-wave rectify → smoothed envelope
4. Autocorrelation → rough beat period (40–210ms range, snapped to known BPH)
5. **Epoch folding** → stacks 80+ tick periods coherently → +20dB effective gain
6. Multi-resolution period refinement
7. Daily rate = deviation from nearest known BPH × 86400

## Setup

1. Open in Android Studio (Hedgehog or newer)
2. Connect Pixel 8 Pro via USB with developer mode enabled
3. Run on device (min SDK 26)

## Project structure

```
app/src/main/java/com/kargathra/timegrapher/
├── audio/
│   └── TimegrapherEngine.kt   ← Core audio + DSP
├── data/
│   └── TimegrapherViewModel.kt ← State + result averaging
├── ui/
│   ├── theme/Theme.kt          ← Colours, typography
│   ├── components/             ← Reusable composables
│   └── screens/MainScreen.kt   ← Main UI
└── MainActivity.kt
```

## Key decisions

- `UNPROCESSED` audio source with `MIC` fallback
- Coroutines for audio processing off main thread
- StateFlow for reactive UI updates
- No external dependencies beyond Jetpack Compose
- Results averaged over multiple 10-second windows for stability
