# CarTerminal v0.5.0 — experimental phone-to-head-unit link

CarTerminal uses the Redmi 9C NFC as the system unit and TEYES X1 as the screen, touch terminal, and audio output. Android 8+ client; Android 10+ Redmi required for a Scrcpy virtual display; Android 11+ required for system audio and Wireless Debugging. Current experimental release candidate: **v0.5.0**. The project includes the pinned Scrcpy Android server v5.0.1 (Apache-2.0) and a native CarTerminal Android client; it does not bundle Scrcpy's desktop SDL client.

## Scrcpy path

- ADB-over-Wi-Fi pairing via Android Wireless Debugging; both devices must join the same normal Wi-Fi LAN. Do not turn on the Redmi hotspot for this workflow. TEYES does not need its own ADB Wi-Fi setting.
- Portrait/landscape virtual display with TEYES-derived size/DPI, H.264 video, configurable max size/FPS/bitrate, fit/crop, reconnect, diagnostics.
- Multi-pointer touch, Android keys, text entry, TEYES clipboard paste to phone, optional phone-to-TEYES clipboard sync (off by default).
- Separate system-audio stream with AAC (default), Opus, or raw PCM output and source-PTS scheduling.
- Scrcpy display power controls are available; physical Redmi screen-off behavior with the virtual display is not confirmed.
- Optional MP4 recording captures the Scrcpy H.264 video and AAC system audio; files are limited to 10 minutes or 256 MB and can be shared from the app. Recording requires AAC and remains hardware-unverified.

## Диагностический журнал

Оба приложения ведут локальный журнал ошибок и важных событий. Он хранит максимум два файла по 64 КБ, удаляет старый файл при ротации и очищает IP-адреса, ADB-отпечатки, PIN и значения полей с паролями/токенами. Журнал можно посмотреть или отправить через системное меню «Поделиться». Он не загружается автоматически в публичный репозиторий: для этого понадобилась бы отдельная безопасная авторизация GitHub.

The stock HOME app remains the default. The client attempts to start it on the virtual display; MIUI/launcher compatibility depends on the phone. CarHome is optional.

## Installation and testing

The v0.5.0 experimental signed APKs are in [GitHub Releases](https://github.com/kaliastr2009-commits/CarTerminal/releases/tag/v0.4.8). Install the server APK on Redmi and client APK on TEYES. Pair Wireless Debugging once from the TEYES client, approve the ADB key on the phone, then start the Scrcpy virtual display. Install and test only while parked.

CI builds both APKs, verifies the pinned Scrcpy server/license assets, runs protocol tests, and signs the packages. These checks do not prove operation on Redmi/TEYES; no vehicle hardware check has been completed.

## Not yet implemented or validated

Phone-to-TEYES clipboard sync, recording, USB/OTG ADB host, TEYES microphone return, steering wheel/MCU/CAN/ACC/DSP integration, power/thermal lifecycle, and coordinated rollback are not complete. Camera forwarding is not suitable for this Android 11 Redmi generation and would not take priority over TEYES stock reverse/360 cameras. Keep stock TEYES firmware and APKs unchanged.

See [Scrcpy audit and compatibility status](docs/scrcpy-audit.md) and [virtual display plan](docs/virtual-display-plan.md). The older authenticated MediaProjection mode remains available as a fallback. Do not expose server port 8765 to the internet or enter passwords through the test UI.
