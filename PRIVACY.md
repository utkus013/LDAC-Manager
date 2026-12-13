# Privacy

LDAC Manager has no internet permission, advertising, analytics or tracking SDK.
The app uses Android's local Bluetooth and companion services.

## Access and storage

- Nearby devices (BLUETOOTH_CONNECT) allows the app to inspect connected audio
  devices and request codec preferences. Revoking it pauses Bluetooth operations.
  Saved preferences remain available if you grant permission again.
- Android manages the companion association you approve. Companion background
  and presence permissions let Android notify the app about associated devices.
  Turning restoration off stops automatic work and requests observation cleanup.
  The association is separate from that switch.
- Private preferences use device addresses to distinguish devices. They can
  include names, selected quality, automation, permission recovery and observation
  cleanup state. Theme and interaction settings use a separate private store.
- Android backup rules exclude these preference files, their backup copies and
  local diagnostics from cloud backup and device transfer. Logs also use the
  app's no-backup directory. Manufacturer transfer tools may behave differently.

## Diagnostics

Settings → Diagnostic history displays up to 200 recent entries, newest first.
Timestamps, codec names, requested modes, timing and failure categories can
reveal usage patterns. Device labels are neutral. Before storage, messages are
bounded to 256 characters and filtered for identifiers and unsafe details.
Review logs yourself before sharing. Filtering cannot identify every sensitive detail.

**Copy logs** puts the retained history on Android's clipboard with a sensitive
content flag. Clipboard behavior depends on Android and the keyboard. Other
copies, including text you paste elsewhere, are outside the app's control.

**Clear history** asks for confirmation, clears the displayed entries and
requests deletion of the private history file. Retry if cleanup fails.
Storage is asynchronous. Abrupt process termination can interrupt a pending
write or deletion. New events can appear after clearing. This action does
not remove your device preferences, association or previously copied text.
