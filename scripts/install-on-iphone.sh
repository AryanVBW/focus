#!/bin/zsh
# Builds Focus and installs it on the iPhone connected to this Mac.
#
#   scripts/install-on-iphone.sh            pick the version from your Apple account
#   scripts/install-on-iphone.sh full       full app (needs a paid developer account)
#   scripts/install-on-iphone.sh free       Focus Free (works with a free Apple ID)
#
# Before the first run:
#   1. Xcode → Settings → Accounts → + → sign in with your Apple ID.
#   2. iPhone: Settings → Privacy & Security → Developer Mode → On, and connect it by cable.
# Optional environment variables: FOCUS_TEAM_ID, FOCUS_BUNDLE_ID (if the bundle ID is taken).
set -euo pipefail
cd "$(dirname "$0")/.."
export DEVELOPER_DIR="${DEVELOPER_DIR:-/Applications/Xcode.app/Contents/Developer}"

# --- The iPhone ---------------------------------------------------------------
xcrun devicectl list devices --json-output /tmp/focus-devices.json >/dev/null 2>&1 || true
DEVICE=$(python3 - <<'EOF'
import json
try:
    devices = json.load(open('/tmp/focus-devices.json'))['result']['devices']
except Exception:
    devices = []
for d in devices:
    hw = d.get('hardwareProperties', {})
    cp = d.get('connectionProperties', {})
    if hw.get('platform') == 'iOS' and hw.get('reality') != 'simulated':
        print(hw.get('udid', '') + '|' + d.get('deviceProperties', {}).get('name', 'iPhone') + '|' + str(cp.get('pairingState', '')))
        break
EOF
)
if [[ -z "$DEVICE" ]]; then
  echo "No iPhone found. Connect it with a cable, unlock it and tap Trust." >&2
  exit 1
fi
UDID="${DEVICE%%|*}"
NAME=$(echo "$DEVICE" | cut -d'|' -f2)
PAIRING=$(echo "$DEVICE" | cut -d'|' -f3)
echo "iPhone: $NAME ($UDID)"
if [[ "$PAIRING" != "paired" ]]; then
  echo "Pairing with the iPhone. Unlock it and tap Trust if it asks…"
  if ! xcrun devicectl manage pair --device "$UDID" >/dev/null 2>&1; then
    echo "The iPhone isn't trusted yet. Unlock it, tap Trust This Computer, enter the passcode, then run this again." >&2
    exit 1
  fi
fi

# --- The Apple account (signed in to Xcode) -------------------------------------
TEAM_INFO=$(python3 - <<'EOF'
import plistlib, subprocess
try:
    prefs = plistlib.loads(subprocess.check_output(['defaults', 'export', 'com.apple.dt.Xcode', '-']))
except Exception:
    prefs = {}
teams = []
# Xcode 15 and later use the first key, older versions the second.
for key in ('IDEProvisioningTeamByIdentifier', 'IDEProvisioningTeams'):
    for account_teams in (prefs.get(key) or {}).values():
        for team in account_teams:
            teams.append((bool(team.get('isFreeProvisioningTeam', False)), team.get('teamID', ''), team.get('teamName', '')))
# Prefer a paid team.
teams.sort(key=lambda t: t[0])
if teams:
    free, team_id, name = teams[0]
    print(f"{team_id}|{'free' if free else 'paid'}|{name}")
EOF
)
TEAM="${FOCUS_TEAM_ID:-${TEAM_INFO%%|*}}"
if [[ -z "$TEAM" ]]; then
  echo "No Apple account in Xcode. Open Xcode → Settings → Accounts, sign in, then run this again." >&2
  exit 1
fi
KIND=$(echo "$TEAM_INFO" | cut -d'|' -f2)
echo "Team: $(echo "$TEAM_INFO" | cut -d'|' -f3) ($TEAM, ${KIND:-unknown} account)"

# --- Which version -----------------------------------------------------------------
VARIANT="${1:-}"
if [[ -z "$VARIANT" ]]; then
  [[ "$KIND" == "free" ]] && VARIANT=free || VARIANT=full
fi
if [[ "$VARIANT" == "full" && "$KIND" == "free" ]]; then
  echo "A free Apple ID can't sign the Screen Time features. Use: scripts/install-on-iphone.sh free" >&2
  exit 1
fi

if [[ "$VARIANT" == "free" ]]; then
  PROJECT=Free/FocusFree.xcodeproj; SCHEME=FocusFree
  if [[ ! -d "$PROJECT" ]]; then
    echo "Generating the Focus Free project (needs XcodeGen)…"
    xcodegen generate --spec Free/project.yml --quiet
  fi
  echo "Installing Focus Free (no app blocking, schedules or limits)."
else
  PROJECT=Focus.xcodeproj; SCHEME=Focus
  echo "Installing the full app."
fi

# --- Build and sign ----------------------------------------------------------------------
APP=build/device/Build/Products/Debug-iphoneos/Focus.app
LOG=build/device-build.log
mkdir -p build

build() {
  # Never install an app left over from an earlier build.
  rm -rf "$APP"
  local extra=()
  [[ -n "${FOCUS_BUNDLE_ID:-}" ]] && extra+=("FOCUS_BUNDLE_ID=$FOCUS_BUNDLE_ID")
  xcodebuild -project "$PROJECT" -scheme "$SCHEME" -configuration Debug \
    -destination "id=$UDID" -derivedDataPath build/device \
    -allowProvisioningUpdates -allowProvisioningDeviceRegistration \
    FOCUS_DEVELOPMENT_TEAM="$TEAM" "${extra[@]}" build > "$LOG" 2>&1
}

echo "Building and signing. This takes a few minutes."
echo "If your Mac asks to let codesign use a key in your keychain, enter your Mac password and click Always Allow."
if ! build; then
  # Bundle IDs and App Groups are unique across all Apple accounts. If someone
  # else registered ours, retry once with one that includes the team ID.
  if [[ -z "${FOCUS_BUNDLE_ID:-}" ]] && grep -qiE "not available|cannot be registered" "$LOG"; then
    FOCUS_BUNDLE_ID="com.${(L)TEAM}.focus"
    echo "That bundle ID belongs to another developer. Trying $FOCUS_BUNDLE_ID instead…"
    build || true
  fi
fi
if [[ ! -d "$APP" ]] || ! grep -q "BUILD SUCCEEDED" "$LOG"; then
  echo "The build failed:" >&2
  grep -E "error:" "$LOG" | sort -u | head -20 >&2 || true
  echo "Full log: $LOG" >&2
  exit 1
fi
BUNDLE_ID=$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$APP/Info.plist")
echo "Built $BUNDLE_ID."

# --- Install and open ----------------------------------------------------------------------
xcrun devicectl device install app --device "$UDID" "$APP"
if ! xcrun devicectl device process launch --device "$UDID" "$BUNDLE_ID" >/dev/null 2>&1; then
  echo
  echo "Installed. iOS needs you to trust the developer before the first launch:"
  echo "  iPhone → Settings → General → VPN & Device Management → your Apple ID → Trust"
  echo "Then open Focus from the Home Screen."
else
  echo "Installed and opened Focus on the iPhone."
fi
[[ "$VARIANT" == "free" ]] && echo "Free installs stop working after 7 days: run this script again to renew."
exit 0
