# Contributing

For a compatibility report, include the app version, Android version, phone
and audio device models, active codec, steps, expected result and actual result.
Mention whether the app was visible, minimized or dismissed. Include only the
relevant diagnostic lines after reviewing them. Remove personal names,
addresses, association IDs, serial numbers, paths and unrelated timestamps.
Never attach credentials, signing files, complete device bug reports or private exports.

Use the [build instructions](README.md#build). From the repository root run
`sh gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`. On Windows
use gradlew.bat instead of sh gradlew. See [testing](docs/TESTING.md) for
instrumentation and optimized builds.

Keep changes focused. For Bluetooth changes explain callback ownership,
permission checks, cancellation, retry limits and effects on older Android
versions. Include deterministic regressions where possible. Report actual
hardware and configured preference readback separately from emulator checks.
Flag any hardware-dependent behavior you could not test.

Submit only work you have the right to contribute under GPL-3.0-only.
Identify upstream sources and preserve their notices. Explain any additional
license terms before introducing third-party material.
