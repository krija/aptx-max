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

V rámci zvoleného kodeku si zároveň vypýta najvyššiu dostupnú frekvenciu a bitovú hĺbku.

Dôležité: aplikácia nepodvrhuje vendor-bity a nevytvára `aptX Lossless` z ničoho. Ak firmvér alebo slúchadlá neukazujú Lossless ako dostupný režim, vyberie sa najlepší režim zo skutočného selectable zoznamu. Na otestovanom Meizu 21 + Xiaomi Buds 5 Pro firmvér ukázal maximum `aptX Adaptive / 96 kHz / 24-bit / stereo`.

## Funkcie

- **Výber najlepšieho kodeku** s najvyššou frekvenciou / bitovou hĺbkou, akú zariadenie reálne ponúka.
- **Automaticky pri pripojení** (voliteľné) — Shizuku daemon sám nahodí najlepší kodek vždy, keď sa pripoja A2DP slúchadlá. Zapína sa prepínačom v appke.
- **Watchdog** — pár sekúnd po každom nahodení raz zopakuje aplikovanie, pre firmvéry, čo kodek vrátia späť.
- **Quick Settings dlaždica** — nahodenie najlepšieho kodeku jedným ťuknutím, bez otvárania appky.
- **Auto-kontrola pri otvorení** — pri otvorení appky sa rovno ukáže aktuálny kodek; ťuknutím na log ho skopíruješ do schránky.
- **Lokalizované** do angličtiny, slovenčiny a ruštiny — riadi sa jazykom zariadenia (predvolená angličtina).
- **Tmavý / svetlý režim** sa riadi systémovým prepínačom (natívny vzhľad `DeviceDefault`).
- Adaptívna ikona (vrátane monochromatického/témovaného variantu).

> Daemon pre auto-aplikáciu beží, kým žije Shizuku. Po reštarte (najmä ADB/wireless Shizuku) spusti Shizuku a raz otvor appku, nech sa znova aktivuje.

## Inštalácia

Hotový APK je v priečinku `releases/` ako `releases/aptx-max.apk`.

1. Nainštaluj Shizuku.
2. Spusti Shizuku cez ADB alebo root.
3. Nainštaluj `releases/aptx-max.apk`.
4. Otvor `aptX Max`, udeľ povolenie Shizuku a ťukni na `Zapnúť najlepší kodek` (alebo pridaj Quick Settings dlaždicu, prípadne zapni auto-aplikáciu).

## Zostavenie

### GitHub Actions (ľubovoľná platforma)

Repozitár obsahuje workflow `.github/workflows/build.yml`. Spusti ho ručne v záložke **Actions** (`workflow_dispatch`) alebo necháš bežať pri push-i. Nastaví Android SDK, zostaví a podpíše APK, nahrá ho ako artefakt `aptx-max` a **commitne `releases/aptx-max.apk` do repozitára** (predchádzajúci prepíše).

> Na forku: najprv povoľ Actions (záložka **Actions** → „I understand my workflows, enable them") a povoľ Actions push (**Settings → Actions → General → Workflow permissions → Read and write permissions**).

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
- `releases/aptx-max.apk` v repozitári.

APK sa podpisuje debug-kľúčom z `signing/debug.keystore`. Ten kľúč je v repozitári len pre reprodukovateľné testovacie zostavenia a pre aktualizácie poverch existujúceho APK; na produkčný release treba samostatný privátny kľúč.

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
