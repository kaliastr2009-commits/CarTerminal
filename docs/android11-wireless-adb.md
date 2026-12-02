# Android 11 wireless ADB pairing

## Network requirement

Redmi 9C NFC (Android 11) and TEYES must be connected as Wi-Fi clients to the same local access point/router. The phone's portable hotspot mode is not suitable: MIUI only exposes Android Wireless Debugging while the phone is connected to Wi-Fi. Internet access is not required, but the access point must allow clients to communicate with each other.

TEYES does not need its own "ADB over Wi-Fi" developer setting. CarTerminal Client runs the ADB host and connects over the local network to the phone's Wireless Debugging pairing endpoint.

## Pairing flow in the development branch

1. Connect the phone and head unit to the same normal Wi-Fi network.
2. On Redmi, enable **Developer options → Wireless debugging**.
3. On the Wireless debugging page, note its IP address and normal connection port.
4. Open **Pair device with pairing code** and enter its pairing port and six-digit code in CarTerminal Client on TEYES, along with the phone's IP and the normal connection port.
5. The client performs the ADB TLS 1.3 + SPAKE2 pairing and stores a per-install ADB host key/certificate in TEYES app-private no-backup storage. PINs and derived pairing secrets are not logged or persisted.
6. Confirm the ADB connection in CarTerminal Client, then start the Scrcpy virtual display.

The pairing port and connection port are different. Wireless Debugging may change the normal connection port after it is toggled or the phone reboots; repeat pairing/configuration when the endpoint changes. The phone must remain on the same Wi-Fi LAN while using Scrcpy.

## Limits

This implements Android 11+ Wireless Debugging pairing and its TLS ADB transport. The existing legacy ADB-over-TCP port 5555 path remains as fallback for already configured devices. Pairing has automated protocol/build checks; Redmi-to-TEYES operation, OEM network isolation, reconnect behavior, audio/video timing, and TEYES TLS provider support still require the physical test.
