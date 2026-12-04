# Android 11 wireless ADB pairing

## Network requirement

Redmi 9C NFC (Android 11) and TEYES must be on the same local Wi-Fi network. Redmi connects as a Wi-Fi client; do not enable its hotspot. A home router, portable router, or TEYES-provided Wi-Fi access point can provide the network if it allows the two clients to communicate. Internet access is not required. The legacy four-digit PIN mode may ask for the phone hotspot; that is a separate old connection mode and is not required for Scrcpy.

TEYES does not need its own "ADB over Wi-Fi" developer setting. CarTerminal Client runs the ADB host and connects over the local network to the phone's Wireless Debugging pairing endpoint. On the client screen, use **Pair ADB over Wi-Fi (Android 11+)**; do not use the generic legacy **Connect** button to start Scrcpy.

## Pairing flow in the development branch

1. Connect the phone and head unit to the same normal Wi-Fi network.
2. On Redmi, enable **Developer options → Wireless debugging**.
3. On the Wireless debugging page, note its IP address and normal connection port.
4. Open **Pair device with pairing code** and enter its pairing port and six-digit code in CarTerminal Client on TEYES, along with the phone's IP and the normal connection port.
5. The client performs the ADB TLS 1.3 + SPAKE2 pairing and stores a per-install ADB host key/certificate in TEYES app-private no-backup storage. PINs and derived pairing secrets are not logged or persisted.
6. Confirm the ADB connection in CarTerminal Client, then start the Scrcpy virtual display.

The pairing port and connection port are different. Wireless Debugging may change its connection port or phone IP after toggling Wi-Fi or rebooting. The client now tries the saved endpoint first, then discovers `_adb-tls-connect._tcp` using Android NSD/mDNS and updates the saved address after ADB TLS authentication succeeds. If the access point blocks multicast/mDNS, re-enter the current IP and connection port or use a network that permits local device discovery. The phone must remain on the same Wi-Fi LAN while using Scrcpy.

## Limits

This implements Android 11+ Wireless Debugging pairing and its TLS ADB transport. The existing legacy ADB-over-TCP port 5555 path remains as fallback for already configured devices. Pairing has automated protocol/build checks; Redmi-to-TEYES operation, OEM network isolation/mDNS behavior, reconnect behavior, audio/video timing, and TEYES TLS provider support still require the physical test.
