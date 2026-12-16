#!/usr/bin/env bash
# Pixel 6. Restore the emulator's animation settings before the rest of the smoke suite.
set -eu
pkg=com.dasein.poryadok
settings=(animator_duration_scale transition_animation_scale window_animation_scale)
original=()
for key in "${settings[@]}"; do original+=("$(adb shell settings get global "$key" | tr -d '\r')"); done
restore() {
  for i in "${!settings[@]}"; do
    if [ "${original[i]}" = null ]; then adb shell settings delete global "${settings[i]}"
    else adb shell settings put global "${settings[i]}" "${original[i]}"; fi
  done
  adb shell am force-stop "$pkg"
}
trap restore EXIT
dump() {
  timeout 14 adb shell uiautomator dump /sdcard/motion.xml >/dev/null &&
    adb shell cat /sdcard/motion.xml | tr '>' '\n'
}
wait_for() {
  for try in 1 2 3 4; do
    dump > motion-ui.txt || true
    if grep -Eq "$1" motion-ui.txt; then return; fi
    sleep 1
  done
  echo "Missing UI: $1"
  adb exec-out screencap -p > shots/motion_failure.png
  exit 1
}
for key in "${settings[@]}"; do adb shell settings put global "$key" 1; done
adb shell am force-stop "$pkg"
# Both switch halves, saved style on cold launch and return to the original theme.
tap_match() {
  wait_for "$1"
  xy=$(grep -m1 "$1" motion-ui.txt | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' | awk 'NF==4{print int(($1+$3)/2),int(($2+$4)/2)}')
  test -n "$xy"
  adb shell input tap $xy
  sleep 2
}
adb shell am start -W -n "$pkg/.MainActivity" --es route appearance
tap_match 'content-desc="Сменить стиль'
wait_for 'text="(Ночной|Дневной) стиль"'
if grep -q 'text="Ночной стиль"' motion-ui.txt; then tap_match 'content-desc="Сменить стиль'; fi
wait_for 'text="Дневной стиль"'
adb exec-out screencap -p > shots/eclipse_day.png
tap_match 'content-desc="Сменить стиль'
wait_for 'text="Ночной стиль"'
adb exec-out screencap -p > shots/eclipse_night.png
tap_match 'text="Сохранить изменения"'
adb shell am force-stop "$pkg"
adb shell am start -W -n "$pkg/.MainActivity" --es route appearance
wait_for 'text="Ночной стиль"'
tap_match 'text="Выключить"'
wait_for 'text="Выберите стиль"'
tap_match 'text="Сохранить изменения"'
echo 'Eclipse smoke passed'
adb shell am force-stop "$pkg"
adb shell am start -W -n "$pkg/.MainActivity" --es route healthHub
sleep 3
wait_for 'text="[^"]*Шаги'
xy=$(grep -m1 'text="[^"]*Шаги' motion-ui.txt | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' | awk 'NF==4{print int(($1+$3)/2),int(($2+$4)/2)}')
test -n "$xy"
adb shell dumpsys gfxinfo "$pkg" reset >/dev/null
adb shell input tap $xy
sleep 2
wait_for 'шагов сегодня'
adb exec-out screencap -p > shots/motion_steps.png
adb shell input swipe 938 550 120 550 380
sleep 2
wait_for 'Сожжено|Базовый обмен'
adb exec-out screencap -p > shots/motion_energy.png
adb shell input keyevent KEYCODE_BACK
sleep 2
wait_for 'text="[^"]*Шаги'
adb shell dumpsys gfxinfo "$pkg" | grep -E 'Total frames rendered|Janky frames|percentile' || true
adb shell settings put global animator_duration_scale 0
adb shell am force-stop "$pkg"
adb shell am start -W -n "$pkg/.MainActivity" --es route steps
sleep 2
wait_for 'шагов сегодня'
adb shell input swipe 938 550 120 550 380
sleep 2
wait_for 'Сожжено|Базовый обмен'
echo 'Motion smoke passed'
