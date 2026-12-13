# Changelog

# 

# This document records the development history of LDAC Manager.

# 

# Version 1.0 is the first public release. All preceding versions represent internal development milestones and were not publicly distributed.

# 

# v1.0 — First stable release

# 

# Features

# 

# Per-device LDAC quality preferences.

# 

# Four quality modes: High quality, Balanced, Connection priority and Adaptive.

# 

# Automatic quality restoration when associated Bluetooth audio devices reconnect.

# 

# Configured codec information and restoration verification.

# 

# Light, dark, pure black and dynamic color appearance options.

# 

# Configurable haptic feedback.

# 

# Persistent, privacy-conscious diagnostic history.

# 

# Event-driven background operation without continuous polling.

# 

# No root, Shizuku, Accessibility Service or internet permission required.

# 

# Publication

# 

# Released under GPL-3.0-only.

# 

# Added source code documentation and explanatory comments.

# 

# Published architecture diagrams, testing records and compatibility limitations.

# 

# Added privacy documentation, contribution guidelines and third-party notices.

# 

# Prepared the public repository and application screenshots.

# 

# The final APK is byte-for-byte identical to the validated v1.0-RC1 production binary.

# 

# Internal development milestones

# 

# v1.0-RC1 — Production release candidate

# 

# Introduced a dedicated production signing identity.

# 

# Added a release signing and verification script.

# 

# Aligned application version metadata with the first stable release.

# 

# Corrected an R8 optimization-related startup failure involving Kotlin collection classes.

# 

# Retained release optimization with a targeted preservation rule.

# 

# Reduced the APK size to approximately 2.5 MiB.

# 

# Verified native library alignment for 16 KB page-size compatibility.

# 

# Inspected production APK permissions, manifest, signing and backup configuration.

# 

# Validation included 213 JVM tests and 10 Android instrumentation tests, production emulator checks on APIs 31, 33, 35, 36 and 37, and physical acceptance of the signed production APK.

# 

# v0.9.5-A — Final interface corrections

# 

# Restored consistent spacing between cards when LDAC is inactive.

# 

# Clarified the automatic restoration description when another codec is active.

# 

# Preserved the existing Bluetooth behavior and restoration architecture.

# 

# This milestone concluded application development before release engineering.

# 

# v0.9.5 — Pre-release correctness and launcher identity

# 

# Added recovery controls for unsuccessful diagnostic history deletion.

# 

# Corrected stale restoration generations during rapid reconnection on legacy companion callback paths.

# 

# Improved connected-device presentation when Bluetooth is disabled or a device disconnects.

# 

# Replaced unsafe framework exception details with controlled user-facing messages.

# 

# Allowed automatic restoration to be disabled while LDAC is inactive.

# 

# Introduced a custom dot-matrix waveform launcher icon.

# 

# Added adaptive, monochrome and legacy launcher icon resources.

# 

# Validation: 213 JVM tests and 10 Android instrumentation tests passed.

# 

# v0.9.4-C — Interface refinement and navigation

# 

# Corrected internal predictive back navigation.

# 

# Removed unwanted full-screen scaling and fading during internal back gestures.

# 

# Improved back gesture cancellation and completion handling.

# 

# Refined the theme selection dialog.

# 

# Improved selected-quality contrast across appearance modes.

# 

# Clarified pure black appearance and diagnostic deletion descriptions.

# 

# Validation: 201 JVM tests and 9 Android instrumentation tests passed.

# 

# v0.9.4-B — Settings and appearance

# 

# Expanded application settings and appearance controls.

# 

# Added system, light and dark theme selection.

# 

# Introduced dynamic colors and pure black dark appearance.

# 

# Added configurable haptic feedback.

# 

# Integrated diagnostic history, device refresh and application information into Settings.

# 

# Added permissions and privacy explanations.

# 

# v0.9.4-A — Interface redesign

# 

# Introduced a redesigned Material 3 interface.

# 

# Added custom dot-matrix headings and locally drawn visual elements.

# 

# Redesigned connected-device information and audio quality selection.

# 

# Improved the presentation of automatic restoration controls.

# 

# Established a consistent monochrome visual identity.

# 

# v0.9.3-B — Readiness-assisted restoration

# 

# Introduced readiness-assisted automatic restoration using existing UI codec observations.

# 

# Allowed a pending restoration to advance when active LDAC was observed.

# 

# Required independent Bluetooth profile validation before submitting a codec request.

# 

# Preserved the ordinary restoration fallback for background operation.

# 

# Maintained bounded retry and verification behavior.

# 

# Avoided additional Bluetooth inspections and continuous polling.

# 

# Development measurements indicated approximately 74% lower application latency in the foreground and 68% lower latency while minimized on the tested hardware.

# 

# These measurements represent the timing of configured quality application, not instantaneous audio bitrate or universal performance guarantees.

# 

# v0.9.3-A — Restoration performance measurement

# 

# Added monotonic restoration timing instrumentation.

# 

# Recorded Bluetooth profile acquisition, codec readiness, request and verification intervals.

# 

# Added per-operation counters for attempts, retries, recovery and codec writes.

# 

# Measured existing UI codec observations without introducing additional Bluetooth inspections.

# 

# Preserved the existing restoration timing policy.

# 

# Validation: 133 JVM tests passed.

# 

# v0.9.2 — Privacy and persistent diagnostics

# 

# Introduced persistent, app-private diagnostic history.

# 

# Limited retained history to 200 entries.

# 

# Added neutral device labels and diagnostic identifier filtering.

# 

# Implemented asynchronous diagnostic storage and clearing.

# 

# Marked copied diagnostic history as sensitive clipboard content.

# 

# Excluded device preferences and diagnostics from Android backup and transfer rules.

# 

# Improved terminal diagnostics when LDAC is inactive.

# 

# Validation: 114 JVM tests passed.

# 

# v0.9.1 — Companion API compatibility

# 

# Introduced version-specific companion association and presence observation handling.

# 

# Added support for modern association IDs and Android presence events.

# 

# Preserved compatibility with legacy address-based observation.

# 

# Normalized overlapping companion and A2DP connection callbacks.

# 

# Improved duplicate restoration prevention across callback sources.

# 

# Distinguished Bluetooth audio connection events from BLE proximity.

# 

# Improved association resolution, reassociation and chooser lifecycle handling.

# 

# Preserved existing healthy observation registrations during upgrades.

# 

# Validation: 90 JVM tests passed.

# 

# v0.9 — Verification recovery and startup reconciliation

# 

# Added one bounded recovery cycle following a confirmed configuration mismatch.

# 

# Kept recovery within the existing restoration attempt budget.

# 

# Added startup reconciliation of saved automatic restoration preferences.

# 

# Improved handling of missing companion associations and pending observation cleanup.

# 

# Preserved saved quality preferences when associations became unavailable.

# 

# Avoided unnecessary registration of healthy observations.

# 

# Validation: 54 JVM tests passed.

# 

# v0.8.3 — Observation and permission consistency

# 

# Serialized automatic restoration enablement and observation registration.

# 

# Persisted automatic restoration only after successful observation registration.

# 

# Added cleanup tracking for unsuccessful observation removal.

# 

# Improved handling of Nearby devices permission denial, revocation and regrant.

# 

# Prevented obsolete callbacks from resuming after permission recovery.

# 

# Preserved saved device preferences during permission loss.

# 

# Validation: 38 JVM tests passed.

# 

# Post-reboot restoration was also physically demonstrated on the tested phone after unlocking, without opening the application or introducing a boot receiver.

# 

# v0.8.2 — Profile acquisition and retry handling

# 

# Introduced a five-second Bluetooth profile acquisition timeout.

# 

# Ensured exactly-once delivery of profile acquisition results.

# 

# Added cleanup for late and repeated profile callbacks.

# 

# Introduced coordinated UI refresh handling.

# 

# Prevented overlapping refreshes and obsolete UI results.

# 

# Distinguished temporary restoration failures from terminal failures.

# 

# Preserved bounded restoration retries.

# 

# Validation: 26 JVM tests passed.

# 

# v0.8.1 — Shared restoration coordination

# 

# Introduced an application-scoped restoration coordinator shared by UI and background service paths.

# 

# Added independent restoration operation ownership for each device.

# 

# Prevented duplicate restoration operations.

# 

# Prioritized manual quality selections over older automatic operations.

# 

# Improved cancellation throughout asynchronous restoration stages.

# 

# Added safeguards against obsolete Bluetooth callbacks.

# 

# Validation: 12 JVM tests passed.

# 

# For detailed implementation information, see Architecture.

# 

# For release validation, hardware coverage and known testing limitations, see Testing.

