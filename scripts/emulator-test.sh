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

# Attach to the WebView of one specific app. More than one WebView can be alive at
# the same time, so the socket is picked by the app's pid, never by order.
attach_devtools() {
  local pkg="$1"
  adb forward --remove-all >/dev/null 2>&1 || true
  local pid socket i
  for i in $(seq 1 15); do
    pid="$(adb shell pidof "$pkg" 2>/dev/null | tr -d '\r' | awk '{print $1}')"
    if [ -n "$pid" ]; then
      break
    fi
    sleep 2
  done
  if [ -z "$pid" ]; then
    echo "no running process for $pkg"
    return 1
  fi
  socket="webview_devtools_remote_$pid"
  if ! adb shell cat /proc/net/unix 2>/dev/null | grep -q "$socket"; then
    echo "no devtools socket $socket yet"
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
adb install -r dist/Qureo-1.1.3.apk
adb install -r dist/Qureo-Admin-1.1.3.apk

echo "== user app =="
adb shell am force-stop com.qureo.portal
adb shell am start -n com.qureo.portal/com.qureo.webapp.SplashActivity >/dev/null
sleep 0.35
shot "api${API}-01a-splash"
sleep 0.5
shot "api${API}-01b-splash"
sleep 8
shot "api${API}-02-user-home"
echo "== push token =="
adb logcat -d -s QureoPush:I | tail -5 || true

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
adb shell am force-stop com.qureo.portal
adb shell am force-stop com.qureo.portal.admin
adb shell am start -n com.qureo.portal.admin/com.qureo.webapp.SplashActivity >/dev/null
sleep 10
shot "api${API}-04-admin-login"

RESULT=0
if attach_devtools com.qureo.portal.admin; then
  python3 scripts/cdp.py wait-ready || true
  if python3 scripts/cdp.py login; then
    sleep 2
    shot "api${API}-05-admin-logged-in"
    echo "== restart the admin app =="
    adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
    sleep 4
    adb shell am force-stop com.qureo.portal.admin
    sleep 2
    adb shell am start -n com.qureo.portal.admin/com.qureo.webapp.SplashActivity >/dev/null
    sleep 10
    shot "api${API}-06-admin-after-restart"
    if attach_devtools com.qureo.portal.admin; then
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

echo "== notification test =="
# The account has to exist before the app tries to sign in with it.
bash scripts/notify-test.sh create "${TEST_USER_CODE:-900000123}" || true
adb shell am force-stop com.qureo.portal.admin
adb shell am force-stop com.qureo.portal
adb shell am start -n com.qureo.portal/com.qureo.webapp.SplashActivity >/dev/null
sleep 9
if attach_devtools com.qureo.portal; then
  python3 scripts/cdp.py user-login "${TEST_USER_CODE:-900000123}" || true
fi
# The app re-sends the token on a timer, so give it one round before triggering.
sleep 55
adb logcat -d -s QureoPush:I | tail -6 || true
bash scripts/notify-test.sh unlock "${TEST_USER_CODE:-900000123}" || true
sleep 25
adb shell cmd statusbar expand-notifications >/dev/null 2>&1 || true
sleep 4
shot "api${API}-08-notification"
adb shell cmd statusbar collapse >/dev/null 2>&1 || true
sleep 35
adb shell cmd statusbar expand-notifications >/dev/null 2>&1 || true
sleep 4
shot "api${API}-09-notification-late"
adb shell cmd statusbar collapse >/dev/null 2>&1 || true
sleep 1

shot "api${API}-07-final"
echo "== screenshots =="
ls -l "$SHOTS"
exit $RESULT
