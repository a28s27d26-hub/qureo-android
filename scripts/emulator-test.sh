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
adb install -r dist/Qureo-1.1.4.apk
adb install -r dist/Qureo-Admin-1.1.4.apk

echo "== user app =="
adb shell am force-stop com.qureo.portal
adb shell am start -n com.qureo.portal/com.qureo.webapp.SplashActivity >/dev/null
sleep 0.35
shot "api${API}-01a-splash"
sleep 0.5
shot "api${API}-01b-splash"
sleep 8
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
TEST_CODE="${TEST_USER_CODE:-900000321}"
# The account has to exist before the app signs in with it.
bash scripts/notify-test.sh create "$TEST_CODE" || true
# Start from a known level, so the two unlocks below always change something.
bash scripts/notify-test.sh unlock "$TEST_CODE" 1 || true
adb shell am force-stop com.qureo.portal.admin
adb shell am force-stop com.qureo.portal
adb shell am start -n com.qureo.portal/com.qureo.webapp.SplashActivity >/dev/null
sleep 9
if attach_devtools com.qureo.portal; then
  python3 scripts/cdp.py user-login "$TEST_CODE" || true
fi
# The app polls every 45 seconds; the first poll only records what is already there.
sleep 12
shot "api${API}-08-user-signed-in"
adb logcat -d -s QureoNotif:I | tail -4 || true

echo "== new chapter while the app is open =="
bash scripts/notify-test.sh unlock "$TEST_CODE" 7 || true
sleep 60
adb logcat -d -s QureoNotif:I | tail -6 || true
adb shell cmd statusbar expand-notifications >/dev/null 2>&1 || true
sleep 4
shot "api${API}-09-notification-app-open"
adb shell cmd statusbar collapse >/dev/null 2>&1 || true

echo "== new chapter while the app is closed =="
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
sleep 3
bash scripts/notify-test.sh unlock "$TEST_CODE" 12 || true
# Leaving the app schedules one quick check a minute later, which is what runs here.
echo "waiting for the background check"
sleep 100
adb logcat -d -s QureoNotif:I | tail -6 || true
adb shell cmd statusbar expand-notifications >/dev/null 2>&1 || true
sleep 4
shot "api${API}-10-notification-app-closed"
echo "== notification details =="
adb shell dumpsys notification --noredact 2>/dev/null | grep -A16 "pkg=com.qureo.portal" | head -40 || true
echo "== tap the notification =="
echo "screen: $(adb shell wm size 2>/dev/null | tr -d '\r') density: $(adb shell wm density 2>/dev/null | tr -d '\r')"
echo "focus before tap: $(adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus || true)"
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1 || true
COORDS="$(python3 scripts/tap-coords.py)"
if [ -z "$COORDS" ]; then COORDS="540 700"; fi
echo "tapping the notification at $COORDS"
adb shell input tap $COORDS >/dev/null 2>&1 || true
sleep 6
FOCUS="$(adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus || true)"
echo "focus after tap: $FOCUS"
case "$FOCUS" in
  *com.qureo.portal*)
    echo "the notification opened the app"
    ;;
  *)
    echo "tap missed, trying the keyboard"
    adb shell input keyevent 20 >/dev/null 2>&1 || true
    sleep 1
    adb shell input keyevent 66 >/dev/null 2>&1 || true
    sleep 6
    echo "focus after enter: $(adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus || true)"
    ;;
esac
shot "api${API}-11-opened-from-notification"
# Does input tapping work in this emulator at all? "Clear all" is a plain button.
adb shell input tap 994 1586 >/dev/null 2>&1 || true
sleep 4
echo "focus after clear-all tap: $(adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus || true)"
shot "api${API}-12-after-clear-all"
adb shell cmd statusbar collapse >/dev/null 2>&1 || true
sleep 1

shot "api${API}-07-final"
echo "== screenshots =="
ls -l "$SHOTS"
exit $RESULT
