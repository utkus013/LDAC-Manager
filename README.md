# LDAC Manager

Choose an LDAC quality preference for each Bluetooth audio device and restore
it automatically when that device reconnects. LDAC Manager runs locally on
Android 12 or newer. It needs no root, Shizuku, Accessibility Service or internet access.

## Install and set up

1. In this project's GitHub Releases, download **LDAC-Manager-v1.0.apk** and
   compare its SHA-256 with the release checksum. Install it using Android's
   package installer. If prompted, allow installation from the source you used.
2. Connect LDAC-capable headphones or earbuds. Enable LDAC in Android's
   Bluetooth device settings if necessary.
3. Open LDAC Manager, grant Nearby devices access and approve the association
   for the connected device in Android's companion chooser.
4. Choose a quality mode. Enable **Automatic restoration** to request it again
   on connection. Each device has its own saved preference.

If Android reports a signature conflict with a development build, export any
diagnostics you need and note your settings before removing that installation.
Removal resets local data and may require a fresh companion association.

## What the selection means

| Preference | Nominal setting |
|---|---|
| High quality | 990 / 909 kbps |
| Balanced | 660 / 606 kbps |
| Connection priority | 330 / 303 kbps |
| Adaptive | Best effort |

These are codec preferences. Actual transmission bitrate depends on Android,
the audio device and the connection. The app checks the configured value after
automatic restoration. You can still turn restoration off while using another codec.

Pull down to refresh, or open Settings to refresh devices, change appearance
and haptics, or inspect the local diagnostic history.

## Compatibility and privacy

Android's non-public Bluetooth methods can change or be restricted. Association
does not guarantee codec access. Background restrictions and force-stop can
prevent restoration. The app cannot add LDAC support to incompatible hardware.

Production emulator checks covered APIs 31, 33, 35, 36 and 37. Physical testing
used a Xiaomi 13T with EarFun Air Pro 4i. See [testing](docs/TESTING.md) for limits.

Device preferences and up to 200 diagnostic entries stay in app-private storage.
Sharing copied logs is your choice. See [privacy](PRIVACY.md).

## Build

Use JDK 25, Android SDK Platform 37 and the included Gradle 9.6.0 wrapper.
Set ANDROID_HOME to your SDK or configure the SDK in Android Studio.
The first build needs access to the configured dependency repositories.

```sh
sh gradlew :app:assembleDebug
sh gradlew :app:assembleRelease
```

On Windows use `gradlew.bat` instead of `sh gradlew`. APKs appear under
`app/build/outputs/apk/`. The release task produces an unsigned optimized APK.
Use your own signing identity for independent builds. Official signing credentials
are unnecessary for building and are never distributed.

See [architecture](docs/ARCHITECTURE.md), [testing](docs/TESTING.md) and
[contributing](CONTRIBUTING.md).

## Credits and license

Project creator and maintainer — **[GitHub username pending]**. The maintainer
directed the product, performed physical testing and validated the release.
OpenAI tools assisted with development, documentation and artwork references.

Original project contributions use [GPL-3.0-only](LICENSE).
[Third-party notices](THIRD_PARTY_NOTICES.md) describe upstream terms.
LDAC is a trademark of Sony Corporation. This independent project has no
affiliation with Sony, Google, EarFun or Android device manufacturers.
