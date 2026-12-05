# Medhanta LEAD — Android app

A native Android (Kotlin + Jetpack Compose) companion app for the Medhanta LEAD
equipment logbook. Scan or search equipment, record a signed log that appears in
the portal, or dictate a log in any language and have it transcribed to English.

> **The APK is built by GitHub Actions**, not committed. Every push to `main`
> compiles a debug APK and uploads it as a workflow artifact; tagging `v*` also
> attaches it to a GitHub Release. See **Getting the APK** below.

## Features

- **Medhanta sign-in** (OIDC) in a WebView; the session is shared with native API calls.
- **Equipment list** with instant search (code / name / location) and kind filters, each row showing live status.
- **QR scan** (CameraX + ML Kit) that resolves the equipment and opens it.
- **Equipment detail**: status, calibration/PM/overdue, and recent signed entries.
- **New log**: activity picker driven by the portal's logbook types, dynamic form (checklist, cleaning type, calibration fields, remarks), validation, the real **/sign e-signature**, then commit — so the entry shows in the portal as *Awaiting verification*.
- **Voice log**: record in any language → backend (Sarvam) → English text → review → sign → save.
- Corporate Medhanta theme (brand gradient, logo), smooth animations.

## Architecture

```
Android app ──native REST (shared cookie)──▶  Medhanta LEAD backend   (reads, entries, /sign)
            ──multipart (X-Medhanta-Cookie)─▶  Our PHP API /voice/transcribe ──▶ Sarvam AI
```

- Writes use Medhanta's own signed endpoint (`POST /api/equipment/{id}/entries`,
  two-phase `check` → sign → commit). The e-signature is produced by the portal's
  `/sign` page in a WebView, so entries are fully Part-11 compliant.
- The voice endpoint lives in the PHP API in this project's sibling backend
  package; the Sarvam key stays on that server, never in the app or this repo.

### Endpoints the app points at — `net/Net.kt`
```kotlin
object Config {
    const val MEDHANTA = "https://logbook.demo.187-126-126-5.sslip.io"
    const val BACKEND  = "https://taxizee.com/lb/api"   // our voice endpoint
}
```
Change these if the hosts move.

## Getting the APK

1. Push this repo to GitHub (see below). The **Build APK** workflow runs automatically.
2. Open the repo's **Actions** tab → the latest **Build APK** run → **Artifacts** →
   download **medhanta-lead-debug-apk**. Unzip to get `app-debug.apk`.
3. Install on a device (allow "install from unknown sources"). It's a debug build,
   self-signed, fine for testing.
4. To cut a versioned release: `git tag v1.0 && git push --tags` — the APK is also
   attached to the GitHub Release.

## Building locally (optional)

Open in Android Studio (Koala or newer) and Run, or:
```bash
gradle :app:assembleDebug      # or ./gradlew once Android Studio fetches the wrapper jar
```
Requires JDK 17 and the Android SDK (compileSdk 35). Output:
`app/build/outputs/apk/debug/app-debug.apk`.

## Backend setup (voice)

In the PHP API's server config (`logbook_config.php`, outside `public_html`), add:
```php
'medhanta' => ['base' => 'https://logbook.demo.187-126-126-5.sslip.io'],
'sarvam'   => ['key' => '<your Sarvam key>', 'endpoint' => 'https://api.sarvam.ai/speech-to-text-translate', 'model' => 'saaras:v2.5'],
```
The endpoint verifies the caller's Medhanta session before spending a Sarvam call.

## Permissions

- **Camera** — QR scanning. **Microphone** — voice logs. **Internet** — API.

## Notes & caveats

- This project was authored without a local Android toolchain, so the **first CI
  build is the first compile**. If it fails, open the Actions log, share the error,
  and it's a quick fix. The code is organised so fixes are localised.
- The cleaning submit payload is confirmed against the live portal; calibration,
  use and pressure-reading payloads follow the portal's form and may need a small
  tweak once tested on a real device.
- `applicationId` is `com.medhanta.lead` (debug builds install as `…lead.debug`).

## Project layout

```
app/src/main/java/com/medhanta/lead/
  MedhantaApp.kt        Application (Coil SVG loader, cookies)
  MainActivity.kt       Compose nav host
  AppViewModel.kt       shared state (session, equipment cache, logbook types)
  net/Net.kt            OkHttp + WebView cookie bridge + config
  data/                 Models, Repo (Medhanta + voice), WavRecorder
  ui/theme/             Medhanta colours & typography
  ui/components/        header, status chips, cards, SignDialog (WebView)
  ui/screens/           Splash, Login, EquipmentList, Scan, Detail, NewLog, VoiceLog, Success
.github/workflows/android.yml   builds & uploads the APK
```
