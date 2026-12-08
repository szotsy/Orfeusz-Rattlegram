# Orfeusz Rattlegram

**Android radio text messaging with GPS position sharing.**

Orfeusz Rattlegram (OR) is an independent Android application built on the audio modem from the original [Rattlegram](https://github.com/aicodix/rattlegram) project. It extends Rattlegram's radio text messaging with a practical operator interface, background reception and radio-based position sharing.

> **Status:** public alpha release. Current release: `0.1.0-alpha7.5.3`. The application is under active development; alpha features and stability may change.

## Screenshots

**Messages – organized conversation view**

![Organized incoming and outgoing messages](docs/Screenshot_20261208_094700_Orfeusz%20Rattlegram.jpg)

**Menu – quick access to the main features**

![Application main menu](docs/Screenshot_20261208_094707_Orfeusz%20Rattlegram.jpg)

**Online map – own position and received stations**

![Online map showing stations and the connecting distance line](docs/Screenshot_20261208_094730_Orfeusz%20Rattlegram.jpg)

**Offline radar – stations and distance rings without an internet connection**

![Offline radar with distance rings and station markers](docs/Screenshot_20261208_094742_Orfeusz%20Rattlegram.jpg)

## What does Orfeusz add to Rattlegram?

The original Rattlegram provides the audio-frequency modem transport. Orfeusz builds on it and adds these application-level features:

- **Background reception:** an Android foreground service keeps reception active while the app is not on screen. Android requires microphone permission and a persistent service notification; device power-management policies may affect operation.
- **Message log:** received and transmitted messages, sender callsigns and timestamps are shown in a readable conversation-style interface.
- **Ping:** send a short radio test message and receive incoming ping notifications.
- **GPS position transmission:** manually send the device's current coordinates as radio data.
- **Incoming position handling:** received coordinates are saved per callsign and can be displayed later on the map.
- **Online map:** view your own position and received stations, select a station, see distance and a connecting line.
- **Offline radar:** a radar-style view of received stations around your own position, usable without a network connection.
- **Compass:** north-up or heading-up orientation in the map and radar views.
- **Station handling:** received stations have individual markers; select which station's distance and connection you want to inspect.
- **Flexible audio settings:** configure the input audio source, receive and transmit channels, sample rate, carrier frequency and transmission mode.
- **Receive-level meter:** visual feedback for the incoming audio signal level.
- **Vibration alerts:** configurable vibration feedback for incoming messages.
- **Multilingual interface:** Hungarian, English, German and Russian language resources.

## Orfeusz vs. original Rattlegram

| Feature | Original Rattlegram | Orfeusz Rattlegram |
|---|---|---|
| Rattlegram audio modem | Yes | Yes, based on the original modem |
| Radio text messaging | Yes | Yes |
| Ping | Yes | Yes |
| Message log and conversation bubbles | Basic interface | Extended operator interface |
| Background reception service | Not part of the original app | Yes |
| GPS position send/receive | No | Yes |
| Online map with station positions | No | Yes |
| Offline radar | No | Yes |
| Distance and compass | No | Yes |
| Per-station markers | No | Yes |
| Extended audio and vibration settings | Basic modem settings | Extended settings |

The differences are at the application level. OR does not claim greater radio range, improved modem sensitivity or different RF performance compared with the original Rattlegram modem.

## Limitations

- GPS position transmission is currently **manual**; automatic or scheduled position reports are not implemented.
- Position sharing is sent as radio data, not through an internet-based tracking service.
- The offline radar is not a downloadable offline map package; it displays positions, directions and distances.
- Background reception requires microphone permission and the Android foreground-service mechanism. Some manufacturer power-management policies may interrupt it.
- Sharing the original Rattlegram modem does not mean that unmodified Rattlegram clients can interpret OR's custom GPS payload format.

## Download

The latest alpha APK and release notes are available on [GitHub Releases](https://github.com/szotsy/Orfeusz-Rattlegram/releases).

## Requirements

- Android 6.0 (API 23) or later.
- Microphone permission for radio reception.
- Location permission for GPS features.
- Internet access for the online map; the offline radar works without internet.

## Build

The project uses the Gradle Wrapper. Android SDK 36, Android NDK `28.2.13676358` and CMake `3.22.1` are required.

Build a debug APK:

```bash
./gradlew assembleDebug
```

GitHub Actions builds a debug APK automatically. A signed release build requires the Android signing key configured in the repository secrets.

## Original project and licensing

Orfeusz Rattlegram is based on the Android/C++ source code of **Rattlegram**, created by Ahmet Inan.

- Upstream project: [aicodix/rattlegram](https://github.com/aicodix/rattlegram)
- Imported upstream version: **1.19**
- Imported commit: `c850991f74970b382790d87565388adadb3ea95a`
- Original Rattlegram license: **0BSD**
- License for original Orfeusz-specific contributions: **GNU GPL-3.0-only**

The GPL-3.0 license does not replace the original Rattlegram 0BSD license or the licenses of other third-party components. Copyright and license notices must be retained. See:

- [LICENSE](LICENSE) – full GPL-3.0 text
- [LICENSES.md](LICENSES.md) – license scope and summary
- [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) – third-party components and attributions
- [UPSTREAM.md](UPSTREAM.md) – exact upstream revision and import details
- [UPSTREAM_README.md](UPSTREAM_README.md) – original upstream README

## Privacy

Microphone audio is used to decode Rattlegram messages. Reception uses a temporary in-memory buffer; microphone audio is not saved as an audio recording. Decoded messages and shared coordinates are stored locally as required by the application's features.

## Contributing

Please report bugs and feature requests through [GitHub Issues](https://github.com/szotsy/Orfeusz-Rattlegram/issues).
