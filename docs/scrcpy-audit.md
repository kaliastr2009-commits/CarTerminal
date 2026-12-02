# Scrcpy integration audit for CarTerminal 0.4.0

Audited upstream **scrcpy v5.0.1**, commit `a60891aea193d92e7e5c3942700eca63f9d19a5f` ([source](https://github.com/Genymobile/scrcpy/tree/v5.0.1)). License: Apache-2.0 ([LICENSE](https://github.com/Genymobile/scrcpy/blob/v5.0.1/LICENSE)); upstream has no separate NOTICE file. No upstream source has been copied into CarTerminal yet, so the current changes do not create a derivative of scrcpy. If source is vendored later, preserve the license, attribution, and modified-file notices.

## Relevant upstream design

- Android server captures a display surface and encodes with `MediaCodec`; a rotation or display-configuration change restarts the capture session.
- Video, audio, and control use separate channels. Video is unbuffered by default to reduce latency; audio buffering is independently configurable.
- Input injection uses Android hidden `InputManager` APIs, which require the server to run with ADB shell privileges. A normal app cannot call these APIs.
- The desktop client uses SDL and FFmpeg; it is not an Android client APK that can be dropped onto TEYES.
- Scrcpy virtual displays can choose resolution and DPI and launch apps there, but creating and controlling those displays depends on its privileged server. It is not available to an ordinary `MediaProjection` app.
- System audio capture requires Android 11 or newer. The project target is Redmi 9C NFC; exact installed Android/MIUI version still needs device confirmation.

## CarTerminal implementation and limits

The paired app-based mode remains the fallback: Android `MediaProjection` + hardware H.264 `MediaCodec` on the phone, hardware `MediaCodec` decode on TEYES, and the existing authenticated connection. The integration branch now also has an experimental ADB/Scrcpy path: the client uploads the pinned server, requests a secondary display, parses H.264 stream metadata and sends live pointer/key messages. This code has not yet passed CI or run on devices. The first implementation disables Scrcpy audio, uses a fixed 5 Mbps / 30 FPS profile, and requires TCP ADB port 5555 to be enabled and authorized in advance.

The stock launcher remains the Android default. CarHome remains available as an optional HOME app and is not selected automatically. This permits the stock launcher to follow its own portrait/landscape behavior.

The paired fallback cannot force the stock launcher into a new resolution/DPI. The Scrcpy virtual display requires Android 10+ on Redmi; Android 8.1 on TEYES is acceptable as a video decoder client, but codec support/performance must be checked there. Launcher compatibility with secondary displays is device-dependent. Audio is not enabled in the Scrcpy path; Bluetooth remains the current audio option. Camera priority, ACC, steering buttons, microphone return, and automatic ADB reconnect remain unimplemented or unverified.

## Device checks still required

On a parked vehicle, verify portrait and landscape rotation on Redmi 9C NFC, launcher reflow, touch alignment, TEYES fit/crop modes, hardware H.264 decoding, reconnection after rotation and Wi-Fi loss, screen-off behavior, heat, and power use. These are hardware checks; a successful APK build does not prove them.
