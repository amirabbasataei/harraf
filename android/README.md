# Harraf for Android

Phase 0 of [PLAN.md](../PLAN.md): proves the floating button, background recording and text insertion. Speech recognition is faked, so every dictation inserts the same Persian sentence.

## Build

Needs JDK 17 and Android SDK 36. Put the SDK path in `local.properties` (`sdk.dir=...`).

```powershell
$env:JAVA_HOME = 'C:\Android\jdk\jdk-17.0.21.1+2'
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Code map

| Package | Purpose |
|---|---|
| `overlay` | Accessibility service, floating button, rules for when to show it |
| `audio` | Recorder, and the three ways to get background microphone access |
| `insertion` | Four ways to insert text, tried in order and checked by reading the field back |
| `transcription` | `Transcriber` interface; a fake for now, the gateway client in Phase 1 |
| `ui` | Test screen: permissions, test fields, method switches, log |

## Phase 0 test results

Test each app with record method 1 and automatic insertion. If recording is silent or refused, try methods 2 and 3. The log shows which insertion method worked and the peak volume (`peak 0` means silence).

| Phone and Android version | App | Button appears | Record method and peak | Insert method | Notes |
|---|---|---|---|---|---|
| | Harraf test fields | | | | |
| | Telegram | | | | |
| | WhatsApp | | | | |
| | Chrome | | | | |
| | Password field (button must not appear) | | | | |
