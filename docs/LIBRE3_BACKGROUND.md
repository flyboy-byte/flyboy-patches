# Libre 3 on Wear OS: background (collected 2026-12-17)

Leads gathered before the APK was inspected. Community reports are unconfirmed until checked on a
device. Findings from the APK itself are in [LIBRE3_RESEARCH.md](LIBRE3_RESEARCH.md).

## Boundaries
An experimental port on an unsupported watch is not the validated medical product. Do not rely on a
test build for readings or alarms, and do not defeat sensor security, integrity, warning or alarm
safeguards.

## Watches
| Watch | Factory images | Recovery access | Note |
|---|---|---|---|
| Pixel Watch 1 | yes | special debug adapter | less attractive |
| Pixel Watch 2 | yes | USB through the charging puck, OEM unlock, fastboot | AsteroidOS `aurora` port |
| Pixel Watch 3 | yes | USB debug and fastboot, OEM unlock | experimental UEFI work; 32-bit apps reported |
| Pixel Watch 4 and 5 | yes | special debug adapter | |

Also worth comparing: Samsung, OnePlus, Oppo and TicWatch models.

## Open questions, in order of risk
1. Can the watch read the sensor over NFC? Having NFC payments does not show it can read tags.
2. Does the app keep a BLE connection, reconnect, and alarm reliably while the watch sleeps?
3. Do Wear OS gaps (no WebView) block setup screens?
4. Does a re-signed APK run?
5. Battery and heat.

Read-only device check: `adb shell getprop ro.product.cpu.abilist` (also `abilist32`, `abilist64`,
`ro.zygote`) and `adb shell pm list features`.

## If an app ever needs 64-bit on a 32-bit watch
Not needed for Libre 3 US 3.6.10. Options, none tried: a mixed 32/64-bit stock-derived system, a
64-bit AOSP system image on the stock vendor partition, an Android container, or a watch that is
64-bit already.

## Links
- [Pixel Watch factory images](https://developers.google.com/android/images-watch), [OTA images](https://developers.google.com/android/ota-watch)
- [AsteroidOS Pixel Watch 2](https://asteroidos.org/watches/aurora/), [Pixel Watch 3 UEFI guides](https://github.com/WOA-Project/PixelWatch-Guides)
- [Juggluco on Wear OS](https://www.juggluco.nl/JugglucoWearOS/overview.html), [watch comparison](https://github.com/j-kaltes/Juggluco/wiki/WearOS-watches), [old patched Libre 3 notes](https://www.juggluco.nl/Juggluco/libre3/patched.html)
- [Wear OS standalone networking](https://developer.android.com/training/wearables/data/network-communication), [BLE in the background](https://developer.android.com/develop/connectivity/bluetooth/ble/background)
- [DensityToggle](https://github.com/channelramble/DensityToggle), [WearForge](https://github.com/dmitthedazed/wearforge)
