# NetScope

A native Android app for seeing what is on your network. Plain Java, no third-party libraries.

## Screens
- **Home:** Wi-Fi name, signal, channel, IP addresses, and your internet provider on request.
- **Devices:** finds devices on your local network (ping, port probes, mDNS, UPnP, NetBIOS).
- **Wi-Fi analyzer:** nearby networks, channel graph and the least crowded channel.
- **Bluetooth radar:** nearby devices with a rough distance estimate.
- **Speed test:** download, upload and ping, with the last five results.

## Privacy
No analytics, ads or accounts. The internet is contacted only when you tap:
- **Find my provider** asks `ipwho.is`, which sees your public IP address.
- **Start test** exchanges data with `speed.cloudflare.com`.

Device discovery stays on your local network.

## Limits
- Android does not give apps other devices' MAC addresses.
- Wi-Fi names and network scans need location permission and location turned on.
- Devices that sleep or block probes may not appear.
- Bluetooth distance is an estimate from signal strength.

## Build
Open in Android Studio (SDK 35), or let GitHub Actions build `app-debug.apk`.
