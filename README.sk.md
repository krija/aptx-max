# aptX Max

*[English](README.md) · [Slovensky](README.sk.md) · [Русский](README.ru.md)*

`aptX Max` je malá Android aplikácia, ktorá cez Shizuku vyberie najlepší dostupný A2DP kodek na pripojených Bluetooth slúchadlách.

Načíta `BluetoothCodecStatus`, vezme zoznam `mCodecsSelectableCapabilities` pre každé pripojené A2DP zariadenie a vyberie najlepšiu reálne dostupnú možnosť:

1. explicitný Lossless kodek, ak ho firmvér ukazuje ako samostatný codec/capability;
2. aptX Adaptive;
3. LHDC/LHAC;
4. LDAC;
5. aptX HD;
6. aptX;
7. LC3/Opus;
8. AAC/SBC.

Dôležité: aplikácia nepodvrhuje vendor-bity a nevytvára `aptX Lossless` z ničoho. Ak firmvér alebo slúchadlá neukazujú Lossless ako dostupný režim, vyberie sa najlepší režim zo skutočného selectable zoznamu. Na otestovanom Meizu 21 + Xiaomi Buds 5 Pro firmvér ukázal maximum `aptX Adaptive / 96 kHz / 24-bit / stereo`.

## Jazyky a vzhľad

- **Lokalizované** do angličtiny, slovenčiny a ruštiny — rozhranie sa riadi jazykom zariadenia (pri ostatných jazykoch je predvolená angličtina).
- **Tmavý / svetlý režim** sa riadi systémovým prepínačom (natívny vzhľad `DeviceDefault`).
- Adaptívna ikona (vrátane monochromatického/témovaného variantu).

## Inštalácia

Hotový APK je v `releases/aptx-max.apk`.

1. Nainštaluj Shizuku.
2. Spusti Shizuku cez ADB alebo root.
3. Nainštaluj `releases/aptx-max.apk`.
4. Otvor `aptX Max`, udeľ povolenie Shizuku a ťukni na `Zapnúť najlepší kodek`.

## Zostavenie

### GitHub Actions (ľubovoľná platforma)

Repozitár obsahuje workflow `.github/workflows/build.yml`. Spusti ho ručne v záložke **Actions** (`workflow_dispatch`) alebo necháš bežať pri push-i. Nastaví Android SDK, zostaví a podpíše APK a nahrá ho ako artefakt `aptx-max` (obsahuje `releases/aptx-max.apk` a `build/set-a2dp-codec.dex`).

> Na forku najprv povoľ Actions v záložke **Actions** („I understand my workflows, enable them").

### Lokálne (Windows)

Potrebné:

- Windows;
- Android SDK Platform `android-36` alebo novšiu;
- Android SDK Build Tools s `aapt2`, `d8`, `zipalign`, `apksigner`;
- JDK, napr. Android Studio JBR.

Zostavenie:

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

Výstupy:

- `build/aptx-max.apk`;
- `build/set-a2dp-codec.dex`;
- aktualizovaný `releases/aptx-max.apk`.

APK sa podpisuje debug-kľúčom z `signing/debug.keystore`. Ten kľúč je v repozitári len pre reprodukovateľné testovacie zostavenia a pre aktualizácie poverch APK z `releases/`; na produkčný release treba samostatný privátny kľúč.

## ADB helper

Na jednorazové spustenie bez APK môžeš poslať helper do telefónu:

```powershell
adb push build\set-a2dp-codec.dex /data/local/tmp/set-a2dp-codec.dex
adb shell CLASSPATH=/data/local/tmp/set-a2dp-codec.dex app_process /system/bin SetA2dpCodec
```

Skript pre Android shell:

```sh
/data/local/tmp/set_best_a2dp_codec.sh
```

## Kontrola na zariadení

Užitočné príkazy:

```sh
settings get global bluetooth_a2dp_codec
settings get global bluetooth_a2dp_codec_sample_rate
settings get global bluetooth_a2dp_codec_bits_per_sample
dumpsys bluetooth_manager | grep -i -E 'Current Codec|mCodecConfig|mCodecsSelectableCapabilities'
```
