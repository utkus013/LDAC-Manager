# Restoring a configured LDAC preference

Android and the audio device negotiate an A2DP configuration on connection.
A new negotiation can select a default instead of the user's previous choice.
LDAC Manager tries to restore one configuration field. Verification reads
the configured preference at that moment. It cannot measure instantaneous
bitrate or guarantee that Android will retain the value indefinitely.

## Component map

```mermaid
flowchart TD
    UI[MainActivity and Compose] --> VM[MainViewModel]
    VM --> Refresh[RefreshCoordinator]
    VM --> Settings[ObservationSettings]
    Settings --> CDM[CompanionController]
    VM --> Receiver[AudioConnectionReceiver]
    Receiver --> Presence[PresenceEvents and PresenceAdapter]
    Service[LdacCompanionService] --> Presence
    Presence --> RC[RestorationCoordinator]
    Refresh -->|accepted hint via ViewModel| RC
    VM -->|manual ownership| RC
    VM --> BT[BluetoothConnectionManager]
    RC --> Env[AndroidRestorationEnvironment]
    Env --> BT
    BT -->|proxy actions| Codec[LdacController]
    Env --> Pref[PreferencesRepository]
    VM --> Pref
    RC -->|via environment| Log[DiagnosticLogger]
```

- [MainActivity](../app/src/main/java/com/ldacmanager/android/MainActivity.kt) hosts Compose Material 3 screens and permission
  and chooser launchers. [MainViewModel](../app/src/main/java/com/ldacmanager/android/ui/MainViewModel.kt) manages the
  dynamic receiver, manual selections and UI state. Pull-to-refresh and Settings
  refresh use [RefreshCoordinator](../app/src/main/java/com/ldacmanager/android/ui/RefreshCoordinator.kt). Changed inputs
  suppress an obsolete result and reserve one replacement fetch.
- [QualityRestorer](../app/src/main/java/com/ldacmanager/android/service/QualityRestorer.kt) shares a coordinator across
  UI and service lifetimes. [PresenceEvents](../app/src/main/java/com/ldacmanager/android/service/PresenceEvents.kt)
  connects device preferences and optional UI listeners.
  [LdacCompanionService](../app/src/main/java/com/ldacmanager/android/service/LdacCompanionService.kt) can start without a screen.
- [PreferencesRepository](../app/src/main/java/com/ldacmanager/android/data/PreferencesRepository.kt) keeps per-address
  quality and automation choices separate from [appearance and haptics](../app/src/main/java/com/ldacmanager/android/ui/UiPreferences.kt).
  Settings also links to Diagnostics, About and Permissions & Privacy.

## Authorization and Android versions

BLUETOOTH_CONNECT grants access to connected devices. The companion chooser
authorizes a specific device for this app. LDAC Manager requires that association
for changes and uses it to observe presence. Authorization cannot make an
Android implementation expose restricted codec methods.

[CompanionController](../app/src/main/java/com/ldacmanager/android/bluetooth/CompanionController.kt) uses
[AssociationDirectory](../app/src/main/java/com/ldacmanager/android/bluetooth/AssociationDirectory.kt) to resolve current
records. Missing addresses, conflicting IDs and ambiguous matches cannot silently
select another device. Reassociation may replace an ID without changing the address.

| API | Association and observation | Service |
|---|---|---|
| 31–32 | Legacy address list, onDeviceFound, address observation | Address callbacks |
| 33–35 | myAssociations, onAssociationPending, address observation | AssociationInfo and legacy fallback |
| 36+ | ObservingDevicePresenceRequest with current ID | DevicePresenceEvent and fallbacks. Removal gated at 36.1 |

[ObservationSettings](../app/src/main/java/com/ldacmanager/android/service/ObservationSettings.kt) saves enablement
after registration. Disabling cancels work first and can leave a cleanup marker
if stopping observation fails. Reconciliation checks missing associations,
pending cleanup and permission recovery without routinely re-registering healthy
devices. [PermissionSession](../app/src/main/java/com/ldacmanager/android/bluetooth/PermissionSession.kt) prevents a
regrant from reviving a revoked callback.

[BluetoothConnectionManager](../app/src/main/java/com/ldacmanager/android/bluetooth/BluetoothConnectionManager.kt) uses
[ProfileAcquisition](../app/src/main/java/com/ldacmanager/android/bluetooth/ProfileAcquisition.kt) to claim one result.
The five-second timeout covers binding. Late proxies are released. Cleanup
failure cannot turn a submitted write into a retry.

[LdacController](../app/src/main/java/com/ldacmanager/android/bluetooth/LdacController.kt) reflects getCodecStatus,
getCodecConfig, accessors, the constructor and setCodecConfigPreference. It
rereads the configuration, requires codec type 4 and skips an equivalent choice.
It sets priority 1000000 and codecSpecific1 while preserving type, sample rate,
bit depth, channel mode and codecSpecific2 through 4.
[LdacQuality](../app/src/main/java/com/ldacmanager/android/data/LdacQuality.kt) maps 1000, 1001, 1002 and 1003 to High,
Balanced, Connection priority and Adaptive. Reading 3 also means Adaptive.
Non-SDK access can vary with Android version and manufacturer.

## From connection to verification

[PresenceAdapter](../app/src/main/java/com/ldacmanager/android/service/PresenceAdapter.kt) merges edges per address
without a global cooldown. Modern BLE proximity alone cannot establish an audio
transition. A legacy disappearance triggers an audio probe. Before API 36 a new
appearance during that probe can replace the automatic generation. On API 36
a mirrored legacy event must not reopen an established connection.

```mermaid
sequenceDiagram
    participant P as Presence adapter
    participant C as Coordinator
    participant U as UI refresh
    participant B as Android profile
    P->>C: Eligible connection
    C->>C: Schedule fallback at 2 s
    opt Accepted LDAC observation before fallback
        U->>C: Matching ticket and generation
        C->>C: Cancel timer and advance same operation
    end
    C->>B: Acquire and validate device, association and codec
    opt Different preference and current ownership
        C->>B: Request saved quality
    end
    C->>C: Wait for verification deadline
    C->>B: Acquire again and read configured quality
    B-->>C: Match, mismatch or read failure
```

[RestorationCoordinator](../app/src/main/java/com/ldacmanager/android/service/RestorationCoordinator.kt) tracks one
automatic operation per address on the main looper. Manual selection cancels
older automatic work. Callback checks cover operation and acquisition identity,
permission, automation and saved quality. Cancellation cannot undo a request
already submitted to Android.

```mermaid
stateDiagram-v2
    [*] --> Pending
    Pending --> Attempt: fallback or hint
    Attempt --> Retry: temporary failure with budget
    Retry --> Attempt: deadline
    Attempt --> Verify: submitted or already correct
    Verify --> Recovery: first mismatch with budget
    Recovery --> Attempt: wait 2 s
    Verify --> Done: match, read failure or final mismatch
    Attempt --> Done: terminal failure or exhausted
    Pending --> Cancelled
    Retry --> Cancelled
    Attempt --> Cancelled
    Verify --> Cancelled
    Recovery --> Cancelled
    Cancelled --> [*]
    Done --> [*]
```

Disconnection, disabling automation, permission loss and superseding ownership
can invalidate work. Recovery cannot start another retry cycle.

[RestorationPolicy](../app/src/main/java/com/ldacmanager/android/service/RestorationPolicy.kt) permits a fresh accepted
UI read of active LDAC started after scheduling to advance a pending connection
operation. The restoration checks its own live profile before writing.

- Ordinary attempts wait 2 seconds initially and between temporary failures
  such as profile timeouts or unavailable codec information. Early audio
  absence can be temporary. Confirmed loss, permission failures and unsupported
  reflection are terminal.
- Promoted retries target 2, 5 and 8 seconds after scheduling. A missed slot
  waits another 2 seconds. Four application attempts cover all paths.
- Verify after 1.5 seconds, with a 3.5-second floor from scheduling on the
  promoted first attempt. A mismatch allows one recovery after 2 seconds if
  budget remains. Verification reads consume no attempt. Success ends the operation.

While minimized the UI receiver may remain registered. After dismissal, companion
delivery can still use the ordinary fallback without UI inspection. There is no
polling loop, periodic job, foreground service or boot receiver. Force-stop and
manufacturer restrictions can prevent delivery.

## Diagnostics

[RestorationTiming](../app/src/main/java/com/ldacmanager/android/service/RestorationTiming.kt) measures monotonic intervals.
[DiagnosticLogger](../app/src/main/java/com/ldacmanager/android/util/DiagnosticLogger.kt) uses neutral device labels.
[DiagnosticHistory](../app/src/main/java/com/ldacmanager/android/util/DiagnosticHistory.kt) retains 200 entries with
sanitized messages of up to 256 characters. Serial asynchronous writes use
generation checks and staged replacement. Abrupt exit can lose recent changes.
Copied history is marked sensitive. Backup rules exclude both preference
stores and logs. The app requests no internet permission.
