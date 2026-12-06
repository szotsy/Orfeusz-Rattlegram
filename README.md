# Orfeusz Rattlegram (OR)

An independent Android radio-messaging project based on the Rattlegram audio modem.

## Project status

**Initial project setup. Development has not started and no APK is available yet.**

The project aims to add:
- Background message reception with silent Android notifications and configurable vibration (no notification audio).
- Addressed messages, acknowledgements and message history.
- Two-way GPS position sharing and manual position requests.
- Offline maps and terrain-aware radio coverage estimation.

The Rattlegram audio modem remains the underlying transport. New application and protocol features will be developed separately.

## Product identity and UI

- **Name:** Orfeusz Rattlegram
- **Short name:** OR
- **Relationship:** independent application and repository; not a module of Orfeusz Gateway (OG).
- **Interface:** follow OG's visual language: dark surfaces, clear status hierarchy, consistent panels, typography, spacing and controls.
- **Accent:** use the green associated with Rattlegram's snake as the OR brand accent.
- **Launcher icon:** adapt the OG icon's overall design, replace “OG” with “OR”, and recolor the mark in Rattlegram green.

The complete UI, settings, notifications and in-app help are planned in Hungarian, English, German and Russian. On first launch, use the device language when supported; allow manual selection in settings. New features must include all four translations.

See [docs/OR-DESIGN.md](docs/OR-DESIGN.md) for the UI and identity specification.

## Licensing

The Orfeusz Rattlegram project and original contributions are intended to be licensed under **GNU GPL-3.0-only**. Third-party code retains its original license and notices. See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Upstream

The upstream Rattlegram project is maintained by Ahmet Inan:
https://github.com/aicodix/rattlegram

The upstream Android/C++ source is the technical baseline. Preserve its license and notices, record the exact imported commit, and keep local modifications identifiable. See [UPSTREAM.md](UPSTREAM.md).

## Development principles

1. Establish and verify a clean upstream build before adding application features.
2. Do not claim background operation or any other capability until it is implemented and tested.
3. Keep the interface responsive on phones and tablets.
4. Keep connection, receive, transmit and error states distinct and grounded in actual app state.
