# Jarvis Mobile AI Agent (`Mobile_app`)

An Android AI automation agent that can access and control **all apps on your phone** — for example:
- **"Open Google Maps and start directions to Pune Station"** → launches Maps turn-by-turn navigation or route view directly and inspects the screen.
- **"Open Gmail application and read the latest mail"** → launches Gmail, reads the live UI screen tree, opens the top email, and summarizes it.
- **"Open WhatsApp / YouTube / Settings / any installed app"** → discovers installed packages, launches apps, reads UI nodes, taps, types, scrolls, and navigates.

All files live inside `Mobile_app/` without modifying the desktop app.

---

## Option 1: Run Immediately via ADB (`Mobile_app/adb-agent`) — No Android Studio Needed

Uses Node.js and `adb.exe` (already installed on this PC) to control any Android phone connected over USB or Wireless ADB.

1. On your Android phone, enable **Developer Options → USB Debugging** and connect via USB (tap **Allow** on the phone prompt).
2. Start the server:
   ```powershell
   cd e:\AI_AGENT\Mobile_app\adb-agent
   npm start
   ```
3. Open **http://localhost:3900** (or the `Network:` URL from your phone's browser on the same Wi-Fi).
4. Click **Models** to add an API key (OpenAI, Groq, Gemini, Claude, DeepSeek, etc.) or use local Ollama, then send commands or tap the quick-action chips.

---

## Option 2: Standalone Native Android APK (`Mobile_app/android-app`)

A complete Kotlin + Jetpack Compose Android app that runs **directly on the phone** using Android `AccessibilityService`, `PackageManager`, and a floating overlay bubble (`OverlayService`).

1. Open `e:\AI_AGENT\Mobile_app\android-app` in **Android Studio** (or build with JDK 17 + Android SDK Platform 35).
2. Build & install on your phone (`Build → Build APK(s)` or `Run`).
3. Open **Jarvis AI Agent** on your phone:
   - Tap **Enable** on the banner to turn on **Jarvis AI Automation Service** in Android Accessibility Settings.
   - Optionally grant **Display over other apps** to show the floating Jarvis bubble & tap ripple indicator.
   - Add your model in **Models**, then ask Jarvis to navigate in Maps, read Gmail, or automate any app.
