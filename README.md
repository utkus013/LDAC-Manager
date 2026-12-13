<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="LDAC Manager icon">

# LDAC Manager

**Your preferred LDAC quality, automatically restored.**

An open-source, privacy-focused LDAC quality manager for Android.

![Android](https://img.shields.io/badge/Android-12%2B-3DDC84?logo=android&logoColor=white)
![Version](https://img.shields.io/badge/Version-1.0-blue)
![License](https://img.shields.io/badge/License-GPLv3-orange)
![Root](https://img.shields.io/badge/Root-Not%20required-lightgrey)

[![Download](https://img.shields.io/badge/Download-LDAC%20Manager-black?style=for-the-badge&logo=github)](https://github.com/utkus013/LDAC-Manager/releases/latest)

</div>

## Overview

Android can reset your preferred LDAC quality when a Bluetooth
audio device reconnects. LDAC Manager lets you save a quality
preference for each device and automatically restore it on connection.

No root, Shizuku, Accessibility Service or internet access required.

> [!IMPORTANT]
> Although LDAC Manager has undergone extensive automated and
> physical testing, real-world hardware validation is currently
> limited to a single phone and Bluetooth audio device combination.
>
> Compatibility with other hardware remains largely unverified.
> Bug reports and compatibility reports are encouraged.

## Screenshots

<div align="center">
<img src="docs/screenshots/main-light.png" width="240" alt="Light theme">
<img src="docs/screenshots/main-dark.png" width="240" alt="Pure black theme">
<img src="docs/screenshots/settings-dark.png" width="240" alt="Settings">
</div>

## Features

- **Automatic restoration** — Restore your saved LDAC quality
  when your audio device reconnects.
- **Per-device preferences** — Configure each Bluetooth audio
  device independently.
- **Four quality modes** — High quality, Balanced, Connection
  priority and Adaptive.
- **Codec information** — Inspect the configured codec, sample
  rate, bit depth and channel mode.
- **Verification** — Check whether the configured quality
  matches your saved preference.
- **Event-driven operation** — No continuous polling,
  periodic jobs or foreground service.
- **Customizable appearance** — Light, dark, pure black and
  dynamic color themes.
- **Local diagnostics** — Inspect, copy and clear recent
  restoration history.
- **Privacy-focused** — No internet permission, advertising,
  analytics or tracking.

## Installation

1. Download **LDAC-Manager-v1.0.apk** from the
   [latest release](https://github.com/utkus013/LDAC-Manager/releases/latest).
2. Compare its SHA-256 checksum with the published release checksum.
3. Install the APK using Android's package installer.
   If prompted, allow installation from the source you used.

Removal resets local data and may
require a fresh companion association.

## Getting started

1. Connect your LDAC-capable headphones or earbuds.
2. Enable LDAC in Android's Bluetooth device settings if necessary.
3. Open LDAC Manager and grant Nearby devices access.
4. Approve the device association through Android's companion chooser.
5. Select your preferred audio quality.
6. Enable **Automatic restoration**.

Each device has its own saved preference.

Pull down to refresh connected devices, or use the refresh
option in Settings.

## Audio quality modes

| Preference | Nominal setting |
|---|---|
| High quality | 990 / 909 kbps |
| Balanced | 660 / 606 kbps |
| Connection priority | 330 / 303 kbps |
| Adaptive | Best effort |

These values represent codec preferences, not measurements
of instantaneous transmission bitrate.

Actual bitrate depends on Android, the audio device and
the connection. LDAC Manager verifies the configured value
after automatic restoration.

You can disable automatic restoration even when another
audio codec is active.

## Compatibility

LDAC Manager requires Android 12 (API 31) or newer and
an LDAC-capable audio device.

Android's non-public Bluetooth methods can change or be
restricted. Companion association does not guarantee codec
access on every device.

Background restrictions and force-stop can prevent automatic
restoration. The app cannot add LDAC support to incompatible hardware.

### Validation

| Environment | Result |
|---|---|
| Android 12 — API 31 | Emulator tested |
| Android 12L — API 32 | Not directly tested |
| Android 13 — API 33 | Emulator tested |
| Android 14 — API 34 | Not directly tested |
| Android 15 — API 35 | Emulator tested |
| Android 16 — API 36 | Emulator and physical testing |
| Android 17 — API 37 | Emulator tested |

Physical testing was performed using a Xiaomi 13T running
HyperOS 3 with EarFun Air Pro 4i earbuds.

The v1.0 release validation included 223 passing automated
tests across the JVM and instrumentation suites.

Emulator testing does not establish real Bluetooth codec
compatibility or manufacturer-specific background behavior.

See the [full validation record](docs/TESTING.md) for
test coverage, results and limitations.

## Privacy

LDAC Manager operates locally and requests no internet permission.

Device preferences and up to 200 diagnostic entries are stored
in app-private storage. Android backup rules exclude these files.

Diagnostic messages are sanitized before storage, but users
should still review logs before sharing them.

See the [privacy documentation](PRIVACY.md) for details.

## Building from source

### Requirements

- JDK 25
- Android SDK Platform 37
- Included Gradle 9.6.0 wrapper

Set `ANDROID_HOME` to your Android SDK location or configure
the SDK in Android Studio.

The first build requires access to the configured dependency
repositories.

### Build commands

Linux / macOS:

    sh gradlew :app:assembleDebug
    sh gradlew :app:assembleRelease

Windows:

    .\gradlew.bat :app:assembleDebug
    .\gradlew.bat :app:assembleRelease

APKs are generated under `app/build/outputs/apk/`.

The release task produces an unsigned optimized APK.
Use your own signing identity for independent builds.

Official production signing credentials are not required
for building and are never distributed.

## Documentation

| Document | Description |
|---|---|
| [Architecture](docs/ARCHITECTURE.md) | Bluetooth access, restoration logic, component relationships and internal behavior |
| [Testing](docs/TESTING.md) | Regression tests, release validation and compatibility evidence |
| [Privacy](PRIVACY.md) | Permissions, local storage and diagnostic data |
| [Contributing](CONTRIBUTING.md) | Development and compatibility reporting guidelines |
| [Changelog](CHANGELOG.md) | Release history |
| [Third-party notices](THIRD_PARTY_NOTICES.md) | Dependencies, attribution and upstream licensing |

## Credits

Project creator and maintainer — **[utkus013](https://github.com/utkus013)**.

The maintainer directed the product, performed physical
testing and validated the release.

OpenAI tools assisted with development, documentation
and artwork references.

## License

Original project contributions are licensed under
[GNU General Public License v3.0 only](LICENSE).

Third-party components retain their respective licenses.
See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

LDAC is a trademark of Sony Corporation. This independent
project has no affiliation with Sony, Google, EarFun or
Android device manufacturers.
