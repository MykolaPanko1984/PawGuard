#!/usr/bin/env bash
set -euo pipefail

mkdir -p appium-results/logs appium-results/junit appium-results/screenshots

adb wait-for-device
adb devices
adb shell "command -v curl >/dev/null && curl -sS -o /dev/null -w 'Auth HTTP %{http_code}\n' http://10.0.2.2:9099/ || true"

# Start Appium 2 server and wait until ready on :4723
appium server --address 127.0.0.1 --port 4723 --log-timestamp > appium-results/logs/appium-server.log 2>&1 &
APPIUM_PID=$!
trap 'kill "$APPIUM_PID" 2>/dev/null || true' EXIT

for attempt in $(seq 1 30); do
  if curl -sf http://127.0.0.1:4723/status >/dev/null 2>&1; then
    echo "Appium 2 server is ready."
    break
  fi
  if [ "$attempt" -eq 30 ]; then
    echo "ERROR: Appium 2 server failed to start within 30s." >&2
    cat appium-results/logs/appium-server.log >&2 || true
    exit 1
  fi
  sleep 1
done

npm --prefix appium test
