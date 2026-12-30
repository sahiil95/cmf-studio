# Third-Party Notices & Attributions

CMF Studio combines two MIT-licensed open-source Android companion projects into a single unified application for CMF Watch 3 Pro, Watch Pro 2, and Watch Pro:

1. **FMC Companion** (`:fmc`, package `tools.fmc.companion`)
   - Upstream: https://github.com/fmctools/companion
   - License: MIT License — Copyright (c) 2026 CMF Tech Community
   - Provides: WireKit BLE K-channel transport, App Loader inspection, FMC Watch Face Store & uploader, FMC Community Watch App Store, phone `settings.html` WebView bridge, firmware shelf, and Miniapp RPC services (calendar, weather, location, HTTP, storage, notifications, media, speech, documents, background jobs).

2. **CMF Watch Client** (`:watch`, package `com.cmfwatch.companion`)
   - Upstream: https://github.com/ArunaK-netizen/cmf_watch_client
   - License: MIT License — Copyright (c) 2026 CMF Watch Client Contributors
   - Provides: Direct BLE pairing (`AT GETSECRET` + QR/scan), session sign-in, health/vitals sync (steps, heart rate, sleep, SpO2, stress, workouts), watch settings, alarms, reminders, weather push, notification/call forwarding, music info & controls, find watch/phone, AI Health Coach, SOS, Android home widgets, and Quick Settings tiles.

3. **Protocol research references**: Protocol formats referenced by upstream projects derive from public community documentation including Gadgetbridge and `cmf-watch-sdk`. No AGPL code is included in this repository.
