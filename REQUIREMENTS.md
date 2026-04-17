# KARGATHRA & Co — Timegrapher
## Product Requirements Document

**Version:** 1.0
**Status:** Pre-build
**Platform:** Android (native Kotlin + Jetpack Compose)
**Package:** com.kargathra.timegrapher

---

## 1. Product Vision

A professional-grade mechanical watch timegrapher app for Android. Built for watch enthusiasts and independent watchmakers who want accurate, reliable timing analysis without the cost of dedicated hardware. The app should feel like a precision instrument — not a utility app.

---

## 2. Core Measurement Metrics

These four values are the primary output of every measurement session. They mirror what a professional Witschi or Greiner timegrapher displays.

### 2.1 Daily Rate
- **What it is:** How many seconds per day the watch gains or loses
- **Unit:** sec / day
- **Display:** Signed value with one decimal place (e.g. `+4.2`, `-11.7`)
- **Colour coding:**
  - Green: -5 to +5 s/day (excellent)
  - Amber: -15 to -5 or +5 to +15 s/day (acceptable)
  - Red: outside 15 s/day (needs regulation)

### 2.2 Beat Rate
- **What it is:** The number of balance wheel beats per hour
- **Unit:** bph
- **Display:** Integer (e.g. `28800`)
- **Auto-detected** from audio, snapped to nearest known value
- **Known values:** 18000, 19800, 21600, 25200, 28800, 36000

### 2.3 Beat Error
- **What it is:** The timing asymmetry between the tic and the toc. A perfectly adjusted watch has 0.0ms beat error. High beat error indicates the banking pins need adjustment.
- **Unit:** milliseconds
- **Display:** One decimal place (e.g. `0.4 ms`)
- **Colour coding:**
  - Green: 0.0-0.5 ms
  - Amber: 0.5-1.5 ms
  - Red: >1.5 ms
- **Derivation:** Difference in timing between alternating tic and toc events within the folded waveform

### 2.4 Amplitude
- **What it is:** The swing angle of the balance wheel in degrees. Indicates the power and health of the movement. A well-serviced watch at full wind should show 270-310 degrees. Low amplitude suggests worn oils, weak mainspring, or mechanical problems.
- **Unit:** degrees
- **Display:** Integer (e.g. `284`)
- **Colour coding:**
  - Green: 260-315 degrees
  - Amber: 220-260 degrees
  - Red: below 220 degrees
- **Derivation:** Derived from tick impulse energy and duration relative to the lift angle setting. Requires lift angle calibration for accuracy.
- **Dependency:** Lift angle setting must be configured correctly for accurate results.

---

## 3. Measurement Settings

### 3.1 BPH Selector
- Options: 18000, 21600, 25200, 28800, 36000, AUTO
- Default: AUTO (algorithm detects from audio)
- Layout: 3x2 grid of tap targets
- AUTO highlighted in gold when selected
- Manual selection overrides auto-detection

### 3.2 Lift Angle
- **What it is:** The angle through which the balance wheel lifts the pallet fork. Required for accurate amplitude calculation.
- Range: 35-70 degrees
- Default: 53 degrees (covers most Swiss and Japanese lever escapements)
- Control: Slider with live degree readout
- Common reference values:
  - 38 degrees — Co-axial escapement (Omega)
  - 45 degrees — Some vintage movements
  - 52 degrees — ETA 2824, Sellita SW200
  - 53 degrees — Seiko NH35/NH36, ETA 2892
  - 58 degrees — Some pocket watch movements

### 3.3 Co-axial Toggle
- Shortcut that simultaneously sets:
  - Lift angle to 38 degrees
  - BPH to 25200 (standard Omega co-axial)
- Toggle switch with label: CO-AXIAL ESCAPEMENT

### 3.4 Measurement Position
- Positions: Dial Up, Dial Down, Crown Up, Crown Down, Crown Left, Crown Right
- Selected via icon row or dropdown
- Stored with each measurement result
- Future: positional variance report across all 6 positions

---

## 4. Audio Engine

### 4.1 Microphone Source
- Primary: AudioRecord with UNPROCESSED source — raw PCM, bypasses all Android audio HAL processing
- Fallback: MIC source if UNPROCESSED unavailable on device
- Sample rate: 44100 Hz
- Format: 16-bit PCM mono
- The UNPROCESSED source is the fundamental reason this native app works where the web version did not

### 4.2 External Microphone Support
- Detect connected USB-C audio devices via AudioManager
- Present device selector when multiple inputs are available
- Auto-select external/USB-C mic when detected (but do not auto-select earpiece or speaker outputs)
- Preferred external hardware: USB-C piezo contact microphone with watch placed directly on capsule

### 4.3 Two-Phase Ambient Calibration
Every measurement session begins with calibration to establish the noise floor and set an accurate detection threshold.

**Phase 1 — Silence (3 seconds)**
- User keeps still, no watch present
- Records ambient noise floor RMS

**Phase 2 — Placement (5 seconds)**
- Countdown gives user time to place watch crown on mic port
- Visual countdown with clear instruction text

**Phase 3 — Watch recording (3 seconds)**
- Records combined signal (ambient + watch ticks)
- Computes SNR = watch RMS / silence RMS
- Sets detection threshold at midpoint between noise floor and watch signal
- Displays SNR with quality indicator:
  - Green: SNR above 3x (reliable)
  - Amber: SNR 1.5-3x (marginal — quieter environment recommended)
  - Red: SNR below 1.5x (too noisy — measurement may be unreliable)
- Option to skip calibration for experienced users

### 4.4 DSP Pipeline
1. Raw 44100 Hz PCM from UNPROCESSED AudioRecord
2. Bandpass filter: 500-10000 Hz (watch tick frequency range)
3. Full-wave rectify and 2ms smoothed envelope
4. Autocorrelation on envelope to find rough beat period (search range 40-210ms)
5. Snap rough period to nearest known BPH beat period within 3% tolerance
6. Epoch folding at rough period — stacks 80+ periods coherently for +20dB effective gain
7. Multi-resolution period refinement (coarse, medium, fine passes)
8. Beat error: phase difference between alternating tick positions in folded profile
9. Amplitude: energy integral of tick impulse normalised by lift angle setting
10. Daily rate: (measured period minus ideal period) / ideal period x 86400

---

## 5. User Interface

### 5.1 Design Language
- **Brand name:** KARGATHRA & Co
- **Tagline:** Precision Timing Analysis
- **Logo:** K inside an inverted triangle, gold on dark
- **Colour palette:**
  - Background: #0A0C10 (near-black blue-black)
  - Surface/panel: #141720
  - Gold (primary): #E8C47A
  - Green (good/accurate): #52E88A
  - Amber (marginal/warning): #FFB347
  - Red (poor/error): #FF6B6B
  - Blue (progress/info): #3A7BD5
  - Text primary: #E8E0D0 (warm off-white)
  - Text secondary: #8A8070 (muted warm grey)
- **Typography:** Monospace for all data, labels and UI elements. Serif (Cormorant Garamond or system serif) for the brand name only.
- **Feel:** Precision instrument aesthetic. Restrained, dark, gold accents. Not a consumer utility app.

### 5.2 Main Screen Layout (top to bottom)
1. Header — brand name and K logo
2. Status bar — pulsing dot and current state text
3. Action bar — START/STOP button, signal confidence bar, recording progress bar
4. Calibration panel — visible during calibration phases only
5. Audio waveform — live oscillogram, 90dp height
6. Timegrapher trace — dot pattern canvas, 150dp height
7. Metrics grid — 2x2 cards: Daily Rate, Beat Rate, Beat Error, Amplitude
8. BPH selector — 3x2 grid
9. Settings row — lift angle slider, co-axial toggle, position selector
10. Watch profiles (future feature)

### 5.3 Timegrapher Trace Canvas
- Dots plot left to right, one dot per completed 10-second analysis window
- X axis: time progression
- Y axis: daily rate deviation, range -30 to +30 s/day visible
- Dot colour: green/amber/red based on rate quality
- Two dashed guide lines at +5 and -5 s/day
- Centre line at 0 s/day
- Canvas scrolls or wraps when full

### 5.4 Calibration Overlay
- Appears full-width between action bar and waveform during calibration
- Four step indicators: Silence, Place, Watch, Measuring
- Large countdown number (prominent)
- Progress bar
- Live noise floor, watch signal, and SNR readout
- Plain-English instruction text at each phase

### 5.5 Animations
- Status dot pulses during recording
- START/STOP button colour transitions on state change
- Metric values animate when they update
- Confidence bar fills smoothly
- Recording progress bar fills over each 10-second window
- Calibration panel slides in and out

---

## 6. Watch Collection (Future — v2)

### 6.1 Watch Profiles
- Save named watches with photo (e.g. Seiko SKX007, Omega Speedmaster)
- Store per watch: BPH, lift angle, co-axial flag, notes
- Quick-select from main screen before measuring

### 6.2 Measurement History
- Each session stores: date, position, daily rate, beat error, amplitude, confidence, window count
- List view per watch showing historical readings
- Trend line showing rate drift over time
- Compare pre-service and post-service readings

### 6.3 Positional Variance
- Guide user through measuring all 6 positions
- Summary view showing rate in each position on a single screen
- Indicates which positions need regulation attention

---

## 7. Export and Sharing (Future — v2)

### 7.1 Results Image
- Generate a shareable result card
- Shows: watch name, date, position, daily rate, beat error, amplitude, trace screenshot
- KARGATHRA & Co branding
- Share via standard Android share sheet

### 7.2 PDF Report
- Full measurement report across all positions
- Historical trend if multiple sessions stored
- Intended for watchmakers to share with customers

---

## 8. Technical Specification

| Item | Value |
|---|---|
| Min Android version | API 26 (Android 8.0) |
| Target SDK | 34 |
| Architecture | MVVM + Coroutines + StateFlow |
| UI framework | Jetpack Compose |
| Audio source | UNPROCESSED with MIC fallback |
| Sample rate | 44100 Hz |
| Analysis window | 10 seconds |
| Permissions required | RECORD_AUDIO only |
| External dependencies | Jetpack Compose BOM and AndroidX only |
| Orientation | Portrait only |
| Primary test device | Google Pixel 8 Pro |

---

## 9. Out of Scope for v1.0

- Beat error waveform diagram (numeric value only in v1)
- Cloud sync or user accounts
- Apple Watch or WearOS companion
- Quartz watch analysis
- Tourbillon or free-sprung balance correction
- Isochronism testing
- Multiple watch profiles (v2)
- History and export (v2)

---

## 10. Open Questions

- **Amplitude accuracy:** How closely does energy-based amplitude estimation match a true mechanical measurement? Needs validation against a known hardware timegrapher (e.g. Witschi or Weishi 1000).
- **Beat error at low SNR:** Beat error requires detecting the phase difference between tic and toc within the folded waveform. This may require higher SNR than rate detection alone. Needs device testing to confirm.
- **Calibration skip:** Should experienced users be able to skip the two-phase calibration and go straight to measurement? Recommend yes — add a skip option from the calibration panel.
- **Amplitude formula:** The standard formula is Amplitude = arcsin(Lift Angle / 2 x impulse duration / beat period). Needs empirical tuning against known watches.

---

## 11. Feature Backlog

Items identified during development that are deferred from v1.0 but should be tracked for future iterations.

| # | Feature | Description | Priority |
|---|---|---|---|
| B1 | FFT autocorrelation for BPH detection | Replace pure autocorrelation with FFT-based approach for more precise period estimation at low SNR. Particularly useful for noisy environments or faint signals. | High |
| B2 | Amplitude from tick envelope peak analysis | Replace the current energy-integral estimate with a proper peak-envelope analysis of the tick impulse shape. More accurate — avoids dependency on signal level. Cross-validate against known hardware timegrapher. | High |
| B3 | Export measurement as PDF/CSV | Generate a shareable result from each session. PDF for human-readable reports (watchmaker sharing with customer). CSV for data export and comparison. | Medium |
| B4 | Multiple watch profiles | Save named watches with photo, BPH, lift angle, co-axial flag and notes. Quick-select before measuring. History stored per watch. | Medium |
| B5 | Calibration mode with reference signal | Allow the user to play a known reference tone (e.g. from a metronome or calibration track) and verify the engine measures it accurately. Useful for validating the DSP pipeline before trusting real measurements. | Medium |
| B6 | Watch database | Built-in database of common movements with their target specifications — BPH, lift angle, typical amplitude range, typical regulation tolerance. Examples: ETA 2824 (28800 bph, 52°, 270-310°), Seiko NH35 (21600 bph, 53°, 260-300°), Omega co-axial (25200 bph, 38°). | Low |
