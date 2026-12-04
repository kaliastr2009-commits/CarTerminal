# Scrcpy integration audit for CarTerminal v0.5.0

Audited upstream **scrcpy v5.0.1**, commit `a60891aea193d92e7e5c3942700eca63f9d19a5f` ([source](https://github.com/Genymobile/scrcpy/tree/v5.0.1)). License: Apache-2.0 ([LICENSE](https://github.com/Genymobile/scrcpy/blob/v5.0.1/LICENSE)). CarTerminal packages the pinned upstream Android server JAR and includes its license and notice assets; the TEYES-facing Android client is CarTerminal code because upstream's desktop client uses SDL/FFmpeg and is not an Android APK.

## Implemented in CarTerminal

- Starts the Scrcpy Android server as the explicitly ADB-authorized shell user and requests a separate virtual display with the selected portrait/landscape dimensions and DPI. The stock HOME app is launched on that display when Android accepts it; CarHome remains optional.
- Receives H.264 video on a dedicated stream and decodes it through Android `MediaCodec`; exposes maximum frame size, FPS, and bitrate. Fit mode preserves proportions; fill mode crops edges.
- Sends Scrcpy touch, key, and text control messages. The touch surface tracks multiple pointers and maps them from the displayed video rectangle to the virtual display size.
- Receives system audio on a separate stream. The client offers AAC (default), Opus, and raw PCM output and plays decoded audio through `AudioTrack`.
- Maps source presentation timestamps to the TEYES monotonic clock and schedules decoded frames/audio against that timeline to reduce drift.
- Can send TEYES clipboard text to the Redmi and request paste; optional phone-to-TEYES clipboard sync is off by default and requires explicit activation; exposes Scrcpy display power on/off controls.
- Uses Android 11 Wireless Debugging pairing, ADB TLS authorization, mDNS endpoint rediscovery after address/port changes, reconnect retries, and a connection diagnostics screen. Both devices must be on the same regular Wi-Fi LAN. Redmi hotspot mode is not needed.

CI has built both APKs, verified the packaged pinned server and Apache license assets, and passed protocol tests. This confirms compilation and tested protocol encoders only; it does not confirm behavior on either physical device.

CarTerminal also provides an app-private diagnostic log in both client and server apps. It keeps two rotating files capped at 64 KiB each, limits individual entries, and redacts IPv4 addresses, ADB fingerprints, PINs, clipboard labels, passwords, and tokens. A share-sheet action exports a bounded snapshot only after the user taps it. Automatic upload to GitHub is not configured because the APK must not contain a repository write token.

## Still missing or requires device/platform work

- **Physical phone screen off:** the Scrcpy display-power command is present, but its effect with a virtual display must be confirmed on Redmi. Do not treat this as verified screen-off operation.
- **Clipboard synchronization:** phone-to-TEYES sync is implemented as an opt-in while the Scrcpy session is active; it must still be checked on the actual Redmi/TEYES pair. Sensitive clipboard content may be copied, so the setting remains off by default.
- **Recording:** optional bounded H.264/AAC MP4 capture and share sheet are implemented. Requires AAC; validate MP4 playback, A/V sync, storage behavior, and hardware load on Redmi/TEYES.
- **ADB over USB/OTG:** current client is an ADB-over-Wi-Fi host; TEYES USB-host/OTG ADB discovery and transport are not implemented.
- **Microphone return:** TEYES microphone audio is not sent to Redmi. Scrcpy does not provide this route; Android app-level microphone injection is not available as a normal unprivileged feature.
- **Camera forwarding:** Scrcpy camera capture requires newer Android support than the Redmi's Android 11 generation. CarTerminal keeps TEYES reverse/360 camera functions untouched and does not intercept their display.
- **Steering wheel buttons and MCU/CAN/ACC/DSP integration:** no documented TEYES API or tested event/audio-routing interface has been established. Stock APKs/firmware remain untouched.
- **Automatic reconnect on ignition, sleep/wake, thermal/battery safeguards, coordinated client/server package updates and rollback:** not fully implemented or hardware-validated. The current ADB reconnect loop does not replace a tested vehicle power lifecycle.
- **Launcher compatibility:** launching the original HOME app on a secondary display depends on MIUI/launcher behavior and must be checked on the actual Redmi. Some apps may force the physical display or refuse secondary display launch.

## Hardware checks required

With the vehicle parked, test Android 11 Wireless Debugging pairing and reconnection, Redmi/TEYES shared Wi-Fi, portrait and landscape, launcher layout, resolution/DPI and touch alignment, hardware H.264 decode, AAC/Opus/PCM compatibility, A/V sync, display power, loss/recovery, heat, battery charging, and stock camera/audio/MCU behavior. No APK compilation result substitutes for these checks. Do not change TEYES firmware or штатные APKs.
