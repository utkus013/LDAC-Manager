# Validation record for v1.0

The production candidate was built from commit `6b31a37`. The results below
are historical. Documentation changes did not trigger a new test run.

| Release engineering check | Result |
|---|---|
| Debug JVM regression suite | 213 passed |
| Debug instrumentation on API 37 | 10 passed |
| Combined | 223 of 223 passed |
| Debug lint | 0 errors, 27 warnings |
| Release lint | 0 errors, 27 warnings |

[JVM tests](../app/src/test/java/com/ldacmanager/android) use simulated callbacks
and timing to exercise ownership, late profile delivery, reconnect generations,
readiness, retry and recovery limits, permission loss, observation reconciliation,
diagnostic cleanup and presentation. [Instrumentation](../app/src/androidTest/java/com/ldacmanager/android)
checks Android UI behavior on a debug build. Neither suite proves that a
particular Bluetooth stack accepts a codec request.

## Production APK

The first optimized build failed during ProcessLifecycleInitializer startup.
R8 moved a Kotlin collections subclass away from its package-private parent,
causing IllegalAccessError. The [targeted rule](../app/src/main/keepRules/rules.keep)
preserves the subclass name while allowing optimization and shrinking.
The corrected production binary passed cold startup throughout the tested
matrix. Debug results alone would have missed this defect.

| API | Android | Signed production runtime |
|---|---|---|
| 31 | 12 | Passed, AOSP x86_64 |
| 32 | 12L | No direct runtime test |
| 33 | 13 | Passed, Google APIs x86_64 |
| 34 | 14 | No direct runtime test |
| 35 | 15 | Passed, Google APIs x86_64 |
| 36 | 16 | Passed, Google APIs x86_64 |
| 37 | 17 | Passed during release engineering |

Extended checks on 31, 33, 35 and 36 covered installation, cold launch,
permission denial, grant and revocation, disconnected presentation, Bluetooth
toggling, refresh, navigation, theme persistence and diagnostic clearing and
persistence. Back gestures were also exercised on 35 and 36 with on-screen
navigation. API 33 showed delayed Bluetooth service recovery. No app crash
or ANR was identified. Emulator results do not establish real LDAC negotiation,
companion presence delivery or OEM background behavior.

## Hardware evidence

The project maintainer tested a Xiaomi 13T running HyperOS 3 on Android 16
with EarFun Air Pro 4i earbuds. Development builds covered all four selections,
association and observation, permission recovery, automatic restoration,
manual precedence, rapid reconnect, minimized and dismissed operation,
post-reboot restoration and inactive LDAC. The maintainer separately confirmed
final physical acceptance of the production APK. The full historical matrix
was not repeated for that acceptance. Other phones, manufacturers and audio
devices remain unverified.

## Running the checks

Use JDK 25, Android SDK 37 and the Gradle wrapper. Run from the checkout
root. For instrumentation, start a disposable emulator with no production
installation of this package. On Windows use gradlew.bat in place of sh gradlew.

```sh
sh gradlew :app:testDebugUnitTest
sh gradlew :app:assembleDebug :app:assembleDebugAndroidTest
sh gradlew :app:connectedDebugAndroidTest
sh gradlew :app:lintDebug :app:lintRelease
```

Inspect app/build/reports for test and lint output. To check optimization,
build with `sh gradlew :app:assembleRelease`, sign a local copy with your own
test identity and launch it on an isolated device. Check cold startup and
logs for linkage errors before testing settings and permission recovery.
For changes affecting Bluetooth, also confirm a manual preference readback
and one automatic reconnect on real equipment. Record the build, OS, codec
and observed outcome without sharing device identifiers.
