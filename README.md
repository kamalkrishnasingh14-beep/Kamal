# PaisaFlow

PaisaFlow is an Android personal finance tracker built with **Kotlin** and **Jetpack Compose** featuring tactile **3D animated buttons** and **100% on-device SMS money-flow extraction with automatic categorization**.

## Key Features

- **3D Animated Button System (`Buttons3D.kt`)**: Extruded keycap-style buttons with spring-driven press depression, subtle 3D perspective tilt (`rotationX`), inner specular rim highlights, sweeping shimmer sheen on primary CTAs, haptic feedback, 3D category pill chips, floating 3D FAB, and a 3D bottom dock navigation bar.
- **SMS Money Flow Fetching (`READ_SMS` + `RECEIVE_SMS`)**:
  - Scans the SMS inbox via `ContentResolver` (`content://sms/inbox`) on a background thread.
  - Supports live incoming bank/UPI SMS capture via `SmsBroadcastReceiver` (toggleable).
  - Parses Indian bank, UPI, card, wallet, and salary SMS formats (HDFC, ICICI, SBI, Axis, Kotak, PNB, BoB, IDFC, Yes Bank, Paytm, PhonePe, Google Pay, and more).
  - Filters out OTPs, promotional offers, collect requests, and failed/declined alerts.
  - Deduplicates entries using SHA-256 reference/message keys so re-syncing never duplicates transactions.
- **Smart Auto-Categorization (`TransactionCategorizer.kt`)**:
  - Automatically tags transactions across 13 categories (Food & Dining, Groceries, Transport & Fuel, Shopping, Bills & Utilities, Entertainment, Health & Wellness, Rent & Housing, Investments, Transfers, Salary & Income, Refund & Cashback, Other).
  - Tap any transaction to change its category and save a **learned merchant rule** so future SMS alerts from that merchant are auto-tagged consistently.
- **4 Screens**:
  - **Flow**: Net money flow hero card, inflow/outflow ratio bar, month switcher, 3D quick actions, top category bars, and recent transactions.
  - **History**: Search, 3D type (`All` / `Expense` / `Income`) and category filters, and date-grouped transaction list.
  - **Categories**: Animated Compose Canvas donut chart, expense/income toggle, category share breakdown, and payment mode totals.
  - **Messages**: SMS permission card, one-tap inbox scanner with metrics (`Read` / `Added` / `Dupes` / `Ignored`), live auto-capture toggle, **Paste & Categorize SMS** tester with 1-tap sample bank messages, and learned merchant rules manager.
- **App Protection & Privacy**:
  - **4-Digit PIN Lock**: Salted `PBKDF2WithHmacSHA256` hashing (12,000 iterations, constant-time comparison), tactile 3D animated numpad, shake error feedback, and 30-second lockout after 5 wrong attempts.
  - **Biometric Unlock**: Fingerprint / Face Unlock via AndroidX `BiometricPrompt`.
  - **Auto-Lock Timer**: Configurable lock when minimized (`Now`, `30s`, `1m`, `5m`).
  - **Screen & Balance Privacy**: `FLAG_SECURE` blocks screenshots, screen recording, and Recents previews; one-tap 3D eye button masks Home amounts as `₹•••••`.

## Distribution Flavors

- **`playSafe` (default, Google Play Protect–compatible):**
  - Removes `READ_SMS`, `RECEIVE_SMS`, and `SmsBroadcastReceiver` completely via [src/playSafe/AndroidManifest.xml](app/src/playSafe/AndroidManifest.xml).
  - Imports UPI & bank transactions via **CSV Statement Import** (`CsvStatementParser` + Android system file picker, zero storage permissions), **Share-to-PaisaFlow** (`ACTION_SEND` `text/plain` from Messages / GPay / PhonePe / Paytm), **Paste & Categorize SMS**, and manual entry.
  - Recommended path for **zero-SMS live bank auto-sync on Google Play Store**: integrate an RBI-licensed **Account Aggregator (AA)** partner (e.g., Finvu / Anumati / Setu AA).
- **`fullSms` (`com.paisaflow.app.sms`):**
  - Keeps live `READ_SMS` + `RECEIVE_SMS` inbox scanning and `SmsBroadcastReceiver` for `adb` development installs or Play Store apps with an approved SMS Declaration.

See [PRIVACY_POLICY.md](PRIVACY_POLICY.md) for the on-device privacy policy ready for Play Console.

## Privacy

All parsing, categorization, PIN hashing, and SQLite storage happen **100% locally on the device**. No `INTERNET` permission or external servers are used.

## Build & Test

```bash
# Play-Protect-safe flavor (default)
./gradlew testPlaySafeDebugUnitTest assemblePlaySafeRelease

# Full SMS inbox flavor
./gradlew testFullSmsDebugUnitTest assembleFullSmsRelease
```
(Or open the project directly in Android Studio with JDK 17+ and Android SDK 35.)