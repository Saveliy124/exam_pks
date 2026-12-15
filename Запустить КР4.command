#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
health=http://127.0.0.1:8080/actuator/health
if ! curl -fsS --max-time 4 "$health" 2>/dev/null | grep -q '"UP"'; then
  bash scripts/kr3-start.sh
fi
curl -fsS "$health" | grep -q '"UP"' || { echo "Проверьте запуск КР3."; exit 1; }

cd android-client
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
for java_home in /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home /usr/local/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home; do
  if [[ -x "$java_home/bin/java" ]]; then export JAVA_HOME="$java_home"; break; fi
done
if ! command -v adb >/dev/null || ! command -v emulator >/dev/null; then
  echo "Установите Android SDK с Platform Tools и Emulator. См. android-client/README.md"
  exit 1
fi
avd="${KR4_AVD:-ExamCenter_API_35}"
if ! emulator -list-avds | grep -Fxq "$avd"; then
  echo "Нет устройства $avd. Создайте его в Device Manager или задайте KR4_AVD."
  exit 1
fi
find_exam_device() {
  local serial
  for serial in $(adb devices | awk '/^emulator-[0-9]+[[:space:]]+device/{print $1}'); do
    if adb -s "$serial" emu avd name 2>/dev/null | tr -d '\r' | grep -Fxq "$avd"; then
      echo "$serial"
      return 0
    fi
  done
}
echo "Сборка Android-клиента"
./gradlew --quiet clean assembleDebug
emulator_pid=""
serial="$(find_exam_device)"
if [[ -z "$serial" ]]; then
  echo "Запуск $avd"
  mkdir -p build
  nohup emulator -avd "$avd" -gpu swiftshader -no-boot-anim -no-snapshot >build/emulator.log 2>&1 </dev/null &
  emulator_pid=$!
fi
for i in {1..120}; do
  if [[ -z "$serial" ]]; then serial="$(find_exam_device)"; fi
  if [[ -n "$serial" ]] && adb -s "$serial" shell getprop sys.boot_completed | tr -d '\r' | grep -qx 1; then
    adb -s "$serial" install -r app/build/outputs/apk/debug/app-debug.apk
    adb -s "$serial" shell am start -W -n ru.mirea.examcenter.android.debug/ru.mirea.examcenter.android.ui.LoginActivity
    # am start может вернуть Status: ok даже при падении Activity сразу после запуска.
    sleep 3
    if ! adb -s "$serial" shell pidof ru.mirea.examcenter.android.debug >/dev/null; then
      echo "КР4 завершилась сразу после запуска. Проверьте adb logcat -b crash."
      exit 1
    fi
    echo "КР4 запущена. Используйте учётную запись КР3."
    if [[ -n "$emulator_pid" ]]; then
      echo "Окно запуска можно закрыть после завершения работы с эмулятором."
      wait "$emulator_pid"
    fi
    exit 0
  fi
  sleep 2
done
echo "Эмулятор не запустился. Проверьте android-client/build/emulator.log"
exit 1
