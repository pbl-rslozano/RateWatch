# RateWatch

RateWatch is an Android app that watches the currency pairs you care about, shows how currencies perform against each other, and notifies you when one rises or falls.

![Rates, chart, strength and alerts screens, with example rates](docs/screenshots.png)

*The rates in these screenshots are made-up examples.*

## Download
**[Download RateWatch 1.3.2](https://github.com/pbl-rslozano/RateWatch/raw/main/download/rsL-RateWatch-1.3.2-build20270101.apk)** (APK, 10 MB)

Open the file on your phone. Android will ask you to allow installing apps from your browser or file manager.

## Features
- **Rates:** follow your own list of pairs from 39 currencies, and press, hold and drag to reorder them.
- **Charts:** see any pair over 7, 30 or 90 days, 1 year or 5 years.
- **Strength:** rank currencies from strongest to weakest and compare them pair by pair.
- **Alerts:** get notified when a rate reaches your target, or moves by a set percentage within 1, 7 or 30 days.
- **Background checks:** rates update while the app is closed.
- **Private:** no account, ads or tracking. Your pairs and alerts stay on your phone.
- **Languages:** English and Arabic.

## Good to know
- Rates are daily reference rates, not live trading prices, and banks and transfer shops will differ. Hourly rates are optional with your own Open Exchange Rates App ID.
- Android may delay background checks to save battery.
- Requires Android 8.0 or later.
- Version 1.3.2 has been tested on simulated Android 16, not yet on a range of real phones. The Arabic text has not been reviewed by a native speaker.

## Build
Needs JDK 21, Gradle 9.8.1 and Android SDK platform 37.1. Kotlin, Jetpack Compose and WorkManager.

```
gradle :core:test :app:testDebugUnitTest
gradle :app:assembleDebug
```

- `core/`: alert rules, strength ranking, rate sources and check logic, in plain Kotlin
- `app/`: screens, storage, background job and notifications

To sign a release, put a `keystore.properties` file in this folder with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Git ignores it. Never commit it or the key.

## Credits
Rates: [Frankfurter](https://frankfurter.dev) and [Rates By Exchange Rate API](https://www.exchangerate-api.com).
Font: Space Grotesk, [SIL Open Font License](docs/SpaceGrotesk-OFL.txt).

Developed by rsLozano.
