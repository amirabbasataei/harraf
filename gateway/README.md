# Dikte gateway

Its code, Docker image and server folder still use the app's first name, Harraf.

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

## Run it on the server

It runs in Docker behind nginx, which handles HTTPS. `.env` holds `AVALAI_API_KEY`, `ACCESS_TOKENS` and `DAILY_SECONDS_PER_USER`, and exists only on the server.

To update, build here and copy two things to `/opt/harraf/build` on the server: `build/install/harraf-gateway/lib` and `deploy/Dockerfile`, with the same paths.

```sh
./gradlew test installDist
# then on the server:
cd /opt/harraf/build && docker build -f deploy/Dockerfile -t harraf-gateway:current .
cd /opt/harraf && docker compose up -d
```

`deploy/compose.yml` belongs at `/opt/harraf/compose.yml`. After changing `.env`, for example to add a tester, run `docker compose up -d` again. See what was used with `docker compose exec app cat /data/usage.csv`.

## What it keeps

One line per transcription in `data/usage.csv` (the `usage` volume on the server): time, tester, audio seconds, provider, model, outcome and response time. Audio and text are never stored or logged. The daily limit is counted from this file and starts again at midnight in Tehran.

## Adding a provider

Write one class that implements `TranscriptionProvider`, and add its name to the `when` in `Main.kt`.

## Tests

```sh
./gradlew test
```
