# PaisaFlow v2.0.0

PaisaFlow is an offline-first Android personal finance tracker built with **Kotlin** and **Jetpack Compose**, redesigned with a **Navy-Teal Executive UI**, **normal-sized Calibri-compatible typography (Carlito)**, **3D animated buttons**, **multi-bank statement uploads (CSV, Excel `.xlsx`, TSV/TXT, OFX/QFX, JSON)**, an **on-device AI Assistant**, **Speech-to-Text**, **Touch-to-Speak mode**, and **App Protection**.

## Key Features

- **5-Tab 3D Interface**:
  - **Flow**: Net money flow card, month switcher, animated inflow/outflow ratio bar, quick actions (`Upload File`, `Ask AI`, `Add`), Touch-to-Speak toggle, balance mask (`₹•••••`), App Protection shield, top categories, and recent transactions.
  - **History**: Search bar with **3D Voice Search (Speech-to-Text)**, `All` / `Expense` / `Income` and category 3D filters, date-grouped transactions, and 3D floating `+` button.
  - **AI**: 100% on-device **AI Financial Assistant** answering spending, category, bank, UPI, biggest-expense, recent-transaction, and savings-tip questions — plus voice/text commands like `"Add expense 250 Swiggy"`.
  - **Import**: Upload statements across **multiple Indian banks** (HDFC, ICICI, SBI, Axis, Kotak, PNB, BoB, IDFC First, Yes Bank, IndusInd, Federal, Canara, Union, Paytm Bank) in **CSV**, **Excel (`.xlsx`)**, **TSV/TXT**, **OFX/QFX**, and **JSON**, plus uploaded-statement history, **Share Mode** (`ACTION_SEND`), and **Paste SMS / Statement Data**.
  - **Stats**: Animated Compose Canvas donut chart, Expense/Income toggle, category share breakdown, and payment-mode totals.
- **Speech-to-Text & Touch-to-Speak**:
  - **Speech-to-Text**: Uses Android's built-in `RecognizerIntent` (zero `RECORD_AUDIO` permission) for AI questions and History search.
  - **Touch-to-Speak Mode**: Uses offline Android `TextToSpeech` (Indian English `en-IN` with fallback). When toggled ON, tapping any balance card, AI reply, or transaction reads it aloud.
- **Typography**: Uses bundled open-source **Carlito** (`res/font/calibri_*.ttf`), metric-compatible with Microsoft Calibri, tuned to normal, comfortable reading sizes (`14sp` body, `15sp` card titles, `20sp` headings, `26sp` hero balance).
- **App Protection**: Salted `PBKDF2WithHmacSHA256` 4-digit PIN lock with 3D numpad, 30-second lockout after 5 wrong tries, Fingerprint/Face Unlock (`BiometricPrompt`), configurable auto-lock timer, `FLAG_SECURE` screenshot/Recents blocking, and balance masking.

## Distribution Flavors

- **`playSafe` (default, Google Play Protect–compatible)**: Zero `READ_SMS`, `RECEIVE_SMS`, `RECORD_AUDIO`, `BIND_NOTIFICATION_LISTENER_SERVICE`, `BIND_ACCESSIBILITY_SERVICE`, `INTERNET`, or storage permissions.
- **`fullSms` (`com.paisaflow.app.sms`)**: Keeps live `READ_SMS` + `RECEIVE_SMS` inbox scanning & `SmsBroadcastReceiver` for `adb` installs or Play Store apps with an approved SMS Declaration.

See [PRIVACY_POLICY.md](PRIVACY_POLICY.md) for the on-device privacy policy.

## Build & Test

```bash
./gradlew testPlaySafeDebugUnitTest assemblePlaySafeRelease
```