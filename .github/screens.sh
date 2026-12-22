#!/bin/bash
# Runs the demo on the emulator, taps through it and saves screenshots and any crash.
mkdir -p screens
A=com.gcurtis79.gridiron
shot() { adb exec-out screencap -p > "screens/$1.png"; }
# Taps the control whose text or description matches.
tap() {
  adb shell rm -f /sdcard/ui.xml
  for i in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml 2>&1 | grep -q 'dumped to' && break
  done
  adb shell cat /sdcard/ui.xml > screens/ui.xml
  read -r x y < <(python3 - "$1" <<'P'
import re, sys
s = open('screens/ui.xml', encoding='utf8').read()
for n in re.findall(r'<node[^>]*>', s):
    # Dialog buttons are drawn in capitals, so ignore case.
    w, m = sys.argv[1].lower(), n.lower()
    if f'text="{w}"' in m or f'content-desc="{w}"' in m:
        a, b, c, d = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups())
        print((a + c) // 2, (b + d) // 2); break
P
)
  echo "tap '$1' at ${x:-NOT FOUND} $y" >> screens/log.txt
  [ -n "$x" ] && adb shell input tap "$x" "$y"
}
adb install -r Grid-Iron-test.apk
adb logcat -c
adb shell settings put global hide_error_dialogs 1
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
sleep 20
adb shell am start -W -n $A/.MainActivity; sleep 5; shot 0-safety
tap "I understand"; sleep 2; shot 1-connect
tap "About and safety"; sleep 2; shot 1b-about
tap "Close"; sleep 1
tap "Find my iron"; sleep 3; shot 2-permission
tap "Allow"; sleep 4; shot 2b-searching
adb shell am force-stop $A
adb shell am start -W -n $A/.MainActivity --ez demo true; sleep 10; shot 3-heating
sleep 15; adb shell input tap 954 1048; sleep 5; shot 4-control
adb shell input tap 540 650; sleep 6; shot 4b-off
adb shell input tap 954 1048; sleep 2; shot 4c-off-raised
adb shell input tap 540 650; sleep 12; shot 4d-on-again
adb shell input tap 770 208; sleep 3; shot 4e-fahrenheit
adb shell input tap 954 1048; sleep 8; shot 4f-fahrenheit-up
# Presets: a short hold stores, a long hold stores and names, a tap selects.
adb shell input tap 770 208; sleep 1
adb shell input swipe 204 1200 204 1200 1000; sleep 1; shot 9a-preset-stored
adb shell input tap 954 1048; sleep 1
adb shell input swipe 540 1200 540 1200 2300
# Letters typed while the keyboard is still opening get lost, so wait for it.
for i in $(seq 1 20); do
  adb shell dumpsys input_method | grep -q 'mInputShown=true' && break; sleep 1
done
sleep 5; shot 9b-preset-label
adb shell input text Leadfree; sleep 5; shot 9b2-typed-fast
adb shell input keyevent ENTER; sleep 4; shot 9c-preset-named
adb shell input swipe 876 1200 876 1200 2300; sleep 3
for c in S M D space w o r k; do
  if [ $c = space ]; then adb shell input keyevent SPACE; else adb shell input text $c; fi; sleep 1
done
sleep 2; shot 9e-typed-slowly
adb shell input keyevent ENTER; sleep 4; shot 9f-second-named
adb shell input tap 204 1200; sleep 3; shot 9d-preset-tapped
adb shell am force-stop $A
adb shell am start -W -n $A/.MainActivity --ez demo true --ez settings true; sleep 4; shot 5-settings
tap "Raise Boost temperature"; sleep 1; shot 6-changed
tap "Save to iron"; sleep 1; shot 6-saved
adb shell input swipe 540 1700 540 400 300; sleep 3; shot 7-settings-more
adb shell input keyevent HOME; sleep 2; adb shell input swipe 540 1900 540 500 300; sleep 4; shot 8-launcher
adb logcat -d -b crash > screens/crash.txt
adb logcat -d AndroidRuntime:E '*:S' >> screens/crash.txt
exit 0
