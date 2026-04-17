#!/bin/bash
# ─────────────────────────────────────────────────────────────────────────────
# KARGATHRA & Co — Timegrapher
# VM Setup Script: installs Android build environment and builds the APK
#
# Usage:
#   chmod +x setup.sh
#   ./setup.sh
#
# Tested on: Ubuntu 22.04 LTS
# ─────────────────────────────────────────────────────────────────────────────

set -e  # Exit immediately on any error

# ── Colours for output ────────────────────────────────────────────────────────
RED='\033[0;31m'
GREEN='\033[0;32m'
GOLD='\033[0;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No colour

log()     { echo -e "${BLUE}[setup]${NC} $1"; }
success() { echo -e "${GREEN}[✓]${NC} $1"; }
warn()    { echo -e "${GOLD}[!]${NC} $1"; }
error()   { echo -e "${RED}[✗]${NC} $1"; exit 1; }

# ── Config ────────────────────────────────────────────────────────────────────
ANDROID_SDK_ROOT="$HOME/android-sdk"
CMDLINE_TOOLS_VERSION="11076708"
CMDLINE_TOOLS_URL="https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip"
ANDROID_API="34"
BUILD_TOOLS="34.0.0"
GRADLE_VERSION="8.6"
PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"

echo ""
echo -e "${GOLD}╔══════════════════════════════════════════╗${NC}"
echo -e "${GOLD}║   KARGATHRA & Co — Timegrapher Setup     ║${NC}"
echo -e "${GOLD}╚══════════════════════════════════════════╝${NC}"
echo ""

# ── Step 1: System dependencies ───────────────────────────────────────────────
log "Installing system dependencies..."
sudo apt-get update -qq
sudo apt-get install -y -qq \
    openjdk-17-jdk \
    wget \
    unzip \
    curl \
    git \
    adb \
    android-tools-adb

# Verify Java
JAVA_VERSION=$(java -version 2>&1 | head -1)
success "Java installed: $JAVA_VERSION"

# ── Step 2: Android SDK command line tools ────────────────────────────────────
log "Installing Android SDK command line tools..."

mkdir -p "$ANDROID_SDK_ROOT/cmdline-tools"

if [ ! -f "/tmp/cmdline-tools.zip" ]; then
    wget -q --show-progress "$CMDLINE_TOOLS_URL" -O /tmp/cmdline-tools.zip
fi

unzip -q -o /tmp/cmdline-tools.zip -d /tmp/cmdline-tools-extracted
mkdir -p "$ANDROID_SDK_ROOT/cmdline-tools/latest"
cp -r /tmp/cmdline-tools-extracted/cmdline-tools/* "$ANDROID_SDK_ROOT/cmdline-tools/latest/"
rm -rf /tmp/cmdline-tools-extracted

success "Command line tools installed at $ANDROID_SDK_ROOT"

# ── Step 3: Environment variables ─────────────────────────────────────────────
log "Setting environment variables..."

export ANDROID_HOME="$ANDROID_SDK_ROOT"
export ANDROID_SDK_ROOT="$ANDROID_SDK_ROOT"
export PATH="$PATH:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/build-tools/$BUILD_TOOLS"

# Persist to shell profile
PROFILE_FILE="$HOME/.bashrc"
if ! grep -q "ANDROID_HOME" "$PROFILE_FILE" 2>/dev/null; then
    cat >> "$PROFILE_FILE" << EOF

# Android SDK
export ANDROID_HOME="$ANDROID_HOME"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export PATH="\$PATH:\$ANDROID_HOME/cmdline-tools/latest/bin:\$ANDROID_HOME/platform-tools:\$ANDROID_HOME/build-tools/$BUILD_TOOLS"
EOF
    success "Environment variables added to $PROFILE_FILE"
else
    warn "Android environment variables already in $PROFILE_FILE — skipping"
fi

# ── Step 4: Accept licenses and install SDK packages ──────────────────────────
log "Accepting Android SDK licenses..."
yes | sdkmanager --licenses > /dev/null 2>&1 || true

log "Installing Android platform and build tools (this may take a few minutes)..."
sdkmanager \
    "platform-tools" \
    "platforms;android-$ANDROID_API" \
    "build-tools;$BUILD_TOOLS"

success "Android SDK packages installed"

# ── Step 5: Gradle wrapper ────────────────────────────────────────────────────
log "Setting up Gradle wrapper..."
cd "$PROJECT_DIR"

if [ ! -f "gradlew" ]; then
    log "Downloading Gradle $GRADLE_VERSION..."

    # Download Gradle distribution
    GRADLE_URL="https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip"
    wget -q --show-progress "$GRADLE_URL" -O /tmp/gradle.zip
    unzip -q -o /tmp/gradle.zip -d /tmp/gradle-dist
    GRADLE_BIN="/tmp/gradle-dist/gradle-${GRADLE_VERSION}/bin/gradle"
    chmod +x "$GRADLE_BIN"

    # Generate wrapper
    "$GRADLE_BIN" wrapper --gradle-version "$GRADLE_VERSION" --distribution-type bin
    success "Gradle wrapper created"
else
    success "Gradle wrapper already exists"
fi

chmod +x gradlew

# ── Step 6: Build the APK ─────────────────────────────────────────────────────
log "Building debug APK..."
echo ""
./gradlew assembleDebug --no-daemon
echo ""

APK_PATH="$PROJECT_DIR/app/build/outputs/apk/debug/app-debug.apk"

if [ -f "$APK_PATH" ]; then
    APK_SIZE=$(du -sh "$APK_PATH" | cut -f1)
    success "APK built successfully: $APK_PATH ($APK_SIZE)"
else
    error "Build failed — APK not found at expected path"
fi

# ── Step 7: Export the APK ───────────────────────────────────────────────────
echo ""
echo -e "${GOLD}─────────────────────────────────────────────${NC}"
echo -e "${GOLD}  Export APK${NC}"
echo -e "${GOLD}─────────────────────────────────────────────${NC}"
echo ""

# Copy APK to home directory with a friendly name for easy access
EXPORT_PATH="$HOME/timegrapher.apk"
cp "$APK_PATH" "$EXPORT_PATH"
success "APK copied to: $EXPORT_PATH"

# Get VM IP address
VM_IP=$(hostname -I | awk '{print $1}')

echo ""
echo "  ┌─────────────────────────────────────────┐"
echo "  │  APK ready to download                  │"
echo "  └─────────────────────────────────────────┘"
echo ""
echo "  Option 1 — Download via browser:"
echo "    Starting HTTP server on port 8080..."
echo "    Open in your browser:"
echo "    http://${VM_IP}:8080/timegrapher.apk"
echo ""
echo "  Option 2 — SCP from your local machine:"
echo "    scp $(whoami)@${VM_IP}:~/timegrapher.apk ~/Downloads/"
echo ""
echo "  Option 3 — If VM has a file manager/download UI:"
echo "    Browse to: $EXPORT_PATH"
echo ""
echo -e "${GOLD}─────────────────────────────────────────────${NC}"
echo -e "${GOLD}  Install on Pixel 8 Pro (no PC needed)${NC}"
echo -e "${GOLD}─────────────────────────────────────────────${NC}"
echo ""
echo "  1. Transfer timegrapher.apk to your phone:"
echo "     - Email it to yourself, or"
echo "     - Upload to Google Drive, or"
echo "     - Use Nearby Share from another Android device"
echo ""
echo "  2. On your Pixel 8 Pro:"
echo "     - Open the Files app"
echo "     - Tap the APK file"
echo "     - Tap 'Install' (allow unknown apps if prompted — one time only)"
echo "     - App appears as 'Timegrapher' in your app drawer"
echo ""

# Start HTTP server for easy download
# Runs in background — press Ctrl+C to stop
echo -e "${BLUE}[setup]${NC} Starting download server at http://${VM_IP}:8080/timegrapher.apk"
echo "        Press Ctrl+C to stop the server when done downloading."
echo ""
cd "$HOME" && python3 -m http.server 8080

# ── Summary ───────────────────────────────────────────────────────────────────
echo -e "${GOLD}─────────────────────────────────────────────${NC}"
echo -e "${GREEN}  Setup complete${NC}"
echo -e "${GOLD}─────────────────────────────────────────────${NC}"
echo ""
echo "  APK:       $APK_PATH"
echo "  Android:   API $ANDROID_API"
echo "  Build tools: $BUILD_TOOLS"
echo "  Gradle:    $GRADLE_VERSION"
echo ""
echo "  Useful commands:"
echo "    Rebuild:          ./gradlew assembleDebug"
echo "    Clean build:      ./gradlew clean assembleDebug"
echo "    Install on device: adb install -r $APK_PATH"
echo "    View device logs: adb logcat -s TimegrapherEngine"
echo ""
