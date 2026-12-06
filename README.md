# Orfeusz Rattlegram

An independent Android radio-messaging project based on the Rattlegram audio modem.

## Project status

**Foundation imported; first Orfeusz-branded interface is implemented and its debug build is being validated.** No public release is available yet.

Current baseline:
- Upstream Rattlegram Android/C++ source imported.
- Orfeusz application identity, dark green visual theme, launcher icon and first home screen added.
- Debug build workflow configured in GitHub Actions.

Planned application features:
- Background message reception with silent Android notifications and configurable vibration.
- Addressed messages, acknowledgements and message history.
- Two-way GPS position sharing and manual position requests.
- Offline maps and terrain-aware radio coverage estimation.

The Rattlegram audio modem remains the underlying transport. New application and protocol features will be developed separately.

## Product identity and UI

- **Name:** Orfeusz Rattlegram
- **Short name:** OR
- **Application ID:** `hu.orfeusz.rattlegram`
- **Relationship:** independent application and repository; not a module of Orfeusz Gateway (OG).
- **Interface:** follow OG's visual language: dark surfaces, clear status hierarchy, consistent panels, typography, spacing and controls.
- **Accent:** Rattlegram-inspired bright green.
- **Launcher icon:** OG-inspired frame with OR monogram in green.

The complete UI, settings, notifications and in-app help are planned in Hungarian, English, German and Russian. On first launch, use the device language when supported; allow manual selection in settings. New features must include all four translations.

See [docs/OR-DESIGN.md](docs/OR-DESIGN.md) for the UI and identity specification.

## Licensing

The Orfeusz Rattlegram project and original contributions are intended to be licensed under **GNU GPL-3.0-only**. Third-party code retains its original license and notices. See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Upstream

The upstream Rattlegram project is maintained by Ahmet Inan:
https://github.com/aicodix/rattlegram

The upstream Android/C++ source is the technical baseline. Preserve its license and notices, record the exact imported commit, and keep local modifications identifiable. See [UPSTREAM.md](UPSTREAM.md).

## Development principles

1. Preserve the upstream modem functionality and its license notices.
2. Do not claim background operation or any other capability until it is implemented and tested.
3. Keep the interface responsive on phones and tablets.
4. Keep connection, receive, transmit and error states distinct and grounded in actual app state.
