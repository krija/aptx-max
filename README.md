# aptX Max

*[English](README.md) · [Slovensky](README.sk.md) · [Русский](README.ru.md)*

`aptX Max` is a small Android app that selects the best available A2DP codec on connected Bluetooth headphones through Shizuku.

It reads `BluetoothCodecStatus`, takes the `mCodecsSelectableCapabilities` list for each connected A2DP device and picks the best option that is actually available:

1. an explicit Lossless codec, if the firmware exposes it as a separate codec/capability;
2. aptX Adaptive;
3. LHDC/LHAC;
4. LDAC;
5. aptX HD;
6. aptX;
7. LC3/Opus;
8. AAC/SBC.

Within the chosen codec it also requests the highest selectable sample rate and bit depth.

Important: the app does not fake vendor bits and does not conjure `aptX Lossless` out of thin air. If the firmware or the headphones do not expose Lossless as an available mode, the best mode from the real selectable list is chosen. On a tested Meizu 21 + Xiaomi Buds 5 Pro the firmware reported a maximum of `aptX Adaptive / 96 kHz / 24-bit / stereo`.

## Features

- **Best-codec selection** with the highest sample rate / bit depth the device actually offers.
- **Auto-apply on connect** (optional) — a Shizuku daemon re-applies the best codec automatically whenever A2DP headphones connect. Toggle it with the switch in the app.
- **Watchdog** — a few seconds after each apply it re-applies once, in case the firmware reverts the codec.
- **Quick Settings tile** — apply the best codec with one tap, without opening the app.
- **Auto-check on launch** — the current codec is shown when you open the app; tap the log to copy it to the clipboard.
- **Localized** into English, Slovak and Russian — follows the device language (defaults to English).
- **Dark / light theme** follows the system switch (native `DeviceDefault` look).
- Adaptive launcher icon (with a monochrome/themed variant).

> The auto-apply daemon runs while Shizuku is alive. After a reboot (especially ADB/wireless Shizuku), start Shizuku and open the app once to re-arm it.

## Installation

A ready-made APK is at `releases/aptx-max.apk`.

1. Install Shizuku.
2. Start Shizuku via ADB or root.
3. Install `releases/aptx-max.apk`.
4. Open `aptX Max`, grant the Shizuku permission and tap `Enable best codec` (or add the Quick Settings tile, or turn on auto-apply).

## Build

### GitHub Actions (any platform)

The repository ships a workflow at `.github/workflows/build.yml`. Run it manually from the **Actions** tab (`workflow_dispatch`) or let it run on push. It sets up the Android SDK, builds and signs the APK, uploads it as the `aptx-max` artifact, and commits `releases/aptx-max.apk` to the repository (replacing the previous one).

> On a fork: enable Actions first (**Actions** tab → "I understand my workflows, enable them"), and allow Actions to push (**Settings → Actions → General → Workflow permissions → Read and write permissions**).

### Local (Windows)

Requirements:

- Windows;
- Android SDK Platform `android-36` or newer;
- Android SDK Build Tools with `aapt2`, `d8`, `zipalign`, `apksigner`;
- a JDK, e.g. the Android Studio JBR.

Build:

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

Outputs:

- `build/aptx-max.apk`;
- `build/set-a2dp-codec.dex`;
- `releases/aptx-max.apk` in the repository.

The APK is signed with the debug key from `signing/debug.keystore`. That key is in the repository only for reproducible test builds and for updating over the existing APK; a production release needs a separate private key.

## ADB helper

For a one-off run without the APK you can push the helper to the phone:

```powershell
adb push build\set-a2dp-codec.dex /data/local/tmp/set-a2dp-codec.dex
adb shell CLASSPATH=/data/local/tmp/set-a2dp-codec.dex app_process /system/bin SetA2dpCodec
```

Script for the Android shell:

```sh
/data/local/tmp/set_best_a2dp_codec.sh
```

## On-device checks

Useful commands:

```sh
settings get global bluetooth_a2dp_codec
settings get global bluetooth_a2dp_codec_sample_rate
settings get global bluetooth_a2dp_codec_bits_per_sample
dumpsys bluetooth_manager | grep -i -E 'Current Codec|mCodecConfig|mCodecsSelectableCapabilities'
```
