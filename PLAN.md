# Harraf: Development Plan

A Persian voice-typing app for Android. When a text field is focused in any app, a floating button appears. The user taps it, speaks, taps again, and the text is inserted into the field.

- **Platform:** Android, native Kotlin
- **Users:** in Iran
- **Distribution:** Cafe Bazaar only
- **Speech-to-text (STT):** ElevenLabs during development, likely Setaresh at launch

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
  - show floating button     audio     - TranscriptionProvider  ---->  ElevenLabs
  - record audio           -------->       (chosen by config)          Setaresh
  - insert text            <--------   - Persian text cleanup          ...
                             text
```

### Swapping providers

The gateway owns a small interface, and each provider is one class that implements it:

```kotlin
interface TranscriptionProvider {
    suspend fun transcribe(audio: AudioInput, options: TranscribeOptions): Transcript
}

data class Transcript(val text: String, val audioSeconds: Double)
```

- The active provider is set by configuration: `STT_PROVIDER=elevenlabs` or `STT_PROVIDER=setaresh`.
- Switching means adding one class and changing one setting. **No app update is needed**, so users on old versions switch too.
- Provider-specific fields, errors and model names never leave the provider class.
- The app sends M4A (AAC, 16 kHz, mono). ElevenLabs and Setaresh both accept it. If a later provider does not, the gateway converts it.
- All providers run against the same set of recorded Persian test clips.

### The app's API contract

```
POST /v1/transcribe
Authorization: Bearer <token>
Content-Type: multipart/form-data     (field: file)

200 { "text": "...", "audio_seconds": 7.4 }
4xx/5xx { "error": "quota_exceeded" | "audio_too_long" | "no_speech" | "unauthorized" | "provider_unavailable" }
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

**If this fails:** build a Persian voice keyboard (IME) instead. The gateway and recording code still apply.

---

## Phase 1: MVP

The full loop with real speech recognition, used daily by you and a few friends.

**Gateway**
- `POST /v1/transcribe` with the `TranscriptionProvider` interface
- `ElevenLabsProvider`, with the language fixed to Persian
- `FakeProvider` for tests and offline work
- One access token per tester, plus limits on clip length and daily use
- API keys kept in server environment variables, never in the app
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
- ElevenLabs may not be reachable directly from Iran. Host this gateway outside Iran, and confirm early that it is reachable from Iranian networks without a VPN.
- ElevenLabs' free plan is reported to exclude commercial use. Use it for development and private testing only.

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

## Phase 3: Choose the launch provider

Pay for a Setaresh plan only now, when the app works and real test audio exists.

**Build**
- `SetareshProvider`
- A benchmark script that runs the same clips through every provider
- 50 to 100 clips recorded with consent: casual speech, accents, noise, and English words inside Persian sentences
- Persian cleanup in the gateway: correct ی and ک, half-spaces, punctuation and digits
- Automatic fallback to a second provider when the first fails, if the cost is acceptable

**Compare:** word error rate, how many edits the text needs, response time, and cost per minute.

**Ask Setaresh in writing**
- Is use inside a consumer app allowed? Their terms prohibit redistributing the service.
- Do unused credits carry over to the next month?
- Is there volume pricing?
- What are the maximum file size and length?

**Exit criteria**
- Provider chosen from measured results
- Production runs on it through the configuration change alone
- Cost per active user is known

**Fallback candidates:** Avanegar, IoType.

---

## Phase 4: Public launch on Cafe Bazaar

**Build**
- Sign-in, and tokens issued per user in place of tester tokens
- Free quota, then a paid subscription through Bazaar in-app billing, verified on the server
- Server-side usage tracking and a spending cap
- Remaining minutes shown in the app
- Privacy policy, a clear accessibility disclosure, and data deletion
- Store listing, screenshots and a short demo video
- Gateway monitoring and alerts

**Pricing input:** at Setaresh's listed rates (general model, about 540 toman per minute), someone dictating 5 minutes a day costs about 81,000 toman a month. Set the free quota and price from the usage measured in Phases 2 and 3.

**Exit criteria**
- Approved and live on Bazaar
- Purchase, renewal and expiry tested end to end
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
| Setaresh quality is not good enough | Phase 3 | Benchmark first; other providers fit the same interface |
| STT cost exceeds revenue | Phase 3 | Quotas, spending cap, cheaper model |

## Needed before starting

**Phase 0**
- An Android phone with USB debugging, ideally Android 14 or later, plus a second brand

**Phase 1**
- An ElevenLabs account and API key
- A small server outside Iran, with a domain and HTTPS
