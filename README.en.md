# Orfeusz Rattlegram

**Android radio text messaging with GPS position sharing.**

Orfeusz Rattlegram (OR) is an independent Android application built on the audio modem from the original [Rattlegram](https://github.com/aicodix/rattlegram) project. It extends Rattlegram's radio text messaging with a practical operator interface, background reception and radio-based position sharing.

> **Status:** the `1.0.0` debug build has been built on the development branch; the `main` branch and release tag remain unchanged.

## Screenshots

**Messages – organized conversation view**

![Organized incoming and outgoing messages](docs/Screenshot_20261208_094700_Orfeusz%20Rattlegram.jpg)

**Menu – quick access to the main features**

![Application main menu](docs/Screenshot_20261208_094707_Orfeusz%20Rattlegram.jpg)

**Offline radar – stations and distance rings without an internet connection**

![Offline radar with distance rings and station markers](docs/Screenshot_20261208_094742_Orfeusz%20Rattlegram.jpg)

## What does Orfeusz add to Rattlegram?

The original Rattlegram provides the audio-frequency modem transport. Orfeusz builds on it and adds these application-level features:

- **Background reception:** an Android foreground service keeps reception active while the app is not on screen. Android requires microphone permission and a persistent service notification; device power-management policies may affect operation.
- **Message log:** received and transmitted messages, sender callsigns and timestamps are shown in a readable conversation-style interface.
- **Ping:** send a short radio test message and receive incoming ping notifications.
- **GPS position transmission:** manually send the device's current coordinates as radio data.
- **Incoming position handling:** received coordinates are saved per callsign and displayed on the radar.
- **Offline radar:** a radar-style view of received stations around your own position, usable without a network connection.
- **Organic Maps export:** one tap exports all current partner positions to a GPX file with each partner's callsign as its waypoint name; Orfeusz opens Organic Maps directly, or opens Google Play if it is not installed.
- **Compass:** north-up or heading-up orientation in the radar view.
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
| Export of named partner points to Organic Maps | No | Yes |
| Offline radar | No | Yes |
| Distance and compass | No | Yes |
| Per-station markers | No | Yes |
| Extended audio and vibration settings | Basic modem settings | Extended settings |

The differences are at the application level. OR does not claim greater radio range, improved modem sensitivity or different RF performance compared with the original Rattlegram modem.

## Limitations

- GPS position transmission is currently **manual**; automatic or scheduled position reports are not implemented.
- Position sharing is sent as radio data, not through an internet-based tracking service.
- The offline radar is not a downloadable map package; it displays own and partner positions, directions and distances.
- Organic Maps is a separate app; Orfeusz hands off named partner points using the GPX format.
- Background reception requires microphone permission and the Android foreground-service mechanism. Some manufacturer power-management policies may interrupt it.
- Sharing the original Rattlegram modem does not mean that unmodified Rattlegram clients can interpret OR's custom GPS payload format.

## Download

The development-branch debug APK is available in the artifacts of the [GitHub Actions build](https://github.com/szotsy/Orfeusz-Rattlegram/actions/runs/48234462830). This is not a public release yet.

## Requirements

- Android 6.0 (API 23) or later.
- Microphone permission for radio reception.
- Location permission for GPS features.
- Organic Maps must be installed to import exported points; if it is missing, Orfeusz opens its Google Play listing.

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
