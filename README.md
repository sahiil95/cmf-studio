# CMF Studio

A unified **Nothing X–style + FMC Tools** Android companion app for **CMF Watch 3 Pro**, **CMF Watch Pro 2**, and **CMF Watch Pro** — built with Kotlin & Jetpack Compose.

> **Ek hi jagah par dono worlds:** Direct BLE watch control, health/vitals sync, workouts, settings, notifications, calls, music, alarms, weather **AND** FMC Watch Face Store, Community Watch Apps, App Loader, Firmware Shelf, phone `settings.html` pages, and Miniapp RPC services.

## Modes

Because CMF watches accept one primary BLE session at a time, **CMF Studio** supports both modes from the top Hub sheet:

| Mode | Best for | How it works |
|---|---|---|
| **Direct Mode** *(Replace Nothing X)* | Using CMF Studio as your main watch app | Holds the authenticated BLE session (`AT GETSECRET` QR/scan pairing) for health sync, settings, notifications, calls, music, workouts, watch faces — and shares the paired watch MAC with FMC's K-channel engine. Keep Nothing X closed in this mode. |
| **Side-by-Side Mode** *(Keep Nothing X)* | Keeping Nothing X for health/calls while using FMC | Pauses Direct BLE so Nothing X stays connected, while FMC connects over channel key **K** for App Loader checks, Watch Apps Store, RPC services, and settings pages. |

During watch-face or firmware uploads, CMF Studio automatically pauses FMC K-channel calls (`exclusiveTransferActiveProvider`) so replies never collide.

## What's Inside

- **Watch realm (`:watch`, MIT — `ArunaK-netizen/cmf_watch_client`)**
  - Direct BLE pairing (QR code or nearby scan) + auto-reconnect + foreground service
  - Health & Vitals: steps, distance, calories, heart rate, resting HR, sleep stages, SpO₂, stress, workouts, GPS routes, PDF/PNG share cards
  - AI Health Coach (bring-your-own-key), Emergency SOS (`BETA`), Health Connect sync, encrypted Google Drive backup
  - Watch controls: alarms, reminders, weather sync, time/units, continuous monitoring, raise-to-wake, move/water reminders, favourite contacts, workout order, notifications, incoming calls, music info & controls, find watch / find phone
  - Nothing OS Android home-screen widgets & Quick Settings tiles
- **FMC realm (`:fmc`, MIT — `fmctools/companion`)**
  - FMC Watch Face Store, on-watch face manager, custom face uploader
  - FMC Watch Apps Store, installed apps, per-app RPC permission switches, phone `settings.html` WebView bridge
  - App Loader status, firmware shelf, widget catalog, rescue tools
  - Miniapp RPC services over channel key **K** (calendar, weather, location, HTTP, storage, battery, notifications, media, speech, documents, background jobs)

## CMF Watch 3 Pro Compatibility Notes

- **Direct BLE:** Shares the CMF Watch Pro 2 protocol (`D398` / Watch 3 Pro); feature behavior can vary by firmware version.
- **FMC Custom Apps & App Loader:** Stock firmware supports watch faces only. Installing custom watch apps / RPC services requires compatible patched firmware + App Loader (check the **FMC → Watch** tab for live watch status).
- **Nothing X–exclusive items:** Proprietary Nothing cloud AI/ChatGPT, news briefings, official vendor OTA firmware updates, and undocumented commands (e.g., DND schedule sync, quick replies, camera shutter, starting workouts remotely) are not publicly documented and may remain unavailable or require Nothing X.

## Build

Requires JDK 17+ and Android SDK (`compileSdk 36`, `minSdk 31` / Android 12+).

```bash
./gradlew testDebugUnitTest assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Project Structure

- `:app` (`com.sahiil95.cmfstudio`) — Unified shell (`StudioApp`, `StudioMainActivity`, `StudioConnectionHub`, `StudioHubSheet`, adaptive dot-matrix icon)
- `:watch` (`com.cmfwatch.companion`) — Direct BLE watch suite (MIT)
- `:fmc` (`tools.fmc.companion`) — FMC Companion suite (MIT)

## License & Credits

MIT License — see [`LICENSE`](LICENSE) and [`NOTICE.md`](NOTICE.md).
- [`fmctools/companion`](https://github.com/fmctools/companion) (MIT)
- [`ArunaK-netizen/cmf_watch_client`](https://github.com/ArunaK-netizen/cmf_watch_client) (MIT)
