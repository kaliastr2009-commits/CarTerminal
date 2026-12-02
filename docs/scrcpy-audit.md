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

The current app-based path stays unprivileged: Android `MediaProjection` + hardware H.264 `MediaCodec` on the phone, hardware `MediaCodec` decode on TEYES, and the existing paired/authenticated connection. Low-latency encoder mode is requested on Android 11+ when available; small TCP buffers limit queued video. The source display keeps Android's current orientation; the TEYES client fits or crops proportionally. Rotation, resolution, or density changes end the old stream so the client reconnects and the encoder is created using the new physical-display geometry. Touches are normalized against the displayed video and mapped back to the phone's current physical display. The integration branch adds sampled Accessibility gestures for up to 10 pointers, allow-listed system navigation/volume commands, and text setting for the focused non-password field. Multi-touch arrives as a completed gesture after fingers lift, and text injection depends on app accessibility support; neither matches Scrcpy's live hidden input stream.

The stock launcher remains the Android default. CarHome remains available as an optional HOME app and is not selected automatically. This permits the stock launcher to follow its own portrait/landscape behavior.

This app-based path cannot force the stock launcher into a new resolution/DPI or launch apps on a separate virtual display. Navigation/volume actions and non-password text setting use Accessibility and are limited by the target app. Display-aware live input and independent virtual displays require an explicitly authorized ADB-shell backend based on scrcpy-server; they are not claimed as implemented. Accessibility multi-touch is approximate and must be checked with maps and other apps. Android 8.1 on TEYES can receive the H.264 stream, but actual codec support and performance must be checked on the head unit. Phone audio capture is not available through scrcpy on Android 10; Bluetooth remains the current audio path.

## Device checks still required

On a parked vehicle, verify portrait and landscape rotation on Redmi 9C NFC, launcher reflow, touch alignment, TEYES fit/crop modes, hardware H.264 decoding, reconnection after rotation and Wi-Fi loss, screen-off behavior, heat, and power use. These are hardware checks; a successful APK build does not prove them.
