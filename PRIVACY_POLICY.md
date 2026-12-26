# PaisaFlow Privacy Policy

**Last updated:** December 26, 2026

PaisaFlow is designed to be **100% offline and on-device**.

## Data Collection & Sharing
- **No servers or cloud uploads:** PaisaFlow does not request the `INTERNET` permission and cannot transmit your financial data, messages, or personal information off your device.
- **No analytics, ads, or third-party tracking SDKs:** PaisaFlow contains zero advertising or analytics trackers.
- **Play-Safe Edition (`playSafe`):** Does **not** request `READ_SMS`, `RECEIVE_SMS`, `BIND_NOTIFICATION_LISTENER_SERVICE`, `BIND_ACCESSIBILITY_SERVICE`, or storage permissions. Transactions are imported only when you explicitly share a message to PaisaFlow, paste text, select a CSV bank statement through Android's system file picker, or add an entry manually.
- **Full-SMS Edition (`fullSms`):** When explicitly granted `READ_SMS` / `RECEIVE_SMS`, messages are parsed locally on-device solely to extract transaction amount, debit/credit type, merchant, bank, mode, and category. Non-financial messages (OTPs, promos, personal chats) are ignored and never stored.

## Local Storage & Security
- All transactions, learned merchant rules, and app lock settings are stored locally inside the app's private storage with `android:allowBackup="false"`.
- PINs are stored only as salted `PBKDF2WithHmacSHA256` hashes (never plaintext).
- You can delete individual transactions, clear rules, or uninstall the app at any time to permanently remove all data.

## Contact
Questions or feedback can be submitted via the repository issue tracker: https://github.com/kamalkrishnasingh14-beep/Kamal/issues
