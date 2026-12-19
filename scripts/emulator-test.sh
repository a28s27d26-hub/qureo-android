#!/usr/bin/env bash
# Installs both APKs on the emulator, drives them, and captures screenshots.
set -uo pipefail

API="${1:-30}"
SHOTS="shots"
mkdir -p "$SHOTS"

shot() {
  adb exec-out screencap -p > "$SHOTS/$1.png" 2>/dev/null || true
}

wait_boot() {
  adb wait-for-device
  for _ in $(seq 1 120); do
    if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then
      return 0
    fi
    sleep 2
  done
  echo "emulator did not finish booting"
  return 1
}

attach_devtools() {
  adb forward --remove-all >/dev/null 2>&1 || true
  local socket
  socket="$(adb shell cat /proc/net/unix 2>/dev/null | grep -o 'webview_devtools_remote_[0-9]*' | head -1 | tr -d '\r')"
  if [ -z "$socket" ]; then
    echo "no webview devtools socket found"
    return 1
  fi
  echo "attaching to $socket"
  adb forward tcp:9222 "localabstract:$socket" >/dev/null
  return 0
}

wait_boot || exit 1
adb shell settings put global window_animation_scale 0 >/dev/null 2>&1 || true
adb shell settings put global transition_animation_scale 0 >/dev/null 2>&1 || true
adb shell settings put global animator_duration_scale 0 >/dev/null 2>&1 || true
adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
sleep 2

echo "== install =="
adb install -r dist/Qureo-1.0.0.apk
adb install -r dist/Qureo-Admin-1.0.0.apk

echo "== user app =="
adb shell am force-stop com.qureo.portal
adb shell am start -n com.qureo.portal/com.qureo.webapp.SplashActivity >/dev/null
sleep 3
shot "api${API}-01-user-splash"
sleep 7
shot "api${API}-02-user-home"

echo "== offline screen =="
adb shell cmd connectivity airplane-mode enable >/dev/null 2>&1 || true
sleep 2
adb shell am force-stop com.qureo.portal
adb shell am start -n com.qureo.portal/com.qureo.webapp.SplashActivity >/dev/null
sleep 6
shot "api${API}-03-user-offline"
adb shell cmd connectivity airplane-mode disable >/dev/null 2>&1 || true
sleep 4
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true

echo "== admin app =="
adb shell am force-stop com.qureo.portal.admin
adb shell am start -n com.qureo.portal.admin/com.qureo.webapp.SplashActivity >/dev/null
sleep 10
shot "api${API}-04-admin-login"

RESULT=0
if attach_devtools; then
  python3 scripts/cdp.py wait-ready || true
  if python3 scripts/cdp.py login; then
    sleep 2
    shot "api${API}-05-admin-logged-in"
    echo "== restart the admin app =="
    adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
    sleep 2
    adb shell am force-stop com.qureo.portal.admin
    sleep 2
    adb shell am start -n com.qureo.portal.admin/com.qureo.webapp.SplashActivity >/dev/null
    sleep 10
    shot "api${API}-06-admin-after-restart"
    if attach_devtools; then
      if ! python3 scripts/cdp.py session-check; then
        RESULT=1
      fi
    else
      RESULT=1
    fi
  else
    echo "sign-in step failed"
    RESULT=1
  fi
else
  echo "could not attach to the WebView for the sign-in check"
  RESULT=1
fi

shot "api${API}-07-final"
echo "== screenshots =="
ls -l "$SHOTS"
exit $RESULT
