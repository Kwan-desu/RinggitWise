# RinggitWise

Malaysian personal finance app for Android built with Kotlin and Jetpack Compose.

[![Release](https://img.shields.io/github/v/release/Kwan-desu/RinggitWise?color=10B981&label=Release)](https://github.com/Kwan-desu/RinggitWise/releases/tag/v1.5.0)
[![Android](https://img.shields.io/badge/Android-7.0%20to%2016%20(API%2024--36)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0+-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Currency](https://img.shields.io/badge/Currency-RM-10B981)](#)
[![License](https://img.shields.io/badge/License-Non--Commercial_%2F_Source--Required-D97706.svg)](LICENSE)

Built for **Malaysian Ringgit (RM)** tracking. Every payment opens as a **torn-paper receipt** showing the bank or eWallet it came from. It also tracks **Tolong Beli** claims with WhatsApp sharing, scans receipts offline with **Google ML Kit OCR** or with **Gemini AI**, reminds you about bills, and tracks savings goals.

---

<div align="center">
  <a href="https://github.com/Kwan-desu/RinggitWise/releases/download/v1.5.0/RinggitWise-v1.5.0.apk">
    <img src="https://img.shields.io/badge/Download_APK-v1.5.0-18181B?style=for-the-badge&logo=android&logoColor=white" height="42" alt="Download APK" />
  </a>
</div>

---

## Screens

| Home | Receipt | Activity | Insights |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/home.webp" width="200" alt="Home screen" /> | <img src="docs/screenshots/receipt.webp" width="200" alt="Receipt screen" /> | <img src="docs/screenshots/activity.webp" width="200" alt="Activity screen" /> | <img src="docs/screenshots/insights.webp" width="200" alt="Insights screen" /> |
| Budget left, what you can spend per day, and bills | A cut-paper receipt for each payment | Every payment with its bank or eWallet | Daily spending and top categories |

Sample data.

---

## Features

### 1. Receipts
- Tap any payment to open it as a cut-paper receipt with the logo and colours of the bank or eWallet, such as Touch 'n Go eWallet, MAE, CIMB OCTO or GrabPay.
- Share the receipt as an image. It is marked as a personal record, not proof of payment.

### 2. Insights
- Swipe up on the spending card on Home to see each bank, eWallet, card or cash on its own. Tap one to see its payments.
- One daily spending chart, plus ranked lists of categories and payment methods. Custom categories keep their own icon and colour.
- Refunds, money in and transfers don't count as spending.

### 3. Split bills and Tolong Beli claims
- **Split bill:** share one payment with friends, evenly or by amount. Only your share counts as spending, and the payment stays one entry with one receipt.
- **Tolong Beli:** tag what you paid for family or friends. It counts as your spending until they pay you back.
- Ask each person to pay over WhatsApp, and mark them as paid back one by one.

<img src="docs/screenshots/split-and-limits.webp" width="720" alt="Splitting a bill with three friends, its receipt, and category limits on Home" />

### 4. Smart Scan and payment notifications
- **Smart Scan:** camera, gallery, PDF or pasted text. Pictures and text can be read on the phone. PDFs need your own Gemini key.
- **Gemini (optional):** uses Gemini Helium, with Gemini Hydrogen as the backup when Helium is busy or at its limit. Ask questions such as "How much did I spend this month?" or describe a change, and check it before it is saved. Gemini looks up only the totals and entries it needs, and each answer says what it looked at. The model can be changed in Settings. With a free key, Google may use what you send to improve its products.
- **Payment notifications (opt-in, read on the phone):** finds payments in notifications from Samsung Wallet, Google Wallet, Malaysian eWallets and banks. They can be saved automatically or wait for you to check them. One payment reported by both a wallet and a bank is saved once.
- **Automation:** save a payment from Samsung Modes and Routines, Tasker, MacroDroid, the app shortcut or the share menu.

### 5. Limits, bills and savings goals
- **Category limits:** set the most you want to spend on a category each month, such as RM 400 for Mamak & Dining. You get an alert at 80% and at the limit, also when a payment is saved in the background.
- Reminders for recurring bills. A missed bill stays overdue until you mark it as paid.
- Progress towards each savings goal.

### 6. Look, backup and updates
- Dark, light and system themes, and a home-screen widget.
- Seasonal themes for Chinese New Year, Christmas, Hari Raya and Deepavali, with moving decorations. They come on by themselves near each festival, or you can choose in Settings, Appearance.
- Export to CSV, or back up and restore. Restoring can be undone.
- Checks GitHub Releases for new versions.

---

## Installation

Download the debug APK directly from the latest GitHub release:

- **Latest Release:** [RinggitWise-v1.5.0.apk](https://github.com/Kwan-desu/RinggitWise/releases/tag/v1.5.0)
- **Minimum Android:** Android 7.0 (API 24)
- **Target Android:** Android 16 (API 36)

---

## Build from Source

### Prerequisites
- Android Studio Ladybug or newer with JDK 17+
- Android SDK Platform 36

### Commands

```bash
git clone https://github.com/Kwan-desu/RinggitWise.git
cd RinggitWise/native-android
./gradlew assembleDebug
```

The generated APK is written to `native-android/app/build/outputs/apk/debug/app-debug.apk`.

---

## Tech Stack

| Component | Technology |
|---|---|
| Language | Kotlin 2.0 |
| UI Framework | Jetpack Compose (Material 3) |
| Offline OCR | Google ML Kit Text Recognition (`com.google.mlkit:text-recognition`) |
| Cloud AI | Google Gemini API |
| Background Work | AndroidX WorkManager |
| Local Storage | App-private SharedPreferences + Kotlinx Serialization (the Gemini key is encrypted with Android Keystore) |
| Image Loading | Coil Compose |
| State Management | StateFlow + Unidirectional Data Flow |

---

## Trademarks

Bank and eWallet names and logos belong to their owners. RinggitWise uses them only to show which service a payment came from. It is not affiliated with or endorsed by any of them.

---

## License

Licensed under the **RinggitWise Non-Commercial Source-Required License (v1.0)** — see [LICENSE](LICENSE) for full terms:

- You **cannot sell** or monetize the app, builds, or derivative works for commercial gain.
- You **cannot distribute** the app or modified builds (including APKs) without providing the full corresponding source code under the same license.
