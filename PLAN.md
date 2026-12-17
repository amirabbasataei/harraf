# Dikte (دیکته): Development Plan

A Persian voice-typing app for Android, named Dikte (دیکته, "dictation"). It was called Harraf until December 2026; the gateway and the server still use that name inside. The gateway is at https://dikte.varaqa.ir; harraf.varaqa.ir still works for builds before 0.2.1. When a text field is focused in any app, a floating button appears. The user taps it, speaks, taps again, and the text is inserted into the field.

- **Platform:** Android, native Kotlin
- **Users:** in Iran
- **Distribution:** Cafe Bazaar only
- **Speech-to-text (STT):** ElevenLabs `scribe_v2`, through AvalAI (an Iranian reseller paid in toman)
- **Status:** Phase 0 passed. Phase 1 works on two phones, and the gateway is deployed with HTTPS. Next: a week with five testers.

## Guiding rules

1. **Riskiest part first.** The overlay, background microphone and text insertion can sink the project, so they are proven before anything else is built.
2. **The app never knows which STT provider is used.** It talks only to our own gateway.
3. **Each phase ends with something that runs on a real phone.** Do not start the next phase until the exit criteria are met.

## Architecture

```
Android app                          Gateway (our server)              STT provider
-----------                          --------------------              ------------
AccessibilityService                 POST /v1/transcribe
  - detect focused text field          - auth, limits
  - show floating button     audio     - TranscriptionProvider  ---->  AvalAI
  - record audio           -------->       (chosen by config)          others
  - insert text            <--------   - Persian text cleanup          ...
                             text
```

### Swapping providers

The gateway owns a small interface, and each provider is one class that implements it:

```kotlin
interface TranscriptionProvider {
    suspend fun transcribe(audio: AudioInput): Transcript
}

data class Transcript(val text: String, val audioSeconds: Double)
```

- The active provider and model are set by configuration: `STT_PROVIDER=avalai`, `STT_MODEL=scribe_v2`.
- Switching means adding one class and changing one setting. **No app update is needed**, so users on old versions switch too.
- Provider-specific fields, errors and model names never leave the provider class.
- The app sends M4A (AAC, 16 kHz, mono), which AvalAI accepts. If a later provider does not, the gateway converts it.
- All providers run against the same set of recorded Persian test clips.

### The app's API contract

```
POST /v1/transcribe
Authorization: Bearer <token>
Content-Type: multipart/form-data     (field: file)

200 { "text": "...", "audio_seconds": 7.4 }
4xx/5xx { "error": "quota_exceeded" | "audio_too_long" | "no_speech" | "unauthorized" | "invalid_request" | "provider_unavailable" }
```

### Technology

| Part | Choice | Reason |
|---|---|---|
| App screens | Jetpack Compose | Declarative, close to Flutter in style |
| Floating button | Plain Android `View` in a `TYPE_ACCESSIBILITY_OVERLAY` window | Light, and needs no separate "draw over apps" permission |
| Networking | OkHttp + kotlinx.serialization | Small and standard |
| Gateway | Ktor (Kotlin) | One language for the whole project |
| Minimum Android | 8.0 (API 26) | Wide device coverage |

Start with a single app module organised by package (`overlay`, `audio`, `insertion`, `transcription`, `ui`). Split it into modules only if it becomes necessary.

---

## Phase 0: Prove the core on a real phone

No network and no design. A fake transcriber returns a fixed Persian sentence.

**Build**
- Project skeleton with an `AccessibilityService`
- Detection of a focused, editable field, and of the keyboard opening and closing
- A floating button that appears and disappears with the field
- Tap to record, tap to stop, saving an M4A file
- Text insertion at the cursor, trying these in order:
  1. The accessibility input method API (Android 13+)
  2. `ACTION_SET_TEXT`, keeping existing text and cursor position
  3. Clipboard and paste
  4. Copy to clipboard and tell the user

**Main question to answer: can we record while another app is on screen?**
Android 14+ blocks starting a microphone foreground service from the background, with few exemptions. Test in this order:
1. Record directly inside the accessibility service. Android's audio-sharing rules treat these services as privileged.
2. Start a microphone foreground service from the accessibility service.
3. Start the service from a brief transparent activity.

**Exit criteria**
- Detect, record and insert all work in Telegram, WhatsApp and Chrome
- Tested on at least two phones, including a Xiaomi or Samsung, with one on Android 14 or later
- The recording contains real audio, not silence
- The button never appears on password fields

**Result (17 December 2026):** passed on a Motorola Edge 20 Pro, Android 13. Recording directly inside the accessibility service works over other apps, and text went in through the accessibility input method API every time. Phase 1 then worked on a Xiaomi Poco M6, Android 15, which covers the remaining phones.

**If it fails there:** build a Persian voice keyboard (IME) instead. The gateway and recording code still apply.

---

## Phase 1: MVP

The full loop with real speech recognition, used daily by you and a few friends.

**Gateway**
- `POST /v1/transcribe` with the `TranscriptionProvider` interface
- `AvalAiProvider`: `POST https://api.avalai.ir/v1/audio/transcriptions` (OpenAI-compatible multipart, fields `file` and `model`), reading `text` from the reply
- Log the audio seconds used by each token, as the base for billing later
- `FakeProvider` for tests and offline work
- One access token per tester, plus limits on clip length and daily use
- The API key is read from a local `.env` file that git ignores, never stored in the app
- No audio or transcript text in logs or storage

**App**
- Replace the fake transcriber with the gateway client
- Button states: idle, recording, processing, error
- Cancel a recording, and stop automatically at 60 seconds
- A short setup flow: explain accessibility access, request the microphone, show a test field
- Clear Persian messages for no internet, no speech and server errors

**Exit criteria**
- A new tester gets from install to first dictated sentence without help
- A 10-second clip returns text in about 2 seconds on Iranian mobile data
- Five people use it for a week and say whether they would keep it

**Deliberately left out:** accounts, payments, history, settings, live transcription.

**Notes**
- **No server is needed for development.** The gateway runs on the developer's Mac, and `adb reverse tcp:8080 tcp:8080` lets the phone reach it over USB. Cleartext traffic to localhost is allowed in debug builds only.
- Friends can only test once the gateway is on a small server inside Iran, with a domain and HTTPS.
- First eight dictations on two phones, 3 to 17 seconds long: AvalAI answered in 0.8 to 2.2 s, 1.5 s on average. This leaves out the upload from the phone, which went over USB; mobile data is still to be measured.
- Setup was hard on the Xiaomi: installing over USB was blocked by default, and the accessibility page was hard to find. Testers with a Xiaomi need their own instructions.
- AvalAI's sign-up credit (up to 200,000 toman) lasts 7 days.
- First test, one 10-second clip of casual Persian with English words: `scribe_v2` got every word right in 1.4 s. `groq.whisper-large-v3-turbo` took 0.8 s with two wrong words and no punctuation, at about a fifth of the price. `gpt-transcribe` is documented but was rejected by the endpoint.

---

## Phase 2: Reliability and private beta

**Build**
- Keep the service alive on Xiaomi, Samsung and Huawei, with per-brand battery instructions
- Detect when the service has been turned off, and guide the user to re-enable it
- Keep a failed recording in memory so the user can retry without speaking again
- Handle calls, screen lock, rotation, headsets and switching apps mid-recording
- Draggable button that remembers its position
- Per-app off switch, with banking and payment apps off by default
- Crash reports that contain no user text or audio

**Test in:** Telegram, WhatsApp, Instagram, Chrome, SMS, Eitaa, Bale, Rubika, Divar and a notes app.

**Exit criteria**
- 20 to 50 beta users
- At least 95% of dictations insert correctly across the test apps
- The service survives a full day on each tested brand
- No noticeable battery complaints

**Do in parallel:** email developers@cafebazaar.ir to confirm their position on apps that use accessibility access. A refusal would change the product, so get the answer before Phase 4.

---

## Phase 3: Confirm provider, quality and cost

`scribe_v2` was chosen from a single clip. Confirm it on real speech before charging anyone.

**Build**
- A benchmark script that runs the same clips through several models
- 50 to 100 clips recorded with consent: casual speech, accents, noise, and English words inside Persian sentences
- Persian cleanup in the gateway: correct ی and ک, half-spaces, punctuation and digits
- Automatic fallback to a second model when the first fails
- Decide whether Whisper is good enough for a free or cheaper tier

**Compare:** word error rate, how many edits the text needs, response time, and cost per minute.

**Check with AvalAI**
- Is use inside a paid consumer app allowed?
- What are the rate limits at each account level, and is there volume pricing?

**Known weakness:** AvalAI forwards audio to models outside Iran. An international internet outage would probably stop the service, and the privacy policy must say where audio goes. Avanegar is the domestic fallback to evaluate; its API page returned a 403 error from outside Iran.

**Already ruled out:** Setaresh and IoType.

**Exit criteria**
- Model confirmed from measured results
- Fallback tested by switching the configuration
- Cost per active user is known

---

## Phase 4: Public launch on Cafe Bazaar

**Build**
- Sign-in, and tokens issued per user in place of tester tokens
- **Prepaid balance:** each user tops up their own account and dictation is charged by audio seconds
  - Top-up packs sold through Bazaar in-app billing and verified on the server before credit is added
  - A ledger on the server records every top-up, charge and refund; the balance is the sum of its entries
  - Each purchase is credited once only, and failed dictations are not charged
  - Balance, usage history and a low-balance warning in the app
- A free starting credit for new users
- Read Bazaar's payment rules before choosing between its billing and an outside gateway
- Daily limit per user and a total spending cap
- Privacy policy, a clear accessibility disclosure, and data deletion
- Store listing, screenshots and a short demo video
- Gateway monitoring and alerts

**Pricing input:** `scribe_v2` costs $0.000062 per second, about 1,100 toman a minute at 293,500 toman to the dollar. The first real charges matched this price, not the higher one in AvalAI's documentation ($0.00009722); check again before setting prices. Someone dictating 5 minutes a day costs about 165,000 toman a month. The cost follows the dollar, so prices must be easy to change on the server.

**Exit criteria**
- Approved and live on Bazaar
- Top-up, charging, refund and an interrupted purchase tested end to end
- Average revenue per paying user exceeds their STT cost

---

## Phase 5: Enrichment

Pick by user demand, one at a time. Suggested order:

1. **Smart cleanup:** remove filler words and repetitions, fix self-corrections
2. **Personal dictionary:** names and specialist terms
3. **Writing styles:** formal, casual, or different per app
4. **History:** stored on the device only, and optional
5. **Voice commands:** "new line", "delete that"
6. **Edit by voice:** select text and say how to change it
7. **Live transcription:** text appears while speaking; needs a provider with streaming
8. **More ways to start:** quick settings tile, hold to talk, Persian voice keyboard

---

## Main risks

| Risk | Found in | Response |
|---|---|---|
| Android blocks background recording | Phase 0 | Three approaches to test, then the keyboard version |
| Some apps reject inserted text | Phase 0 | Four insertion methods, ending with copy |
| Phone makers kill the service | Phase 2 | Brand-specific setup guidance and status detection |
| Bazaar rejects accessibility use | Phase 2 | Ask early; keyboard version as fallback |
| AvalAI stops working or international internet is cut | Any time | Other providers fit the same interface; evaluate a domestic one |
| STT cost exceeds revenue, or the dollar rises | Phase 3 | Prepaid balance, spending cap, cheaper model |

## Needed before starting

**Phase 1**
- An AvalAI API key, placed by the developer in the gateway's `.env` on the Mac
- JDK 17 or later on the Mac

**Before sharing with friends**
- A small server inside Iran, with a domain and HTTPS
