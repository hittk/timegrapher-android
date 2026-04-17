#!/usr/bin/env python3
"""
Pre-flight validation script for KARGATHRA Timegrapher Android project.
Run this before every zip delivery. All checks must pass.
"""

import re
import os
import sys

BASE = '/home/claude/timegrapher-android'
SRC  = f'{BASE}/app/src/main/java/com/kargathra/timegrapher'

# ── Load files ────────────────────────────────────────────────────────────────
def load(path):
    with open(path) as f:
        return f.read()

files = {
    'TimegrapherEngine.kt':    f'{SRC}/audio/TimegrapherEngine.kt',
    'TimegrapherViewModel.kt': f'{SRC}/data/TimegrapherViewModel.kt',
    'MainScreen.kt':           f'{SRC}/ui/screens/MainScreen.kt',
    'DebugScreen.kt':          f'{SRC}/ui/screens/DebugScreen.kt',
    'Components.kt':           f'{SRC}/ui/components/Components.kt',
    'WaveformCanvas.kt':       f'{SRC}/ui/components/WaveformCanvas.kt',
    'Theme.kt':                f'{SRC}/ui/theme/Theme.kt',
    'MainActivity.kt':         f'{SRC}/MainActivity.kt',
}

contents = {name: load(path) for name, path in files.items()}
manifest  = load(f'{BASE}/app/src/main/AndroidManifest.xml')
root_gradle = load(f'{BASE}/build.gradle')
app_gradle  = load(f'{BASE}/app/build.gradle')
settings    = load(f'{BASE}/settings.gradle')
props       = load(f'{BASE}/gradle.properties')

issues  = []
passed  = []

def ok(msg):   passed.append(f'  ✓ {msg}')
def fail(msg): issues.append(f'  ✗ {msg}')

# ─────────────────────────────────────────────────────────────────────────────
# 1. GRADLE FILES
# ─────────────────────────────────────────────────────────────────────────────
print("── Gradle ──────────────────────────────────────────────────────────────")

if 'plugin.compose' in root_gradle:
    fail("root build.gradle: contains plugin.compose (causes build failure on Kotlin 1.9.x)")
else:
    ok("root build.gradle: no plugin.compose")

if 'plugin.compose' in app_gradle:
    fail("app/build.gradle: contains plugin.compose")
else:
    ok("app/build.gradle: no plugin.compose")

if 'kotlinCompilerExtensionVersion' in app_gradle:
    ok("app/build.gradle: kotlinCompilerExtensionVersion present")
else:
    fail("app/build.gradle: missing kotlinCompilerExtensionVersion")

if 'composeOptions' in app_gradle:
    ok("app/build.gradle: composeOptions block present")
else:
    fail("app/build.gradle: missing composeOptions block")

if "include ':app'" in settings:
    ok("settings.gradle: app module included")
else:
    fail("settings.gradle: app module not included")

if 'android.useAndroidX=true' in props:
    ok("gradle.properties: AndroidX enabled")
else:
    fail("gradle.properties: android.useAndroidX=true missing")

# ─────────────────────────────────────────────────────────────────────────────
# 2. MANIFEST
# ─────────────────────────────────────────────────────────────────────────────
print("\n── Manifest ────────────────────────────────────────────────────────────")

if 'RECORD_AUDIO' in manifest:
    ok("RECORD_AUDIO permission declared")
else:
    fail("RECORD_AUDIO permission missing from manifest")

if 'android:exported="true"' in manifest:
    ok("MainActivity exported=true")
else:
    fail("MainActivity not exported — app won't appear in launcher")

if 'mipmap/ic_launcher' in manifest:
    ok("Icon references mipmap resource")
else:
    fail("Icon not pointing to mipmap resource")

# ─────────────────────────────────────────────────────────────────────────────
# 3. BANNED PATTERNS (will cause build failure or runtime crash)
# ─────────────────────────────────────────────────────────────────────────────
print("\n── Banned patterns ─────────────────────────────────────────────────────")

BANNED = [
    ('drawWithCache',           'use drawBehind instead'),
    ('onDrawWithContent',       'use drawBehind instead'),
    ('private fun Double.roundToInt()', 'conflicts with kotlin.math.roundToInt'),
]

for name, content in contents.items():
    for pattern, reason in BANNED:
        if pattern in content:
            fail(f"{name}: contains '{pattern}' — {reason}")

ok("No banned patterns found") if not any(
    pattern in c for _, c in contents.items() for pattern, _ in BANNED
) else None

# ─────────────────────────────────────────────────────────────────────────────
# 4. COROUTINE SAFETY
# ─────────────────────────────────────────────────────────────────────────────
print("\n── Coroutine safety ────────────────────────────────────────────────────")

eng = contents['TimegrapherEngine.kt']
eng_lines = eng.split('\n')

# isActive is only directly available inside a coroutine builder (launch/async)
# In a suspend fun it must be accessed via coroutineContext.isActive or
# via a stored Job reference
for i, line in enumerate(eng_lines, 1):
    if re.search(r'\bisActive\b', line) and 'import' not in line and 'engineJob' not in line:
        fail(f"TimegrapherEngine.kt line {i}: bare 'isActive' in suspend fun — "
             f"use engineJob?.isActive == true instead")

if not any(re.search(r'\bisActive\b', l) and 'import' not in l and 'engineJob' not in l
           for l in eng_lines):
    ok("TimegrapherEngine: isActive used safely via engineJob reference")

# Check scope is Dispatchers.IO not Default for audio
if 'Dispatchers.IO' in eng:
    ok("TimegrapherEngine: audio runs on Dispatchers.IO")
else:
    fail("TimegrapherEngine: should use Dispatchers.IO for audio processing")

# ─────────────────────────────────────────────────────────────────────────────
# 5. RING BUFFER INTEGRITY
# ─────────────────────────────────────────────────────────────────────────────
print("\n── Ring buffer integrity ────────────────────────────────────────────────")

# waveRing: size must match bitmask
if 'FloatArray(512)' in eng and 'wavePos and 511' in eng:
    ok("waveRing: size 512 matches bitmask 511")
else:
    fail("waveRing: size/bitmask mismatch")

# AUTOCORR_WINDOW must be power of 2 for AND bitmask
match = re.search(r'AUTOCORR_WINDOW\s*=\s*(\d+)', eng)
if match:
    val = int(match.group(1))
    is_pow2 = val > 0 and (val & (val - 1)) == 0
    if is_pow2:
        ok(f"AUTOCORR_WINDOW={val} is power of 2 ({val/44100:.2f}s at 44100Hz)")
    else:
        fail(f"AUTOCORR_WINDOW={val} is NOT power of 2 — AND bitmask will corrupt indices")
else:
    fail("AUTOCORR_WINDOW not found in engine")

# AUTOCORR_UPDATE must be less than AUTOCORR_WINDOW
upd = re.search(r'AUTOCORR_UPDATE\s*=\s*SAMPLE_RATE\s*/\s*(\d+)', eng)
win = re.search(r'AUTOCORR_WINDOW\s*=\s*(\d+)', eng)
if upd and win:
    update_val = 44100 // int(upd.group(1))
    window_val = int(win.group(1))
    if update_val < window_val:
        ok(f"AUTOCORR_UPDATE={update_val} < AUTOCORR_WINDOW={window_val}")
    else:
        fail(f"AUTOCORR_UPDATE={update_val} >= AUTOCORR_WINDOW={window_val} — will never trigger")

# ─────────────────────────────────────────────────────────────────────────────
# 6. IMPORTS vs USAGE
# ─────────────────────────────────────────────────────────────────────────────
print("\n── Import coverage ─────────────────────────────────────────────────────")

IMPORT_CHECKS = [
    ('drawBehind',          'draw.drawBehind',       ['MainScreen.kt', 'DebugScreen.kt']),
    ('animateFloatAsState', 'animateFloatAsState',    ['Components.kt', 'DebugScreen.kt', 'WaveformCanvas.kt']),
    ('animateColorAsState', 'animateColorAsState',    ['Components.kt']),
    ('rememberScrollState', 'rememberScrollState',    ['MainScreen.kt', 'DebugScreen.kt']),
    ('verticalScroll',      'verticalScroll',         ['MainScreen.kt', 'DebugScreen.kt']),
    ('collectAsState',      'collectAsState',         ['MainScreen.kt', 'DebugScreen.kt']),
    ('remember {',          'runtime.remember',       ['WaveformCanvas.kt']),
]

for usage, req_import, check_files in IMPORT_CHECKS:
    for fname in check_files:
        c = contents[fname]
        imports = [l.strip() for l in c.split('\n') if l.strip().startswith('import')]
        if usage in c:
            covered = any(req_import in imp for imp in imports)
            if covered:
                ok(f"{fname}: '{usage}' covered by import")
            else:
                fail(f"{fname}: uses '{usage}' but missing import containing '{req_import}'")

# ─────────────────────────────────────────────────────────────────────────────
# 7. API CONTRACT: ViewModel ↔ Engine
# ─────────────────────────────────────────────────────────────────────────────
print("\n── API contract: ViewModel ↔ Engine ────────────────────────────────────")

vm = contents['TimegrapherViewModel.kt']

# Engine must be private
if 'private val engine' in vm:
    ok("ViewModel: engine is private")
else:
    fail("ViewModel: engine is public — UI can bypass ViewModel")

# Every engine.X call in ViewModel must exist in engine
vm_engine_calls = set(re.findall(r'engine\.(\w+)', vm))
for ref in sorted(vm_engine_calls):
    if ref in eng:
        ok(f"engine.{ref} exists")
    else:
        fail(f"engine.{ref} called by ViewModel but not found in engine")

# ─────────────────────────────────────────────────────────────────────────────
# 8. API CONTRACT: Screens ↔ ViewModel
# ─────────────────────────────────────────────────────────────────────────────
print("\n── API contract: Screens ↔ ViewModel ──────────────────────────────────")

screens_combined = contents['MainScreen.kt'] + contents['DebugScreen.kt']
screen_vm_calls = set(re.findall(r'viewModel\.(\w+)', screens_combined))

for ref in sorted(screen_vm_calls):
    if ref in vm:
        ok(f"viewModel.{ref} exists")
    else:
        fail(f"viewModel.{ref} called by screens but not in ViewModel")

# ─────────────────────────────────────────────────────────────────────────────
# 9. DATA CLASS FIELDS: MeasurementResult & DebugInfo
# ─────────────────────────────────────────────────────────────────────────────
print("\n── Data class field coverage ───────────────────────────────────────────")

result_fields_used = set(re.findall(r'result\.(\w+)', screens_combined)) - {'collectAsState'}
debug_fields_used  = set(re.findall(r'debug\.(\w+)',  screens_combined)) - {'collectAsState'}

for field in sorted(result_fields_used):
    if field in eng:
        ok(f"MeasurementResult.{field} exists")
    else:
        fail(f"MeasurementResult.{field} used in UI but not in engine")

for field in sorted(debug_fields_used):
    if field in eng:
        ok(f"DebugInfo.{field} exists")
    else:
        fail(f"DebugInfo.{field} used in UI but not in engine")

# ─────────────────────────────────────────────────────────────────────────────
# 10. THEME COLOURS
# ─────────────────────────────────────────────────────────────────────────────
print("\n── Theme colours ───────────────────────────────────────────────────────")

theme = contents['Theme.kt']
all_code = ''.join(contents.values())
color_defs = set(re.findall(r'val (\w+)\s*=\s*Color\(', theme))
color_refs  = set(re.findall(r'KargathraColors\.(\w+)', all_code))

for c in sorted(color_refs):
    if c in color_defs:
        ok(f"KargathraColors.{c} defined")
    else:
        fail(f"KargathraColors.{c} referenced but not defined in Theme")

# ─────────────────────────────────────────────────────────────────────────────
# 11. MAIN ACTIVITY
# ─────────────────────────────────────────────────────────────────────────────
print("\n── MainActivity ────────────────────────────────────────────────────────")

main = contents['MainActivity.kt']
checks = [
    ('RECORD_AUDIO' in main,         'RECORD_AUDIO runtime permission requested'),
    ('viewModels' in main,           'viewModels() delegate used'),
    ('MainScreen(' in main,          'MainScreen called'),
    ('KargathraTheme' in main,       'KargathraTheme applied'),
    ('hasPermission' in main or 'PermissionScreen' in main, 'Permission denied state handled'),
]
for condition, msg in checks:
    ok(msg) if condition else fail(msg)

# ─────────────────────────────────────────────────────────────────────────────
# 12. ICON ASSETS
# ─────────────────────────────────────────────────────────────────────────────
print("\n── Icon assets ─────────────────────────────────────────────────────────")

res_base = f'{BASE}/app/src/main/res'
densities = ['mipmap-mdpi', 'mipmap-hdpi', 'mipmap-xhdpi', 'mipmap-xxhdpi', 'mipmap-xxxhdpi']
for d in densities:
    path = f'{res_base}/{d}/ic_launcher.png'
    if os.path.exists(path):
        size = os.path.getsize(path)
        ok(f"{d}/ic_launcher.png exists ({size} bytes)")
    else:
        fail(f"{d}/ic_launcher.png missing")

logo_path = f'{res_base}/drawable/logo_kargathra.png'
if os.path.exists(logo_path):
    ok(f"drawable/logo_kargathra.png exists")
else:
    fail("drawable/logo_kargathra.png missing — in-app logo will break")

# ─────────────────────────────────────────────────────────────────────────────
# SUMMARY
# ─────────────────────────────────────────────────────────────────────────────
print("\n" + "="*70)
print(f"PASSED: {len(passed)}   FAILED: {len(issues)}")
print("="*70)

if issues:
    print(f"\n🔴 ISSUES — fix before zipping:\n")
    for i in issues:
        print(i)
    sys.exit(1)
else:
    print("\n✅ ALL CHECKS PASSED — safe to zip and deliver")
    sys.exit(0)
