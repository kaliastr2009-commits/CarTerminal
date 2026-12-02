# Independent virtual display: implementation notes

## Current state

CarTerminal v0.4.2 captures the phone's physical display with `MediaProjection`. The `VirtualDisplay` in `Capture` is only the projection's encoder sink (`VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR`); it does not create an independent Android display for launching apps. No virtual-display mode is shipped yet.

## Scrcpy path audited

Pinned upstream is scrcpy v5.0.1 (`a60891aea193d92e7e5c3942700eca63f9d19a5f`, Apache-2.0). Its `NewDisplayCapture` creates a separate display with configurable resolution and DPI, tracks geometry changes, and can launch an app on that display. The Android server is started by an ADB host under the `shell` identity. That privilege is why an ordinary CarTerminal app cannot call the same hidden display and input APIs directly.

The TEYES Android client cannot use scrcpy's SDL/FFmpeg desktop client as-is. The intended adaptation is: use an ADB host/authorized shell channel to start the pinned server on Redmi; consume H.264 with CarTerminal's Android `MediaCodec` client; route input to the selected display with Scrcpy's display-aware injection. Keep the existing MediaProjection path as fallback.

## Work sequence

1. Add an ADB transport/bootstrap for TEYES with explicit first-time authorization; persist only the generated host key and device pairing material needed for reconnect.
2. Package/build the pinned Scrcpy Android server reproducibly and preserve Apache-2.0 attribution and modified-file notices.
3. Add a separate-display profile. Select dimensions and DPI from TEYES's actual display metrics; do not resize the phone's physical display.
4. Launch the stock launcher on the virtual display when it supports secondary displays; provide a selectable app launch fallback. Keep physical display and stock camera path intact.
5. Map touch coordinates into the virtual display and use the shell-side multi-pointer input implementation. Keep the current Accessibility gestures only for physical-display fallback.
6. Add lifecycle cleanup, reconnect, diagnostics and fallback when ADB/server/display creation fails.
7. Verify CI, signed APKs, then test on Redmi 9C NFC and TEYES X1 while parked. CI cannot validate OEM display policies, input, camera priority, or thermal behavior.

## Device-dependent requirement

The first ADB authorization/pairing must be completed on the phone (or through a previously authorized USB/ADB host). This is a one-time physical approval. Whether Redmi's installed Android/MIUI exposes Wireless debugging and whether TEYES X1 can act as the ADB host are not yet confirmed. Until then, the current physical-display mode remains the only available mode.

## Implementation progress

The branch now contains ADB v1 framing, 2048-bit RSA host-key persistence/encoding/signing, and a direct TCP CNXN/AUTH plus one-shell-stream transport. The client adds a read-only ADB check on TCP port 5555; it reports Android release and stores the host key only in app-private no-backup storage. Tests cover framing corruption, key encoding/persistence, and a mock adbd handshake. This is still groundwork: wireless pairing/discovery, multi-stream transport, Scrcpy server packaging/launch, Scrcpy video/control protocol adaptation, and virtual-display lifecycle remain pending. ADB requires adbd to be enabled on the phone and its host key approved there. No APK should be described as having independent virtual-display support until the end-to-end path builds and works.
