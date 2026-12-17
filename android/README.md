# Harraf for Android

Phase 1 of [PLAN.md](../PLAN.md): dictation in any app, through our own [gateway](../gateway/README.md).

## Build

Needs JDK 17 and Android SDK 36. Put the SDK path in `local.properties` (`sdk.dir=...`).

```powershell
$env:JAVA_HOME = 'C:\Android\jdk\jdk-17.0.21.1+2'
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. By default it talks to a gateway on `127.0.0.1:8080`, which the phone reaches through `adb reverse tcp:8080 tcp:8080`. For testers, add `-Pharraf.gatewayUrl=https://...`; plain HTTP works only for `127.0.0.1`, and only in debug builds.

On a computer with little memory, add `--no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process`.

## Code map

| Package | Purpose |
|---|---|
| `overlay` | Accessibility service, floating button, rules for when to show it |
| `audio` | Recorder, and the three ways to get background microphone access |
| `insertion` | Four ways to insert text, tried in order and checked by reading the field back |
| `transcription` | `Transcriber` interface, and the gateway client that implements it |
| `ui` | Setup steps for a new tester, and a diagnostics screen with test fields, method switches and the log |

## Phase 0 test results

Test each app with record method 1 and automatic insertion. If recording is silent or refused, try methods 2 and 3. The log shows which insertion method worked and the peak volume (`peak 0` means silence).

| Phone and Android version | App | Button appears | Record method and peak | Insert method | Notes |
|---|---|---|---|---|---|
| | Harraf test fields | | | | |
| | Telegram | | | | |
| | WhatsApp | | | | |
| | Chrome | | | | |
| | Password field (button must not appear) | | | | |
