#!/usr/bin/env bash
# Устанавливает APK на эмулятор, заполняет примером, открывает экраны и снимает скриншоты.
set -x
PKG=com.dasein.poryadok
mkdir -p shots
# Проверка обновления: сначала ставим предыдущий выпуск с примером данных, потом новую сборку поверх.
curl -sSL -o old.apk https://github.com/dasein00/outfit-creator/releases/download/android-v1.0.20/DASEIN.apk || true
if [ -s old.apk ]; then
  adb install old.apk
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
  adb shell am start -W -n $PKG/.MainActivity --ez demo true
  sleep 20
  adb exec-out screencap -p > shots/00_old_version.png
  adb shell am force-stop $PKG
fi
adb logcat -c
adb install -r apk/DASEIN.apk
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
# Погода: разрешение на геолокацию и точка на карте (Ереван), чтобы экран не ждал системного диалога.
adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION || true
adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION || true
adb emu geo fix 44.51 40.18 || true

adb shell am start -W -n $PKG/.MainActivity --ez demo true
sleep 15
adb exec-out screencap -p > shots/00_today.png

tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  xy=$(adb shell cat /sdcard/ui.xml 2>/dev/null | tr '>' '\n' | grep -m1 -F "text=\"$1\"" | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' | awk 'NF==4{print int(($1+$3)/2), int(($2+$4)/2)}')
  if [ -n "$xy" ]; then adb shell input tap $xy; else echo "не найдено: $1"; fi
  sleep 3
}
# Рукоделие: ручки в картинах по номерам и алмазная мозаика с кодами цветов на схеме (фото — нарисованная картинка).
tap_desc() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  xy=$(adb shell cat /sdcard/ui.xml 2>/dev/null | tr '>' '\n' | grep -m1 -E "content-desc=\"$1" | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' | awk 'NF==4{print int(($1+$3)/2), int(($2+$4)/2)}')
  if [ -n "$xy" ]; then adb shell input tap $xy; else echo "не найдено: $1"; fi
  sleep 3
}
adb shell settings put global hide_error_dialogs 1 || true
adb shell input keyevent KEYCODE_BACK
timeout 225 bash .github/scripts/motion.sh || { echo "::error::Motion smoke failed"; exit 1; }
# Проверяем загрузку локальной 3D-модели и горизонтальный жест внутри вкладки «Замеры».
adb shell "am start -n $PKG/.MainActivity --es route 'health?tab=2'"
orbit_node() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || return 1
  adb shell cat /sdcard/ui.xml | tr '>' '\n' | grep -m1 -F 'content-desc="Модель тела в 3D,'
}
figure=""
for attempt in $(seq 1 10); do
  figure=$(orbit_node) && break
  sleep 2
done
if [ -z "$figure" ]; then echo "3D-модель не загрузилась"; exit 1; fi
read -r x1 x2 y <<< "$(echo "$figure" | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' | awk '{print int($1+($3-$1)*.2),int($1+($3-$1)*.8),int(($2+$4)/2)}')"
adb exec-out screencap -p > shots/00_body_3d_front.png
adb shell input swipe "$x1" "$y" "$x2" "$y" 600
sleep 1
turned=$(orbit_node)
if ! echo "$turned" | grep -Eq 'Модель тела в 3D, [1-9][0-9]*°'; then echo "Жест не повернул 3D-модель"; exit 1; fi
adb exec-out screencap -p > shots/00_body_3d_turned.png
echo "3D gesture passed"
adb push .github/scripts/fixtures/craft_photo.png /sdcard/Pictures/craft_photo.png
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/craft_photo.png
adb shell "am start -n $PKG/.MainActivity --es route 'craft'"
sleep 6
tap_text "Картины по номерам"
tap_text "Цветные ручки"
adb shell input swipe 540 1700 540 900 600
sleep 2
adb exec-out screencap -p > shots/00_craft_1_pens.png
adb shell input swipe 540 700 540 2000 300
sleep 1
adb shell input swipe 540 700 540 2000 300
sleep 1
tap_text "Алмазная мозаика"
tap_desc "Новая схема"
sleep 3
adb exec-out screencap -p > shots/00_craft_2_picker.png
tap_desc "(Photo|Фото|Media)"
sleep 8
adb exec-out screencap -p > shots/00_craft_3_mosaic.png
adb shell input swipe 540 1800 540 1100 600
sleep 2
adb exec-out screencap -p > shots/00_craft_4_mosaic_table.png
tap_text "Выкладывать"
sleep 3
adb exec-out screencap -p > shots/00_craft_5_work.png
adb shell input keyevent KEYCODE_BACK
adb shell am force-stop $PKG
adb shell am start -W -n $PKG/.MainActivity
sleep 5

# Тенденции веса: плашка во вкладке «Вес», подробный раздел, свайп показателей, история.
adb shell settings put global hide_error_dialogs 1 || true
adb shell input keyevent KEYCODE_BACK
adb shell "am start -n $PKG/.MainActivity --es route 'health?tab=1'"
sleep 6
adb shell input swipe 540 1700 540 900 600
sleep 2
adb exec-out screencap -p > shots/00_trend_1_card.png
adb shell "am start -n $PKG/.MainActivity --es route 'weightTrend'"
sleep 6
adb exec-out screencap -p > shots/00_trend_2_screen.png
tap_text "Месяц"
adb exec-out screencap -p > shots/00_trend_2_month.png
tap_text "Год"
tap_text "+"
tap_text "+"
adb exec-out screencap -p > shots/00_trend_2_year_zoom.png
tap_text "Неделя"
adb shell input swipe 540 1800 540 800 600
sleep 2
adb exec-out screencap -p > shots/00_trend_3_carousel.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
cy=$(adb shell cat /sdcard/ui.xml 2>/dev/null | tr '>' '\n' | grep -m1 -F 'text="ИМТ"' | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\2 \4/' | awk 'NF==2{print int(($1+$2)/2)}')
if [ -n "$cy" ]; then adb shell input swipe 900 $cy 200 $cy 250; sleep 3; fi
adb exec-out screencap -p > shots/00_trend_4_swiped.png
adb shell input swipe 540 1800 540 700 600
sleep 2
adb exec-out screencap -p > shots/00_trend_5_analysis.png
tap_text "Исторические записи"
adb exec-out screencap -p > shots/00_trend_6_history.png
adb shell input keyevent KEYCODE_BACK

# Ровные ряды плашек — в начале, пока эмулятор жив.
# Системные окна эмулятора («Pixel Launcher не отвечает») закрывают снимки — прячем их.
adb shell settings put global hide_error_dialogs 1 || true
adb shell input keyevent KEYCODE_BACK
adb shell am start -n $PKG/.MainActivity --es route "tutor"
sleep 6
tap_text "Сохранить"
adb exec-out screencap -p > shots/00_even_tutor_ready.png
for r in finance healthHub appearance "tutorCards" "health?tab=0" "wellbeing?tab=2" "review" "today"; do
  adb shell "am start -n $PKG/.MainActivity --es route '$r'"
  sleep 5
  adb exec-out screencap -p > "shots/00_even_$(echo "$r" | tr '?=/' '___').png"
done
adb shell input swipe 540 1800 540 600 400
sleep 2
adb exec-out screencap -p > shots/00_even_today_scrolled.png

routes=(
  "tasks" "calendar" "finance" "more" "habits" "goals"
  "health?tab=0" "health?tab=1" "health?tab=2" "health?tab=3" "health?tab=4" "health?tab=5"
  "wellbeing?tab=0" "wellbeing?tab=1" "wellbeing?tab=2"
  "notes" "tops" "top/1" "wardrobe" "outfits" "wheel" "review" "settings" "search"
  "finance?tab=1" "finance?tab=2" "finance?tab=3" "finance?tab=4" "finance?tab=5" "finance?tab=6" "calendar?tab=1"
  "task/1" "txn/0" "habit/1" "habitEdit/0" "goal/1" "event/1" "note/2"
  "recipes" "recipes?tab=1&mode=0" "recipes?tab=1&mode=1" "recipes?tab=1&mode=2" "recipes?tab=2" "recipes?tab=3"
  "recipe/1" "recipe/20" "recipeEdit/0" "menuCreate" "presets" "preset/1" "shopping" "cookHistory"
  "steps" "sber" "finNotebook"
  "health?tab=1" "wellbeing?tab=1" "habitEdit/1" "tasks" "tops"
  "healthHub" "plan?tab=0" "plan?tab=1" "plan?tab=2" "topsHub?tab=0" "topsHub?tab=1" "topsHub?tab=2" "topsHub?tab=3"
  "media/0?kind=0" "media/1?kind=0" "mediaSearch?kind=0" "mediaSearch?kind=2" "recipe/5" "health?tab=0"
  "bodyDetail/0" "weightTrend" "bodyCompare" "kpImport?kind=0" "topsHub?tab=0" "recipeEdit/1"
  "bodyScience" "widgetEditor" "plan?tab=2" "notes" "page/1" "page/2"
  "training?tab=0" "training?tab=1" "training?tab=2" "training?tab=3" "trainingPlan/1" "exercise/1" "session/1"
  "calendar?tab=2" "holiday/ru_newyear" "holiday/arm_vardavar" "health?tab=2" "bodyScience" "weightTrend" "recipe/3" "recipe/140" "recipe/170" "weather" "widgetEditor" "smallTalk" "sber" "tasks" "backup" "steps" "craft" "pressure" "tutor" "tutorWords" "tutorDict" "tutorTranslate?tab=0" "tutorTranslate?tab=1" "calendar?tab=3" "calendar?tab=4" "likes" "craftMine" "craftPbn" "craftPencils" "iconManager" "training?tab=4" "whatToCook" "tutorCards" "tutorChat?tab=0" "tutorChat?tab=1" "mediaLink" "finImport" "finAi" "finInfo" "appearance" "reader" "readerBook/1" "readerBook/2" "readerNotes" "uiTexts"
)
i=1
for r in "${routes[@]}"; do
  # Проверяем независимые глубокие ссылки сериями, без накопления сотни экранов в стеке.
  if (( (i - 1) % 18 == 0 )); then
    adb shell am force-stop "$PKG" || exit 1
  fi
  adb shell "am start -n $PKG/.MainActivity --es route '$r'"
  sleep 4
  name=$(printf "%02d_%s" "$i" "$(echo "$r" | tr '?=/' '___')")
  if ! timeout 18 adb exec-out screencap -p > "shots/$name.png" || [ ! -s "shots/$name.png" ]; then
    echo "::error::No emulator screenshot at $name"
    exit 1
  fi
  i=$((i + 1))
done

# Читалка: книга, следующая страница, меню, PDF.
adb shell am start -n $PKG/.MainActivity --es route "readerBook/1"
sleep 6
adb exec-out screencap -p > shots/89_reader.png
adb shell input tap 1000 1300
sleep 2
adb exec-out screencap -p > shots/89_reader_next.png
adb shell input tap 540 1300
sleep 2
adb exec-out screencap -p > shots/89_reader_menu.png
adb shell input keyevent KEYCODE_BACK
sleep 1
adb shell am start -n $PKG/.MainActivity --es route "readerBook/2"
sleep 6
adb exec-out screencap -p > shots/89_reader_pdf.png

adb shell am start -n $PKG/.MainActivity --es route "wardrobe"
sleep 3
adb shell input tap 385 1980
sleep 3
adb exec-out screencap -p > shots/99_wardrobe_tap.png

# Мастер нового рецепта: шаг «Ингредиенты» и выбор из базы.
adb shell am start -n $PKG/.MainActivity --es route "recipeEdit/0"
sleep 3
adb shell input text "Test"
adb exec-out screencap -p > shots/98_recipe_wizard.png

# Выбор иллюстрации рецепта: окно на весь экран с сеткой картинок.
adb shell am start -n $PKG/.MainActivity --es route "recipeEdit/1"
sleep 4
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
b=$(adb shell cat /sdcard/ui.xml | grep -o 'text="Иллюстрация"[^>]*bounds="[^"]*"' | grep -o 'bounds="[^"]*"' | head -1 | grep -o '[0-9]\+' | tr '\n' ' ')
if [ -n "$b" ]; then set -- $b; adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep 3; fi
adb exec-out screencap -p > shots/95_illustration_picker.png

# Добавить вес: кнопки шага на одной строке.
adb shell am start -n $PKG/.MainActivity --es route "health?tab=1"
sleep 4
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
b=$(adb shell cat /sdcard/ui.xml | grep -o 'text="+ Взвешивание"[^>]*bounds="[^"]*"' | grep -o 'bounds="[^"]*"' | head -1 | grep -o '[0-9]\+' | tr '\n' ' ')
if [ -n "$b" ]; then set -- $b; adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep 3; fi
adb exec-out screencap -p > shots/94_add_weight.png

# Погода: даём эмулятору координаты несколько раз и ждём загрузки прогноза.
adb shell am start -n $PKG/.MainActivity --es route "weather"
for k in 1 2 3 4 5 6; do adb emu geo fix 44.51 40.18 || true; sleep 4; done
adb exec-out screencap -p > shots/90_weather_loaded.png
adb shell input swipe 540 1700 540 500 400
sleep 2
adb exec-out screencap -p > shots/90_weather_loaded_2.png

# Праздники: раскрыть первый праздник в списке (нажатие по строке со стрелкой ▾).
adb shell am start -n $PKG/.MainActivity --es route "calendar?tab=2"
sleep 4
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
b=$(adb shell cat /sdcard/ui.xml | grep -o 'text="▾"[^>]*bounds="[^"]*"' | grep -o 'bounds="[^"]*"' | head -1 | grep -o '[0-9]\+' | tr '\n' ' ')
if [ -n "$b" ]; then set -- $b; adb shell input tap $(( ($1 + $3) / 2 - 300 )) $(( ($2 + $4) / 2 )); sleep 3; fi
adb exec-out screencap -p > shots/92_holiday_expanded.png
adb shell input swipe 540 1700 540 700 400
sleep 2
adb exec-out screencap -p > shots/92_holiday_expanded_2.png

# Рецепт: ссылка «Добавить видео рецепта» прокручивает к разделу видео.
adb shell am start -n $PKG/.MainActivity --es route "recipe/3"
sleep 4
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
b=$(adb shell cat /sdcard/ui.xml | grep -o 'text="▶ [^"]*"[^>]*bounds="[^"]*"' | grep -o 'bounds="[^"]*"' | head -1 | grep -o '[0-9]\+' | tr '\n' ' ')
if [ -n "$b" ]; then set -- $b; adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep 3; fi
adb exec-out screencap -p > shots/91_recipe_videos.png

# Главная: метрики под первым экраном и плашка фактов внизу.
adb shell am force-stop $PKG
adb shell am start -W -n $PKG/.MainActivity
sleep 6
adb shell input swipe 540 1700 540 700 400
sleep 2
adb exec-out screencap -p > shots/96_today_metrics.png
for k in 1 2 3 4 5 6 7 8; do adb shell input swipe 540 1900 540 300 200; sleep 1; done
sleep 2
adb exec-out screencap -p > shots/97_today_facts.png

# Отчёт весов «Поделиться» → DASEIN: настоящее распознавание на устройстве (цифры в картинке вымышленные).
adb push .github/scripts/fixtures/scale_report.png /sdcard/Pictures/scale_report.png
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/scale_report.png
sleep 5
id=$(adb shell content query --uri content://media/external/images/media --projection _id:_display_name | grep scale_report | grep -o '_id=[0-9]*' | head -1 | cut -d= -f2)
adb shell am force-stop $PKG
adb shell am start -n $PKG/.MainActivity -a android.intent.action.SEND -t image/png -d content://media/external/images/media/$id --grant-read-uri-permission
sleep 20
adb exec-out screencap -p > shots/93_scale_report.png
for k in 1 2 3 4 5; do adb shell input swipe 540 1600 540 800 600; sleep 2; adb exec-out screencap -p > shots/93_scale_report_$k.png; done

# Сохранить распознанное и открыть детали этого взвешивания (эмулятор живёт по UTC).
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
b=$(adb shell cat /sdcard/ui.xml | grep -o 'text="Сохранить"[^>]*bounds="[^"]*"' | grep -o 'bounds="[^"]*"' | head -1 | grep -o '[0-9]\+' | tr '\n' ' ')
if [ -n "$b" ]; then set -- $b; adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep 3; fi
adb shell am start -n $PKG/.MainActivity --es route "bodyDetail/1793871660000"
sleep 5
for k in 1 2 3 4 5 6; do adb shell input swipe 540 2000 540 500 300; sleep 1; done
adb exec-out screencap -p > shots/93_scale_saved.png

# Замеры: нажатие по карточке «Талия» открывает ввод одного обхвата.
adb shell am force-stop $PKG
adb shell am start -n $PKG/.MainActivity --es route "health?tab=2"
sleep 5
adb exec-out screencap -p > shots/93_measure.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
b=$(adb shell cat /sdcard/ui.xml | grep -o 'text="Талия"[^>]*bounds="[^"]*"' | grep -o 'bounds="[^"]*"' | head -1 | grep -o '[0-9]\+' | tr '\n' ' ')
if [ -n "$b" ]; then set -- $b; adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep 3; fi
adb exec-out screencap -p > shots/93_measure_one.png

timeout 20 adb logcat -d -b crash > shots/crash.txt || exit 1
[ -s shots/crash.txt ] || echo "no crashes" > shots/crash.txt
timeout 20 adb logcat -d | grep -E "AndroidRuntime|FATAL|Poryadok|poryadok|System.err" | tail -300 > shots/log.txt || true
if adb shell pidof $PKG > /dev/null; then echo "APP ALIVE" > shots/status.txt; else echo "APP DEAD" > shots/status.txt; fi
cat shots/status.txt
echo "---- crash buffer ----"
cat shots/crash.txt
# Вылет приложения — ошибка автотеста (с первой строкой исключения в аннотации).
if grep -q "FATAL EXCEPTION" shots/crash.txt; then
  echo "::error title=App crash::$(grep -m1 -A4 'FATAL EXCEPTION' shots/crash.txt | sed 's/.*AndroidRuntime: //' | tr '\n' ' ')"
  exit 1
fi
