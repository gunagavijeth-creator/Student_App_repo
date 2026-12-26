#!/usr/bin/env bash
set -euo pipefail
package=org.steadyschool.present.preview
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb logcat -c
adb shell am start -W -S -n "$package/org.steadyschool.present.MainActivity"
for attempt in {1..10}; do
    sleep 2
    if ! adb shell pidof "$package"; then break; fi
    adb shell uiautomator dump /sdcard/window.xml || continue
    if adb exec-out cat /sdcard/window.xml | grep -F 'Welcome back' > /dev/null; then
        sleep 3
        adb shell pidof "$package"
        echo "The sign-in screen rendered and the app stayed open."
        exit 0
    fi
done
adb logcat -d -b crash
adb shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' || true
exit 1
