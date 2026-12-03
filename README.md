# HS110 Smart Plugs – Android app

An Android app to switch, time and monitor **TP-Link HS110** (and HS100) smart plugs on your
local network, without the Kasa app or any cloud account. It is the companion of the KDE Plasma
widget [HS110Plasmoid](https://github.com/sergiodavies/HS110Plasmoid) and offers the
same functions and settings.

- On/off switch for each plug, up to 16 plugs
- Live power draw, how long the plug has been on (from the plug's own counter), and energy used
  in the current on-period (HS110 only)
- **Timers:** "switch on for 30 min", or "switch off after 2 h" on a running plug, with presets
  and a custom time. The countdown is stored **in the plug itself**, so it still fires when the
  phone is off the network or the app is closed
- Optional default on-time per plug, applied when you use the switch
- Optional confirmation before switching on and/or off, per plug
- Per-plug name, IP address and icon; add, remove and reorder plugs; refresh interval
- Settings can be copied as JSON, and the Plasma widget's settings can be imported

## Installing

**Ready-built APK.** Every push to this repository is built by GitHub Actions. Open the
**Actions** tab, choose the latest successful **Build APK** run, download the `hs110plugs-apk`
artifact, unzip it and open `app-debug.apk` on the phone (allow installing from that source when
Android asks).

**Building it yourself.** Open the folder in Android Studio and press *Run*, or from a terminal
with the Android SDK installed:

```sh
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The build is signed with the key in `app/debug.keystore`, which is committed on purpose: every
build, wherever it is made, can be installed over the previous one without losing settings.
It is not suitable for publishing in an app store.

## Moving the settings over from the Plasma widget

On the computer:

```sh
grep plugsJson ~/.config/plasma-org.kde.plasma.desktop-appletsrc
```

Copy the output to the phone (the whole line is fine), then in the app open
**Settings → ⋮ → Import JSON**. Names, addresses, confirmations and default on-times are kept;
Breeze icon names are mapped to the closest icon available in the app.

## How it works

The app speaks the protocol documented by
[softScheck/tplink-smartplug](https://github.com/softScheck/tplink-smartplug): JSON commands over
TCP port 9999, obfuscated with an XOR "autokey" cipher (initial key 171) and a 4-byte length
prefix. All plugs are polled in parallel while the app is on screen; nothing runs in the
background, because the timers live in the plugs.

- **On-time** comes from the plug's `on_time` counter, so it is right even if the plug was
  switched on by another program. It restarts if the plug reboots (e.g. after a power cut).
- **Energy** is the difference in the plug's cumulative meter since the app first saw the plug
  on. The starting reading is remembered between app launches as long as the plug stays on. If
  the plug was already on when the app first saw it, the label says "measured since HH:MM".
- When a time limit is requested, the countdown is read back from the plug; if the plug did not
  keep it, the plug is switched off again instead of being left on indefinitely.

## Limitations

- **Android 17 and local-network access.** The app targets Android 15 (API 35). From Android 17,
  apps that target API 37 or later must ask the user for the *local network* permission before
  they can reach devices on the LAN; apps with an older target keep access. Raising
  `targetSdk` to 37 will need a runtime request for `ACCESS_LOCAL_NETWORK`.
- **Same network only.** The plugs are reached directly on the LAN; the app does not work from
  outside your home network.
- **Firmware.** Some newer TP-Link firmware disables the unencrypted port-9999 protocol. If your
  plugs work with softScheck's `tplink_smartplug.py`, they work here.
- **No authentication.** Anything on your network can switch these plugs.
- **Safety.** Timers and remote switching are a convenience, not a safety device.

## Licence

[Creative Commons Attribution-NonCommercial-ShareAlike 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/)
(CC BY-NC-SA 4.0) – see [LICENSE](LICENSE). Non-commercial use only; modified versions must be
shared under the same licence, and please publish their source.

This is a source-available licence, not "open source" in the sense of the Open Source
Initiative's definition. For commercial use, contact the author.
