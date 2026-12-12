#!/bin/bash
set -x
mkdir -p shots
export ANDROID_AVD_HOME=$HOME/.android/avd
mkdir -p $ANDROID_AVD_HOME
export PATH=$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH
IMG='system-images;android-35;google_apis;x86_64'
yes | sdkmanager "$IMG" platform-tools emulator >/dev/null
echo no | avdmanager create avd -f -n t -k "$IMG" -d pixel_6
emulator -avd t -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -no-snapshot >shots/emulator.log 2>&1 &
timeout 180 adb wait-for-device || { cat shots/emulator.log; exit 1; }
for i in $(seq 1 120); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done
[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] || { cat shots/emulator.log; exit 1; }
sleep 30
# No animations, so the screen can settle for the text dump.
for k in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $k 0; done
adb install -r -g app/build/outputs/apk/debug/app-debug.apk || exit 1
adb logcat -c
adb shell am start -W -n com.netscope.app/.MainActivity
sleep 8
tapText() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  adb exec-out cat /sdcard/ui.xml | python3 -c '
import re,sys
want=sys.argv[1]
for n in re.findall(r"<node [^>]*>", sys.stdin.read()):
    a=dict(re.findall(r"([\w-]+)=\"([^\"]*)\"", n))
    if (a.get("text") or a.get("content-desc"))==want:
        x1,y1,x2,y2=map(int,re.findall(r"\d+",a["bounds"]))
        print((x1+x2)//2,(y1+y2)//2); break
' "$1" > /tmp/xy
  [ -s /tmp/xy ] && adb shell input tap $(cat /tmp/xy) || echo "NOT FOUND: $1"
}
shot() {
  adb exec-out screencap -p > shots/$1.png
  echo "=== SCREEN $1"
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  adb exec-out cat /sdcard/ui.xml | python3 -c '
import re,sys
for n in re.findall(r"<node [^>]*>", sys.stdin.read()):
    a=dict(re.findall(r"([\w-]+)=\"([^\"]*)\"", n))
    t=a.get("text") or a.get("content-desc")
    if t: print(a["bounds"], t)
'
}
# Five equal tabs inside the floating bar of a 1080x2400 screen.
tab() { adb shell input tap $((32 + 203 * $1 + 101)) 2220; }
shot 1-home
adb shell input swipe 540 1900 540 500 300; sleep 2
shot 1b-home-lower
tapText "Find my provider"; sleep 12
shot 1c-provider
tab 1; sleep 6; shot 2-devices-scanning; sleep 25; shot 2b-devices
tapText "10.0.2.15"; sleep 3; shot 2c-device-detail
adb shell input swipe 540 1900 540 600 300; sleep 2; shot 2d-device-lower
tapText "Ping, port scan and traceroute"; sleep 2; tapText "Ping"; sleep 14; shot 2e-tools-ping
tapText "Port scan"; sleep 10; shot 2f-tools-ports
tapText "Traceroute"; sleep 8; shot 2g-tools-trace
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
tab 2; sleep 6; shot 3-wifi
tab 3; sleep 2; adb shell input swipe 540 1900 540 900 300; sleep 2; shot 4-radar
adb shell input tap 540 1571; sleep 12; shot 4b-radar-scanning
adb shell input swipe 540 1900 540 600 300; sleep 25; shot 4c-radar-results
tab 4; sleep 3; shot 5-speed
tapText "Start test"; sleep 7; shot 5b-speed-running
sleep 25; shot 5c-speed-done
adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell am start -W -n com.netscope.app/.MainActivity; sleep 3; shot 6-resumed
adb logcat -d -b crash > shots/crash.txt
adb logcat -d AndroidRuntime:E '*:S' >> shots/crash.txt
echo '=== CRASHES'; cat shots/crash.txt
echo '=== END'
cp app/build/reports/lint-results-debug.txt shots/ 2>/dev/null
adb shell pidof com.netscope.app || echo "APP NOT RUNNING" >> shots/crash.txt
adb emu kill
exit 0
