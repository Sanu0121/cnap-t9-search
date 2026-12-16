# CNAP T9 Search

A fast, **100% offline** Android companion dialer/search app (Kotlin + Jetpack Compose Material 3) that indexes **unsaved TRAI CNAP caller names** for instant T9 & QWERTY search—without replacing your stock Phone app.

## Why?
On Indian mobile networks, TRAI CNAP displays the caller's registered name for unsaved numbers, but most stock Phone apps do **not** index unsaved CNAP names in T9 dialpad search or Recents search. **CNAP T9 Search** bridges that gap locally on your device.

## Privacy & Offline Guarantee
- **No `INTERNET` permission:** `android.permission.INTERNET` is intentionally absent from `AndroidManifest.xml`.
- **No cloud backup:** `android:allowBackup="false"` prevents automatic cloud backups of call data.
- **100% local storage:** Indexed entries are stored solely in a private on-device Room SQLite database.
- **No analytics, ads, or third-party trackers.**

## UI Previews (Sample Data)

| T9 Dialpad & CNAP Search | Schema Inspector & Setup |
| :---: | :---: |
| <img src="docs/screenshots/home-t9-preview.png" width="280" alt="CNAP T9 Search Home UI Preview" /> | <img src="docs/screenshots/schema-inspector-preview.png" width="280" alt="Schema Inspector UI Preview" /> |

## How Caller Resolution Works
All sources are merged by normalized phone number (matching Indian `+91` / `0` prefixes to a 10-digit key):

1. **Source A — Dynamic `CallLog.Calls` Scanner (`READ_CALL_LOG`):**
   - Queries `CallLog.Calls.CONTENT_URI` (`projection = null`) and inspects `cursor.columnNames` dynamically at runtime.
   - Resolves valid names in priority order across `cnap_name`, `asserted_display_name`, `name` (`CACHED_NAME`), `bname`, `caller_name`, `display_name`, `sec_cnap_name`, or a user-pinned custom column.
   - Safely probes `content://logs/call` where accessible and cross-checks `ContactsContract.PhoneLookup` (`READ_CONTACTS`) to badge **Contact** vs **CNAP** / **Captured**.
2. **Source B — Live Telecom Capture (`CallScreeningService`):**
   - Immediately allows all calls without blocking or silencing and captures `callDetails.callerDisplayName` (`TELECOM_CNAP`).
3. **Source C — Opt-in Call Notification Capture (`NotificationListenerService`):**
   - Fallback for OEM ROMs that strip CNAP from `CallScreeningService` and `CallLog`.
   - Watches system dialer/incall notifications (`CATEGORY_CALL` and stock dialer packages) and correlates name-only incoming notifications against the newest unsaved `CallLog` entry within ±60 seconds (`NOTIF_CAPTURE`).

## Features
- **T9 + QWERTY Search (`T9Matcher`):** Space-insensitive matching (`3232327` → `"Dada Das"`), word-boundary prefix (`327` → `"Das"`), initials (`33` → `"Dada Das"`), and phone substring matching with highlighted spans.
- **Companion Actions:** Tap to call (`ACTION_CALL` with `ACTION_DIAL` fallback), or expand a row for **Call**, **WhatsApp** (`wa.me/91...`), **Copy**, **Edit Local Name**, and **Save to Contacts**.
- **Schema Inspector & Setup:** Permission/service checklist, `CallLog.Calls` column dump, 5 most recent unsaved rows (masked by default with an unmask test toggle), custom CNAP column picker, and privacy-masked **Copy Report**.

## Building from Source
- **Min SDK:** 29 (Android 10)
- **Compile / Target SDK:** 35 (Android 15)

```bash
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Sideload Setup Note (Android 13+)
If you sideload the APK directly on your phone and Android shows **"App was denied access"** / **"Restricted settings"** when enabling **Call Notification Listener (Source C)**:
1. Open **Settings → Apps → CNAP T9 Search** (App info).
2. Tap the **three-dot menu (`⋮`)** in the top-right (or bottom on some OEMs) → **Allow restricted settings**.
3. Return to **Notification Access** and enable **CNAP T9 Call Notification Capture**.
