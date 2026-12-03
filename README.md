# SmartAgent Android + Docker (الوكيل الذكي المفتوح المصدر)

تطبيق أندرويد مفتوح المصدر (MIT) يعمل بمفتاح API خاص بك (DeepSeek / OpenAI / Google Gemini / OpenRouter / Groq / مخصص)، ومجهّز بدمج كامل لـ **Docker** و **Termux**:
- **إدارة وفحص Docker من داخل التطبيق:** يدعم فحص حالة Docker والحاويات، تشغيل الأدوات الناقصة داخل حاويات Docker (`projectdiscovery/nuclei`، `httpx`، `katana`، `nmap`، `python`، `node`، `golang`)، والاتصال بخادم Docker بعيد عبر `DOCKER_HOST` (مثل `ssh://user@laptop-ip` على Kali Linux).
- **بناء ملف الـ APK عبر Docker بأمر واحد:** يحتوي المشروع على `Dockerfile` و`docker-compose.yml` و`build-docker.sh` لإنتاج ملف `dist/SmartAgent-debug.apk` تلقائياً بدون تثبيت Android SDK يدوياً.
- **خيار البناء المحلي على Termux:** لا يزال `build-termux.sh` متوفراً للبناء المباشر على الهاتف.

## 1) إنتاج ملف APK عبر Docker (على Kali Linux أو WSL2)
```bash
bash build-docker.sh
```
سيتم توليد الملف الجاهز للتثبيت في:
`dist/SmartAgent-debug.apk`

## 2) بناء ملف APK مباشرة داخل Termux
```bash
bash build-termux.sh
```

## 3) تفعيل ربط Termux لمرة واحدة
```bash
mkdir -p ~/.termux
grep -q '^allow-external-apps=true' ~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps=true' >> ~/.termux/termux.properties
termux-reload-settings
```
ثم امنح التطبيق صلاحية **Run commands in Termux environment** من إعدادات أندرويد.
