# PaisaPulse

**Every Payment. Every Rupee. In Control.**

PaisaPulse is a local-first Android app that tracks your spending against a daily budget. It reads payment
notifications from supported UPI apps (after you grant Notification Access), records confirmed outgoing
payments without counting duplicates, and tells you how much of today's budget is left.

PaisaPulse is **not** a payment app. It never initiates payments, never asks for UPI PINs, OTPs or bank
passwords, and never interacts with other apps. It has **no internet permission**: all data stays on the
device and is excluded from cloud backup.

> Status: **MVP / debug build for personal testing.** Not production-ready until it has been tested on real
> devices against real payment-app notifications (see "Known limitations").

---

## Features

| Area | What's implemented |
|---|---|
| Design | iOS-inspired look: drifting colour-mesh background, frosted-glass cards, floating blurred tab bar (real backdrop blur via the Haze library on Android 12+, translucent fallback below), budget ring, iOS-style icons, switches and sliders, light & dark |
| Home | Greeting, date, remaining budget (or overspend, never clamped), animated progress bar with warning marker, status pill (On track / Halfway / Approaching / Over budget), spent / limit, tracking status, quick actions, review queue, recent activity |
| Budget | Default ₹500/day, any amount, awareness % and warning % thresholds, budget day starting at midnight (or up to 5 AM) in the device's local timezone, persisted in DataStore |
| Automatic detection | `NotificationListenerService` for Google Pay, PhonePe, Paytm, BHIM; per-app enable/disable; catch-up after reconnect/reboot; WorkManager maintenance job (rebind + fingerprint pruning) |
| Bank SMS (opt-in) | Off by default. When turned on (Settings → Bank SMS, or *Or track from bank SMS* on Home), asks for `RECEIVE_SMS` + `READ_SMS`, records debit SMS from bank sender IDs in real time, and back-fills the current month from the inbox. Works when payment-app notifications don't |
| Parsing | Per-app strategies + generic fallback; amount, payee, UPI ref / bank ref, status, timestamp; classification of success / pending / failed / incoming / request / cashback / refund / promo / reminder / balance / OTP |
| Validation | Uncertain payments become **Pending** (not counted) instead of being silently confirmed |
| De-duplication | UPI ref → bank ref → notification fingerprint / slot → cross-channel pairing (same amount from an app notification and a bank SMS within 5 min, no conflicting refs = one payment) → similarity (amount + payee + time window) → **possible duplicate** for user review; different references are never merged |
| Refunds | Refunds are never expenses. Unambiguous matches (same ref, or a single same-payee same-amount payment) reduce the original payment's day; others wait for manual linking |
| Notifications | Channels (updates / alerts), Android 13+ runtime permission, verbosity (Detailed / Compact / Alerts only), threshold-crossing alerts, lock-screen redaction by default, one updating slot per channel |
| Transactions | Grouped by Today / Yesterday / date, search, date / category / source filters, edit payee & category, delete, manual add with date & time, review actions |
| Categories | Local rule engine (10 categories) + learns your corrections per merchant |
| Insights | Today / week / month, average per day, highest day, last-7-days bar chart with budget line, category donut, source breakdown |
| Settings | Budget, thresholds, day start, tracking status & troubleshooting, supported apps, duplicate window, notification options, privacy info, clear history / delete all data (with confirmation), theme (System / Light / Dark), about |

## Architecture

Native Kotlin · Jetpack Compose · Material 3 · MVVM · Room · DataStore · Coroutines/StateFlow · WorkManager.
Dependency injection is a small manual `AppContainer` (no DI framework) to keep the MVP lean; every component
is constructor-injected and unit-testable.

```
PaymentNotificationListener / SmsReceiver / SmsInboxScanner (thin Android adapters)
  → NotificationFilter            transaction/NotificationFilter.kt
  → TransactionParserRegistry     parser/AppParsers.kt
  → App-specific parser           parser/AppParsers.kt + UpiNotificationParser.kt + UpiTextAnalyzer.kt
  → TransactionValidator          transaction/TransactionValidator.kt
  → DeduplicationEngine           transaction/DeduplicationEngine.kt
  → TransactionRepository (Room)  repository/, data/, database/
  → BudgetCalculator              budget/BudgetCalculator.kt
  → NotificationMessageBuilder → AndroidBudgetNotifier   notification/
  → UI (StateFlow)                ui/home, ui/transactions, ui/insights, ui/settings
```
`TransactionProcessor` orchestrates the pipeline and serialises processing with a mutex.

Money is always stored and computed as integer **paise** (`Long`). Floats are used only for progress-bar fill.

### Package layout
```
com.paisapulse
├── app            AppContainer, PermissionMonitor, MaintenanceWorker
├── core           money (Money, AmountParser), time (DateTicker)
├── data           Room & DataStore repository implementations
├── database       Room entities, DAOs, AppDatabase + Migrations
├── domain.model   Transaction, enums
├── repository     TransactionRepository interface
├── parser         RawNotification, analyzers, per-app parsers, registry, SupportedApps
├── transaction    filter, validator, dedup, categories, refunds, processor, user actions
├── budget         DayWindow, BudgetCalculator, InsightsCalculator
├── notification   listener service, message builder, notifier, tracking status
├── sms            SmsReceiver, SmsInboxScanner, SMS permissions (parser: parser/BankSmsParser.kt)
├── settings       UserSettings, SettingsRepository
├── navigation     bottom navigation + permission request
├── ui             theme, components, common (editor sheet, dialogs), home, transactions, insights, settings
└── utils          Permissions
```

### Adding a new payment app
1. Add the package to `SupportedApps` and to `<queries>` in `AndroidManifest.xml`.
2. Create a `UpiNotificationParser` subclass with app-specific `appPatterns`.
3. Register it in `TransactionParserRegistry.default()`.
4. Add anonymized fixtures to `app/src/test/.../testutil/Fixtures.kt` and tests to `ParserTest`.

## Building

Requirements: JDK 17, Android SDK Platform 35 + Build-Tools 35. (Android Studio Ladybug or newer works out of the box.)

```powershell
# Windows
.\gradlew.bat testDebugUnitTest      # run unit tests
.\gradlew.bat assembleDebug          # build debug APK
```
```bash
# macOS / Linux
./gradlew testDebugUnitTest assembleDebug
```
The APK is written to `app/build/outputs/apk/debug/app-debug.apk` (application id `com.paisapulse.debug`).

If Gradle can't find the SDK, create `local.properties` with `sdk.dir=<path to Android SDK>`.

**Cloud build:** push to GitHub — `.github/workflows/android.yml` runs the unit tests, builds the debug APK and
uploads it as the `PaisaPulse-debug-apk` artifact.

### Installing on a phone (from GitHub Releases)

Download `PaisaPulse-<version>.apk` from the repository's **Releases** page. Always use the release APK
(application id `com.paisapulse`), not a debug build: every release is signed with the same key, so a newer
version installs over an older one and keeps your data.

**Why Play Protect blocks the install.** In India, Google Play Protect's enhanced fraud protection blocks apps
that request SMS or notification-listener access when they are installed from a browser, a messaging app or a
file manager. PaisaPulse needs exactly those permissions to detect payments, so a normal "download and tap"
install is blocked with *"App blocked to protect your device"*. Signing the app does not change this, and
PaisaPulse does not try to work around it. Pick one of these:

1. **Install over USB (recommended).** On the phone enable *Developer options → USB debugging*, connect it to a
   computer with [Android platform-tools](https://developer.android.com/tools/releases/platform-tools), then run
   `adb install -r PaisaPulse-<version>.apk`. Play Protect still scans the app, but this install source is not
   blocked. Updates are installed the same way.
2. **Pause Play Protect scanning just for the install.** Play Store → profile icon → *Play Protect* → ⚙ →
   turn off *Scan apps with Play Protect*, install the APK, then **turn scanning back on immediately**.
   Only do this for an APK you downloaded from this repository's Releases page; while scanning is off,
   any app you install is unchecked.
3. **Google Play.** Publishing on Play (or a Play testing track) avoids sideloading entirely, but needs a Play
   developer account and Google's approval of the SMS / notification-listener permission declarations.

After installing:

1. Open PaisaPulse → **Enable** on the tracking card → allow notification access for PaisaPulse.
2. **Android 13+ restricted settings:** if the switch is greyed out, open *Settings → Apps → PaisaPulse → ⋮ →
   Allow restricted settings*, then grant notification access again.
3. **Bank SMS (optional but recommended):** Settings → Bank SMS → turn on → allow SMS. If Android says the
   permission is restricted, use the same *Allow restricted settings* step.
4. On Xiaomi / Oppo / Vivo / Realme / Samsung, set PaisaPulse battery usage to *Unrestricted* so tracking isn't stopped.
5. Optional: long-press the home screen → *Widgets* → *PaisaPulse budget*, and resize it to taste.

Verify the download (optional): the release signing certificate SHA-256 is
`f5:cf:02:a6:54:ab:c4:4a:ee:f7:55:94:99:b1:0b:d2:8b:9a:70:9c:0d:f3:c2:c1:65:31:a6:64:38:2d:8a:0c`
(`apksigner verify --print-certs PaisaPulse-<version>.apk`). If it differs, do not install the file.

### Publishing a release (maintainer)

1. Bump `versionCode` / `versionName` in `app/build.gradle.kts`.
2. `.\gradlew.bat testDebugUnitTest assembleRelease` — needs the release key (see below). Output:
   `app/build/outputs/apk/release/app-release.apk`.
3. Create a GitHub Release, attach the APK renamed to `PaisaPulse-<version>.apk`, and paste the changelog.

**Release key.** The signing key is kept outside the repository at `~/.android-keys/paisapulse-release.jks`, with
its passwords in `~/.android-keys/paisapulse-keystore.properties` (or set `PAISAPULSE_KEYSTORE_PROPS` /
`PAISAPULSE_STORE_FILE`, `PAISAPULSE_STORE_PASSWORD`, `PAISAPULSE_KEY_ALIAS`, `PAISAPULSE_KEY_PASSWORD`).
**Back both files up somewhere safe and private.** If the key is lost, existing users can't install updates
without uninstalling (and losing their data). Never commit them; `.gitignore` excludes `*.jks` and keystore properties.

## Testing

Unit tests (`app/src/test`) cover: budget calculation & thresholds, overspending, daily aggregation, midnight
rollover, timezone change, DST, custom day start, notification parsing for all four apps, multiple currency
formats, failed / incoming / request / cashback / promo / reminder / balance / OTP rejection, missing amount,
unknown merchant, garbage text, de-duplication (refs, slots, similarity, same-amount legit payments),
pending→success upgrade, pending→failed, refunds (matched, unmatched, partial, capped, manual linking),
category classification & learned rules, notification wording & lock-screen redaction, notification permission
denied, notification access revoked (tracking state), insights aggregation, user actions, bank SMS parsing (HDFC / SBI / ICICI / Axis / Kotak shapes, card spends, credits,
refunds, OTP, mandates, failed, balance-only), bank sender filtering, and app + SMS cross-channel de-duplication.

Parser fixtures are **synthetic and anonymized**. Payment apps do not publish their notification formats, so
real-device samples should be collected (with personal data removed) and added as fixtures.

### Verification status (v0.5.0)
- [x] Project compiles; `assembleDebug` produces `app-debug.apk` (min SDK 26, target SDK 35)
- [x] 130 unit tests pass (`testDebugUnitTest`); `lintRelease` reports 0 errors
- [x] Release APK: signed (v2) with the release key, R8-minified, not debuggable; exported components are the launcher activity, the widget receiver and system-permission-guarded SMS / notification-listener / job / RemoteViews components
- [x] No INTERNET or accessibility permission; SMS permissions are requested only when the user turns on Bank SMS
- [ ] Bank SMS parsing not yet verified against real SMS from the user's own banks
- [x] UI checked on a Galaxy S23 FE (dark mode); light mode not yet checked on a device
- [ ] Notification parsing not yet verified against real Google Pay / PhonePe / Paytm / BHIM notifications
- [ ] Listener reconnect, reboot recovery and OEM battery behaviour not yet tested on hardware
- [ ] Room migration v1→v2 (adds `pairedSource`) has no instrumented test yet; both schemas are exported to `app/schemas/`

## Known limitations (honest list)

- **Notification formats are unverified.** Patterns are based on commonly seen wording; real apps may differ by
  version, language or experiment. Low-confidence results are stored as *Needs review* rather than counted.
  Real-device testing with each app is required before relying on totals.
- Some apps may not post a notification for every payment (or only when the app is backgrounded). Payments without
  a notification can't be detected — add them manually.
- Only English notification text is supported.
- Refund matching is conservative: partial refunds are matched only via a shared reference; otherwise link manually.
  Payment-app "reversal" flows beyond simple refunds are not yet modelled.
- Bank SMS formats vary by bank and change over time; unrecognised SMS are ignored or marked *Needs review*.
  Unknown bank sender IDs are accepted only if they look like a bank header (e.g. `XX-ABCBNK`).
- **Google Play policy:** `READ_SMS` / `RECEIVE_SMS` are restricted on Play and need an approved declaration.
  A Play release would need that review (or a build without SMS); this debug build is for sideloading only.
- Single currency (INR).
- OEM battery optimisation can stop the listener; Android rebinds it, and the app catches up on notifications still
  in the shade from the last 12 hours.
- Debug build only; release signing is not configured.

## Privacy

- No `INTERNET` permission, no analytics, no account, no backend. The merged manifest additionally contains
  `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED` and `FOREGROUND_SERVICE`; these are contributed by
  the WorkManager library (job scheduling/constraints) and do not allow network access.
- Only notifications from enabled, supported payment packages are read; everything else is dropped before any text is accessed.
- Raw notification text is never stored — only amount, payee, app, time, references, and a SHA-256 processing fingerprint.
- SMS is read only after the user turns on Bank SMS and grants the permission. Messages are filtered by sender ID
  first: personal numbers, promotional (`-P`) headers and non-bank senders are dropped before the body is read.
  The SMS body is never stored.
- Text containing OTP / UPI PIN language is discarded immediately.
- No transaction details are logged; debug builds log only outcome types.
- `allowBackup=false` and data-extraction rules exclude all data from cloud backup and device transfer.
- Lock-screen notifications hide amounts by default.
