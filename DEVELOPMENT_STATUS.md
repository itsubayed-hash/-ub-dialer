# Development status

Last updated: 2026-12-01 (evening)

## Summary

All planned features are written. **Nothing has been compiled for Android or run on a phone yet.** The sandbox used to write the code has no Android SDK and no access to Google or Maven repositories, so the first real build happens in GitHub Actions.

## Verified so far (with evidence)

- Pure Kotlin logic in `core/` (number cleaning, T9, feed parsing and validation, identity resolution, duration format) compiled with a local Kotlin compiler and passed a local check harness.
- Workflow YAML parses.
- A manual compile-style review of all Android Kotlin found one real bug (a call-style notification Android 12+ would reject); it was fixed. This review is not a substitute for a real build.

## NOT verified

- Android compilation of `data/`, `system/`, `telecom/`, `ui/` (no SDK here).
- Gradle dependency versions (chosen without registry access; the first CI run is the real check).
- Unit tests under Gradle (`CoreLogicTest`), Room schema generation.
- Every physical feature: calling, answering, default-dialer role, call screening, dual SIM, notifications, contacts and call-log editing, update downloads. None has been tested on a device.

## Known limitations

- No verified free spam or name dataset exists for Bangladesh or India; none is included.
- Names are shown only from contacts or the user's own notes. Verified and Business identity tiers are reserved and unused.
- Spam lists are community data. Matches are shown as listed or suspected, never confirmed.
- Reports are local only. There is no sync backend.
- T9 matching works for Latin letters only.
- Call screening only sees numbers that are not in contacts (Android rule). Auto-reject is off by default.
- Outgoing calls from other apps use the system flow; only the default phone app shows UB Dialer's call screen.
- Contact add and edit open Android's own contact editor.
- No instrumented or UI tests, no Room migration tests yet.
- Release signing key not provided; release builds are unsigned until the owner supplies one.
- Not yet published: the repository is `https://github.com/itsubayed-hash/-ub-dialer` (leading hyphen is intentional). The cloud session that wrote the code was refused push access (the Claude GitHub App is not installed on it), so the first push, and therefore the first CI build, still has to happen from the owner's machine.

## Remaining tasks

1. (Done) Manual review of Kotlin. 2. (Done) Local git commit.
3. Publish to `itsubayed-hash/ub-dialer` (needs the owner to run `gh auth login`).
4. Fix whatever the first CI build reports, repeat until green.
5. Test on a real phone and update this file.
