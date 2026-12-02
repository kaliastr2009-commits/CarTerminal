# Independent virtual display: implementation notes

## Current state

The existing paired Wi-Fi video mode still mirrors the phone's physical display. A separate experimental Scrcpy path is now wired in the client: it uploads the pinned server through ADB, requests a virtual display at the TEYES resolution/DPI, decodes H.264 with Android `MediaCodec`, and maps live multi-pointer events to Scrcpy's control channel. The UI offers portrait and landscape profiles and attempts to start the phone's selected HOME package on the virtual display.

The initial video/input implementation passed CI and produced signed APKs; the current audio and quality-controls changes still need their CI run. Nothing has been tested on the Redmi or TEYES. Independent display needs Android 10+ on the phone, an authorized ADB endpoint. The development branch adds Android 11 Wireless Debugging pairing using the phone's pair code and connect port; both devices must be on the same normal Wi‑Fi network, not the phone's hotspot. Audio playback capture needs Android 11+; on older versions Scrcpy reports audio unavailable while video can continue. Exit returns to the physical-display fallback.

## Scrcpy path audited

Pinned upstream is scrcpy v5.0.1 (`a60891aea193d92e7e5c3942700eca63f9d19a5f`, Apache-2.0). Its `NewDisplayCapture` creates a separate display with configurable resolution and DPI, tracks geometry changes, and can launch an app on that display. The Android server is started by an ADB host under the `shell` identity. That privilege is why an ordinary CarTerminal app cannot call the same hidden display and input APIs directly.

The TEYES Android client cannot use scrcpy's SDL/FFmpeg desktop client as-is. The intended adaptation is: use an ADB host/authorized shell channel to start the pinned server on Redmi; consume H.264 with CarTerminal's Android `MediaCodec` client; route input to the selected display with Scrcpy's display-aware injection. Keep the existing MediaProjection path as fallback.

## Remaining work

1. Pass CI for the AAC audio receiver and user-selectable resolution cap, FPS, and bitrate.
2. Verify codec support and A/V timing in CI where possible; actual performance, phone heat, and DSP routing require the devices.
3. Check how the stock launcher behaves on the secondary display; add an app-selection fallback if HOME cannot run there.
4. Test on Redmi 9C NFC and TEYES X1 while parked. CI cannot validate OEM display policies, input, camera priority, audio, or thermal behavior.

## Device-dependent requirement

The first ADB authorization must be completed on the phone (or with a previously authorized host). The ADB key stays in the client app's private no-backup directory. Whether Redmi's installed Android/MIUI exposes ADB over Wi-Fi consistently across reboots is not yet confirmed. TEYES is the ADB host; no root or stock TEYES APK changes are intended.

## Implementation progress

The branch contains ADB v1 framing and RSA authorization, pinned unmodified Scrcpy v5.0.1 server package with Apache-2.0 license, a video parser, and client launch/decode/touch. The first client tranche passed CI. This tranche adds AAC audio decode and quality settings and is pending CI. ADB pairing/discovery is not automated; TCP ADB must already be enabled. Do not describe the feature as field-tested until physical-device checks are complete.
