# ADB Wi-Fi: IP, port, hotspot and shared Wi-Fi

Android 11+ Wireless Debugging assigns a new TCP port dynamically. CarTerminal therefore must not pin port 5555 or any other fixed port for the secure ADB service. It stores the paired Redmi device GUID, uses the matching `_adb-tls-connect` mDNS service, and updates the saved phone IP and connect port after a successful connection. The previously saved endpoint is tried first for fast reconnect.

For a stable phone IP on a home/router network, configure a DHCP reservation in the router using the Redmi Wi-Fi MAC address. A DHCP reservation is optional; it does not fix ADB's random port. The app discovers that port from mDNS.

Supported network layouts:

- Redmi is connected as a Wi-Fi client to the TEYES hotspot.
- Redmi and TEYES are both clients on the same router or access point.
- Redmi hotspot is used only if MIUI keeps Wireless Debugging enabled and lets TEYES reach the phone. Some MIUI builds turn Wireless Debugging off while the Redmi hotspot is active; Android does not expose a CarTerminal API to force it back on. In that case use the TEYES hotspot or a shared router.

If discovery works but TLS fails, check that Wireless Debugging is still enabled and that the access point does not isolate Wi-Fi clients. The app now matches the mDNS instance returned by pairing and reports the last connection error instead of trying unrelated ADB devices and showing a generic message.

The update downloader uses its own network connection and is separate from Scrcpy/ADB. A successful APK update does not prove that the ADB video/control connection is available.
