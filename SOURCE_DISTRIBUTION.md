# LDAC Manager 1.0 source distribution

Download **LDAC-Manager-v1.0-source.zip** alongside **LDAC-Manager-v1.0.apk**.
No account, fee or request to the maintainer should be necessary. Both downloads
must remain available together. GitHub's automatically generated tag archives
cover the repository at the tag and omit this package's library extracts.

## Which revision?

The recorded production source is commit
`6b31a3783d900d29c88b2403a9d5d5fca1ee13a6`, tree
`1a0ab804e4e7470301822214127db9a98b6b39ed`. The APK's embedded VCS metadata
reports `3f7306605f0f776c685057b16c1df291f3ee0b12`, the preceding checkout.
The release changes were recorded in the subsequent production commit.
The earlier tree alone lacks the version code 2 update, visible v1.0 label,
release signing helper and targeted Kotlin R8 rule. The APK has version code 2.
The VCS entry records a revision, not a digest of the working directory.
The later publication tree adds documentation, attribution and Kotlin comments.
It is not the original build checkout.

APK SHA-256
`F61F9D6F4BB5270B5ADFD58F33740BE62CBA8AFA9F188281202E02899E066F92`

## Using the archive

- **project/** holds all 89 original tracked files, including resources, tests,
  Gradle wrapper, catalogs, scripts and app/src/main/keepRules/rules.keep.
  The top-level LICENSE applies to the original project contributions under
  GPL-3.0-only. Third-party files retain their own terms.
- **libraries/** contains editable upstream sources. **SOURCES.tsv** lists
  the exact Maven source URLs and SHA-256 values of the original JARs before
  extraction. Additional native, schema and resource sources are described below.
- **INVENTORY.tsv** maps the release runtime graph to APK evidence. DEX
  matches use R8 original-to-output class names and APK class definitions.
  A marker is evidence of packaging, not proof that library code executed.
  Several additional Kotlin extension and annotation sources are supplied
  because inlined and compile-time uses need not leave a class definition.
  No direct class match was found for the empty lifecycle-viewmodel facade
  or kotlinx-serialization-core-jvm. The Android viewmodel variant is included.
- **notices/** includes the upstream coroutines notice, Kotlin attribution and
  license entries copied from the APK. Read [third-party notices](THIRD_PARTY_NOTICES.md)
  with [GPLv3](LICENSE) and [Apache 2.0](LICENSE-APACHE-2.0.txt).

## Build and install a modified copy

From project/ use a JDK 25 environment, Android SDK Platform 37, Build Tools
36.0.0 and the included Gradle 9.6.0 wrapper. Set ANDROID_HOME to your SDK.
The wrapper resolves Gradle, Android Gradle plugin 9.5.3, Compose compiler
plugin 2.2.10 and published dependencies from the configured repositories.
The normal build uses the published binaries. The source extracts are for
inspection and modification, not a preconfigured offline Maven repository.

```sh
sh gradlew :app:assembleDebug
sh gradlew :app:assembleRelease
```

Use gradlew.bat on Windows. Install the debug APK from app/build/outputs/apk/debug/
on a separate device or profile without a conflicting installation. For your
own release build, use zipalign and apksigner from Android Build Tools with
your own key on the unsigned APK under app/build/outputs/apk/release/.
See [Android's signing instructions](https://developer.android.com/build/building-cmdline#sign_cmdline).
The original Sign-Release.ps1 is a maintainer-specific helper, not a prerequisite.
An independently signed build ordinarily cannot update the official APK
in place. No private credentials are included. No byte-identical reproduction
of the signed APK is promised.

## Library inputs

The package preserves module source paths, AAR resource XML, manifests
and consumer rules where applicable. Upstream inputs include the following
AndroidX release revisions in [frameworks/support](https://android.googlesource.com/platform/frameworks/support/).

| Component | Revision | Supplement |
|---|---|---|
| Core 1.16.0 | `096ee90dd35920496448ba4b5c14f3979bcfee47` | core/core/src/main resources and stableAidl |
| Compose UI and Foundation 1.10.4 | `6b6d8d062bfb0daa907101a196d1ea43d60ecfe2` | androidMain resources |
| Material 3 1.4.0 | `5113b82a4ed6416d6344efa50e41db8cb65928ff` | androidMain resources |
| Graphics Path 1.0.1 | `8a05a22af450d589ef911d772a001a49dcb05b71` | graphics/graphics-path main sources and build.gradle |
| Emoji2 1.4.0 | `2d25c5e925564cf1f52fb6d2f88088d2dd5becfe` | emoji2/emoji2 relocation configuration |

For Graphics Path use the Android NDK toolchain with CMake 3.22.1,
the module's C++17 flags, version script and CMakeLists.txt. The APK ships
the AAR's original arm64-v8a, armeabi-v7a, x86 and x86_64 binaries.
Emoji2's supplemental sources include the [Noto adapters](https://android.googlesource.com/platform/external/noto-fonts/+/5254d1e7e65c6826ee5a7a797ad6927c2714355d/emoji-compat-flatbuffers/)
and [FlatBuffers Java 1.12.0](https://repo.maven.apache.org/maven2/com/google/flatbuffers/flatbuffers-java/1.12.0/flatbuffers-java-1.12.0-sources.jar).
To modify a library, use its upstream build system, publish the modified
artifact to a local repository and point your checkout at that version.
The full upstream monorepos and general-purpose tools are not bundled.

## Redistribution

For network downloads follow [GPLv3 sections 1 and 6(d)](https://www.gnu.org/licenses/gpl-3.0.html#section6).
Provide equivalent access to the corresponding source at no additional charge.
If hosting source separately, put clear directions beside the binary and
maintain availability for as long as the binary is offered. A moving branch
or an unmonitored upstream link is insufficient. Keep the accompanying
licenses, notices and build inputs with the matching version. Update source
and modification notices when distributing changed versions.
