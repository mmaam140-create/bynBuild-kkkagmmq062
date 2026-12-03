#!/data/data/com.termux/files/usr/bin/bash
set -e

echo "=== SmartAgent Android — فحص وبناء البيئة على Termux ==="

# 1) تفعيل allow-external-apps تلقائياً لربط التطبيق مع Termux
mkdir -p "$HOME/.termux"
if ! grep -q '^allow-external-apps=true' "$HOME/.termux/termux.properties" 2>/dev/null; then
  echo 'allow-external-apps=true' >> "$HOME/.termux/termux.properties"
  echo "[+] تم تفعيل allow-external-apps=true في ~/.termux/termux.properties"
  command -v termux-reload-settings >/dev/null 2>&1 && termux-reload-settings || true
fi

# 2) فحص Java (JDK 17/21)
if ! command -v java >/dev/null 2>&1; then
  echo "[!] Java غير مثبّت. ثبّته عبر: pkg install -y openjdk-17"
  exit 1
fi
echo "[✓] Java: $(java -version 2>&1 | head -n 1)"

# 3) فحص Gradle
if ! command -v gradle >/dev/null 2>&1 && [ ! -x "./gradlew" ]; then
  echo "[!] Gradle غير مثبّت. ثبّته عبر: pkg install -y gradle"
  exit 1
fi
command -v gradle >/dev/null 2>&1 && echo "[✓] Gradle: $(gradle -v | grep '^Gradle ' | head -n 1)"

# 4) البحث عن ANDROID_HOME
if [ -z "$ANDROID_HOME" ]; then
  for d in "$HOME/android-sdk" "$PREFIX/share/android-sdk" "$HOME/Android/Sdk" "/sdcard/android-sdk"; do
    if [ -d "$d" ]; then
      export ANDROID_HOME="$d"
      break
    fi
  done
fi

if [ -z "$ANDROID_HOME" ] || [ ! -d "$ANDROID_HOME" ]; then
  echo "[!] لم يتم العثور على Android SDK."
  echo "    حدد المسار أولاً: export ANDROID_HOME=$HOME/android-sdk"
  exit 1
fi
echo "[✓] ANDROID_HOME: $ANDROID_HOME"
echo "sdk.dir=$ANDROID_HOME" > local.properties

# 5) البحث عن ARM64 aapt2
AAPT2_BIN="$(command -v aapt2 || true)"
if [ -z "$AAPT2_BIN" ] && [ -x "$PREFIX/bin/aapt2" ]; then
  AAPT2_BIN="$PREFIX/bin/aapt2"
fi
if [ -z "$AAPT2_BIN" ]; then
  AAPT2_BIN="$(find "$ANDROID_HOME/build-tools" -maxdepth 2 -name aapt2 2>/dev/null | sort -V | tail -n 1 || true)"
fi

GRADLE_FLAGS="--no-daemon"
if [ -n "$AAPT2_BIN" ]; then
  echo "[✓] ARM64 aapt2: $AAPT2_BIN"
  GRADLE_FLAGS="$GRADLE_FLAGS -Pandroid.aapt2FromMavenOverride=$AAPT2_BIN"
else
  echo "[!] تحذير: لم يُعثر على aapt2 محلي؛ سيحاول Gradle استخدام النسخة الافتراضية."
fi

# 6) بناء APK
if command -v gradle >/dev/null 2>&1; then
  gradle clean assembleDebug $GRADLE_FLAGS
else
  ./gradlew clean assembleDebug $GRADLE_FLAGS
fi

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$APK_PATH" ]; then
  echo "[✓] تم بناء التطبيق بنجاح: $APK_PATH"
  if command -v termux-open >/dev/null 2>&1; then
    termux-open "$APK_PATH"
  fi
fi
