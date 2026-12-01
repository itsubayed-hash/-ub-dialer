# UB Dialer

A free, private Android phone app with honest caller ID. Dark, futuristic design. Kotlin, Jetpack Compose, Room, DataStore. Licensed under Apache-2.0.

> **Status:** early version 0.1.0. The code was written and reviewed, but it had not been compiled or run on a phone when this file was written. See [DEVELOPMENT_STATUS.md](DEVELOPMENT_STATUS.md) for exactly what is verified and what is not.

## What it does

- **Home**: search, recent and missed calls, favourites (quick dial), caller-ID chips, spam indicators.
- **Keypad**: T9 contact suggestions, long-press 0 for `+`, international formatting, dual-SIM choice, warning for invalid numbers.
- **Contacts**: reads your phone's contacts, A–Z index, search, add, edit, delete, favourites, call, message.
- **History**: the real Android call log, filters, search, delete one or all.
- **Real calling**: can become your default phone app (you choose in an Android window). Incoming and outgoing call screens, answer, reject, end, mute, speaker, hold, keypad tones.
- **Caller ID and spam**: offline. Names come only from your contacts or your own notes. Spam warnings come from downloaded public lists and your own reports. UB Dialer never invents a name and never calls a number "confirmed spam".
- **Number lookup**: validate, country, type, formats, spam status, copy, save, block, report.
- **Settings**: theme, default SIM, caller ID, spam warnings, optional auto-reject, country priorities, block list, database updates, privacy.

## Privacy

No account, no ads, no server. Contacts and call history are read from Android and never uploaded. Reports are saved on your phone only. The only network use is downloading public spam lists over HTTPS.

## Data sources and honest coverage

| Source | Licence | Covers |
|---|---|---|
| teleph0ne-spam-list | ODbL 1.0 | Mostly Europe and the US, community entries |
| PH Scam DB | MIT | Philippines scam numbers |

There is **no** free, verified spam or name dataset for **Bangladesh** or **India**, so none is included. For those countries the app still validates numbers, shows country and number type, and uses your contacts, blocks and reports. Lists are community data and can be wrong.

## Install the debug APK

1. Open the repository's **Actions** tab, open the latest successful **Build** run, and download the artifact `ub-dialer-debug-apk`.
2. Unzip it and copy `app-debug.apk` to your phone.
3. Open the file and allow "Install unknown apps" for your file manager when Android asks.
4. Open UB Dialer. To take calls, choose it as your phone app from the Home card.

## Build it yourself

Requirements: JDK 17, Android SDK platform 36 and build-tools 36.0.0.

```
./gradlew testDebugUnitTest assembleDebug
```

The APK appears in `app/build/outputs/apk/debug/`.

### In Termux

Termux cannot run the Android SDK reliably. The simplest route is to let GitHub build it:

```
pkg install git gh
gh auth login          # follow the prompts in your browser; never paste tokens into chat
git clone https://github.com/itsubayed-hash/-ub-dialer
```

Then open the Actions tab on GitHub and download the APK artifact as described above.

## Release builds

Release signing uses your own key, which is never stored in this repository. Set these environment variables, then run `./gradlew assembleRelease`:

```
UB_KEYSTORE_PATH  UB_KEYSTORE_PASSWORD  UB_KEY_ALIAS  UB_KEY_PASSWORD
```

Without them the release build is unsigned. The debug APK is signed with Android's debug key and installs normally.

## Community reports and sync

Reports are local-first. There is no backend. A sync provider could be added later behind an interface (for example a static JSON file on GitHub Pages for downloads, or a free-tier hosted service for uploads), but none exists today and nothing is uploaded.

## Licence

Apache-2.0. See [LICENSE](LICENSE). Third-party data keeps its own licences, listed in the app under Settings, Spam database.
