# Harraf gateway

The small server between the app and the speech-to-text provider. The API contract is in [PLAN.md](../PLAN.md).

## Run it on your computer

Needs JDK 17 or later.

```sh
cd gateway
cp .env.example .env        # then fill in AVALAI_API_KEY and ACCESS_TOKENS
./gradlew run
```

Make an access code for yourself with `openssl rand -hex 8`, and write it in `.env` as `ACCESS_TOKENS=yourname:code`. To try everything without spending credit, set `STT_PROVIDER=fake`.

Let a phone connected over USB reach it. Repeat this after reconnecting the cable:

```sh
adb reverse tcp:8080 tcp:8080
```

Test it without the app:

```sh
curl http://127.0.0.1:8080/health
curl -H "Authorization: Bearer <code>" -F file=@clip.m4a http://127.0.0.1:8080/v1/transcribe
```

## What it keeps

One line per transcription in `data/usage.csv`: time, tester, audio seconds, provider, model, outcome and response time. Audio and text are never stored or logged. The daily limit is counted from this file and starts again at midnight in Tehran.

## Adding a provider

Write one class that implements `TranscriptionProvider`, and add its name to the `when` in `Main.kt`.

## Tests

```sh
./gradlew test
```
