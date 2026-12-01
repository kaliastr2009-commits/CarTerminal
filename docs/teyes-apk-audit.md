# TEYES stock APK static audit

Audit scope: the six stock APKs supplied in the project conversation. APK files were read-only; none were modified or installed. Package metadata and manifest declarations were parsed locally. This is static analysis only; behavior on the UIS8141E head unit is not confirmed.

| File | Package | Android min/target | Relevant declared components and access | SHA-256 |
|---|---|---:|---|---|
| `190009502_com.syu.camera360.apk` | `com.syu.camera360` | 16 / 26 | DVR/camera activities; CAMERA, WRITE_SETTINGS, WRITE_SECURE_SETTINGS | `0f4d8bedf7568e57ec1f1f752c4321a2b58da27d271176ed2a749fa34432c1ab` |
| `190009508_com.syu.bt.apk` | `com.syu.bt` | 8 / 21 | Bluetooth phone, contacts, call-log activities; phone/Bluetooth services and receivers; includes privileged secure-settings and app-specific `com.syu.bt` permission declarations | `e3570a20a3419eb3e656db04e6e6bff69910fc1f9b228100dcad1ad04d770fbd` |
| `190013004_com.syu.eq.apk` | `com.syu.eq` | 8 / 26 | DSP/EQ activities and a service; RECORD_AUDIO, MODIFY_AUDIO_SETTINGS | `17eef1a8596bf4f907c267e65105d5e5de5aed09161760222a9892e5db37326b` |
| `190095001_com.syu.standby.apk` | `com.syu.standby` | 16 / 17 | Standby activity; coarse/fine location, Internet | `e37b0442a3056b0c750dd4619f714e3cb98afa8a7d956cb08bb347477bc592fc` |
| `190095002_com.syu.av(1).apk` | `com.syu.av` | 16 / 26 | AV activity; camera and storage access | `9e3185b357fecb50a6ac1f43ae847535639cd2b29c319be004c6a6430931be25` |
| `190095005_com.syu.gallery.apk` | `com.syu.gallery` | 19 / 26 | Media/gallery activities and image preload service; storage, overlay, audio and wallpaper access | `72984ec528939a7458bed333c77363dad62f9d76294fcf4058cca1f08ef24dae` |

## Integration implications

- Preserve the stock BT, EQ/DSP, camera/DVR, AV and standby packages. No safe public intent or stable MCU/CAN contract was confirmed by manifest inspection alone.
- Stock apps request privileged permissions (for example `WRITE_SECURE_SETTINGS`, `WRITE_MEDIA_STORAGE`) that ordinary third-party apps cannot assume. Do not copy those permissions or rely on them being granted to CarTerminal.
- Camera priority should be implemented by yielding the foreground/display when TEYES launches its reverse-camera view. This needs parked-device testing; the supplied APK metadata does not establish how the MCU launches or overlays camera output.
- DSP and amplifier routing should stay with TEYES' existing audio path. The EQ app’s microphone/audio declarations are not evidence of a supported external microphone API.
- Next useful step is device-side, read-only inspection of installed package names, exported activities/intents and observed camera/ACC behavior. Do not edit or replace stock APKs.
