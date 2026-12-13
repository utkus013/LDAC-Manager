# Third-party notices

The project's original contributions are licensed under [GPL-3.0-only](LICENSE).
Third-party code and assets retain their respective terms. Keep this file,
the [Apache License 2.0](LICENSE-APACHE-2.0.txt), the GPL and upstream
notices with redistributions. Apache 2.0 material may be combined with
GPLv3 code under [the Apache Software Foundation's compatibility guidance](https://www.apache.org/licenses/GPL-compatibility.html).

## Runtime components

The inventory below records the v1.0 Gradle releaseRuntimeClasspath resolution.
Each listed module declares Apache 2.0 in its published POM or, for
listenablefuture, its [inherited parent](https://repo.maven.apache.org/maven2/com/google/guava/guava-parent/26.0-android/guava-parent-26.0-android.pom).
BOMs select versions. Multiplatform metadata and Android or JVM variants
may describe the same library. This list does not imply every class survives R8.

- [AndroidX](https://android.googlesource.com/platform/frameworks/support/) provides Activity, Core, Lifecycle, Compose, Material 3 and their supporting libraries.
  AndroidX Graphics Path 1.0.1 supplies libandroidx.graphics.path.so for
  arm64-v8a, armeabi-v7a, x86 and x86_64.
- JetBrains projects supply [Kotlin](https://github.com/JetBrains/kotlin),
  [annotations](https://github.com/JetBrains/java-annotations),
  [coroutines](https://github.com/Kotlin/kotlinx.coroutines) and
  [serialization](https://github.com/Kotlin/kotlinx.serialization).
- [Guava](https://github.com/google/guava) provides ListenableFuture.
  [JSpecify](https://github.com/jspecify/jspecify) supplies annotations.

## Source and tooling

The [Gradle wrapper](https://github.com/gradle/gradle/tree/v9.6.0) is distributed
under Apache 2.0. Retain its script headers and embedded license.
The downloaded Gradle distribution, Android SDK, build plugins, debug tooling
and test frameworks are separate development tools. They are not shipped as
application libraries. Android Studio template scaffolding includes example
tests and build files. No separate template asset pack is distributed.

The launcher waveform is locally drawn from a project-specific AI-generated
reference. The interface uses local drawing code for lettering, icons and device
illustrations, with system text rendering. No external font files or branded
icon pack are bundled. Product names belong to their respective owners.

## Distribution

Offer the complete corresponding source alongside each binary at no extra
charge, including the Gradle wrapper, build scripts, version catalog, resources,
optimization rules and any modifications. Preserve the exact source revision
and provide matching dependency sources and notices for incorporated code.
Keep required notices and mark modified upstream files. Private production
credentials are excluded. Recipients can build and sign their own copies.

## v1.0 binary distribution

The accompanying **LDAC-Manager-v1.0-source.zip** contains the production
source tree, both license texts, this document, upstream notices and library
sources. Distribute it beside the APK with equally accessible downloads.
See [source distribution](SOURCE_DISTRIBUTION.md) for provenance and build details.

The release mapping and DEX class definitions give direct class matches for
46 resolved artifacts. Another 21 have a version marker without a matched
class, two have a license entry without a matched class and two have no
direct match. The other 32 coordinates are three BOMs and 29 variant metadata
entries. See INVENTORY.tsv inside the source package for per-module evidence.
Inlining, merging and resource processing limit what a class count can prove.

### Additional upstream attributions

The upstream [kotlinx.coroutines 1.9.0 NOTICE](https://github.com/Kotlin/kotlinx.coroutines/blob/1.9.0/license/NOTICE.txt)
includes the following attribution, also supplied in notices/COROUTINES-NOTICE.txt.

> kotlinx.coroutines library.
> Copyright 2016-2024 JetBrains s.r.o and contributors

The [Kotlin project copyright header](https://github.com/JetBrains/kotlin/blob/v2.2.10/license/COPYRIGHT.txt)
is included in notices/KOTLIN-COPYRIGHT.txt. Kotlin's separate compiler NOTICE
describes the compiler distribution. The APK includes standard library code,
not the compiler distribution.

AndroidX Emoji2 1.4.0 embeds relocated adapter and runtime code in its AAR.
This code does not appear as a separate application dependency.

- [Emoji metadata adapters and schema](https://android.googlesource.com/platform/external/noto-fonts/+/5254d1e7e65c6826ee5a7a797ad6927c2714355d/emoji-compat-flatbuffers/)
  include code credited to The Android Open Source Project, under Apache 2.0.
  No Noto font is distributed with the app.
- [FlatBuffers Java 1.12.0](https://repo.maven.apache.org/maven2/com/google/flatbuffers/flatbuffers-java/1.12.0/flatbuffers-java-1.12.0.pom)
  is licensed under Apache 2.0. The upstream Emoji2 build relocates both
  packages into androidx.emoji2.text.flatbuffer. Original notices remain
  in the respective files.
- [Graphics Path 1.0.1 native sources](https://android.googlesource.com/platform/frameworks/support/+/8a05a22af450d589ef911d772a001a49dcb05b71/graphics/graphics-path/src/main/cpp/)
  include Apache 2.0 headers and Android Open Source Project credits. The
  source package supplements the Kotlin source JAR with C++, headers,
  linker map, CMake configuration and the module build script.

The release uses Android resource processing and scoped R8 optimization.
The library source extracts retain upstream content and attribution. IDE
ownership lists, archive manifests and unrelated tests are omitted.

## Resolved modules

```text
androidx.activity:activity-compose:1.8.2
androidx.activity:activity-ktx:1.8.2
androidx.activity:activity:1.8.2
androidx.annotation:annotation-experimental:1.4.1
androidx.annotation:annotation-jvm:1.9.1
androidx.annotation:annotation:1.9.1
androidx.arch.core:core-common:2.2.0
androidx.arch.core:core-runtime:2.2.0
androidx.autofill:autofill:1.0.0
androidx.collection:collection-jvm:1.5.0
androidx.collection:collection-ktx:1.5.0
androidx.collection:collection:1.5.0
androidx.compose:compose-bom:2026.02.01
androidx.compose.animation:animation-android:1.10.4
androidx.compose.animation:animation-core-android:1.10.4
androidx.compose.animation:animation-core:1.10.4
androidx.compose.animation:animation:1.10.4
androidx.compose.foundation:foundation-android:1.10.4
androidx.compose.foundation:foundation-layout-android:1.10.4
androidx.compose.foundation:foundation-layout:1.10.4
androidx.compose.foundation:foundation:1.10.4
androidx.compose.material:material-ripple-android:1.10.4
androidx.compose.material:material-ripple:1.10.4
androidx.compose.material3:material3-android:1.4.0
androidx.compose.material3:material3:1.4.0
androidx.compose.runtime:runtime-android:1.10.4
androidx.compose.runtime:runtime-annotation-android:1.10.4
androidx.compose.runtime:runtime-annotation:1.10.4
androidx.compose.runtime:runtime-retain-android:1.10.4
androidx.compose.runtime:runtime-retain:1.10.4
androidx.compose.runtime:runtime-saveable-android:1.10.4
androidx.compose.runtime:runtime-saveable:1.10.4
androidx.compose.runtime:runtime:1.10.4
androidx.compose.ui:ui-android:1.10.4
androidx.compose.ui:ui-geometry-android:1.10.4
androidx.compose.ui:ui-geometry:1.10.4
androidx.compose.ui:ui-graphics-android:1.10.4
androidx.compose.ui:ui-graphics:1.10.4
androidx.compose.ui:ui-text-android:1.10.4
androidx.compose.ui:ui-text:1.10.4
androidx.compose.ui:ui-tooling-preview-android:1.10.4
androidx.compose.ui:ui-tooling-preview:1.10.4
androidx.compose.ui:ui-unit-android:1.10.4
androidx.compose.ui:ui-unit:1.10.4
androidx.compose.ui:ui-util-android:1.10.4
androidx.compose.ui:ui-util:1.10.4
androidx.compose.ui:ui:1.10.4
androidx.concurrent:concurrent-futures:1.1.0
androidx.core:core-ktx:1.16.0
androidx.core:core-viewtree:1.0.0
androidx.core:core:1.16.0
androidx.customview:customview-poolingcontainer:1.0.0
androidx.documentfile:documentfile:1.0.0
androidx.dynamicanimation:dynamicanimation:1.0.0
androidx.emoji2:emoji2:1.4.0
androidx.graphics:graphics-path:1.0.1
androidx.interpolator:interpolator:1.0.0
androidx.legacy:legacy-support-core-utils:1.0.0
androidx.lifecycle:lifecycle-common-java8:2.9.4
androidx.lifecycle:lifecycle-common-jvm:2.9.4
androidx.lifecycle:lifecycle-common:2.9.4
androidx.lifecycle:lifecycle-livedata-core-ktx:2.9.4
androidx.lifecycle:lifecycle-livedata-core:2.9.4
androidx.lifecycle:lifecycle-livedata:2.9.4
androidx.lifecycle:lifecycle-process:2.9.4
androidx.lifecycle:lifecycle-runtime-android:2.9.4
androidx.lifecycle:lifecycle-runtime-compose-android:2.9.4
androidx.lifecycle:lifecycle-runtime-compose:2.9.4
androidx.lifecycle:lifecycle-runtime-ktx-android:2.9.4
androidx.lifecycle:lifecycle-runtime-ktx:2.9.4
androidx.lifecycle:lifecycle-runtime:2.9.4
androidx.lifecycle:lifecycle-viewmodel-android:2.9.4
androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4
androidx.lifecycle:lifecycle-viewmodel-savedstate-android:2.9.4
androidx.lifecycle:lifecycle-viewmodel-savedstate:2.9.4
androidx.lifecycle:lifecycle-viewmodel:2.9.4
androidx.loader:loader:1.0.0
androidx.localbroadcastmanager:localbroadcastmanager:1.0.0
androidx.print:print:1.0.0
androidx.profileinstaller:profileinstaller:1.4.0
androidx.savedstate:savedstate-android:1.3.2
androidx.savedstate:savedstate-compose-android:1.3.2
androidx.savedstate:savedstate-compose:1.3.2
androidx.savedstate:savedstate-ktx:1.3.2
androidx.savedstate:savedstate:1.3.2
androidx.startup:startup-runtime:1.1.1
androidx.tracing:tracing:1.2.0
androidx.transition:transition:1.6.0
androidx.versionedparcelable:versionedparcelable:1.1.1
androidx.window:window-core-android:1.5.0
androidx.window:window-core:1.5.0
androidx.window:window:1.5.0
com.google.guava:listenablefuture:1.0
org.jetbrains:annotations:23.0.0
org.jetbrains.kotlin:kotlin-stdlib:2.2.10
org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0
org.jetbrains.kotlinx:kotlinx-coroutines-bom:1.9.0
org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.9.0
org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0
org.jetbrains.kotlinx:kotlinx-serialization-bom:1.7.3
org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.7.3
org.jetbrains.kotlinx:kotlinx-serialization-core:1.7.3
org.jspecify:jspecify:1.0.0
```
