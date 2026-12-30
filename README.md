# SplitTimeZone for Android

[Download CLI 1.1.0](https://github.com/krotname/SplitTimeZone/releases/tag/cli-v1.1.0) - [CLI usage](portable/README.md) - [Experimental clients and validation (RU)](docs/platforms.ru.md)

**English** - [Русский](README.ru.md) - [Roadmap (RU)](ROADMAP.ru.md) - [Download APK 2.3.2](https://github.com/krotname/SplitTimeZone/releases/download/v2.3.2/SplitTimeZone-2.3.2.apk) - [Release notes](https://github.com/krotname/SplitTimeZone/releases/latest)

SplitTimeZone gives selected Chrome tabs the time zone of your home network exit. The Android clock and other sites keep the device time zone. It runs on the phone, needs no account and needs no USB connection or desktop companion.

**2.3.2** is the AppGallery compliance release. It keeps local wireless debugging and removes the privileged root module and startup scripts. It adds a mandatory privacy-policy notice on first launch, a permanent policy link in Settings and About, and the developer name in the policy.

[Distribution and privacy checks (RU)](docs/channels.ru.md) - [Privacy policy (RU)](docs/privacy.ru.md)

![Two tabs at the same instant, one using Android time and one using the exit time](docs/splittimezone.svg)

Tap the refresh icon to read the service status or the info icon for scan counts. The screen updates from service events without a timer. Use **Appearance** and **Language** to override system defaults for the app. The domain field keeps unfinished edits when the window is resized. Only confirmed settings affect the worker.

## Before installing

Use the primary Android user on Android 14 or later, stable Google Chrome with its local debugging socket, and home Wi-Fi on `wlan0` with an IPv4 gateway. In Android Developer options enable **Wireless debugging**. It grants sensitive debugging access; use it only on your own device and a trusted network.

Your router must already send the listed domains and the exit checks through the same exit. SplitTimeZone does not configure a VPN, proxy or traffic accelerator, does not change routes, WebRTC or Android time settings, and does not speed up traffic. One exit is supported at a time.

## Get started

1. Download the signed APK from [GitHub Releases](https://github.com/krotname/SplitTimeZone/releases/latest). Check the published SHA-256 before installing. On first launch read the privacy notice and tap **Agree and continue**; the policy is always available in Settings and About.
2. Join your home Wi-Fi. In Android Developer options, enable Wireless debugging. Keep the settings page and SplitTimeZone open side by side in split screen.
3. Tap **Service -> Pair phone** in SplitTimeZone and **Pair device with pairing code** in Settings. Enter the pairing port and the six-digit code. The main settings page shows a different port for connections. Only fill in the optional connection port if discovery fails.
4. In **Rules**, enter the hostnames served through your home exit, one per line. For example, `example.org` includes `www.example.org`. Tap **Use this Wi-Fi** and allow notifications to see the stop button.
5. Open Chrome and allow time for the first exit check. Reload a page if it cached the device zone. To inspect counters, use **Home -> Details**. Opening SplitTimeZone backgrounds Chrome.

| Phone state | What happens |
| --- | --- |
| Home network, Chrome in front | Checks Chrome tabs and refreshes the exit approximately every 90 seconds after success |
| Chrome in the background or closed | Drops tab connections and stops polling |
| Another gateway or mobile data | Removes overrides and waits for a network event |
| Back at home | Resumes with Chrome in front if the service and its debugging connection are available |

The service runs as a foreground service with a stop control. Android can turn off wireless debugging after a network change or reboot. If this happens, enable it again on trusted Wi-Fi and tap **Home -> Resume**. After a restart, start the service manually. You do not need a computer or Shizuku.

## What stays on the phone

The worker reads tab URLs locally to match hostnames. It checks the public exit through cleanip.io, ipinfo.io and ipwho.is. These services see the exit address. SplitTimeZone sends them no tab URLs. See [privacy, limitations and removal](docs/privacy.ru.md) before granting access.

[Build and test](CONTRIBUTING.md) - [Report a bug](https://github.com/krotname/SplitTimeZone/issues/new) - [Security](SECURITY.md) - [MIT license](LICENSE)
