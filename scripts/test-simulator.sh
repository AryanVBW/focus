#!/bin/zsh
# Runs every test in the iOS Simulator:
#   - FocusKit unit tests (schedules, DeviceActivity windows, stats, storage...)
#   - UI tests that drive the app (onboarding, Focus Mode, timer, Block tab,
#     Mindful Pause, Progress, Settings, Focus Browser)
#   - the Safari extension end-to-end test (turns the extension on in Settings,
#     then checks Shorts are removed in Safari)
# The Focus Browser and Safari tests load YouTube, so they need network access.
#
# Usage: scripts/test-simulator.sh ["iPhone 18 Pro"]
set -euo pipefail
cd "$(dirname "$0")/.."

DEVICE="${1:-iPhone 18 Pro}"
RESULTS="build/TestResults-$(date +%Y%m%d-%H%M%S).xcresult"
mkdir -p build

xcodebuild test \
  -project Focus.xcodeproj \
  -scheme Focus \
  -destination "platform=iOS Simulator,name=$DEVICE" \
  -resultBundlePath "$RESULTS" \
  CODE_SIGN_IDENTITY=- CODE_SIGN_STYLE=Manual DEVELOPMENT_TEAM=

echo "Results and screenshots: $RESULTS (open it in Xcode)"
