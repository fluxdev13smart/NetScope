# NetScope

A native Android network toolkit. Plain Java, no third-party libraries.

## Features
- **Overview:** live signal and latency graphs, Wi-Fi and address details, internet provider with logo.
- **Devices:** make, model, type, system guess, ping, open ports, search, filters, nicknames and new-device flags.
- **Wi-Fi analyzer:** channel graph, least crowded channel, security, standard and router maker per network.
- **Bluetooth:** radar, device type, maker, services and rough distance.
- **Speed test:** live graph, ping, jitter and history.
- **Tools:** ping, port scan, traceroute, DNS lookup, Wake-on-LAN.

## Privacy
No analytics, ads or accounts. The internet is contacted only when you ask:
- **Find my provider** asks `ipwho.is`, then downloads the icon from the provider's own website.
- **Start test** exchanges data with `speed.cloudflare.com`.
- **Also ping the internet** and the tools contact the address shown or typed.

## Limits
- Android hides most MAC addresses from apps. They appear only when a device shares its own.
- Make, model and system are read from what devices announce, and can be missing or wrong.
- Wi-Fi names and scans need location permission and location turned on.

## Credits
Maker names come from the IEEE OUI registry via the `oui-data` package (licence in `app/src/main/assets`).
